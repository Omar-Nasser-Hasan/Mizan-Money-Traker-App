// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.inflation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

class RealInvestmentReturnCalculatorTest {
    @Test
    fun `single deposit can be nominally up but down in real purchasing power`() {
        val result =
            RealInvestmentReturnCalculator.calculate(
                cashFlows = listOf(flow("2025-01-15", 100_000, InvestmentCashFlow.Kind.CONTRIBUTION)),
                currentValueMinor = 120_000,
                valuationDate = LocalDate.parse("2025-02-28"),
                monthlyChanges = listOf(change("2025-01", "0.0"), change("2025-02", "25.0")),
            )

        assertNotNull(result)
        assertEquals(125_000L, result!!.inflationAdjustedContributionsMinor)
        assertEquals(-5_000L, result.realGainMinor)
        assertEquals(BigDecimal("-4.00000000"), result.cumulativeRealReturnPct)
        assertEquals(YearMonth.parse("2025-02"), result.cpiThroughMonth)
    }

    @Test
    fun `multiple dated deposits and cash distributions are restated independently`() {
        val result =
            RealInvestmentReturnCalculator.calculate(
                cashFlows =
                    listOf(
                        flow("2025-01-15", 100_000, InvestmentCashFlow.Kind.CONTRIBUTION),
                        flow("2025-02-15", 50_000, InvestmentCashFlow.Kind.CONTRIBUTION),
                        flow("2025-02-20", 10_000, InvestmentCashFlow.Kind.DISTRIBUTION),
                    ),
                currentValueMinor = 170_000,
                valuationDate = LocalDate.parse("2025-03-31"),
                monthlyChanges =
                    listOf(
                        change("2025-01", "0.0"),
                        change("2025-02", "10.0"),
                        change("2025-03", "10.0"),
                    ),
            )

        assertNotNull(result)
        assertEquals(176_000L, result!!.inflationAdjustedContributionsMinor)
        assertEquals(11_000L, result.inflationAdjustedDistributionsMinor)
        assertEquals(5_000L, result.realGainMinor)
        assertEquals(BigDecimal("2.84090909"), result.cumulativeRealReturnPct)
        assertNotNull(result.annualizedRealXirr)
    }

    @Test
    fun `historical portfolio value is restated to the latest CPI month`() {
        val result =
            RealInvestmentReturnCalculator.calculate(
                cashFlows = listOf(flow("2025-01-15", 100_000, InvestmentCashFlow.Kind.CONTRIBUTION)),
                currentValueMinor = 100_000,
                valuationDate = LocalDate.parse("2025-01-31"),
                monthlyChanges = listOf(change("2025-01", "0.0"), change("2025-02", "10.0")),
            )

        assertNotNull(result)
        assertEquals(0L, result!!.realGainMinor)
    }

    @Test
    fun `a missing CPI month is rejected instead of interpolated`() {
        val result =
            RealInvestmentReturnCalculator.calculate(
                cashFlows = listOf(flow("2025-01-15", 100_000, InvestmentCashFlow.Kind.CONTRIBUTION)),
                currentValueMinor = 110_000,
                valuationDate = LocalDate.parse("2025-03-31"),
                monthlyChanges = listOf(change("2025-01", "0.0"), change("2025-03", "10.0")),
            )

        assertNull(result)
    }

    @Test
    fun `contribution before the CPI history is rejected`() {
        val result =
            RealInvestmentReturnCalculator.calculate(
                cashFlows = listOf(flow("2019-08-31", 100_000, InvestmentCashFlow.Kind.CONTRIBUTION)),
                currentValueMinor = 110_000,
                valuationDate = LocalDate.parse("2019-10-31"),
                monthlyChanges = listOf(change("2019-09", "0.0"), change("2019-10", "1.0")),
            )

        assertNull(result)
    }

    @Test
    fun `no paid-in capital means no return`() {
        val result =
            RealInvestmentReturnCalculator.calculate(
                cashFlows = listOf(flow("2025-01-15", 10_000, InvestmentCashFlow.Kind.DISTRIBUTION)),
                currentValueMinor = 0,
                valuationDate = LocalDate.parse("2025-02-28"),
                monthlyChanges = listOf(change("2025-01", "0.0"), change("2025-02", "5.0")),
            )

        assertNull(result)
    }

    private fun flow(
        date: String,
        amount: Long,
        kind: InvestmentCashFlow.Kind,
    ) = InvestmentCashFlow(LocalDate.parse(date), amount, kind)

    private fun change(
        month: String,
        pct: String,
    ) = MonthlyInflationChange(YearMonth.parse(month), BigDecimal(pct))
}
