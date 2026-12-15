// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.stats

import org.junit.Assert.assertEquals
import org.junit.Test

class PaymentSourceBalancesCalculatorTest {
    @Test
    fun unallocated_is_zero_when_the_ledger_matches_cash_plus_bank_less_card_owed() {
        val result = PaymentSourceBalancesCalculator.reconcile(105_000, cashMinor = 5_000, bankMinor = 300_000, creditOwedMinor = 200_000)
        assertEquals(0L, result.unallocatedMinor)
    }

    @Test
    fun positive_unallocated_means_more_ledger_money_than_the_tracker_records() {
        val result = PaymentSourceBalancesCalculator.reconcile(105_000, cashMinor = 5_000, bankMinor = 299_950, creditOwedMinor = 200_000)
        assertEquals(50L, result.unallocatedMinor)
    }

    @Test
    fun negative_unallocated_means_the_tracker_records_more_than_the_ledger() {
        val result = PaymentSourceBalancesCalculator.reconcile(105_000, cashMinor = 5_000, bankMinor = 300_050, creditOwedMinor = 200_000)
        assertEquals(-50L, result.unallocatedMinor)
    }
}
