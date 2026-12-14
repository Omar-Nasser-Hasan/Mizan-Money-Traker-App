// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.ledger

/** Whether Entry may save its amount fields, and the fee and amount received it would post. */
data class EntrySave(
    val allowed: Boolean,
    val feeMinor: Long,
    val receivedMinor: Long,
) {
    companion object {
        private val blank = EntryAmount.Invalid(EntryAmount.Error.EMPTY)

        /**
         * A blank fee means no fee and a blank amount received takes the market suggestion.
         * A rejected field is never replaced by either default. The amount must always be valid;
         * the fee and amount received only count on a transfer.
         */
        fun of(
            isTransfer: Boolean,
            amount: EntryAmount,
            fee: EntryAmount,
            received: EntryAmount,
            suggestedReceivedMinor: Long?,
        ): EntrySave =
            EntrySave(
                allowed = amount is EntryAmount.Valid && (!isTransfer || (fee.accepted() && received.accepted())),
                feeMinor = fee.minorOr(0L),
                receivedMinor = received.minorOr(suggestedReceivedMinor ?: 0L),
            )

        private fun EntryAmount.accepted(): Boolean = this is EntryAmount.Valid || this == blank

        /** The typed value, [ifBlank] for an empty field, and zero for a rejected one. */
        private fun EntryAmount.minorOr(ifBlank: Long): Long =
            when (this) {
                is EntryAmount.Valid -> minor
                blank -> ifBlank
                else -> 0L
            }
    }
}
