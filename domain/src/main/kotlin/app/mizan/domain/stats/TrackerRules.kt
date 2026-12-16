// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.stats

import app.mizan.domain.ledger.AccountType
import app.mizan.domain.ledger.PaymentType
import app.mizan.domain.ledger.TxnKind

/** A change to, or the value of, the Cash, Bank and Card owed tracker, in EGP minor units. */
data class TrackerAmounts(
    val cashMinor: Long = 0L,
    val bankMinor: Long = 0L,
    val creditOwedMinor: Long = 0L,
) {
    val isZero get() = cashMinor == 0L && bankMinor == 0L && creditOwedMinor == 0L

    operator fun plus(other: TrackerAmounts) =
        TrackerAmounts(
            Math.addExact(cashMinor, other.cashMinor),
            Math.addExact(bankMinor, other.bankMinor),
            Math.addExact(creditOwedMinor, other.creditOwedMinor),
        )

    operator fun unaryMinus() = TrackerAmounts(Math.negateExact(cashMinor), Math.negateExact(bankMinor), Math.negateExact(creditOwedMinor))
}

data class TrackedLeg(
    val accountId: String,
    val currency: String,
    val amountMinor: Long,
    val baseMinor: Long,
    val accountType: AccountType?,
    /** The account is included in the Unallocated check and not archived when the record is written. */
    val reconciled: Boolean,
)

/** The parts of a record that decide what it moves in the tracker. */
data class TrackedRecord(
    val kind: TxnKind,
    val paymentType: PaymentType,
    val legs: List<TrackedLeg>,
) {
    /** Account types and inclusion are left out: editing an account must not change what an unchanged record applied. */
    fun sameMoneyAs(other: TrackedRecord) = kind == other.kind && paymentType == other.paymentType && money() == other.money()

    private fun money() =
        legs
            .map { "${it.accountId}|${it.currency}|${it.amountMinor}|${it.baseMinor}" }
            .sorted()
}

/** The balances after a change, and the part of the change that really happened. */
data class TrackerApplication(
    val balances: TrackerAmounts,
    val applied: TrackerAmounts,
)

object TrackerRules {
    /**
     * Transfers move money between the two accounts' types; every other record follows its payment method. Only the part
     * of a record that lands in accounts included in the Unallocated check moves the tracker, so what the tracker gains
     * is what those accounts gain and Unallocated does not jump.
     */
    fun movement(record: TrackedRecord): TrackerAmounts =
        when (record.kind) {
            TxnKind.ADJUSTMENT -> {
                TrackerAmounts()
            }

            TxnKind.TRANSFER -> {
                record.legs.fold(TrackerAmounts()) { total, leg -> total + byAccountType(leg) }
            }

            TxnKind.EXPENSE,
            TxnKind.INCOME,
            TxnKind.ASSET_INCOME,
            TxnKind.INVESTMENT,
            TxnKind.ASSET_BUY,
            TxnKind.ASSET_SELL,
            TxnKind.DEBT_LEND,
            TxnKind.DEBT_BORROW,
            TxnKind.DEBT_REPAY_IN,
            TxnKind.DEBT_REPAY_OUT,
            -> {
                byPaymentType(
                    record.paymentType,
                    record.legs.filter { it.reconciled }.fold(0L) { total, leg -> Math.addExact(total, leg.baseMinor) },
                )
            }
        }

    /** A withdrawal moves Bank to Cash and a deposit moves Cash to Bank. Neither is a ledger record. */
    fun move(
        amountMinor: Long,
        fromBank: Boolean,
    ): TrackerAmounts {
        require(amountMinor > 0L) { "Enter a positive amount" }
        val toCash = if (fromBank) amountMinor else -amountMinor
        return TrackerAmounts(cashMinor = toCash, bankMinor = -toCash)
    }

    /** Card owed cannot go below zero, so what is applied can be smaller than what was asked. */
    fun apply(
        balances: TrackerAmounts,
        change: TrackerAmounts,
    ): TrackerApplication {
        val wanted = balances + change
        val result = wanted.copy(creditOwedMinor = wanted.creditOwedMinor.coerceAtLeast(0L))
        return TrackerApplication(result, result + -balances)
    }

    /**
     * What an edited record must apply after [takenBack] was returned to the tracker. Null means the record was
     * never tracked and stays that way. An edit that changes no money puts back exactly what was taken.
     */
    fun effectAfterEdit(
        before: TrackedRecord,
        takenBack: TrackerAmounts?,
        after: TrackedRecord,
    ): TrackerAmounts? =
        takenBack?.let {
            if (before.sameMoneyAs(after)) -it else movement(after)
        }

    /** A transfer from money held as Cash or Bank into a credit card pays that card. */
    fun isCardPayment(
        from: AccountType?,
        to: AccountType?,
    ): Boolean = to == AccountType.CREDIT_CARD && from in MONEY_ACCOUNTS

    val MONEY_ACCOUNTS = setOf(AccountType.CASH, AccountType.BANK, AccountType.EWALLET, AccountType.SAVINGS)

    private fun byAccountType(leg: TrackedLeg): TrackerAmounts =
        if (!leg.reconciled) {
            TrackerAmounts()
        } else {
            byType(leg)
        }

    private fun byType(leg: TrackedLeg): TrackerAmounts =
        when (leg.accountType) {
            AccountType.CASH -> TrackerAmounts(cashMinor = leg.baseMinor)
            AccountType.BANK, AccountType.EWALLET, AccountType.SAVINGS -> TrackerAmounts(bankMinor = leg.baseMinor)
            AccountType.CREDIT_CARD -> TrackerAmounts(creditOwedMinor = Math.negateExact(leg.baseMinor))
            AccountType.INVESTMENT, AccountType.OTHER, null -> TrackerAmounts()
        }

    private fun byPaymentType(
        paymentType: PaymentType,
        signedMinor: Long,
    ): TrackerAmounts =
        when (paymentType) {
            PaymentType.CASH -> {
                TrackerAmounts(cashMinor = signedMinor)
            }

            PaymentType.DEBIT, PaymentType.BANK_TRANSFER, PaymentType.INSTAPAY, PaymentType.MOBILE -> {
                TrackerAmounts(
                    bankMinor = signedMinor,
                )
            }

            PaymentType.CREDIT -> {
                TrackerAmounts(creditOwedMinor = Math.negateExact(signedMinor))
            }

            PaymentType.OTHER -> {
                TrackerAmounts()
            }
        }
}
