// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class PaymentSourceBalancesCalculatorTest {
    private val rates =
        mapOf(
            "EGP" to CurrencyRate(BigDecimal.ONE, 2),
            "USD" to CurrencyRate(BigDecimal("50"), 2),
            "KWD" to CurrencyRate(BigDecimal("160.5"), 3),
        )

    private fun tracker(
        cash: Long = 0,
        bank: Long = 0,
        credit: Long = 0,
        usdCash: Long = 0,
        usdBank: Long = 0,
    ) = TrackerAmounts.of(mapOf("EGP" to CurrencyAmounts(cash, bank), "USD" to CurrencyAmounts(usdCash, usdBank)), credit)

    @Test
    fun unallocated_is_zero_when_the_ledger_matches_cash_plus_bank_less_card_owed() {
        // Ledger 105,000 = cash 5,000 + bank 300,000 - card 200,000 (the card's ledger balance is -200,000).
        val result = PaymentSourceBalancesCalculator.reconcile(mapOf("EGP" to 105_000), tracker(5_000, 300_000, 200_000), rates)
        assertEquals(0L, result.unallocatedMinor)
    }

    @Test
    fun positive_unallocated_means_more_ledger_money_than_the_tracker_records() {
        val result = PaymentSourceBalancesCalculator.reconcile(mapOf("EGP" to 105_000), tracker(5_000, 299_950, 200_000), rates)
        assertEquals(50L, result.unallocatedMinor)
    }

    @Test
    fun negative_unallocated_means_the_tracker_records_more_than_the_ledger() {
        val result = PaymentSourceBalancesCalculator.reconcile(mapOf("EGP" to 105_000), tracker(5_000, 300_050, 200_000), rates)
        assertEquals(-50L, result.unallocatedMinor)
    }

    @Test
    fun each_currency_is_compared_on_its_own_and_converted_once_at_todays_rate() {
        // 10.00 USD in the ledger, 9.00 USD in cash: the 1.00 USD gap is 50.00 EGP. EGP matches exactly.
        val result =
            PaymentSourceBalancesCalculator.reconcile(
                mapOf("EGP" to 400_000, "USD" to 1_000),
                tracker(cash = 400_000, usdCash = 900),
                rates,
            )
        assertEquals(5_000L, result.unallocatedMinor)
        assertEquals(400_000L + 45_000L, result.cashEgpMinor)
        assertEquals(0L, result.bankEgpMinor)
    }

    @Test
    fun a_rate_move_changes_only_the_egp_value_of_a_currency_that_already_matches() {
        val matching = tracker(usdCash = 1_000)
        val cheaper = rates + ("USD" to CurrencyRate(BigDecimal("52"), 2))
        assertEquals(0L, PaymentSourceBalancesCalculator.reconcile(mapOf("USD" to 1_000), matching, rates).unallocatedMinor)
        assertEquals(0L, PaymentSourceBalancesCalculator.reconcile(mapOf("USD" to 1_000), matching, cheaper).unallocatedMinor)
    }

    @Test
    fun a_currency_without_a_rate_is_left_out_and_reported() {
        val result =
            PaymentSourceBalancesCalculator.reconcile(
                mapOf("EGP" to 1_000, "JPY" to 5_000),
                TrackerAmounts.cash("EGP", 1_000) + TrackerAmounts.cash("JPY", 4_000),
                rates,
            )
        assertEquals(0L, result.unallocatedMinor)
        assertEquals(setOf("JPY"), result.noRateCurrencies)
        assertEquals(1_000L, result.cashEgpMinor)
    }

    @Test
    fun a_currency_that_holds_nothing_needs_no_rate() {
        val result = PaymentSourceBalancesCalculator.reconcile(mapOf("JPY" to 0), TrackerAmounts.ZERO, rates)
        assertTrue(result.noRateCurrencies.isEmpty())
    }

    @Test
    fun three_decimal_currencies_convert_with_their_own_decimals() {
        val result = PaymentSourceBalancesCalculator.reconcile(mapOf("KWD" to 1_000), TrackerAmounts.ZERO, rates)
        assertEquals(16_050L, result.unallocatedMinor)
    }
}
