// Copyright (c) 2026 Mizan contributors
package app.mizan.data.repository

import app.mizan.data.db.AccountBalanceRow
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

/**
 * EGP value of credit-card buckets as the cards' own records stored it: each record's stored EGP value plus the opening
 * balance at the rate of the opening date. Today's rate is never used, so a rate change alone cannot move Unallocated.
 */
fun cardsStoredEgpMinor(rows: List<AccountBalanceRow>): Long =
    rows.sumOf { Math.addExact(it.openingEgpMinorOrNull(it.openingMinor) ?: 0L, it.entryBaseMinor) }
