// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.stats

import app.mizan.domain.ledger.AccountType
import app.mizan.domain.ledger.PaymentType
import app.mizan.domain.ledger.TxnKind

/** Cash and Bank held in one currency, in that currency's minor units. */
data class CurrencyAmounts(
    val cashMinor: Long = 0L,
    val bankMinor: Long = 0L,
) {
    val isZero get() = cashMinor == 0L && bankMinor == 0L

    operator fun plus(other: CurrencyAmounts) =
        CurrencyAmounts(Math.addExact(cashMinor, other.cashMinor), Math.addExact(bankMinor, other.bankMinor))

    operator fun unaryMinus() = CurrencyAmounts(Math.negateExact(cashMinor), Math.negateExact(bankMinor))
}

/**
 * A change to, or the value of, the Cash, Bank and Card owed tracker. Cash and Bank are kept per currency, each in its
 * own minor units and never converted between currencies; Card owed is one EGP figure. Zero currencies are not kept,
 * so equal amounts are always equal.
 */
class TrackerAmounts private constructor(
    val currencies: Map<String, CurrencyAmounts>,
    val creditOwedMinor: Long,
) {
    val isZero get() = currencies.isEmpty() && creditOwedMinor == 0L

    fun cash(currency: String) = currencies[currency]?.cashMinor ?: 0L

    fun bank(currency: String) = currencies[currency]?.bankMinor ?: 0L

    fun withCurrency(
        currency: String,
        amounts: CurrencyAmounts,
    ) = of(currencies + (currency to amounts), creditOwedMinor)

    fun withCreditOwed(minor: Long) = of(currencies, minor)

    operator fun plus(other: TrackerAmounts): TrackerAmounts {
        val merged = currencies.toMutableMap()
        other.currencies.forEach { (code, amounts) -> merged[code] = (merged[code] ?: CurrencyAmounts()) + amounts }
        return of(merged, Math.addExact(creditOwedMinor, other.creditOwedMinor))
    }

    operator fun unaryMinus() = of(currencies.mapValues { -it.value }, Math.negateExact(creditOwedMinor))

    override fun equals(other: Any?) = other is TrackerAmounts && currencies == other.currencies && creditOwedMinor == other.creditOwedMinor

    override fun hashCode() = 31 * currencies.hashCode() + creditOwedMinor.hashCode()

    override fun toString() = "TrackerAmounts($currencies, creditOwedMinor=$creditOwedMinor)"

    companion object {
        val ZERO = TrackerAmounts(emptyMap(), 0L)

        fun of(
            currencies: Map<String, CurrencyAmounts> = emptyMap(),
            creditOwedMinor: Long = 0L,
        ) = TrackerAmounts(currencies.filterValues { !it.isZero }, creditOwedMinor)

        fun cash(
            currency: String,
            minor: Long,
        ) = of(mapOf(currency to CurrencyAmounts(cashMinor = minor)))

        fun bank(
            currency: String,
            minor: Long,
        ) = of(mapOf(currency to CurrencyAmounts(bankMinor = minor)))

        fun credit(minor: Long) = of(creditOwedMinor = minor)
    }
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
     * Transfers move money between the two accounts' types; every other record follows its payment method. Income moves
     * the tracker by its full amount where the money physically arrived (a split only decides which accounts get each
     * share). Every other record moves only the part that lands in accounts included in the Unallocated check, so what the
     * tracker gains is what those accounts gain and Unallocated does not jump. Cash and Bank move in the leg's own currency; Card owed
     * moves in EGP at the rate stored on the record.
     */
    fun movement(record: TrackedRecord): TrackerAmounts =
        when (record.kind) {
            TxnKind.ADJUSTMENT -> {
                TrackerAmounts.ZERO
            }

            TxnKind.TRANSFER -> {
                record.legs.fold(TrackerAmounts.ZERO) { total, leg -> total + byAccountType(leg) }
            }

            TxnKind.INCOME -> {
                record.legs.fold(TrackerAmounts.ZERO) { total, leg -> total + byPaymentType(record.paymentType, leg) }
            }

            TxnKind.EXPENSE,
            TxnKind.ASSET_INCOME,
            TxnKind.INVESTMENT,
            TxnKind.ASSET_BUY,
            TxnKind.ASSET_SELL,
            TxnKind.DEBT_LEND,
            TxnKind.DEBT_BORROW,
            TxnKind.DEBT_REPAY_IN,
            TxnKind.DEBT_REPAY_OUT,
            -> {
                record.legs.filter { it.reconciled }.fold(TrackerAmounts.ZERO) { total, leg ->
                    total +
                        byPaymentType(record.paymentType, leg)
                }
            }
        }

    /** A withdrawal moves Bank to Cash and a deposit moves Cash to Bank, in one currency. Neither is a ledger record. */
    fun move(
        currency: String,
        amountMinor: Long,
        fromBank: Boolean,
    ): TrackerAmounts {
        require(amountMinor > 0L) { "Enter a positive amount" }
        val toCash = if (fromBank) amountMinor else -amountMinor
        return TrackerAmounts.of(mapOf(currency to CurrencyAmounts(cashMinor = toCash, bankMinor = -toCash)))
    }

    /** Card owed cannot go below zero, so what is applied can be smaller than what was asked. */
    fun apply(
        balances: TrackerAmounts,
        change: TrackerAmounts,
    ): TrackerApplication {
        val wanted = balances + change
        val result = wanted.withCreditOwed(wanted.creditOwedMinor.coerceAtLeast(0L))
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

    /**
     * What a live income record still has to add when it was stored with only the part that landed in included accounts
     * (before income moved the tracker by its full amount). Null leaves the record alone: it is already complete, or what
     * it stored is not a smaller share of the full amount in the same currencies (for example an old EGP effect for a
     * dollar record), so it cannot be completed safely.
     */
    fun incomeCompletion(
        stored: TrackerAmounts,
        full: TrackerAmounts,
    ): TrackerAmounts? {
        if (stored == full || stored.creditOwedMinor != full.creditOwedMinor) return null
        if (!full.currencies.keys.containsAll(stored.currencies.keys)) return null
        val partial =
            full.currencies.all { (code, wanted) ->
                val had = stored.currencies[code] ?: CurrencyAmounts()
                had.cashMinor in 0..maxOf(wanted.cashMinor, 0L) && had.bankMinor in 0..maxOf(wanted.bankMinor, 0L)
            }
        return if (partial) full + -stored else null
    }

    /** A transfer from money held as Cash or Bank into a credit card pays that card. */
    fun isCardPayment(
        from: AccountType?,
        to: AccountType?,
    ): Boolean = to == AccountType.CREDIT_CARD && from in MONEY_ACCOUNTS

    val MONEY_ACCOUNTS = setOf(AccountType.CASH, AccountType.BANK, AccountType.EWALLET, AccountType.SAVINGS)

    private fun byAccountType(leg: TrackedLeg): TrackerAmounts =
        if (!leg.reconciled) {
            TrackerAmounts.ZERO
        } else {
            byType(leg)
        }

    private fun byType(leg: TrackedLeg): TrackerAmounts =
        when (leg.accountType) {
            AccountType.CASH -> TrackerAmounts.cash(leg.currency, leg.amountMinor)
            AccountType.BANK, AccountType.EWALLET, AccountType.SAVINGS -> TrackerAmounts.bank(leg.currency, leg.amountMinor)
            AccountType.CREDIT_CARD -> TrackerAmounts.credit(Math.negateExact(leg.baseMinor))
            AccountType.INVESTMENT, AccountType.OTHER, null -> TrackerAmounts.ZERO
        }

    private fun byPaymentType(
        paymentType: PaymentType,
        leg: TrackedLeg,
    ): TrackerAmounts =
        when (paymentType) {
            PaymentType.CASH -> {
                TrackerAmounts.cash(leg.currency, leg.amountMinor)
            }

            PaymentType.DEBIT, PaymentType.BANK_TRANSFER, PaymentType.INSTAPAY, PaymentType.MOBILE -> {
                TrackerAmounts.bank(
                    leg.currency,
                    leg.amountMinor,
                )
            }

            PaymentType.CREDIT -> {
                TrackerAmounts.credit(Math.negateExact(leg.baseMinor))
            }

            PaymentType.OTHER -> {
                TrackerAmounts.ZERO
            }
        }
}
