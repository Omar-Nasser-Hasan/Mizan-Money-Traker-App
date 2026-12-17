// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.stats

import app.mizan.domain.ledger.AccountType
import app.mizan.domain.ledger.AssetCashRequest
import app.mizan.domain.ledger.DebtRequest
import app.mizan.domain.ledger.ExpenseRequest
import app.mizan.domain.ledger.IncomeAllocation
import app.mizan.domain.ledger.IncomeRequest
import app.mizan.domain.ledger.InvestmentRequest
import app.mizan.domain.ledger.LedgerPosting
import app.mizan.domain.ledger.LedgerService
import app.mizan.domain.ledger.PaymentType
import app.mizan.domain.ledger.SplitIncomeRequest
import app.mizan.domain.ledger.TransferRequest
import app.mizan.domain.ledger.TxnKind
import app.mizan.domain.ledger.reconciledByDefault
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/**
 * Unallocated is the ledger of the included accounts minus (Cash + Bank - Card owed). A record must therefore move the
 * tracker by exactly what it moves in the included accounts, or Unallocated jumps by the difference.
 */
class TrackerInvariantTest {
    private val types =
        mapOf(
            "cash" to AccountType.CASH,
            "bank" to AccountType.BANK,
            "card" to AccountType.CREDIT_CARD,
            "invest" to AccountType.INVESTMENT,
        )
    private val reconciled = types.filterValues { reconciledByDefault(it.name) }.keys
    private val at = Instant.parse("2026-12-10T10:00:00Z")
    private val day = LocalDate.parse("2026-12-10")
    private val one = BigDecimal.ONE
    private val service = LedgerService()

    private companion object {
        const val OWED = 1_000_000L
    }

    private val rates = mapOf("EGP" to CurrencyRate(BigDecimal.ONE, 2), "USD" to CurrencyRate(BigDecimal("50"), 2))

    /** Unallocated after the record, starting from a ledger and tracker that match. */
    private fun unallocated(
        posting: LedgerPosting,
        today: Map<String, CurrencyRate> = rates,
    ): Long {
        val legs =
            posting.entries.map {
                TrackedLeg(
                    it.accountId,
                    it.currency,
                    it.amountMinor,
                    it.baseMinor,
                    types.getValue(it.accountId),
                    it.accountId in reconciled,
                )
            }
        val moved = TrackerRules.movement(TrackedRecord(posting.transaction.kind, posting.transaction.paymentType, legs))
        val ledger =
            posting.entries
                .filter { it.accountId in reconciled }
                .groupBy { it.currency }
                .mapValues { (_, entries) -> entries.sumOf { it.amountMinor } }
        // The card already owes 10,000.00 in both, so paying it never takes Card owed below zero.
        val withCardDebt = ledger + ("EGP" to ((ledger["EGP"] ?: 0L) - OWED))
        return PaymentSourceBalancesCalculator.reconcile(withCardDebt, moved + TrackerAmounts.credit(OWED), today).unallocatedMinor
    }

    private fun assertNoJump(
        posting: LedgerPosting,
        today: Map<String, CurrencyRate> = rates,
    ) = assertEquals(0L, unallocated(posting, today))

    private fun expense(
        account: String,
        method: PaymentType,
    ) = service.postExpense(ExpenseRequest(account, "EGP", 5_000, 2, one, "food", at, day, paymentType = method))

    /** Income follows the receipt method for its full amount, so an excluded split line shows up as that share in Unallocated. */
    @Test fun `split income with a line into the investment account leaves exactly the excluded share unallocated`() {
        val split =
            service.postSplitIncome(
                SplitIncomeRequest(
                    listOf(IncomeAllocation("bank", 4_000), IncomeAllocation("invest", 10_000)),
                    "EGP",
                    2,
                    one,
                    at,
                    day,
                    paymentType = PaymentType.CASH,
                ),
            )
        assertEquals(-10_000L, unallocated(split))
    }

    @Test fun `split income into included accounts only`() {
        val split =
            service.postSplitIncome(
                SplitIncomeRequest(
                    listOf(IncomeAllocation("bank", 4_000), IncomeAllocation("cash", 6_000)),
                    "EGP",
                    2,
                    one,
                    at,
                    day,
                    paymentType = PaymentType.BANK_TRANSFER,
                ),
            )
        assertNoJump(split)
    }

    @Test fun `an investment record`() {
        assertNoJump(service.postInvestment(InvestmentRequest("invest", "EGP", 7_000, 2, one, at, day, paymentType = PaymentType.CASH)))
    }

    @Test fun `an asset buy paid from the investment account and from a bank account`() {
        listOf("invest", "bank").forEach { account ->
            val buy =
                service.postAssetCash(
                    AssetCashRequest(account, "EGP", 9_000, 2, one, TxnKind.ASSET_BUY, at, day, paymentType = PaymentType.CASH),
                )
            assertNoJump(buy)
        }
    }

    @Test fun `an asset sale into the investment account`() {
        val sale =
            service.postAssetCash(
                AssetCashRequest("invest", "EGP", 9_000, 2, one, TxnKind.ASSET_SELL, at, day, paymentType = PaymentType.CASH),
            )
        assertNoJump(sale)
    }

    @Test fun `a debt settled into an excluded account and into an included one`() {
        listOf("invest", "cash").forEach { account ->
            TxnKind.entries
                .filter { it.name.startsWith("DEBT_") }
                .forEach { kind ->
                    assertNoJump(
                        service.postDebt(DebtRequest(account, "EGP", 3_000, 2, one, kind, at, day, paymentType = PaymentType.CASH)),
                    )
                }
        }
    }

    @Test fun `expenses and income by payment method on included accounts`() {
        assertNoJump(expense("cash", PaymentType.CASH))
        assertNoJump(expense("bank", PaymentType.DEBIT))
        assertNoJump(expense("card", PaymentType.CREDIT))
        assertNoJump(service.postIncome(IncomeRequest("bank", "EGP", 8_000, 2, one, at, day, paymentType = PaymentType.BANK_TRANSFER)))
    }

    @Test fun `an expense paid with cash from the investment account`() {
        assertNoJump(expense("invest", PaymentType.CASH))
    }

    @Test fun `transfers between every pair of accounts`() {
        types.keys.forEach { from ->
            types.keys.filter { it != from }.forEach { to ->
                val move = service.postTransfer(TransferRequest(from, "EGP", 2_000, 2, one, to, "EGP", 2_000, 2, one, at, day))
                assertNoJump(move)
            }
        }
    }

    @Test fun `a transfer between currencies priced at the booking rate`() {
        val rate = BigDecimal("50")
        val exchange = service.postTransfer(TransferRequest("cash", "EGP", 100_000, 2, one, "bank", "USD", 2_000, 2, rate, at, day))
        assertNoJump(exchange)
    }

    @Test fun `a dollar record does not jump when today's rate differs from the booking rate`() {
        val usd =
            service.postExpense(
                ExpenseRequest("cash", "USD", 1_000, 2, BigDecimal("50"), "food", at, day, paymentType = PaymentType.CASH),
            )
        val moved = rates + ("USD" to CurrencyRate(BigDecimal("52"), 2))
        assertNoJump(usd, moved)
        assertNoJump(usd, rates)
    }

    @Test fun `a dollar income to the bank and a dollar debt do not jump when the rate moves`() {
        val moved = rates + ("USD" to CurrencyRate(BigDecimal("55.5"), 2))
        val income =
            service.postIncome(
                IncomeRequest("bank", "USD", 2_500, 2, BigDecimal("50"), at, day, paymentType = PaymentType.BANK_TRANSFER),
            )
        assertNoJump(income, moved)
        assertNoJump(
            service.postDebt(
                DebtRequest("cash", "USD", 700, 2, BigDecimal("50"), TxnKind.DEBT_LEND, at, day, paymentType = PaymentType.CASH),
            ),
            moved,
        )
    }

    @Test fun `a dollar record whose currency has no rate is left out instead of counted as zero`() {
        val usd =
            service.postExpense(
                ExpenseRequest("cash", "USD", 1_000, 2, BigDecimal("50"), "food", at, day, paymentType = PaymentType.CASH),
            )
        assertNoJump(usd, rates - "USD")
    }
}
