// Copyright (c) 2026 Mizan contributors
package app.mizan.data.inflation

import app.mizan.domain.inflation.MonthlyInflationChange
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.YearMonth

class InflationCacheTest {
    @Test
    fun identicalMonthlyCpiValuesDoNotInvalidateTheCachedCalculation() {
        val cached = listOf(MonthlyInflationChange(YearMonth.of(2026, 8), BigDecimal("1.20")))
        val fetched = listOf(MonthlyInflationChange(YearMonth.of(2026, 8), BigDecimal("1.2")))

        assertTrue(sameCpiValues(cached, fetched))
    }

    @Test
    fun newOrRevisedMonthlyCpiInvalidatesTheCachedCalculation() {
        val cached = listOf(MonthlyInflationChange(YearMonth.of(2026, 8), BigDecimal("1.2")))
        val revised = listOf(MonthlyInflationChange(YearMonth.of(2026, 8), BigDecimal("1.3")))
        val extended = cached + MonthlyInflationChange(YearMonth.of(2026, 9), BigDecimal("0.9"))

        assertFalse(sameCpiValues(cached, revised))
        assertFalse(sameCpiValues(cached, extended))
    }
}
