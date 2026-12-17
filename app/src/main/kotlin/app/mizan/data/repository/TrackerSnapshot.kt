// Copyright (c) 2026 Mizan contributors
package app.mizan.data.repository

import app.mizan.data.db.AccountBalanceRow
import app.mizan.data.db.AccountEntity
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.db.FxRateEntity
import app.mizan.data.db.IncomeEntryTotal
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

/**
 * The included accounts' ledger plus the income that went into accounts outside reconciliation. Income moves Cash or Bank
 * by its full amount, so those shares are money the tracker already counts and must not show up as Unallocated. Once the
 * account is included its balance is in [ledger] and nothing is added here, so nothing is counted twice.
 */
fun ledgerWithKnownIncome(
    ledger: Map<String, Long>,
    incomeTotals: List<IncomeEntryTotal>,
    included: Set<String>,
): Map<String, Long> {
    val known =
        incomeTotals.filter { it.accountId !in included }.groupBy { it.currency }.mapValues { (_, rows) ->
            rows.sumOf { it.amountMinor }
        }
    return (ledger.keys + known.keys).associateWith { Math.addExact(ledger[it] ?: 0L, known[it] ?: 0L) }
}

internal data class TrackerInputs(
    val tracker: TrackerAmounts,
    val balances: List<AccountBalanceRow>,
    val accounts: List<AccountEntity>,
    val fxRates: List<FxRateEntity>,
    val currencies: List<CurrencyEntity>,
)
