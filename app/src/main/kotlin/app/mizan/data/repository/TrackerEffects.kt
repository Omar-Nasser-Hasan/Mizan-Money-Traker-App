// Copyright (c) 2026 Mizan contributors
package app.mizan.data.repository

import app.mizan.data.db.AppDatabase
import app.mizan.data.db.PaymentSourceBalanceEntity
import app.mizan.data.db.TrackerEffectEntity
import app.mizan.domain.ledger.AccountType
import app.mizan.domain.ledger.PaymentType
import app.mizan.domain.ledger.TxnKind
import app.mizan.domain.stats.TrackedLeg
import app.mizan.domain.stats.TrackedRecord
import app.mizan.domain.stats.TrackerAmounts
import app.mizan.domain.stats.TrackerRules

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

    /** Moves money between Cash and Bank without a record, never more than the side it leaves holds. */
    suspend fun moveBetweenCashAndBank(
        amountMinor: Long,
        fromBank: Boolean,
    ) {
        val current = balances.current() ?: PaymentSourceBalanceEntity()
        require(amountMinor <= if (fromBank) current.bankMinor else current.cashMinor) { "Not enough to move" }
        move(TrackerRules.move(amountMinor, fromBank))
    }

    suspend fun accountType(accountId: String): AccountType? {
        val name = database.accountDao().find(accountId)?.type
        return AccountType.entries.firstOrNull { it.name == name }
    }

    private suspend fun stored(transactionId: String): TrackerAmounts? =
        balances.effect(transactionId)?.let { TrackerAmounts(it.cashMinor, it.bankMinor, it.creditOwedMinor) }

    private suspend fun store(
        transactionId: String,
        change: TrackerAmounts,
    ) = save(transactionId, move(change))

    private suspend fun save(
        transactionId: String,
        effect: TrackerAmounts,
    ) = balances.saveEffect(TrackerEffectEntity(transactionId, effect.cashMinor, effect.bankMinor, effect.creditOwedMinor))

    private suspend fun move(change: TrackerAmounts): TrackerAmounts {
        if (change.isZero) return change
        val current = balances.current() ?: PaymentSourceBalanceEntity()
        val result = TrackerRules.apply(TrackerAmounts(current.cashMinor, current.bankMinor, current.creditOwedMinor), change)
        balances.save(
            current.copy(
                cashMinor = result.balances.cashMinor,
                bankMinor = result.balances.bankMinor,
                creditOwedMinor = result.balances.creditOwedMinor,
            ),
        )
        return result.applied
    }
}
