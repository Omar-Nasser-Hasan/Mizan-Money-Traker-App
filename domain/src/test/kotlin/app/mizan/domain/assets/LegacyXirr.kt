// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.assets

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.temporal.ChronoUnit

/** The XIRR implementation before the speed-up, kept only to prove the new one stays within one basis point of it. */
object LegacyXirr {
    private val mc = MathContext.DECIMAL128
    private val minRate = BigDecimal("-0.999999")
    private val maxRate = BigDecimal("1000")

    /** Bisection is deterministic and robust for normal investment cash flows. */
    fun calculate(cashFlows: List<XirrCashFlow>): BigDecimal? {
        if (cashFlows.size < 2 || cashFlows.none { it.amount < BigDecimal.ZERO } ||
            cashFlows.none { it.amount > BigDecimal.ZERO }
        ) {
            return null
        }
        val ordered = cashFlows.sortedBy { it.date }
        if (ChronoUnit.DAYS.between(ordered.first().date, ordered.last().date) < 30) return null
        var low = minRate
        var high = maxRate
        var lowValue = npv(ordered, low)
        val highValue = npv(ordered, high)
        if (lowValue.signum() == highValue.signum()) return null
        repeat(160) {
            val middle = low.add(high, mc).divide(BigDecimal(2), mc)
            val value = npv(ordered, middle)
            if (value.abs() < BigDecimal("0.00000001")) return middle
            if (value.signum() == lowValue.signum()) {
                low = middle
                lowValue = value
            } else {
                high = middle
            }
        }
        return low.add(high, mc).divide(BigDecimal(2), mc)
    }

    private fun npv(
        cashFlows: List<XirrCashFlow>,
        rate: BigDecimal,
    ): BigDecimal {
        val start = cashFlows.first().date
        return cashFlows.fold(BigDecimal.ZERO) { total, flow ->
            val days = ChronoUnit.DAYS.between(start, flow.date)
            val growth = rationalPower(BigDecimal.ONE.add(rate, mc), days, 365)
            total.add(flow.amount.divide(growth, mc), mc)
        }
    }

    private fun rationalPower(
        base: BigDecimal,
        numerator: Long,
        denominator: Int,
    ): BigDecimal {
        if (numerator == 0L) return BigDecimal.ONE
        val exponent = BigDecimal.valueOf(numerator).divide(BigDecimal(denominator), mc)
        return exponential(naturalLog(base).multiply(exponent, mc))
    }

    /** BigDecimal-only logarithm, using repeated square roots to make the atanh series converge quickly. */
    private fun naturalLog(value: BigDecimal): BigDecimal {
        var reduced = value
        var multiplier = BigDecimal.ONE
        var roots = 0
        while ((reduced <= BigDecimal("0.75") || reduced >= BigDecimal("1.5")) && roots < 32) {
            reduced = squareRoot(reduced)
            multiplier = multiplier.multiply(BigDecimal(2))
            roots++
        }
        val y = reduced.subtract(BigDecimal.ONE, mc).divide(reduced.add(BigDecimal.ONE, mc), mc)
        var term = y
        var sum = y
        var divisor = 3L
        repeat(160) {
            term = term.multiply(y, mc).multiply(y, mc)
            sum = sum.add(term.divide(BigDecimal.valueOf(divisor), mc), mc)
            divisor += 2
        }
        return sum.multiply(BigDecimal(2), mc).multiply(multiplier, mc)
    }

    private fun squareRoot(value: BigDecimal): BigDecimal {
        var guess = if (value > BigDecimal.ONE) value.divide(BigDecimal(2), mc) else BigDecimal.ONE
        repeat(80) { guess = guess.add(value.divide(guess, mc), mc).divide(BigDecimal(2), mc) }
        return guess
    }

    private fun exponential(value: BigDecimal): BigDecimal {
        if (value == BigDecimal.ZERO) return BigDecimal.ONE
        val parts =
            value
                .abs()
                .setScale(0, RoundingMode.CEILING)
                .toInt()
                .coerceAtLeast(1)
        val small = value.divide(BigDecimal(parts), mc)
        var sum = BigDecimal.ONE
        var term = BigDecimal.ONE
        for (index in 1..160) {
            term = term.multiply(small, mc).divide(BigDecimal(index), mc)
            sum = sum.add(term, mc)
        }
        return sum.pow(parts, mc)
    }
}
