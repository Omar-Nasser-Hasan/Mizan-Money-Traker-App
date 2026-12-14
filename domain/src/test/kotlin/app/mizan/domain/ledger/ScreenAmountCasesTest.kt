// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.ledger

import app.mizan.domain.ledger.EntryAmount.Error
import app.mizan.domain.ledger.EntryAmount.Invalid
import app.mizan.domain.ledger.EntryAmount.Valid
import org.junit.Assert.assertEquals
import org.junit.Test

/** Inputs the former screen parsers rounded, zeroed or dropped, read the way those screens read them now. */
class ScreenAmountCasesTest {
    @Test
    fun `voice review, goals, budgets, planned payments and debts read amounts like Entry`() {
        listOf(
            Triple("1.005", 2, Invalid(Error.TOO_MANY_DECIMALS)),
            Triple("1,000", 2, Valid(100_000L)),
            Triple("1,5", 2, Invalid(Error.BAD_GROUPING)),
            Triple("1.5", 0, Invalid(Error.TOO_MANY_DECIMALS)),
            Triple("1.2345", 3, Invalid(Error.TOO_MANY_DECIMALS)),
            Triple("-5", 2, Invalid(Error.NOT_POSITIVE)),
        ).forEach { (input, decimals, expected) ->
            assertEquals(input, expected, EntryCalculator.parse(input, decimals))
        }
    }
}
