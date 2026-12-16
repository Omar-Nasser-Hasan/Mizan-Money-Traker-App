// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.mizan.R
import app.mizan.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Test

class AmountTextTest {
    private fun english(
        id: Int,
        args: Array<out Any>,
    ): String =
        when (id) {
            R.string.stats_absolute_change -> "${args[0]} absolute change"
            R.string.stats_percent_change -> "${args[0]} ${args[1]}.${args[2]}% vs previous period"
            R.string.stats_vs_previous_period -> "— vs previous period"
            else -> error("unexpected string $id")
        }

    @Test
    fun financial_change_captions_mask_absolute_amounts_and_percentages() {
        val absolute =
            app.mizan.domain.stats
                .compare(630_000, -450_000, cashFlow = true)
        val percent =
            app.mizan.domain.stats
                .compare(630_000, 450_000)
        assertEquals("EGP 10,800.00 absolute change", changeText(absolute, false, ::english))
        assertEquals("↑ 40.00% vs previous period", changeText(percent, false, ::english))
        assertEquals("••••", changeText(absolute, true, ::english))
        assertEquals("••••", changeText(percent, true, ::english))
    }

    @Test
    fun rendersTwoDecimalWesternDigitAmountsWithTheRequiredSigns() {
        assertEquals("EGP − 12,580.00", formatMizanAmount(-1_258_000, "EGP", AmountStyle.EXPENSE, false))
        assertEquals("EGP + 12,580.00", formatMizanAmount(1_258_000, "EGP", AmountStyle.INCOME, false))
        assertEquals("USD 125.80", formatMizanAmount(12_580, "USD", AmountStyle.TRANSFER, false))
        assertEquals("EGP 125.80", formatMizanAmount(12_580, "EGP", AmountStyle.INVESTMENT, false))
        assertEquals("KWD 12.580", formatMizanAmount(12_580, "KWD", AmountStyle.NEUTRAL, false))
        assertEquals("JPY 12,580", formatMizanAmount(12_580, "JPY", AmountStyle.NEUTRAL, false))
    }

    @Test
    fun hidesButRetainsCurrencyWhenAmountsAreHidden() {
        assertEquals("EGP ••••", formatMizanAmount(Long.MIN_VALUE, "EGP", AmountStyle.EXPENSE, true))
    }

    @Test
    fun formatsDomainMoneyAtItsCurrencyMinorUnitScale() {
        assertEquals("EGP 12,580.00", formatMizanAmount(Money(1_258_000, "EGP")))
    }

    @Test
    fun supportsCurrencyOptionalListRowsHeroPartsHiddenAndNegativeValues() {
        assertEquals("− 280.00", formatMizanAmount(-28_000, "EGP", AmountStyle.EXPENSE, false, showCurrency = false))
        assertEquals("+ 100.00", formatMizanAmount(10_000, "EGP", AmountStyle.INCOME, false, showCurrency = false))
        assertEquals("USD 0.05", formatMizanAmount(5, "USD", AmountStyle.NEUTRAL, false))
        assertEquals("EGP 1,234,567.89", formatMizanAmount(123_456_789, "EGP", AmountStyle.NEUTRAL, false))
        assertEquals("EGP ••••", formatMizanAmount(1_258_000, "EGP", AmountStyle.NEUTRAL, true))
        assertEquals("••••", formatMizanAmount(1_258_000, "EGP", AmountStyle.NEUTRAL, true, showCurrency = false))
        assertEquals("12,580" to ".00", amountParts(1_258_000, "EGP"))
        assertEquals("1,234,567" to ".89", amountParts(123_456_789, "EGP"))
        assertEquals("− 280" to ".00", amountParts(-28_000, "EGP"))
    }

    @Test
    fun theCodeComesFirstInSmallerTypeAndTheDecimalsAreDimmed() {
        val color = Color(0xFFF4806E)
        val parts = amountParts(-28_000, "EGP", null, AmountStyle.EXPENSE)
        val shown = amountString(parts, "EGP", showCurrency = true, hideAmounts = false, color = color, fontSize = 15.sp)
        assertEquals(formatMizanAmount(-28_000, "EGP", AmountStyle.EXPENSE, false), shown.text)
        assertEquals("EGP − 280.00", shown.text)
        val code = shown.spanStyles.first { it.start == 0 }
        assertEquals("EGP ".length, code.end)
        assertEquals(15.sp * CODE_SIZE, code.item.fontSize)
        assertEquals(FontWeight.SemiBold, code.item.fontWeight)
        assertEquals(CODE_ALPHA, code.item.color.alpha, 0.01f)
        val decimals = shown.spanStyles.first { it.start == shown.text.length - ".00".length }
        assertEquals(shown.text.length, decimals.end)
        assertEquals(DECIMALS_ALPHA, decimals.item.color.alpha, 0.01f)
    }

    @Test
    fun aCurrencyWithoutDecimalsHasNoDimmedPartAndAnAmountWithoutACodeStartsWithItsSign() {
        val noDecimals = amountString(amountParts(12_580, "JPY"), "JPY", true, false, Color.White, 15.sp)
        assertEquals("JPY 12,580", noDecimals.text)
        assertEquals(1, noDecimals.spanStyles.size)
        val noCode = amountString(amountParts(10_000, "EGP", null, AmountStyle.INCOME), "EGP", false, false, Color.White, 15.sp)
        assertEquals("+ 100.00", noCode.text)
    }

    @Test
    fun hiddenAmountsDrawOnlyTheMaskWithoutAnyDigit() {
        val hidden = amountString(amountParts(1_258_000, "EGP"), "EGP", true, true, Color.White, 15.sp)
        assertEquals("EGP ••••", hidden.text)
        assertEquals(0, hidden.spanStyles.size)
        assertEquals(false, hidden.text.any(Char::isDigit))
    }

    @Test
    fun theKindSetsTheSignAndOnlyExpenseIncomeAndNegativeNeutralHaveOne() {
        assertEquals("EGP − 1.00", formatMizanAmount(100, "EGP", AmountStyle.EXPENSE, false))
        assertEquals("EGP + 1.00", formatMizanAmount(100, "EGP", AmountStyle.INCOME, false))
        assertEquals("EGP 1.00", formatMizanAmount(100, "EGP", AmountStyle.TRANSFER, false))
        assertEquals("EGP 1.00", formatMizanAmount(100, "EGP", AmountStyle.INVESTMENT, false))
        assertEquals("EGP 1.00", formatMizanAmount(100, "EGP", AmountStyle.NEUTRAL, false))
        assertEquals("EGP − 1.00", formatMizanAmount(-100, "EGP", AmountStyle.NEUTRAL, false))
    }
}
