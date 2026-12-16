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
        assertEquals(TrackerAmounts(cashMinor = -8_000), movement(TxnKind.EXPENSE, PaymentType.CASH, spent))
        assertEquals(TrackerAmounts(bankMinor = -8_000), movement(TxnKind.EXPENSE, PaymentType.DEBIT, spent))
        assertEquals(TrackerAmounts(creditOwedMinor = 8_000), movement(TxnKind.EXPENSE, PaymentType.CREDIT, spent))
        assertEquals(TrackerAmounts(), movement(TxnKind.EXPENSE, PaymentType.OTHER, spent))
    }

    @Test
    fun `income and split income move the whole amount by the receipt method`() {
        assertEquals(TrackerAmounts(cashMinor = 900), movement(TxnKind.INCOME, PaymentType.CASH, leg(900)))
        assertEquals(
            TrackerAmounts(cashMinor = 10_000),
            movement(
                TxnKind.INCOME,
                PaymentType.CASH,
                leg(4_000, AccountType.CASH, "cash"),
                leg(6_000, AccountType.BANK, "bank"),
            ),
        )
        assertEquals(TrackerAmounts(bankMinor = 50), movement(TxnKind.ASSET_INCOME, PaymentType.BANK_TRANSFER, leg(50)))
    }

    @Test
    fun `a transfer moves the tracker by the two account types`() {
        assertEquals(
            TrackerAmounts(cashMinor = -500, bankMinor = 500),
            movement(TxnKind.TRANSFER, PaymentType.BANK_TRANSFER, leg(-500, AccountType.CASH, "c"), leg(500, AccountType.BANK, "b")),
        )
        assertEquals(
            TrackerAmounts(bankMinor = -500, creditOwedMinor = -500),
            movement(TxnKind.TRANSFER, PaymentType.CASH, leg(-500, AccountType.SAVINGS, "s"), leg(500, AccountType.CREDIT_CARD, "k")),
        )
        assertEquals(
            TrackerAmounts(),
            movement(TxnKind.TRANSFER, PaymentType.CASH, leg(-500, AccountType.BANK, "b"), leg(500, AccountType.EWALLET, "w")),
        )
        assertEquals(
            TrackerAmounts(bankMinor = -500),
            movement(TxnKind.TRANSFER, PaymentType.CASH, leg(-500, AccountType.BANK, "b"), leg(500, AccountType.INVESTMENT, "i")),
        )
    }

    @Test
    fun `investment and asset trades move cash or bank by the payment method`() {
        assertEquals(TrackerAmounts(bankMinor = -700), movement(TxnKind.INVESTMENT, PaymentType.BANK_TRANSFER, leg(-700)))
        assertEquals(TrackerAmounts(cashMinor = -700), movement(TxnKind.ASSET_BUY, PaymentType.CASH, leg(-700)))
        assertEquals(TrackerAmounts(creditOwedMinor = 700), movement(TxnKind.ASSET_BUY, PaymentType.CREDIT, leg(-700)))
        assertEquals(TrackerAmounts(cashMinor = 900), movement(TxnKind.ASSET_SELL, PaymentType.CASH, leg(900)))
    }

    @Test
    fun `debt lending and repayment follow the payment method`() {
        assertEquals(TrackerAmounts(cashMinor = -250), movement(TxnKind.DEBT_LEND, PaymentType.CASH, leg(-250)))
        assertEquals(TrackerAmounts(bankMinor = 300), movement(TxnKind.DEBT_BORROW, PaymentType.BANK_TRANSFER, leg(300)))
        assertEquals(TrackerAmounts(cashMinor = 80), movement(TxnKind.DEBT_REPAY_IN, PaymentType.CASH, leg(80)))
        assertEquals(TrackerAmounts(bankMinor = -90), movement(TxnKind.DEBT_REPAY_OUT, PaymentType.DEBIT, leg(-90)))
    }

    @Test
    fun `an adjustment moves nothing`() {
        assertEquals(TrackerAmounts(), movement(TxnKind.ADJUSTMENT, PaymentType.CASH, leg(-100, AccountType.CASH)))
    }

    @Test
    fun `changing an expense to an investment returns no money`() {
        val before = record(TxnKind.EXPENSE, PaymentType.CASH, leg(-1_000))
        val after = record(TxnKind.INVESTMENT, PaymentType.CASH, leg(-1_000))
        val takenBack = -TrackerRules.movement(before)

        val applied = TrackerRules.effectAfterEdit(before, takenBack, after)

        assertEquals(TrackerAmounts(), takenBack + requireNotNull(applied))
    }

    @Test
    fun `an edit that changes money applies the new record`() {
        val before = record(TxnKind.EXPENSE, PaymentType.CASH, leg(-1_000))
        val after = record(TxnKind.EXPENSE, PaymentType.DEBIT, leg(-1_500))

        assertEquals(
            TrackerAmounts(bankMinor = -1_500),
            TrackerRules.effectAfterEdit(before, TrackerAmounts(cashMinor = 1_000), after),
        )
    }

    @Test
    fun `an unchanged edit puts back exactly what was taken, whatever today's rules say`() {
        val legs = arrayOf(leg(-500, AccountType.CASH, "c"), leg(500, AccountType.BANK, "b"))
        val before = record(TxnKind.TRANSFER, PaymentType.CASH, *legs)
        val retyped = record(TxnKind.TRANSFER, PaymentType.CASH, *legs.map { it.copy(accountType = AccountType.OTHER) }.toTypedArray())
        val takenBack = TrackerAmounts(cashMinor = 500, bankMinor = -500)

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
        val result = TrackerRules.apply(TrackerAmounts(100, 200, 30), TrackerAmounts(bankMinor = -50, creditOwedMinor = -50))

        assertEquals(TrackerAmounts(100, 150, 0), result.balances)
        assertEquals(TrackerAmounts(bankMinor = -50, creditOwedMinor = -30), result.applied)
    }

    @Test
    fun `taking back and applying again restores the same balances even after clamping`() {
        val start = TrackerAmounts(creditOwedMinor = 0)
        // The stored effect says 100 was added, but the user has since set card owed to zero.
        val stored = TrackerAmounts(creditOwedMinor = 100)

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
        assertEquals(TrackerAmounts(cashMinor = 500, bankMinor = -500), TrackerRules.move(500, fromBank = true))
        assertEquals(TrackerAmounts(cashMinor = -500, bankMinor = 500), TrackerRules.move(500, fromBank = false))
    }

    @Test
    fun `only the part that lands in included accounts moves the tracker`() {
        val split =
            movement(
                TxnKind.INCOME,
                PaymentType.CASH,
                leg(4_000, AccountType.BANK, "bank"),
                leg(10_000, AccountType.INVESTMENT, "invest", reconciled = false),
            )
        assertEquals(TrackerAmounts(cashMinor = 4_000), split)
        assertEquals(
            TrackerAmounts(),
            movement(TxnKind.INVESTMENT, PaymentType.CASH, leg(-7_000, AccountType.INVESTMENT, "invest", reconciled = false)),
        )
        assertEquals(
            TrackerAmounts(),
            movement(TxnKind.DEBT_LEND, PaymentType.CASH, leg(-250, AccountType.BANK, "off", reconciled = false)),
        )
        assertEquals(
            TrackerAmounts(),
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
}
