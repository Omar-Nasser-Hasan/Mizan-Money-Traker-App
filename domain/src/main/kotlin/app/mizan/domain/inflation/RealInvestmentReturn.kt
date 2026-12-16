// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.inflation

import app.mizan.domain.assets.Xirr
import app.mizan.domain.assets.XirrCashFlow
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** CAPMAS month-over-month urban headline CPI change, expressed in percentage points. */
data class MonthlyInflationChange(
    val month: YearMonth,
    val changePct: BigDecimal,
)

/** A contribution or a distribution paid out of the investment portfolio. */
data class InvestmentCashFlow(
    val date: LocalDate,
    /** Positive amount in report-currency minor units; `kind` determines its direction. */
    val amountMinor: Long,
    val kind: Kind,
) {
    enum class Kind { CONTRIBUTION, DISTRIBUTION }
}

data class RealInvestmentReturn(
    /** Gain/loss in the purchasing power of the latest CPI observation. */
    val realGainMinor: Long,
    /** Gross paid-in capital, with every contribution restated to the latest CPI month. */
    val inflationAdjustedContributionsMinor: Long,
    /** Cash distributed out of the portfolio, restated to the latest CPI month. */
    val inflationAdjustedDistributionsMinor: Long,
    /** Cumulative real gain divided by inflation-adjusted gross contributions, in percent. */
    val cumulativeRealReturnPct: BigDecimal,
    /** Annualized money-weighted return from CPI-deflated flows; null when no valid XIRR exists. */
    val annualizedRealXirr: BigDecimal?,
    val cpiThroughMonth: YearMonth,
)

/** Computes cumulative real return using monthly CAPMAS CPI relatives, without Float/Double math. */
object RealInvestmentReturnCalculator {
    private const val PERCENT_SCALE = 8
    private val hundred = BigDecimal("100")

    /**
     * Contributions are positive input amounts; distributions are positive amounts received outside
     * the portfolio. Internal buys, sells, and reinvested distributions must not be passed here.
     * Monthly CPI is applied to the calendar month of each dated cash flow. The latest available CPI
     * observation is used as the comparison month; no daily inflation is estimated.
     */
    fun calculate(
        cashFlows: List<InvestmentCashFlow>,
        currentValueMinor: Long,
        valuationDate: LocalDate,
        monthlyChanges: List<MonthlyInflationChange>,
        includeAnnualizedXirr: Boolean = true,
        ensureActive: () -> Unit = {},
    ): RealInvestmentReturn? {
        require(currentValueMinor >= 0) { "Current portfolio value cannot be negative." }
        require(cashFlows.all { it.amountMinor > 0 }) { "Cash flow amounts must be positive; use the flow kind for direction." }
        require(cashFlows.all { !it.date.isAfter(valuationDate) }) { "A cash flow cannot occur after the valuation date." }
        if (cashFlows.none { it.kind == InvestmentCashFlow.Kind.CONTRIBUTION }) return null

        val cpi = CpiRelatives.from(monthlyChanges) ?: return null
        val through = cpi.throughMonth
        val latestIndex = cpi.indexAt(through) ?: return null
        val valuationIndex = cpi.indexAt(YearMonth.from(valuationDate)) ?: return null
        val adjustedCurrentValue =
            BigDecimal
                .valueOf(currentValueMinor)
                .multiply(latestIndex.divide(valuationIndex, 24, RoundingMode.HALF_UP))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        val adjustedContributions = ArrayList<Long>()
        val adjustedDistributions = ArrayList<Long>()
        val realFlows = ArrayList<XirrCashFlow>(cashFlows.size + 1)

        for (flow in cashFlows) {
            val flowIndex = cpi.indexAt(YearMonth.from(flow.date)) ?: return null
            val adjustment = latestIndex.divide(flowIndex, 24, RoundingMode.HALF_UP)
            val adjustedMinor = BigDecimal.valueOf(flow.amountMinor).multiply(adjustment)
            when (flow.kind) {
                InvestmentCashFlow.Kind.CONTRIBUTION -> {
                    adjustedContributions += adjustedMinor.setScale(0, RoundingMode.HALF_UP).longValueExact()
                    realFlows += XirrCashFlow(flow.date, adjustedMinor.negate())
                }

                InvestmentCashFlow.Kind.DISTRIBUTION -> {
                    adjustedDistributions += adjustedMinor.setScale(0, RoundingMode.HALF_UP).longValueExact()
                    realFlows += XirrCashFlow(flow.date, adjustedMinor)
                }
            }
        }

        val paidIn = adjustedContributions.fold(0L, Math::addExact)
        if (paidIn == 0L) return null
        val received = adjustedDistributions.fold(0L, Math::addExact)
        val realGain = Math.addExact(Math.addExact(adjustedCurrentValue, received), -paidIn)
        val totalReturnPct =
            BigDecimal
                .valueOf(realGain)
                .multiply(hundred)
                .divide(BigDecimal.valueOf(paidIn), PERCENT_SCALE, RoundingMode.HALF_UP)

        realFlows += XirrCashFlow(valuationDate, BigDecimal.valueOf(adjustedCurrentValue))
        return RealInvestmentReturn(
            realGainMinor = realGain,
            inflationAdjustedContributionsMinor = paidIn,
            inflationAdjustedDistributionsMinor = received,
            cumulativeRealReturnPct = totalReturnPct,
            annualizedRealXirr = if (includeAnnualizedXirr) Xirr.calculate(realFlows, ensureActive) else null,
            cpiThroughMonth = through,
        )
    }
}

/** Converts monthly rates to a relative CPI level. The arbitrary starting level cancels in ratios. */
private class CpiRelatives private constructor(
    private val indices: Map<YearMonth, BigDecimal>,
) {
    val throughMonth: YearMonth = indices.keys.maxOrNull()!!
    private val firstMonth: YearMonth = indices.keys.minOrNull()!!

    fun indexAt(month: YearMonth): BigDecimal? =
        when {
            month.isBefore(firstMonth) -> null
            month.isAfter(throughMonth) -> indices[throughMonth]
            else -> indices[month]
        }

    companion object {
        fun from(changes: List<MonthlyInflationChange>): CpiRelatives? {
            if (changes.isEmpty()) return null
            val ordered = changes.sortedBy { it.month }
            if (ordered.map { it.month }.distinct().size != ordered.size) return null
            if (ordered.any { it.changePct <= BigDecimal("-100") }) return null
            if (ordered.zipWithNext().any { (first, second) -> ChronoUnit.MONTHS.between(first.month, second.month) != 1L }) return null

            val indices = linkedMapOf(ordered.first().month to BigDecimal.ONE)
            ordered.drop(1).forEach { change ->
                val previousMonth = change.month.minusMonths(1)
                val previous = indices[previousMonth] ?: return null
                val monthlyFactor = BigDecimal.ONE.add(change.changePct.movePointLeft(2))
                indices[change.month] = previous.multiply(monthlyFactor)
            }
            return CpiRelatives(indices)
        }
    }
}
