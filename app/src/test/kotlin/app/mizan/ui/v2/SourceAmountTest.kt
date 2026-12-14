// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import app.mizan.domain.ledger.EntryAmount
import org.junit.Assert.assertEquals
import org.junit.Test

class SourceAmountTest {
    @Test
    fun `cash and bank portions may be negative but are never rounded or guessed`() {
        assertEquals(EntryAmount.Valid(-100_000L), cashOrBankAmount("-1,000"))
        assertEquals(EntryAmount.Valid(0L), cashOrBankAmount("0"))
        assertEquals(EntryAmount.Invalid(EntryAmount.Error.TOO_MANY_DECIMALS), cashOrBankAmount("1.005"))
        assertEquals(EntryAmount.Invalid(EntryAmount.Error.BAD_GROUPING), cashOrBankAmount("1,5"))
    }

    @Test
    fun `card owed may be zero but not negative`() {
        assertEquals(EntryAmount.Valid(0L), cardOwedAmount("0"))
        assertEquals(EntryAmount.Invalid(EntryAmount.Error.NEGATIVE), cardOwedAmount("-1"))
    }
}
