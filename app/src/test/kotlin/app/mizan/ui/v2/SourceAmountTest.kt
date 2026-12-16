// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import app.mizan.domain.ledger.EntryAmount
import org.junit.Assert.assertEquals
import org.junit.Test

class SourceAmountTest {
    @Test
    fun `cash and bank portions may be negative but are never rounded or guessed`() {
        assertEquals(EntryAmount.Valid(-100_000L), cashOrBankAmount("-1,000", 2))
        assertEquals(EntryAmount.Valid(0L), cashOrBankAmount("0", 2))
        assertEquals(EntryAmount.Invalid(EntryAmount.Error.TOO_MANY_DECIMALS), cashOrBankAmount("1.005", 2))
        assertEquals(EntryAmount.Invalid(EntryAmount.Error.BAD_GROUPING), cashOrBankAmount("1,5", 2))
    }

    @Test
    fun `cash and bank follow the currency's own decimals`() {
        assertEquals(EntryAmount.Valid(1_500L), cashOrBankAmount("1.500", 3))
        assertEquals(EntryAmount.Valid(1_500L), cashOrBankAmount("1500", 0))
        assertEquals(EntryAmount.Invalid(EntryAmount.Error.TOO_MANY_DECIMALS), cashOrBankAmount("1.5", 0))
    }

    @Test
    fun `card owed may be zero but not negative`() {
        assertEquals(EntryAmount.Valid(0L), cardOwedAmount("0"))
        assertEquals(EntryAmount.Invalid(EntryAmount.Error.NEGATIVE), cardOwedAmount("-1"))
    }
}
