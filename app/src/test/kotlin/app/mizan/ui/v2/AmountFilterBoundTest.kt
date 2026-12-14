// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import app.mizan.domain.ledger.EntryAmount
import org.junit.Assert.assertEquals
import org.junit.Test

class AmountFilterBoundTest {
    @Test
    fun `a filter bound uses the currency's decimals and may be zero`() {
        assertEquals(EntryAmount.Valid(100_000L), amountFilterBound("1,000", "EGP"))
        assertEquals(EntryAmount.Valid(1_234L), amountFilterBound("1.234", "KWD"))
        assertEquals(EntryAmount.Valid(0L), amountFilterBound("0", "EGP"))
    }

    @Test
    fun `a rejected filter bound is never rounded or guessed`() {
        assertEquals(EntryAmount.Invalid(EntryAmount.Error.BAD_GROUPING), amountFilterBound("1,5", "EGP"))
        assertEquals(EntryAmount.Invalid(EntryAmount.Error.TOO_MANY_DECIMALS), amountFilterBound("1.5", "JPY"))
        assertEquals(EntryAmount.Invalid(EntryAmount.Error.NEGATIVE), amountFilterBound("-1", "EGP"))
        assertEquals(EntryAmount.Invalid(EntryAmount.Error.EMPTY), amountFilterBound("", "EGP"))
    }
}
