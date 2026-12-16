// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.assets

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class AssetType { GOLD, STOCK, FUND, OTHER }

enum class AssetTransactionKind { BUY, SELL, INCOME }

/** The persisted fields are deliberately decimal text, never binary floating point. */
data class Asset(
    val id: String,
    val name: String,
    val type: AssetType,
    val symbolOrKarats: String,
    val quoteCurrency: String,
    val unit: String,
    val resaleDeductionPct: BigDecimal = BigDecimal.ZERO,
    val archived: Boolean = false,
    val goldForm: String? = null,
    val priceMode: String = "MANUAL",
)

data class AssetTransaction(
    val id: String,
    val assetId: String,
    val kind: AssetTransactionKind,
    val date: LocalDate,
    val quantity: BigDecimal,
    val unitPrice: BigDecimal,
    val feeMinor: Long,
    /** Cash paid for a buy, or cash received after fees for a sale, in quote-currency minor units. */
    val totalMinor: Long,
    val txnId: String? = null,
    val note: String = "",
)

data class AverageCostPosition(
    val quantity: BigDecimal = BigDecimal.ZERO,
    val costMinor: Long = 0,
    val realizedProfitMinor: Long = 0,
)

object AssetValuation {
    /** Valuation is dealer buy price less the asset-specific resale deduction. */
    fun valueMinor(
        quantity: BigDecimal,
        dealerBuyPrice: BigDecimal,
        currencyDecimals: Int,
        resaleDeductionPct: BigDecimal,
    ): Long {
        require(quantity >= BigDecimal.ZERO && dealerBuyPrice >= BigDecimal.ZERO)
        require(resaleDeductionPct >= BigDecimal.ZERO && resaleDeductionPct <= BigDecimal(100))
        // One HALF_UP rounding, at the end: rounding the gross and the deduction separately can differ by a minor unit.
        return quantity
            .multiply(dealerBuyPrice)
            .multiply(BigDecimal(100).subtract(resaleDeductionPct))
            .movePointRight(currencyDecimals)
            .divide(BigDecimal(100), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun netWorthMinor(
        cashBaseMinor: Long,
        holdingBaseMinors: Iterable<Long>,
    ): Long = holdingBaseMinors.fold(cashBaseMinor, Math::addExact)
}

/** Moving average cost; sells release cost at the average cost immediately before the sale. */
object AverageCost {
    /** Same-day buys come before sells, so a buy and a sell on one date never depend on the order of their ids. */
    internal fun ordered(transactions: List<AssetTransaction>): List<AssetTransaction> =
        transactions.sortedWith(
            compareBy<AssetTransaction> { it.date }.thenBy { if (it.kind == AssetTransactionKind.SELL) 1 else 0 }.thenBy { it.id },
        )

    fun position(transactions: List<AssetTransaction>): AverageCostPosition =
        ordered(transactions).fold(AverageCostPosition()) { state, txn ->
            require(txn.quantity > BigDecimal.ZERO) { "Asset quantity must be positive" }
            require(txn.totalMinor >= 0) { "Asset total must not be negative" }
            when (txn.kind) {
                AssetTransactionKind.BUY -> {
                    state.copy(
                        quantity = state.quantity.add(txn.quantity),
                        costMinor = Math.addExact(state.costMinor, txn.totalMinor),
                    )
                }

                AssetTransactionKind.SELL -> {
                    require(state.quantity >= txn.quantity) { "Cannot sell more than the holding" }
                    val released =
                        BigDecimal
                            .valueOf(state.costMinor)
                            .multiply(txn.quantity)
                            .divide(state.quantity, 0, RoundingMode.HALF_UP)
                            .longValueExact()
                    state.copy(
                        quantity = state.quantity.subtract(txn.quantity),
                        costMinor = Math.subtractExact(state.costMinor, released),
                        realizedProfitMinor = Math.addExact(state.realizedProfitMinor, Math.subtractExact(txn.totalMinor, released)),
                    )
                }

                AssetTransactionKind.INCOME -> {
                    state.copy(realizedProfitMinor = Math.addExact(state.realizedProfitMinor, txn.totalMinor))
                }
            }
        }
}

/** The first sale that is larger than what was held on its date, or null when the whole history is possible. */
data class LotViolation(
    val transactionId: String,
    val date: LocalDate,
    val heldQuantity: BigDecimal,
    val soldQuantity: BigDecimal,
)

/** Checks a trade history before it is written, so [AverageCost.position] never meets an impossible one. */
object AssetLotRules {
    fun firstViolation(transactions: List<AssetTransaction>): LotViolation? {
        var held = BigDecimal.ZERO
        for (txn in AverageCost.ordered(transactions)) {
            if (txn.kind == AssetTransactionKind.BUY) {
                held = held.add(txn.quantity)
            } else if (txn.kind == AssetTransactionKind.SELL) {
                if (txn.quantity > held) return LotViolation(txn.id, txn.date, held, txn.quantity)
                held = held.subtract(txn.quantity)
            }
        }
        return null
    }
}

object GoldRatios {
    private val twentyFourOverTwentyOne = BigDecimal(24).divide(BigDecimal(21), 12, RoundingMode.HALF_UP)
    private val eighteenOverTwentyOne = BigDecimal(18).divide(BigDecimal(21), 12, RoundingMode.HALF_UP)

    fun from21K(price21K: BigDecimal): Map<String, BigDecimal> {
        require(price21K >= BigDecimal.ZERO)
        return mapOf(
            "24K" to price21K.multiply(twentyFourOverTwentyOne),
            "21K" to price21K,
            "18K" to price21K.multiply(eighteenOverTwentyOne),
            "POUND" to price21K.multiply(BigDecimal(8)),
        )
    }
}

data class XirrCashFlow(
    val date: LocalDate,
    val amount: BigDecimal,
)

object Xirr {
    private val mc = MathContext(20, RoundingMode.HALF_EVEN)
    private val work = MathContext(32, RoundingMode.HALF_EVEN)
    private val minRate = BigDecimal("-0.999999")
    private val maxRate = BigDecimal("1000")
    private val two = BigDecimal(2)
    private val ln2 = BigDecimal("0.693147180559945309417232121458176568075500134360255254")
    private val tiny = BigDecimal("1E-34")
    private val widthLimit = BigDecimal("1E-11")
    private val npvLimit = BigDecimal("1E-8")

    /**
     * Bisection is deterministic and robust for normal investment cash flows. ln(1 + rate) is computed once per
     * iteration; [ensureActive] is called every iteration and flow so a caller can cancel a long calculation.
     */
    fun calculate(
        cashFlows: List<XirrCashFlow>,
        ensureActive: () -> Unit = {},
    ): BigDecimal? {
        if (cashFlows.size < 2 || cashFlows.none { it.amount < BigDecimal.ZERO } ||
            cashFlows.none { it.amount > BigDecimal.ZERO }
        ) {
            return null
        }
        val ordered = cashFlows.sortedBy { it.date }
        val start = ordered.first().date
        if (ChronoUnit.DAYS.between(start, ordered.last().date) < 30) return null
        val years = ordered.map { BigDecimal.valueOf(ChronoUnit.DAYS.between(start, it.date)).divide(BigDecimal(365), work) }

        fun npv(rate: BigDecimal): BigDecimal {
            ensureActive()
            val logGrowth = naturalLog(BigDecimal.ONE.add(rate, work))
            var total = BigDecimal.ZERO
            ordered.forEachIndexed { index, flow ->
                ensureActive()
                total = total.add(flow.amount.divide(exponential(logGrowth.multiply(years[index], work)), mc), mc)
            }
            return total
        }
        var low = minRate
        var high = maxRate
        val lowValue = npv(low)
        if (lowValue.signum() == npv(high).signum()) return null
        var middle = low.add(high, mc).divide(two, mc)
        while (high.subtract(low) > widthLimit) {
            middle = low.add(high, mc).divide(two, mc)
            val value = npv(middle)
            if (value.abs() < npvLimit) return middle
            if (value.signum() == lowValue.signum()) low = middle else high = middle
        }
        return low.add(high, mc).divide(two, mc)
    }

    /** ln(x) = k ln 2 + ln(m) with m in [0.75, 1.5), and ln(m) from the fast-converging atanh series. */
    private fun naturalLog(value: BigDecimal): BigDecimal {
        var reduced = value
        var powers = 0
        val upper = BigDecimal("1.5")
        val lower = BigDecimal("0.75")
        while (reduced > upper) {
            reduced = reduced.divide(two, work)
            powers++
        }
        while (reduced < lower) {
            reduced = reduced.multiply(two, work)
            powers--
        }
        val y = reduced.subtract(BigDecimal.ONE, work).divide(reduced.add(BigDecimal.ONE, work), work)
        val ySquared = y.multiply(y, work)
        var term = y
        var sum = y
        var divisor = 3L
        while (term.abs() > tiny) {
            term = term.multiply(ySquared, work)
            sum = sum.add(term.divide(BigDecimal.valueOf(divisor), work), work)
            divisor += 2
        }
        return sum.multiply(two, work).add(ln2.multiply(BigDecimal(powers), work), work)
    }

    /** e^x: halve x until it is small, sum the Taylor series, then square the result back up. */
    private fun exponential(value: BigDecimal): BigDecimal {
        if (value.signum() == 0) return BigDecimal.ONE
        var reduced = value
        var squarings = 0
        val half = BigDecimal("0.5")
        while (reduced.abs() > half) {
            reduced = reduced.divide(two, work)
            squarings++
        }
        var sum = BigDecimal.ONE
        var term = BigDecimal.ONE
        var index = 1L
        while (term.abs() > tiny) {
            term = term.multiply(reduced, work).divide(BigDecimal.valueOf(index), work)
            sum = sum.add(term, work)
            index++
        }
        repeat(squarings) { sum = sum.multiply(sum, work) }
        return sum.round(mc)
    }
}
