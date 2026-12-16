// Copyright (c) 2026 Mizan contributors
package app.mizan.data

import app.mizan.data.repository.TrackerSnapshot
import app.mizan.domain.stats.CurrencyAmounts
import app.mizan.domain.stats.PaymentSourceReconciliation
import app.mizan.domain.stats.TrackerAmounts

/** Cash, Bank and Card owed that are all in EGP. */
internal fun egpTracker(
    cash: Long = 0,
    bank: Long = 0,
    credit: Long = 0,
) = TrackerAmounts.of(mapOf("EGP" to CurrencyAmounts(cash, bank)), credit)

/** What the Stats card shows for EGP-only Cash and Bank that match the ledger. */
internal fun egpSnapshot(
    cash: Long,
    bank: Long,
    credit: Long = 0,
) = TrackerSnapshot(
    egpTracker(cash, bank, credit),
    PaymentSourceReconciliation(cash, bank, credit, 0, emptySet()),
    mapOf("EGP" to 2),
    emptyMap(),
)
