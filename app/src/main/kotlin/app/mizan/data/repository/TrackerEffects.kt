// Copyright (c) 2026 Mizan contributors
package app.mizan.data.repository

import app.mizan.data.db.AppDatabase
import app.mizan.data.db.PaymentSourceBalanceEntity
import app.mizan.data.db.TrackerEffectEntity
import app.mizan.domain.ledger.AccountType
import app.mizan.domain.ledger.PaymentType
import app.mizan.domain.ledger.TxnKind
import app.mizan.domain.stats.CurrencyAmounts
import app.mizan.domain.stats.TrackedLeg
import app.mizan.domain.stats.TrackedRecord
import app.mizan.domain.stats.TrackerAmounts
import app.mizan.domain.stats.TrackerRules

/** Card owed is one EGP figure; its stored rows ride on the EGP row. */
private const val CARD_CURRENCY = "EGP"

internal fun List<PaymentSourceBalanceEntity>.toTrackerAmounts() =
    TrackerAmounts.of(associate { it.currency to CurrencyAmounts(it.cashMinor, it.bankMinor) }, sumOf { it.creditOwedMinor })

internal fun TrackerAmounts.toBalanceRows(): List<PaymentSourceBalanceEntity> {
    val currencies = currencies.keys + if (creditOwedMinor != 0L) setOf(CARD_CURRENCY) else emptySet()
    return currencies.sorted().map {
        PaymentSourceBalanceEntity(it, cash(it), bank(it), if (it == CARD_CURRENCY) creditOwedMinor else 0L)
    }
}

/**
 * Moves the Cash/Bank/Card tracker for records and remembers what each one really moved, so that later
 * reversals never depend on today's rules. Every function must run inside a database transaction.
 */
internal class TrackerEffects(
    private val database: AppDatabase,
) {
    private val balances get() = database.paymentSourceBalanceDao()

    /** Applies the rules to a record that was just written and stores the result. */
    suspend fun record(transactionId: String) = store(transactionId, TrackerRules.movement(read(transactionId)))

    /** Returns the stored effect to the tracker. Null means the record was never tracked. */
    suspend fun reverse(transactionId: String): TrackerAmounts? {
        val stored = stored(transactionId) ?: return null
        val takenBack = move(-stored)
        // What was actually returned is what restoring this record has to apply again.
        save(transactionId, -takenBack)
        return takenBack
    }

    /** Applies the stored effect again when a record leaves Trash. */
    suspend fun reapply(transactionId: String) {
        store(transactionId, stored(transactionId) ?: return)
    }

    /** Finishes an edit: [before] and [takenBack] describe the record as it was before it was rewritten. */
    suspend fun edit(
        before: TrackedRecord,
        takenBack: TrackerAmounts?,
        transactionId: String,
    ) {
        store(transactionId, TrackerRules.effectAfterEdit(before, takenBack, read(transactionId)) ?: return)
    }

    /** Adds what a live income record's stored effect is missing, once. Returns true when it changed anything. */
    suspend fun completeIncome(transactionId: String): Boolean {
        val stored = stored(transactionId) ?: return false
        val missing = TrackerRules.incomeCompletion(stored, TrackerRules.movement(read(transactionId))) ?: return false
        save(transactionId, stored + move(missing))
        return true
    }

    suspend fun read(transactionId: String): TrackedRecord {
        val ledger = database.ledgerDao()
        val transaction = requireNotNull(ledger.findTransaction(transactionId)) { "Record is unavailable" }
        return TrackedRecord(
            TxnKind.valueOf(transaction.kind),
            PaymentType.entries.firstOrNull { it.name == transaction.paymentType } ?: PaymentType.OTHER,
            ledger.entriesForTransaction(transactionId).map {
                val account = database.accountDao().find(it.accountId)
                TrackedLeg(
                    it.accountId,
                    it.currency,
                    it.amountMinor,
                    it.baseMinor,
                    AccountType.entries.firstOrNull { type -> type.name == account?.type },
                    account != null && account.includeInSourceReconciliation && !account.archived,
                )
            },
        )
    }

    /** Moves money between Cash and Bank in one currency without a record, never more than the side it leaves holds. */
    suspend fun moveBetweenCashAndBank(
        currency: String,
        amountMinor: Long,
        fromBank: Boolean,
    ) {
        val current = balances.current().toTrackerAmounts()
        require(amountMinor <= if (fromBank) current.bank(currency) else current.cash(currency)) { "Not enough to move" }
        move(TrackerRules.move(currency, amountMinor, fromBank))
    }

    suspend fun accountType(accountId: String): AccountType? {
        val name = database.accountDao().find(accountId)?.type
        return AccountType.entries.firstOrNull { it.name == name }
    }

    private suspend fun stored(transactionId: String): TrackerAmounts? =
        balances
            .effects(transactionId)
            .takeIf { it.isNotEmpty() }
            ?.let { rows ->
                TrackerAmounts.of(
                    rows.associate { it.currency to CurrencyAmounts(it.cashMinor, it.bankMinor) },
                    rows.sumOf { it.creditOwedMinor },
                )
            }

    private suspend fun store(
        transactionId: String,
        change: TrackerAmounts,
    ) = save(transactionId, move(change))

    private suspend fun save(
        transactionId: String,
        effect: TrackerAmounts,
    ) {
        balances.clearEffects(transactionId)
        // A record that moved nothing still gets a row, which is how "tracked" differs from "never tracked".
        val rows = effect.toBalanceRows().ifEmpty { listOf(PaymentSourceBalanceEntity(CARD_CURRENCY)) }
        balances.saveEffects(rows.map { TrackerEffectEntity(transactionId, it.currency, it.cashMinor, it.bankMinor, it.creditOwedMinor) })
    }

    private suspend fun move(change: TrackerAmounts): TrackerAmounts {
        if (change.isZero) return change
        val result = TrackerRules.apply(balances.current().toTrackerAmounts(), change)
        balances.clear()
        balances.save(result.balances.toBalanceRows())
        return result.applied
    }
}
