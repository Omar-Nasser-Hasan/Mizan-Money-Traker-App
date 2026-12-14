// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.ledger

/** The outcome of reading an amount typed or pasted into Entry. */
sealed interface EntryAmount {
    data class Valid(
        val minor: Long,
    ) : EntryAmount

    data class Invalid(
        val error: Error,
    ) : EntryAmount

    enum class Error {
        EMPTY,
        INVALID_CHARACTER,
        BAD_GROUPING,
        MALFORMED_NUMBER,
        TOO_MANY_DECIMALS,
        INCOMPLETE,
        DIVIDE_BY_ZERO,
        NOT_POSITIVE,
        TOO_LARGE,
    }
}
