// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.io

import app.mizan.domain.ledger.AmountRange
import app.mizan.domain.ledger.EntryAmount
import app.mizan.domain.ledger.EntryCalculator

/**
 * Reads one imported amount. A rejected value fails the row with a fault that names the column only,
 * never what the file contained.
 */
internal fun importedMinor(
    column: String,
    value: String,
    decimals: Int,
    range: AmountRange,
): Long =
    when (val read = EntryCalculator.parseNumber(value, decimals, range)) {
        is EntryAmount.Valid -> read.minor
        is EntryAmount.Invalid -> throw ImportFaultException(fault(read.error), column)
    }

private fun fault(error: EntryAmount.Error): ImportFault =
    when (error) {
        EntryAmount.Error.EMPTY -> ImportFault.AMOUNT_MISSING
        EntryAmount.Error.INVALID_CHARACTER -> ImportFault.AMOUNT_BAD_CHARACTER
        EntryAmount.Error.BAD_GROUPING -> ImportFault.AMOUNT_BAD_GROUPING
        EntryAmount.Error.MALFORMED_NUMBER -> ImportFault.AMOUNT_MALFORMED
        EntryAmount.Error.TOO_MANY_DECIMALS -> ImportFault.AMOUNT_TOO_MANY_DECIMALS
        EntryAmount.Error.INCOMPLETE -> ImportFault.AMOUNT_INCOMPLETE
        EntryAmount.Error.DIVIDE_BY_ZERO -> ImportFault.AMOUNT_DIVIDE_BY_ZERO
        EntryAmount.Error.NOT_POSITIVE -> ImportFault.AMOUNT_NOT_POSITIVE
        EntryAmount.Error.TOO_LARGE -> ImportFault.AMOUNT_TOO_LARGE
        EntryAmount.Error.NEGATIVE -> ImportFault.AMOUNT_NEGATIVE
    }
