// Copyright (c) 2026 Mizan contributors
package app.mizan.data.repository

import app.mizan.data.db.IncomeEntryTotal
import app.mizan.domain.stats.CurrencyRate
import app.mizan.domain.stats.PaymentSourceBalancesCalculator
import app.mizan.domain.stats.TrackerAmounts
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

/** A USD 262.50 income received by bank transfer, split 26.00 and 105.00 to included accounts and 131.50 to Investments. */
class KnownIncomeTest {
    private val rates = mapOf("EGP" to CurrencyRate(BigDecimal.ONE, 2), "USD" to CurrencyRate(BigDecimal("50"), 2))
    private val tracker = TrackerAmounts.bank("USD", 26_250)
    private val income =
        listOf(
            IncomeEntryTotal("essential", "USD", 2_600),
            IncomeEntryTotal("fun", "USD", 10_500),
            IncomeEntryTotal("invest", "USD", 13_150),
        )

    private fun unallocated(
        includedBalances: Map<String, Long>,
        included: Set<String>,
    ) = PaymentSourceBalancesCalculator
        .reconcile(ledgerWithKnownIncome(includedBalances, income, included), tracker, rates)
        .unallocatedMinor

    @Test
    fun `a dollar split income with an excluded share leaves nothing unallocated`() {
        assertEquals(0L, unallocated(mapOf("USD" to 13_100L), setOf("essential", "fun")))
    }

    @Test
    fun `including that account later does not count its share twice`() {
        assertEquals(0L, unallocated(mapOf("USD" to 26_250L), setOf("essential", "fun", "invest")))
    }

    @Test
    fun `without the known income the excluded share is the whole gap`() {
        val gap = PaymentSourceBalancesCalculator.reconcile(mapOf("USD" to 13_100L), tracker, rates).unallocatedMinor
        assertEquals(-657_500L, gap)
    }
}
