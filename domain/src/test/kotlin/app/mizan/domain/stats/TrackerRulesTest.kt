// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.stats

import app.mizan.domain.ledger.AccountType
import app.mizan.domain.ledger.PaymentType
import app.mizan.domain.ledger.TxnKind
import app.mizan.domain.ledger.reconciledByDefault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackerRulesTest {
    private fun leg(
        amount: Long,
        type: AccountType? = AccountType.BANK,
        account: String = "a",
        currency: String = "EGP",
        base: Long = amount,
        reconciled: Boolean = true,
    ) = TrackedLeg(account, currency, amount, base, type, reconciled)

    private fun egp(
        cash: Long = 0,
        bank: Long = 0,
        credit: Long = 0,
    ) = TrackerAmounts.of(mapOf("EGP" to CurrencyAmounts(cash, bank)), credit)

    private fun record(
        kind: TxnKind,
        method: PaymentType,
        vararg legs: TrackedLeg,
    ) = TrackedRecord(kind, method, legs.toList())

    private fun movement(
        kind: TxnKind,
        method: PaymentType,
        vararg legs: TrackedLeg,
    ) = TrackerRules.movement(record(kind, method, *legs))

    @Test
    fun `an expense follows its payment method, not the account type`() {
        val spent = leg(-8_000, AccountType.INVESTMENT)
        assertEquals(egp(cash = -8_000), movement(TxnKind.EXPENSE, PaymentType.CASH, spent))
        assertEquals(egp(bank = -8_000), movement(TxnKind.EXPENSE, PaymentType.DEBIT, spent))
        assertEquals(egp(credit = 8_000), movement(TxnKind.EXPENSE, PaymentType.CREDIT, spent))
        assertEquals(TrackerAmounts.ZERO, movement(TxnKind.EXPENSE, PaymentType.OTHER, spent))
    }

    @Test
    fun `income and split income move the whole amount by the receipt method`() {
        assertEquals(egp(cash = 900), movement(TxnKind.INCOME, PaymentType.CASH, leg(900)))
        assertEquals(
            egp(cash = 10_000),
            movement(
                TxnKind.INCOME,
                PaymentType.CASH,
                leg(4_000, AccountType.CASH, "cash"),
                leg(6_000, AccountType.BANK, "bank"),
            ),
        )
        assertEquals(egp(bank = 50), movement(TxnKind.ASSET_INCOME, PaymentType.BANK_TRANSFER, leg(50)))
    }

    @Test
    fun `a transfer moves the tracker by the two account types`() {
        assertEquals(
            egp(cash = -500, bank = 500),
            movement(TxnKind.TRANSFER, PaymentType.BANK_TRANSFER, leg(-500, AccountType.CASH, "c"), leg(500, AccountType.BANK, "b")),
        )
        assertEquals(
            egp(bank = -500, credit = -500),
            movement(TxnKind.TRANSFER, PaymentType.CASH, leg(-500, AccountType.SAVINGS, "s"), leg(500, AccountType.CREDIT_CARD, "k")),
        )
        assertEquals(
            TrackerAmounts.ZERO,
            movement(TxnKind.TRANSFER, PaymentType.CASH, leg(-500, AccountType.BANK, "b"), leg(500, AccountType.EWALLET, "w")),
        )
        assertEquals(
            egp(bank = -500),
            movement(TxnKind.TRANSFER, PaymentType.CASH, leg(-500, AccountType.BANK, "b"), leg(500, AccountType.INVESTMENT, "i")),
        )
    }

    @Test
    fun `investment and asset trades move cash or bank by the payment method`() {
        assertEquals(egp(bank = -700), movement(TxnKind.INVESTMENT, PaymentType.BANK_TRANSFER, leg(-700)))
        assertEquals(egp(cash = -700), movement(TxnKind.ASSET_BUY, PaymentType.CASH, leg(-700)))
        assertEquals(egp(credit = 700), movement(TxnKind.ASSET_BUY, PaymentType.CREDIT, leg(-700)))
        assertEquals(egp(cash = 900), movement(TxnKind.ASSET_SELL, PaymentType.CASH, leg(900)))
    }

    @Test
    fun `debt lending and repayment follow the payment method`() {
        assertEquals(egp(cash = -250), movement(TxnKind.DEBT_LEND, PaymentType.CASH, leg(-250)))
        assertEquals(egp(bank = 300), movement(TxnKind.DEBT_BORROW, PaymentType.BANK_TRANSFER, leg(300)))
        assertEquals(egp(cash = 80), movement(TxnKind.DEBT_REPAY_IN, PaymentType.CASH, leg(80)))
        assertEquals(egp(bank = -90), movement(TxnKind.DEBT_REPAY_OUT, PaymentType.DEBIT, leg(-90)))
    }

    @Test
    fun `an adjustment moves nothing`() {
        assertEquals(TrackerAmounts.ZERO, movement(TxnKind.ADJUSTMENT, PaymentType.CASH, leg(-100, AccountType.CASH)))
    }

    @Test
    fun `changing an expense to an investment returns no money`() {
        val before = record(TxnKind.EXPENSE, PaymentType.CASH, leg(-1_000))
        val after = record(TxnKind.INVESTMENT, PaymentType.CASH, leg(-1_000))
        val takenBack = -TrackerRules.movement(before)

        val applied = TrackerRules.effectAfterEdit(before, takenBack, after)

        assertEquals(TrackerAmounts.ZERO, takenBack + requireNotNull(applied))
    }

    @Test
    fun `an edit that changes money applies the new record`() {
        val before = record(TxnKind.EXPENSE, PaymentType.CASH, leg(-1_000))
        val after = record(TxnKind.EXPENSE, PaymentType.DEBIT, leg(-1_500))

        assertEquals(
            egp(bank = -1_500),
            TrackerRules.effectAfterEdit(before, egp(cash = 1_000), after),
        )
    }

    @Test
    fun `an unchanged edit puts back exactly what was taken, whatever today's rules say`() {
        val legs = arrayOf(leg(-500, AccountType.CASH, "c"), leg(500, AccountType.BANK, "b"))
        val before = record(TxnKind.TRANSFER, PaymentType.CASH, *legs)
        val retyped = record(TxnKind.TRANSFER, PaymentType.CASH, *legs.map { it.copy(accountType = AccountType.OTHER) }.toTypedArray())
        val takenBack = egp(cash = 500, bank = -500)

        assertEquals(-takenBack, TrackerRules.effectAfterEdit(before, takenBack, retyped))
    }

    @Test
    fun `an untracked record stays untracked when edited`() {
        val before = record(TxnKind.EXPENSE, PaymentType.CASH, leg(-1_000))
        val after = record(TxnKind.EXPENSE, PaymentType.CASH, leg(-9_000))

        assertNull(TrackerRules.effectAfterEdit(before, null, after))
    }

    @Test
    fun `a changed account, currency, amount or method is a money change`() {
        val base = record(TxnKind.EXPENSE, PaymentType.CASH, leg(-10))
        assertTrue(base.sameMoneyAs(base.copy()))
        assertFalse(base.sameMoneyAs(record(TxnKind.EXPENSE, PaymentType.CASH, leg(-10, account = "other"))))
        assertFalse(base.sameMoneyAs(record(TxnKind.EXPENSE, PaymentType.CASH, leg(-10, currency = "USD"))))
        assertFalse(base.sameMoneyAs(record(TxnKind.EXPENSE, PaymentType.CASH, leg(-10, base = -11))))
        assertFalse(base.sameMoneyAs(record(TxnKind.EXPENSE, PaymentType.DEBIT, leg(-10))))
    }

    @Test
    fun `card owed stops at zero and only the part that happened is reported`() {
        val result = TrackerRules.apply(egp(100, 200, 30), egp(bank = -50, credit = -50))

        assertEquals(egp(100, 150, 0), result.balances)
        assertEquals(egp(bank = -50, credit = -30), result.applied)
    }

    @Test
    fun `taking back and applying again restores the same balances even after clamping`() {
        val start = egp(credit = 0)
        // The stored effect says 100 was added, but the user has since set card owed to zero.
        val stored = egp(credit = 100)

        val deleted = TrackerRules.apply(start, -stored)
        val restored = TrackerRules.apply(deleted.balances, -deleted.applied)

        assertEquals(start, restored.balances)
    }

    @Test
    fun `only Cash or Bank money moved into a card pays it`() {
        assertTrue(TrackerRules.isCardPayment(AccountType.CASH, AccountType.CREDIT_CARD))
        assertTrue(TrackerRules.isCardPayment(AccountType.EWALLET, AccountType.CREDIT_CARD))
        assertFalse(TrackerRules.isCardPayment(AccountType.CREDIT_CARD, AccountType.CREDIT_CARD))
        assertFalse(TrackerRules.isCardPayment(AccountType.INVESTMENT, AccountType.CREDIT_CARD))
        assertFalse(TrackerRules.isCardPayment(AccountType.BANK, AccountType.CASH))
        assertFalse(TrackerRules.isCardPayment(null, AccountType.CREDIT_CARD))
    }

    @Test
    fun `new accounts reconcile for the types the migration opted in`() {
        val included = AccountType.entries.filter { reconciledByDefault(it.name) }

        assertEquals(
            listOf(AccountType.CASH, AccountType.BANK, AccountType.EWALLET, AccountType.SAVINGS, AccountType.CREDIT_CARD),
            included,
        )
    }

    @Test
    fun `a withdrawal and a deposit move money between cash and bank`() {
        assertEquals(egp(cash = 500, bank = -500), TrackerRules.move("EGP", 500, fromBank = true))
        assertEquals(egp(cash = -500, bank = 500), TrackerRules.move("EGP", 500, fromBank = false))
    }

    @Test
    fun `income moves the full amount even when a split line lands in an excluded account`() {
        val split =
            movement(
                TxnKind.INCOME,
                PaymentType.CASH,
                leg(4_000, AccountType.BANK, "bank"),
                leg(10_000, AccountType.INVESTMENT, "invest", reconciled = false),
            )
        assertEquals(egp(cash = 14_000), split)
    }

    @Test
    fun `a dollar split income moves Bank USD by the full amount, not only the included lines`() {
        val usd =
            movement(
                TxnKind.INCOME,
                PaymentType.BANK_TRANSFER,
                leg(2_600, AccountType.BANK, "essential", "USD", 130_000),
                leg(10_500, AccountType.BANK, "fun", "USD", 525_000),
                leg(13_150, AccountType.INVESTMENT, "invest", "USD", 657_500, reconciled = false),
            )
        assertEquals(26_250L, usd.bank("USD"))
        assertEquals(0L, usd.bank("EGP"))
    }

    private fun usd(
        cash: Long = 0,
        bank: Long = 0,
    ) = TrackerAmounts.of(mapOf("USD" to CurrencyAmounts(cash, bank)))

    @Test
    fun `income stored with only a share is completed to its full amount`() {
        assertEquals(usd(bank = 13_150), TrackerRules.incomeCompletion(usd(bank = 13_100), usd(bank = 26_250)))
        assertEquals(usd(bank = 26_250), TrackerRules.incomeCompletion(TrackerAmounts.ZERO, usd(bank = 26_250)))
    }

    @Test
    fun `income that is complete, or stored in another currency, is left alone`() {
        assertNull(TrackerRules.incomeCompletion(usd(bank = 26_250), usd(bank = 26_250)))
        // Written before per-currency tracking: the effect is EGP for a dollar record.
        assertNull(TrackerRules.incomeCompletion(egp(bank = 1_312_500), usd(bank = 26_250)))
        assertNull(TrackerRules.incomeCompletion(usd(bank = 30_000), usd(bank = 26_250)))
        assertNull(TrackerRules.incomeCompletion(usd(bank = -5), usd(bank = 26_250)))
    }

    @Test
    fun `other records still move only the part that lands in included accounts`() {
        assertEquals(
            TrackerAmounts.ZERO,
            movement(TxnKind.INVESTMENT, PaymentType.CASH, leg(-7_000, AccountType.INVESTMENT, "invest", reconciled = false)),
        )
        assertEquals(
            TrackerAmounts.ZERO,
            movement(TxnKind.DEBT_LEND, PaymentType.CASH, leg(-250, AccountType.BANK, "off", reconciled = false)),
        )
        assertEquals(
            TrackerAmounts.ZERO,
            movement(
                TxnKind.TRANSFER,
                PaymentType.CASH,
                leg(-500, AccountType.CASH, "c", reconciled = false),
                leg(500, AccountType.BANK, "b", reconciled = false),
            ),
        )
    }

    @Test
    fun `switching an account's inclusion later does not change what an unchanged edit puts back`() {
        val written = record(TxnKind.INCOME, PaymentType.CASH, leg(900, AccountType.BANK, "bank"))
        val toggled = record(TxnKind.INCOME, PaymentType.CASH, leg(900, AccountType.BANK, "bank", reconciled = false))
        assertTrue(written.sameMoneyAs(toggled))
    }

    @Test
    fun `cash and bank move in the record's own currency and are never added across currencies`() {
        val dollars = movement(TxnKind.EXPENSE, PaymentType.CASH, leg(-1_000, AccountType.CASH, currency = "USD", base = -50_000))
        assertEquals(TrackerAmounts.cash("USD", -1_000), dollars)
        assertEquals(0L, dollars.cash("EGP"))

        val both =
            TrackerAmounts.cash("EGP", -200) +
                TrackerAmounts.cash("USD", -1_000) +
                TrackerAmounts.bank("USD", 300)
        assertEquals(-200L, both.cash("EGP"))
        assertEquals(-1_000L, both.cash("USD"))
        assertEquals(300L, both.bank("USD"))
        assertEquals(2, both.currencies.size)
    }

    @Test
    fun `an exchange inside cash moves each currency by its own amount`() {
        val exchange =
            movement(
                TxnKind.TRANSFER,
                PaymentType.BANK_TRANSFER,
                leg(-50_000, AccountType.CASH, "c", currency = "EGP"),
                leg(1_000, AccountType.CASH, "c", currency = "USD", base = 50_000),
            )
        assertEquals(-50_000L, exchange.cash("EGP"))
        assertEquals(1_000L, exchange.cash("USD"))
    }

    @Test
    fun `a card purchase in another currency adds to card owed in EGP at the rate stored on the record`() {
        val purchase =
            movement(TxnKind.EXPENSE, PaymentType.CREDIT, leg(-1_000, AccountType.CREDIT_CARD, "k", currency = "USD", base = -50_000))
        assertEquals(TrackerAmounts.credit(50_000), purchase)

        val payment =
            movement(
                TxnKind.TRANSFER,
                PaymentType.BANK_TRANSFER,
                leg(-1_000, AccountType.BANK, "b", currency = "USD", base = -51_000),
                leg(1_000, AccountType.CREDIT_CARD, "k", currency = "USD", base = 51_000),
            )
        assertEquals(-1_000L, payment.bank("USD"))
        assertEquals(-51_000L, payment.creditOwedMinor)
    }

    @Test
    fun `moving money between cash and bank works in one currency`() {
        val moved = TrackerRules.move("USD", 700, fromBank = true)
        assertEquals(700L, moved.cash("USD"))
        assertEquals(-700L, moved.bank("USD"))
        assertEquals(0L, moved.cash("EGP"))
    }

    @Test
    fun `equal amounts are equal even after currencies cancel out`() {
        assertEquals(TrackerAmounts.ZERO, TrackerAmounts.cash("USD", 5) + TrackerAmounts.cash("USD", -5))
    }
}
