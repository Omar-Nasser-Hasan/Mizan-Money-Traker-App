// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.assets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class AssetLotRulesTest {
    private fun trade(
        id: String,
        kind: AssetTransactionKind,
        date: String,
        quantity: String,
    ) = AssetTransaction(id, "gold", kind, LocalDate.parse(date), BigDecimal(quantity), BigDecimal.ONE, 0, 1_000)

    private val buy = trade("buy", AssetTransactionKind.BUY, "2026-03-01", "10")

    @Test fun `a sale after the purchase is possible`() {
        assertNull(AssetLotRules.firstViolation(listOf(buy, trade("sell", AssetTransactionKind.SELL, "2026-03-05", "10"))))
    }

    @Test fun `a sale backdated before the purchase is a violation`() {
        val violation = AssetLotRules.firstViolation(listOf(buy, trade("sell", AssetTransactionKind.SELL, "2026-02-01", "1")))
        assertNotNull(violation)
        assertEquals("sell", violation!!.transactionId)
        assertEquals(0, BigDecimal.ZERO.compareTo(violation.heldQuantity))
    }

    @Test fun `removing a purchase that a later sale relies on is a violation`() {
        val sell = trade("sell", AssetTransactionKind.SELL, "2026-03-05", "4")
        assertNull(AssetLotRules.firstViolation(listOf(buy, sell)))
        assertNotNull(AssetLotRules.firstViolation(listOf(sell)))
    }

    @Test fun `shrinking a purchase below what was sold is a violation`() {
        val sell = trade("sell", AssetTransactionKind.SELL, "2026-03-05", "4")
        assertNotNull(AssetLotRules.firstViolation(listOf(trade("buy", AssetTransactionKind.BUY, "2026-03-01", "3"), sell)))
    }

    @Test fun `a buy and a sell on the same day are valid whatever their ids`() {
        val sameDayBuy = trade("z-buy", AssetTransactionKind.BUY, "2026-03-01", "5")
        val sameDaySell = trade("a-sell", AssetTransactionKind.SELL, "2026-03-01", "5")
        assertNull(AssetLotRules.firstViolation(listOf(sameDayBuy, sameDaySell)))
        assertEquals(0, BigDecimal.ZERO.compareTo(AverageCost.position(listOf(sameDayBuy, sameDaySell)).quantity))
    }
}
