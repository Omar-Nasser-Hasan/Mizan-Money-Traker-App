// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.io

/** Why an import row or file was rejected. The UI maps each fault to its own text; no file content is ever echoed. */
enum class ImportFault {
    ROW_UNREADABLE,
    CSV_UNCLOSED_QUOTE,
    NO_EVENTS,
    NO_RECORDS,
    MISSING_KIND_COLUMN,
    MISSING_FIELD,
    DUPLICATE_EVENT_ID,
    INVALID_CURRENCY,
    UNKNOWN_PAYMENT_TYPE,
    TRANSFER_NEEDS_DESTINATION,
    TRANSFER_SAME_ACCOUNT,
    TRANSFER_NO_PARTNER,
    QUANTITY_NOT_POSITIVE,
    UNIT_PRICE_NOT_POSITIVE,
    DEBT_DIRECTION_INVALID,
    DEBT_KIND_DIRECTION_MISMATCH,
    DEBT_PRINCIPAL_MISMATCH,
    DEBT_DUPLICATE_OPENING,
    CURRENCY_NOT_ENABLED,
    CURRENCY_NOT_SUPPORTED,
    RATE_MISSING,
    ACCOUNT_TYPE_MISMATCH,
    ASSET_COST_MISMATCH,
    ASSET_ID_CONFLICT,
    EXPENSE_CATEGORY_REQUIRED,
    REPAYMENT_UNKNOWN_DEBT,
    REPAYMENT_CURRENCY_MISMATCH,
    REPAYMENT_KIND_MISMATCH,
    REPAYMENT_EXCEEDS_PRINCIPAL,
    AMOUNT_MISSING,
    AMOUNT_BAD_CHARACTER,
    AMOUNT_BAD_GROUPING,
    AMOUNT_MALFORMED,
    AMOUNT_TOO_MANY_DECIMALS,
    AMOUNT_INCOMPLETE,
    AMOUNT_DIVIDE_BY_ZERO,
    AMOUNT_NOT_POSITIVE,
    AMOUNT_TOO_LARGE,
    AMOUNT_NEGATIVE,
}

/**
 * One import problem. [row] is the file line, [ref] the source reference the file gave the event, and
 * [subject] the column, currency, account or id the fault is about.
 */
data class ImportIssue(
    val fault: ImportFault,
    val row: Int? = null,
    val ref: String? = null,
    val subject: String? = null,
    val extra: String? = null,
)

/** A row-level fault raised while reading one import row. */
internal class ImportFaultException(
    val fault: ImportFault,
    val subject: String? = null,
) : IllegalArgumentException("$fault${subject?.let { ": $it" }.orEmpty()}")
