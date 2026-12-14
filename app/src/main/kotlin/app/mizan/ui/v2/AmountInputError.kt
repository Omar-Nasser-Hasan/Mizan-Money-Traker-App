// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.mizan.R
import app.mizan.domain.ledger.EntryAmount

/** The inline message for a rejected amount; an empty field shows none. */
@Composable
internal fun amountInputError(
    result: EntryAmount,
    currency: String,
    decimals: Int,
    numberOnly: Boolean = false,
): String? =
    when ((result as? EntryAmount.Invalid)?.error) {
        null, EntryAmount.Error.EMPTY -> {
            null
        }

        EntryAmount.Error.INVALID_CHARACTER -> {
            stringResource(
                if (numberOnly) R.string.amount_number_invalid_character else R.string.entry_amount_invalid_character,
            )
        }

        EntryAmount.Error.BAD_GROUPING -> {
            stringResource(R.string.entry_amount_bad_grouping)
        }

        EntryAmount.Error.MALFORMED_NUMBER -> {
            stringResource(R.string.entry_amount_malformed_number)
        }

        EntryAmount.Error.TOO_MANY_DECIMALS -> {
            if (decimals == 0) {
                stringResource(R.string.entry_amount_no_decimals, currency)
            } else {
                pluralStringResource(R.plurals.entry_amount_too_many_decimals, decimals, currency, decimals)
            }
        }

        EntryAmount.Error.INCOMPLETE -> {
            stringResource(R.string.entry_amount_incomplete)
        }

        EntryAmount.Error.DIVIDE_BY_ZERO -> {
            stringResource(R.string.entry_amount_divide_by_zero)
        }

        EntryAmount.Error.NOT_POSITIVE -> {
            stringResource(R.string.entry_amount_not_positive)
        }

        EntryAmount.Error.TOO_LARGE -> {
            stringResource(R.string.entry_amount_too_large)
        }

        EntryAmount.Error.NEGATIVE -> {
            stringResource(R.string.amount_negative)
        }
    }
