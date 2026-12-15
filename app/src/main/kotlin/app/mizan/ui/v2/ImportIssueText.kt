// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import android.content.res.Resources
import app.mizan.R
import app.mizan.domain.io.ImportFault
import app.mizan.domain.io.ImportIssue

/** The text for one import problem. It names the row, column or id, never the file's own content. */
internal fun ImportIssue.text(resources: Resources): String {
    val a = subject.orEmpty()
    val b = extra.orEmpty()
    val body =
        when (fault) {
            ImportFault.ROW_UNREADABLE -> resources.getString(R.string.import_fault_row_unreadable)
            ImportFault.CSV_UNCLOSED_QUOTE -> resources.getString(R.string.import_fault_csv_unclosed_quote)
            ImportFault.NO_EVENTS -> resources.getString(R.string.import_fault_no_events)
            ImportFault.NO_RECORDS -> resources.getString(R.string.import_fault_no_records)
            ImportFault.MISSING_KIND_COLUMN -> resources.getString(R.string.import_fault_missing_kind_column)
            ImportFault.MISSING_FIELD -> resources.getString(R.string.import_fault_missing_field, a)
            ImportFault.DUPLICATE_EVENT_ID -> resources.getString(R.string.import_fault_duplicate_event_id)
            ImportFault.INVALID_CURRENCY -> resources.getString(R.string.import_fault_invalid_currency)
            ImportFault.UNKNOWN_PAYMENT_TYPE -> resources.getString(R.string.import_fault_unknown_payment_type)
            ImportFault.TRANSFER_NEEDS_DESTINATION -> resources.getString(R.string.import_fault_transfer_needs_destination)
            ImportFault.TRANSFER_SAME_ACCOUNT -> resources.getString(R.string.import_fault_transfer_same_account)
            ImportFault.TRANSFER_NO_PARTNER -> resources.getString(R.string.import_fault_transfer_no_partner, a)
            ImportFault.QUANTITY_NOT_POSITIVE -> resources.getString(R.string.import_fault_quantity_not_positive)
            ImportFault.UNIT_PRICE_NOT_POSITIVE -> resources.getString(R.string.import_fault_unit_price_not_positive)
            ImportFault.DEBT_DIRECTION_INVALID -> resources.getString(R.string.import_fault_debt_direction_invalid)
            ImportFault.DEBT_KIND_DIRECTION_MISMATCH -> resources.getString(R.string.import_fault_debt_kind_direction_mismatch)
            ImportFault.DEBT_PRINCIPAL_MISMATCH -> resources.getString(R.string.import_fault_debt_principal_mismatch)
            ImportFault.DEBT_DUPLICATE_OPENING -> resources.getString(R.string.import_fault_debt_duplicate_opening, a)
            ImportFault.CURRENCY_NOT_ENABLED -> resources.getString(R.string.import_fault_currency_not_enabled, a)
            ImportFault.CURRENCY_NOT_SUPPORTED -> resources.getString(R.string.import_fault_currency_not_supported, a)
            ImportFault.RATE_MISSING -> resources.getString(R.string.import_fault_rate_missing, a, b)
            ImportFault.ACCOUNT_TYPE_MISMATCH -> resources.getString(R.string.import_fault_account_type_mismatch, a, b)
            ImportFault.ASSET_COST_MISMATCH -> resources.getString(R.string.import_fault_asset_cost_mismatch)
            ImportFault.ASSET_ID_CONFLICT -> resources.getString(R.string.import_fault_asset_id_conflict, a)
            ImportFault.EXPENSE_CATEGORY_REQUIRED -> resources.getString(R.string.import_fault_expense_category_required)
            ImportFault.REPAYMENT_UNKNOWN_DEBT -> resources.getString(R.string.import_fault_repayment_unknown_debt, a)
            ImportFault.REPAYMENT_CURRENCY_MISMATCH -> resources.getString(R.string.import_fault_repayment_currency_mismatch, a)
            ImportFault.REPAYMENT_KIND_MISMATCH -> resources.getString(R.string.import_fault_repayment_kind_mismatch, a)
            ImportFault.REPAYMENT_EXCEEDS_PRINCIPAL -> resources.getString(R.string.import_fault_repayment_exceeds_principal, a)
            ImportFault.AMOUNT_MISSING -> resources.getString(R.string.import_fault_amount_missing, a)
            ImportFault.AMOUNT_BAD_CHARACTER -> resources.getString(R.string.import_fault_amount_bad_character, a)
            ImportFault.AMOUNT_BAD_GROUPING -> resources.getString(R.string.import_fault_amount_bad_grouping, a)
            ImportFault.AMOUNT_MALFORMED -> resources.getString(R.string.import_fault_amount_malformed, a)
            ImportFault.AMOUNT_TOO_MANY_DECIMALS -> resources.getString(R.string.import_fault_amount_too_many_decimals, a)
            ImportFault.AMOUNT_INCOMPLETE -> resources.getString(R.string.import_fault_amount_incomplete, a)
            ImportFault.AMOUNT_DIVIDE_BY_ZERO -> resources.getString(R.string.import_fault_amount_divide_by_zero, a)
            ImportFault.AMOUNT_NOT_POSITIVE -> resources.getString(R.string.import_fault_amount_not_positive, a)
            ImportFault.AMOUNT_TOO_LARGE -> resources.getString(R.string.import_fault_amount_too_large, a)
            ImportFault.AMOUNT_NEGATIVE -> resources.getString(R.string.import_fault_amount_negative, a)
        }
    return when {
        row != null -> resources.getString(R.string.import_issue_with_row, row, body)
        ref != null -> resources.getString(R.string.import_issue_with_ref, ref, body)
        else -> body
    }
}
