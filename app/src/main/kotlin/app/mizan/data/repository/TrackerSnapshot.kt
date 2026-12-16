// Copyright (c) 2026 Mizan contributors
package app.mizan.data.repository

import app.mizan.domain.stats.PaymentSourceReconciliation
import app.mizan.domain.stats.TrackerAmounts

/** What the Stats tracker card shows. */
data class TrackerSnapshot(
    val amounts: TrackerAmounts,
    val reconciliation: PaymentSourceReconciliation,
    /** Minor-unit decimals of every currency, for typing and showing amounts. */
    val decimals: Map<String, Int>,
    /** When each currency's rate was fetched, in epoch milliseconds. */
    val rateFetchedAt: Map<String, Long>,
)
