// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

/** Amounts use the decimals of their currency from the currencies table; the old fixed table is only a fallback. */
class V2CurrencyDecimalsTest {
    @Test
    fun a_three_decimal_currency_missing_from_the_fallback_table_uses_its_real_decimals() {
        assertEquals("OMR 1.234", formatMizanAmount(1_234, "OMR", AmountStyle.NEUTRAL, false, true, 3))
        assertEquals("OMR 12.34", formatMizanAmount(1_234, "OMR", AmountStyle.NEUTRAL, false, true, null))
    }

    @Test
    fun a_zero_decimal_currency_shows_no_fraction() {
        assertEquals("CLP 1,234", formatMizanAmount(1_234, "CLP", AmountStyle.NEUTRAL, false, true, 0))
    }

    @Test
    fun the_fallback_table_keeps_kwd_and_jpy() {
        assertEquals(3, defaultCurrencyDecimals("KWD"))
        assertEquals(0, defaultCurrencyDecimals("JPY"))
        assertEquals(2, defaultCurrencyDecimals("EGP"))
    }

    @Test
    fun hidden_amounts_show_no_digits_whatever_the_decimals() {
        assertEquals("OMR ••••••", formatMizanAmount(1_234, "OMR", AmountStyle.NEUTRAL, true, true, 3))
    }

    @Test
    fun an_exchange_rate_becomes_stale_after_forty_eight_hours() {
        fun position(ageHours: Long?) =
            V2OtherCurrencyPosition(
                "a",
                "A",
                "USD",
                "Dollar",
                100,
                2,
                BigDecimal.TEN,
                1_000,
                BigDecimal.TEN,
                BigDecimal.TEN,
                BigDecimal.TEN,
                null,
                emptyList(),
                LocalDate.of(2026, 12, 1),
                "Feed",
                ageHours,
            )
        assertFalse(position(47).stale)
        assertTrue(position(48).stale)
        assertFalse(position(null).stale)
    }
}
