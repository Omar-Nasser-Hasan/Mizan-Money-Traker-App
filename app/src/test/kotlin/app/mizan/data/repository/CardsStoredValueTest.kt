// Copyright (c) 2026 Mizan contributors
package app.mizan.data.repository

import app.mizan.data.db.AccountBalanceRow
import app.mizan.domain.stats.CurrencyRate
import app.mizan.domain.stats.PaymentSourceBalancesCalculator
import app.mizan.domain.stats.TrackerAmounts
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class CardsStoredValueTest {
    // A USD card bought 10.00 USD when the rate was 50: stored 500.00 EGP, entry -10.00 USD.
    private fun card(todayRate: String) = AccountBalanceRow("card", "Card", "USD", 2, 0, -1_000, todayRate, "50", entryBaseMinor = -50_000)

    private fun unallocated(todayRate: String): Long {
        val rates = mapOf("EGP" to CurrencyRate(BigDecimal.ONE, 2), "USD" to CurrencyRate(BigDecimal(todayRate), 2))
        return PaymentSourceBalancesCalculator
            .reconcile(emptyMap(), TrackerAmounts.credit(50_000), rates, cardsStoredEgpMinor(listOf(card(todayRate))))
            .unallocatedMinor
    }

    @Test
    fun `changing only today's rate does not move Unallocated for a dollar card`() {
        assertEquals(0L, unallocated("50"))
        assertEquals(0L, unallocated("52"))
        assertEquals(0L, unallocated("47.5"))
    }

    @Test
    fun `the card opening balance is valued at the rate of its opening date`() {
        val row = AccountBalanceRow("card", "Card", "USD", 2, -1_000, 0, "60", "50")
        assertEquals(-50_000L, cardsStoredEgpMinor(listOf(row)))
    }
}
