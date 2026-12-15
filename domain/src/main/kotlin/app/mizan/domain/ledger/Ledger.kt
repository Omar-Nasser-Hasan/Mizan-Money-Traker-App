// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:max-line-length")

package app.mizan.domain.ledger

import app.mizan.domain.money.MoneyMath
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

enum class AccountType { CASH, BANK, EWALLET, SAVINGS, CREDIT_CARD, INVESTMENT, OTHER }

/** Whether a new account of this type takes part in the Cash/Bank/Card reconciliation. */
fun reconciledByDefault(accountType: String): Boolean =
    AccountType.entries.any { it.name == accountType && it != AccountType.INVESTMENT && it != AccountType.OTHER }

enum class TxnKind {
    EXPENSE,
    INCOME,
    TRANSFER,
    DEBT_LEND,
    DEBT_REPAY_IN,
    DEBT_BORROW,
    DEBT_REPAY_OUT,
    ASSET_BUY,
    ASSET_SELL,
    ASSET_INCOME,
    INVESTMENT,
    ADJUSTMENT,
}

enum class TxnStatus { CLEARED, UNCLEARED, RECONCILED }

enum class PaymentType { CASH, DEBIT, CREDIT, BANK_TRANSFER, MOBILE, INSTAPAY, OTHER }

data class AccountBucket(
    val accountId: String,
    val currency: String,
    val openingMinor: Long,
)

data class Entry(
    val id: String,
    val txnId: String,
    val accountId: String,
    val currency: String,
    val amountMinor: Long,
    val rateToBase: BigDecimal,
    val baseMinor: Long,
)

data class LedgerTxn(
    val id: String,
    val kind: TxnKind,
    val bookedAt: Instant,
    val bookedDate: LocalDate,
    val categoryId: String? = null,
    val payeeId: String? = null,
    val note: String = "",
    val status: TxnStatus = TxnStatus.CLEARED,
    val paymentType: PaymentType = PaymentType.CASH,
)

data class LedgerPosting(
    val transaction: LedgerTxn,
    val entries: List<Entry>,
    val impliedRate: BigDecimal? = null,
    val feePosting: LedgerPosting? = null,
)

data class ExpenseRequest(
    val accountId: String,
    val currency: String,
    val amountMinor: Long,
    val currencyDecimals: Int,
    val rateToBase: BigDecimal,
    val categoryId: String,
    val bookedAt: Instant,
    val bookedDate: LocalDate,
    val payeeId: String? = null,
    val note: String = "",
    val status: TxnStatus = TxnStatus.CLEARED,
    val paymentType: PaymentType = PaymentType.CASH,
)

data class InvestmentRequest(
    val accountId: String,
    val currency: String,
    val amountMinor: Long,
    val currencyDecimals: Int,
    val rateToBase: BigDecimal,
    val bookedAt: Instant,
    val bookedDate: LocalDate,
    val payeeId: String? = null,
    val note: String = "",
    val status: TxnStatus = TxnStatus.CLEARED,
    val paymentType: PaymentType = PaymentType.CASH,
)

data class IncomeRequest(
    val accountId: String,
    val currency: String,
    val amountMinor: Long,
    val currencyDecimals: Int,
    val rateToBase: BigDecimal,
    val bookedAt: Instant,
    val bookedDate: LocalDate,
    val categoryId: String? = null,
    val payeeId: String? = null,
    val note: String = "",
    val status: TxnStatus = TxnStatus.CLEARED,
    val paymentType: PaymentType = PaymentType.CASH,
)

data class SplitIncomeRequest(
    val allocations: List<IncomeAllocation>,
    val currency: String,
    val currencyDecimals: Int,
    val rateToBase: BigDecimal,
    val bookedAt: Instant,
    val bookedDate: LocalDate,
    val categoryId: String? = null,
    val payeeId: String? = null,
    val note: String = "",
    val status: TxnStatus = TxnStatus.CLEARED,
    val paymentType: PaymentType = PaymentType.CASH,
)

data class TransferRequest(
    val fromAccountId: String,
    val fromCurrency: String,
    val sentMinor: Long,
    val fromDecimals: Int,
    val fromRateToBase: BigDecimal,
    val toAccountId: String,
    val toCurrency: String,
    val receivedMinor: Long,
    val toDecimals: Int,
    val toRateToBase: BigDecimal,
    val bookedAt: Instant,
    val bookedDate: LocalDate,
    val note: String = "",
    val status: TxnStatus = TxnStatus.CLEARED,
    val paymentType: PaymentType = PaymentType.BANK_TRANSFER,
    val fee: ExpenseRequest? = null,
)

data class DebtRequest(
    val accountId: String,
    val currency: String,
    val amountMinor: Long,
    val currencyDecimals: Int,
    val rateToBase: BigDecimal,
    val kind: TxnKind,
    val bookedAt: Instant,
    val bookedDate: LocalDate,
    val note: String = "",
    val paymentType: PaymentType = PaymentType.CASH,
)

/** The cash leg of an investment buy or sale.  The holding leg belongs to AssetTxn in the data layer. */
data class AssetCashRequest(
    val accountId: String,
    val currency: String,
    val amountMinor: Long,
    val currencyDecimals: Int,
    val rateToBase: BigDecimal,
    val kind: TxnKind,
    val bookedAt: Instant,
    val bookedDate: LocalDate,
    val note: String = "",
    val paymentType: PaymentType = PaymentType.BANK_TRANSFER,
)

data class AdjustmentRequest(
    val accountId: String,
    val currency: String,
    val deltaMinor: Long,
    val currencyDecimals: Int,
    val rateToBase: BigDecimal,
    val bookedAt: Instant,
    val bookedDate: LocalDate,
    val note: String = "Fix balance",
)

/** Validates and constructs immutable ledger postings. Persistence is intentionally outside this service. */
class LedgerService(
    private val id: () -> String = { UUID.randomUUID().toString() },
) {
    fun postExpense(request: ExpenseRequest): LedgerPosting {
        require(request.amountMinor > 0) { "Expense amount must be positive" }
        require(request.categoryId.isNotBlank()) { "Expense category is required" }
        val transaction =
            transaction(
                TxnKind.EXPENSE,
                request.bookedAt,
                request.bookedDate,
                request.categoryId,
                request.payeeId,
                request.note,
                request.status,
                request.paymentType,
            )
        return LedgerPosting(
            transaction,
            listOf(
                entry(
                    transaction.id,
                    request.accountId,
                    request.currency,
                    -request.amountMinor,
                    request.currencyDecimals,
                    request.rateToBase,
                ),
            ),
        )
    }

    fun postInvestment(request: InvestmentRequest): LedgerPosting {
        require(request.amountMinor > 0) { "Investment amount must be positive" }
        require(request.accountId.isNotBlank()) { "Investment account is required" }
        val transaction =
            transaction(
                TxnKind.INVESTMENT,
                request.bookedAt,
                request.bookedDate,
                null,
                request.payeeId,
                request.note,
                request.status,
                request.paymentType,
            )
        return LedgerPosting(
            transaction,
            listOf(
                entry(
                    transaction.id,
                    request.accountId,
                    request.currency,
                    -request.amountMinor,
                    request.currencyDecimals,
                    request.rateToBase,
                ),
            ),
        )
    }

    fun postIncome(request: IncomeRequest): LedgerPosting {
        require(request.amountMinor > 0) { "Income amount must be positive" }
        val transaction =
            transaction(
                TxnKind.INCOME,
                request.bookedAt,
                request.bookedDate,
                request.categoryId,
                request.payeeId,
                request.note,
                request.status,
                request.paymentType,
            )
        return LedgerPosting(
            transaction,
            listOf(
                entry(
                    transaction.id,
                    request.accountId,
                    request.currency,
                    request.amountMinor,
                    request.currencyDecimals,
                    request.rateToBase,
                ),
            ),
        )
    }

    fun postTransfer(request: TransferRequest): LedgerPosting {
        require(request.sentMinor > 0 && request.receivedMinor > 0) { "Transfer amounts must be positive" }
        require(request.fromAccountId != request.toAccountId || request.fromCurrency != request.toCurrency) {
            "A transfer must move between distinct buckets"
        }
        val transaction =
            transaction(
                TxnKind.TRANSFER,
                request.bookedAt,
                request.bookedDate,
                null,
                null,
                request.note,
                request.status,
                request.paymentType,
            )
        val entries =
            listOf(
                entry(
                    transaction.id,
                    request.fromAccountId,
                    request.fromCurrency,
                    -request.sentMinor,
                    request.fromDecimals,
                    request.fromRateToBase,
                ),
                entry(
                    transaction.id,
                    request.toAccountId,
                    request.toCurrency,
                    request.receivedMinor,
                    request.toDecimals,
                    request.toRateToBase,
                ),
            )
        return LedgerPosting(
            transaction = transaction,
            entries = entries,
            impliedRate = MoneyMath.impliedRate(request.sentMinor, request.fromDecimals, request.receivedMinor, request.toDecimals),
            feePosting = request.fee?.let(::postExpense),
        )
    }

    fun postSplitIncome(request: SplitIncomeRequest): LedgerPosting {
        require(request.allocations.isNotEmpty()) { "Income needs an allocation" }
        require(request.allocations.all { it.accountId.isNotBlank() && it.amountMinor > 0 }) {
            "Income allocations must be positive"
        }
        val transaction =
            transaction(
                TxnKind.INCOME,
                request.bookedAt,
                request.bookedDate,
                request.categoryId,
                request.payeeId,
                request.note,
                request.status,
                request.paymentType,
            )
        val entries =
            request.allocations.map {
                entry(transaction.id, it.accountId, request.currency, it.amountMinor, request.currencyDecimals, request.rateToBase)
            }
        // The whole income is converted once; the base units rounding leaves over go to the largest line, so the entries add up to it.
        val wholeBase = MoneyMath.baseMinor(request.allocations.sumOf { it.amountMinor }, request.currencyDecimals, request.rateToBase)
        val leftover = wholeBase - entries.sumOf { it.baseMinor }
        val largest = entries.indices.maxBy { entries[it].amountMinor }
        return LedgerPosting(
            transaction,
            entries.mapIndexed { index, entry -> if (index == largest) entry.copy(baseMinor = entry.baseMinor + leftover) else entry },
        )
    }

    fun postDebt(request: DebtRequest): LedgerPosting {
        require(request.amountMinor > 0) { "Debt amount must be positive" }
        require(request.kind in setOf(TxnKind.DEBT_LEND, TxnKind.DEBT_REPAY_IN, TxnKind.DEBT_BORROW, TxnKind.DEBT_REPAY_OUT)) {
            "Invalid debt transaction kind"
        }
        val transaction =
            transaction(
                request.kind,
                request.bookedAt,
                request.bookedDate,
                null,
                null,
                request.note,
                TxnStatus.CLEARED,
                request.paymentType,
            )
        val signedAmount =
            if (request.kind == TxnKind.DEBT_LEND || request.kind == TxnKind.DEBT_REPAY_OUT) -request.amountMinor else request.amountMinor
        return LedgerPosting(
            transaction,
            listOf(entry(transaction.id, request.accountId, request.currency, signedAmount, request.currencyDecimals, request.rateToBase)),
        )
    }

    fun postAssetCash(request: AssetCashRequest): LedgerPosting {
        require(request.kind == TxnKind.ASSET_BUY || request.kind == TxnKind.ASSET_SELL) { "Invalid asset transaction kind" }
        require(request.amountMinor > 0) { "Asset cash amount must be positive" }
        val transaction =
            transaction(
                request.kind,
                request.bookedAt,
                request.bookedDate,
                null,
                null,
                request.note,
                TxnStatus.CLEARED,
                request.paymentType,
            )
        val signed = if (request.kind == TxnKind.ASSET_BUY) -request.amountMinor else request.amountMinor
        return LedgerPosting(
            transaction,
            listOf(entry(transaction.id, request.accountId, request.currency, signed, request.currencyDecimals, request.rateToBase)),
        )
    }

    fun postAdjustment(request: AdjustmentRequest): LedgerPosting {
        require(request.deltaMinor != 0L) { "Adjustment must change the balance" }
        val transaction =
            transaction(
                TxnKind.ADJUSTMENT,
                request.bookedAt,
                request.bookedDate,
                null,
                null,
                request.note,
                TxnStatus.CLEARED,
                PaymentType.OTHER,
            )
        return LedgerPosting(
            transaction,
            listOf(
                entry(
                    transaction.id,
                    request.accountId,
                    request.currency,
                    request.deltaMinor,
                    request.currencyDecimals,
                    request.rateToBase,
                ),
            ),
        )
    }

    private fun transaction(
        kind: TxnKind,
        bookedAt: Instant,
        bookedDate: LocalDate,
        categoryId: String?,
        payeeId: String?,
        note: String,
        status: TxnStatus,
        paymentType: PaymentType,
    ) = LedgerTxn(id(), kind, bookedAt, bookedDate, categoryId, payeeId, note, status, paymentType)

    private fun entry(
        txnId: String,
        accountId: String,
        currency: String,
        amountMinor: Long,
        decimals: Int,
        rateToBase: BigDecimal,
    ) = Entry(id(), txnId, accountId, currency, amountMinor, rateToBase, MoneyMath.baseMinor(amountMinor, decimals, rateToBase))
}

object BalanceCalculator {
    fun byBucket(
        buckets: List<AccountBucket>,
        entries: List<Entry>,
    ): Map<Pair<String, String>, Long> =
        buckets.associate { (it.accountId to it.currency) to it.openingMinor }.toMutableMap().also { balances ->
            entries.forEach { entry ->
                val key = entry.accountId to entry.currency
                balances[key] = (balances[key] ?: 0L) + entry.amountMinor
            }
        }
}
