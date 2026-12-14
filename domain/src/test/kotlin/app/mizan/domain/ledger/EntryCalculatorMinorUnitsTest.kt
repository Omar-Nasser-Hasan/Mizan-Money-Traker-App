// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.ledger

import app.mizan.domain.ledger.EntryAmount.Error
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryCalculatorMinorUnitsTest {
    @Test
    fun `comma and Arabic separator group thousands`() {
        accepts(100_000L, "1,000", "١٬٠٠٠", "1٬000")
        accepts(1_250_000L, "12,500")
        accepts(123_456_789L, "1,234,567.89", "1٬234٬567٫89")
        accepts(350_000L, "1,000+2,500")
    }

    @Test
    fun `wrong grouping is never guessed`() {
        rejects(Error.BAD_GROUPING, "1,5", "12,50", "1,00,000", ",100", "100,", "0,500", "1,0000", "1000,000", "1.000,5", "1٬5")
        rejects(Error.BAD_GROUPING, "5+1,5")
    }

    @Test
    fun `Arabic digits are normalised and other digits are rejected`() {
        accepts(1_250L, "١٢٫٥", "۱۲٫۵")
        accepts(12_300L, "1٢3", "۱۲۳", "1۲٣")
        rejects(Error.INVALID_CHARACTER, "१००", "１００")
    }

    @Test
    fun `excess typed decimals are rejected rather than rounded`() {
        rejects(Error.TOO_MANY_DECIMALS, "1.005", "1.500", "1.005+1", "2+1.005")
        rejects(Error.TOO_MANY_DECIMALS, "1.5", decimals = 0)
        rejects(Error.TOO_MANY_DECIMALS, "1.2345", decimals = 3)
        accepts(1_234L, "1.234", decimals = 3)
        accepts(1_000L, "1,000", decimals = 0)
    }

    @Test
    fun `only the final result is rounded and halves go up`() {
        accepts(3_333L, "100/3")
        accepts(13L, "1/8")
        accepts(67L, "2÷3")
        accepts(3L, "10/4", decimals = 0)
        accepts(100L, "1/3*3")
    }

    @Test
    fun `operators follow precedence and accept keypad and ASCII forms`() {
        accepts(700L, "1+2×3", "1+2*3")
        accepts(3_000L, "15*2=", "15×2=")
        accepts(1_000L, "20÷2", "20/2")
        accepts(700L, "10-3", "10−3", "١٠−٣")
        accepts(12_580L, "100+25.8")
    }

    @Test
    fun `zero negative and divide by zero are errors`() {
        rejects(Error.DIVIDE_BY_ZERO, "5÷0", "5/0.00", "1+1÷0")
        rejects(Error.NOT_POSITIVE, "0", "0.00", "3−5", "5-5", "−5", "-5", "1/1000")
    }

    @Test
    fun `results beyond a Long are errors`() {
        accepts(Long.MAX_VALUE, "92233720368547758.07")
        rejects(Error.TOO_LARGE, "92233720368547758.08", "99999999999999999999", "99999999999×99999999999")
    }

    @Test
    fun `outer whitespace including no break space is trimmed`() {
        accepts(100_000L, " 1,000 ", "\u00A01,000\u00A0", "\u202F1,000\u2007", "\t1,000\r\n")
    }

    @Test
    fun `any other character is an error`() {
        rejects(Error.INVALID_CHARACTER, "EGP 1,000", "EGP1000", "1,000 ج.م", "$5", "1e5", "100 + 25", "1 000", "1\u00A0000")
        rejects(Error.INVALID_CHARACTER, "10–3", "5=3", "5==", "1،000", "(5)", "5%")
    }

    @Test
    fun `decimal points need digits on both sides`() {
        rejects(Error.MALFORMED_NUMBER, ".5", "5.", "1.2.3", "1,000.", ".")
    }

    @Test
    fun `unfinished and empty input`() {
        rejects(Error.INCOMPLETE, "5+", "+5", "5++3", "5×−3", "5÷")
        rejects(Error.EMPTY, "", "   ", "\u00A0", "=")
    }

    @Test
    fun `equals shows the rounded result and it reads back to the same amount`() {
        assertEquals("33.33", EntryCalculator.resultText("100/3", 2))
        assertEquals("0.13", EntryCalculator.resultText("1/8", 2))
        assertEquals("3", EntryCalculator.resultText("10/4", 0))
        assertEquals("15", EntryCalculator.resultText("10+5=", 2))
        assertEquals("1000", EntryCalculator.resultText("1,000", 2))
        assertNull(EntryCalculator.resultText("1,5", 2))
        assertNull(EntryCalculator.resultText("5+", 2))
        listOf("100/3", "1/8", "1,234,567.89").forEach { typed ->
            val shown = requireNotNull(EntryCalculator.resultText(typed, 2))
            assertEquals(EntryCalculator.parse(typed, 2), EntryCalculator.parse(shown, 2))
        }
    }

    @Test
    fun `a rejection carries nothing that was typed`() {
        listOf("12,34" to "98,76", "12.345" to "98.765", "EGP 12" to "USD 98").forEach { (first, second) ->
            assertEquals(EntryCalculator.parse(first, 2), EntryCalculator.parse(second, 2))
        }
    }

    private fun accepts(
        minor: Long,
        vararg expressions: String,
        decimals: Int = 2,
    ) = expressions.forEach { expression ->
        assertEquals("\"$expression\"", EntryAmount.Valid(minor), EntryCalculator.parse(expression, decimals))
    }

    private fun rejects(
        error: Error,
        vararg expressions: String,
        decimals: Int = 2,
    ) = expressions.forEach { expression ->
        assertEquals("\"$expression\"", EntryAmount.Invalid(error), EntryCalculator.parse(expression, decimals))
    }

    @Test
    fun `a single number follows the same grouping and decimal rules`() {
        assertEquals(EntryAmount.Valid(100_000L), EntryCalculator.parseNumber(" 1,000 ", 2))
        assertEquals(EntryAmount.Valid(150_000L), EntryCalculator.parseNumber("١٬٥٠٠", 2))
        assertEquals(EntryAmount.Invalid(Error.BAD_GROUPING), EntryCalculator.parseNumber("1,5", 2))
        assertEquals(EntryAmount.Invalid(Error.TOO_MANY_DECIMALS), EntryCalculator.parseNumber("1.005", 2))
    }

    @Test
    fun `a single number is not a calculation`() {
        listOf("1+1", "5=", "2*3", "--5").forEach { text ->
            assertEquals(
                text,
                EntryAmount.Invalid(Error.INVALID_CHARACTER),
                EntryCalculator.parseNumber(text, 2, AmountRange.ANY),
            )
        }
    }

    @Test
    fun `the range decides whether zero and a minus sign are accepted`() {
        assertEquals(EntryAmount.Invalid(Error.NOT_POSITIVE), EntryCalculator.parseNumber("0", 2))
        assertEquals(EntryAmount.Invalid(Error.NOT_POSITIVE), EntryCalculator.parseNumber("-5", 2))
        assertEquals(EntryAmount.Valid(0L), EntryCalculator.parseNumber("0", 2, AmountRange.ZERO_OR_MORE))
        assertEquals(EntryAmount.Invalid(Error.NEGATIVE), EntryCalculator.parseNumber("-5", 2, AmountRange.ZERO_OR_MORE))
        assertEquals(EntryAmount.Valid(0L), EntryCalculator.parseNumber("0", 2, AmountRange.ANY))
        assertEquals(EntryAmount.Valid(-500L), EntryCalculator.parseNumber("−5", 2, AmountRange.ANY))
        assertEquals(EntryAmount.Invalid(Error.INCOMPLETE), EntryCalculator.parseNumber("-", 2, AmountRange.ANY))
        assertEquals(EntryAmount.Invalid(Error.EMPTY), EntryCalculator.parseNumber("  ", 2, AmountRange.ANY))
    }
}
