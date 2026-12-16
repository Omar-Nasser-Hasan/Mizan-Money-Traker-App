// Copyright (c) 2026 Mizan contributors
package app.mizan.data.io

import app.mizan.data.db.RecordRow

internal fun recordRow(
    currency: String = "EGP",
    amountMinor: Long = -100,
    note: String = "",
    payee: String? = null,
    account: String = "Cash",
) = RecordRow(
    id = "id",
    entryId = "entry",
    kind = "EXPENSE",
    bookedAt = 0,
    bookedDate = "2026-10-16",
    categoryId = null,
    categoryName = null,
    payeeId = null,
    payeeName = payee,
    note = note,
    status = "CLEARED",
    paymentType = "CASH",
    plannedId = null,
    debtId = null,
    assetTxnId = null,
    createdAt = 0,
    updatedAt = 0,
    accountId = "a",
    accountName = account,
    currency = currency,
    amountMinor = amountMinor,
    rateToBase = "1",
    baseMinor = amountMinor,
    labels = "",
    attachments = "",
)
