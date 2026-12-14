// Copyright (c) 2026 Mizan contributors
package app.mizan.data.repository

import app.mizan.data.db.InboxDraftEntity
import app.mizan.domain.entry.SmsAmount
import app.mizan.domain.entry.SmsDraft
import java.util.UUID

/** The amount a draft can show, post or be matched by; null when the message's amount was not read. */
internal val InboxDraftEntity.readAmountMinor: Long?
    get() = amountMinor.takeIf(SmsAmount::isRead)

/** Confirming posts the stored amount, so a draft without one has to be completed in Entry. */
internal fun requireConfirmable(draft: InboxDraftEntity?): InboxDraftEntity {
    check(draft != null && draft.status == "PENDING") { "Inbox draft was already handled" }
    check(draft.readAmountMinor != null) { "The amount was not read; enter it in Entry" }
    return draft
}

internal fun SmsDraft.toInboxDraft(
    source: String,
    receivedAt: Long,
) = InboxDraftEntity(
    id =
        UUID
            .nameUUIDFromBytes(
                "$source|$sender|${occurredAt.toEpochMilli()}|$amountMinor|$balanceMinor|$rawMessage".toByteArray(),
            ).toString(),
    source = source,
    sender = sender,
    amountMinor = SmsAmount.stored(amountMinor),
    currency = currency,
    merchant = merchant,
    cardLastFour = cardLastFour,
    kind = kind.name,
    reference = reference,
    balanceMinor = balanceMinor,
    occurredAt = occurredAt.toEpochMilli(),
    receivedAt = receivedAt,
    rawMessage = rawMessage,
)
