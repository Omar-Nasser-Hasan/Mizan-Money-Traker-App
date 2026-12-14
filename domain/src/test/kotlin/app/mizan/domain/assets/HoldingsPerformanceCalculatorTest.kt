// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.assets

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class HoldingsPerformanceCalculatorTest {
    @Test
    fun `combined holding return is weighted by total cost and reports the exact loss`() {
        val holdings =
            listOf(
                holding("gold", cost = 100_000, value = 80_000),
                holding("fund", cost = 300_000, value = 270_000),
                holding("stock", cost = 100_000, value = 120_000),
            )

        val result = HoldingsPerformanceCalculator.calculate(holdings)

        assertEquals(500_000L, result.costEgpMinor)
        assertEquals(470_000L, result.valueEgpMinor)
        assertEquals(-30_000L, result.gainLossEgpMinor)
        assertEquals(BigDecimal("-6.00"), result.percent)
    }

    @Test
    fun `combined holding return is unavailable without positive cost basis`() {
        val result = HoldingsPerformanceCalculator.calculate(listOf(holding("empty", cost = 0, value = 50)))

        assertEquals(50L, result.gainLossEgpMinor)
        assertEquals(null, result.percent)
    }

    @Test
    fun `percent rounds half up away from zero`() {
        fun percentFor(secondValue: Long) =
            HoldingsPerformanceCalculator
                .calculate(listOf(holding("gold", cost = 500, value = 500), holding("fund", cost = 300, value = secondValue)))
                .percent

        assertEquals(BigDecimal("0.13"), percentFor(301))
        assertEquals(BigDecimal("-0.13"), percentFor(299))
    }

    @Test
    fun `empty list has zero totals and no percent`() {
        val result = HoldingsPerformanceCalculator.calculate(emptyList())

        assertEquals(HoldingsPerformance(0L, 0L, 0L, null), result)
    }

    private fun holding(
        id: String,
        cost: Long,
        value: Long,
    ) = WealthHoldingValue(
        assetId = id,
        type = AssetType.OTHER,
        name = id,
        quantity = BigDecimal.ONE,
        currency = "EGP",
        valueEgpMinor = value,
        costEgpMinor = cost,
        unrealizedProfitEgpMinor = value - cost,
        realizedProfitEgpMinor = 0,
        weightBasisPoints = 0,
        source = "test",
        staleHours = null,
    )
}
