// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.io

import app.mizan.domain.ledger.AmountRange
import app.mizan.domain.ledger.EntryAmount
import app.mizan.domain.ledger.EntryCalculator

/**
 * Reads one imported amount. A rejected value fails the row with a reason that names the column and
 * the fault only, never what the file contained.
 */
internal fun importedMinor(
    column: String,
    value: String,
    decimals: Int,
    range: AmountRange,
): Long =
    when (val read = EntryCalculator.parseNumber(value, decimals, range)) {
        is EntryAmount.Valid -> read.minor
        is EntryAmount.Invalid -> throw IllegalArgumentException("$column ${fault(read.error)}")
    }

private fun fault(error: EntryAmount.Error): String =
    when (error) {
        EntryAmount.Error.EMPTY -> "is missing"
        EntryAmount.Error.INVALID_CHARACTER -> "has a character that is not a digit or separator"
        EntryAmount.Error.BAD_GROUPING -> "uses commas other than as thousands separators"
        EntryAmount.Error.MALFORMED_NUMBER -> "needs digits on both sides of the decimal point"
        EntryAmount.Error.TOO_MANY_DECIMALS -> "has more decimals than the currency allows"
        EntryAmount.Error.INCOMPLETE -> "is not a complete number"
        EntryAmount.Error.DIVIDE_BY_ZERO -> "divides by zero"
        EntryAmount.Error.NOT_POSITIVE -> "must be more than zero"
        EntryAmount.Error.TOO_LARGE -> "is too large"
        EntryAmount.Error.NEGATIVE -> "cannot be negative"
    }
