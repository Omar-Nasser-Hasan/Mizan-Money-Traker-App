// Copyright (c) 2026 Mizan contributors
package app.mizan.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mizan.data.db.AppDatabase
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.db.DebtEntity
import app.mizan.data.db.EntryEntity
import app.mizan.data.db.TxnEntity
import app.mizan.data.repository.MizanRepository
import app.mizan.domain.assets.Asset
import app.mizan.domain.assets.AssetTransaction
import app.mizan.domain.assets.AssetTransactionKind
import app.mizan.domain.assets.AssetType
import app.mizan.domain.ledger.ExpenseRequest
import app.mizan.domain.ledger.IncomeAllocation
import app.mizan.domain.ledger.InvestmentRequest
import app.mizan.domain.ledger.LedgerService
import app.mizan.domain.ledger.PaymentType
import app.mizan.domain.ledger.SplitIncomeRequest
import app.mizan.domain.ledger.TransferRequest
import app.mizan.domain.ports.GoldPriceProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Every reading is one millisecond later than the last, as two deletes never share a time. */
private class TickingClock(
    private var time: Instant,
) : Clock() {
    override fun instant(): Instant {
        time = time.plusMillis(1)
        return time
    }

    override fun getZone() = ZoneOffset.UTC

    override fun withZone(zone: java.time.ZoneId): Clock = this
}

/** What each repository path does to the Cash, Bank and Card owed tracker, on a real Room database. */
@RunWith(AndroidJUnit4::class)
class TrackerRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: MizanRepository
    private val service = LedgerService()
    private val now = Instant.parse("2026-10-19T12:00:00Z")
    private val day = LocalDate.parse("2026-10-19")

    @Before
    fun open() =
        runBlocking {
            database =
                Room
                    .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
                    .allowMainThreadQueries()
                    .build()
            repository =
                MizanRepository(
                    database.currencyDao(),
                    database,
                    database.fxRateDao(),
                    database.accountDao(),
                    database.referenceDataDao(),
                    database.incomeSetupDao(),
                    database.inboxDao(),
                    database.planningDao(),
                    database.ledgerDao(),
                    database.assetDao(),
                    object : GoldPriceProvider {
                        override suspend fun latest() = null
                    },
                    ApplicationProvider.getApplicationContext(),
                    OkHttpClient(),
                    TickingClock(now),
                )
            database.currencyDao().upsertAll(listOf(CurrencyEntity("EGP", "Pound", "EGP", 2, true)))
            listOf("CASH", "BANK", "CREDIT_CARD", "INVESTMENT").forEach { type ->
                repository.saveAccount(
                    id = type,
                    name = type,
                    type = type,
                    color = "#000000",
                    icon = "wallet",
                    currency = "EGP",
                    openingMinor = 0,
                )
            }
            repository.setPaymentSourceBalances(100_000, 200_000, 50_000)
        }

    @After
    fun close() = database.close()

    @Test
    fun newAccountsJoinReconciliationByType() =
        runBlocking {
            val included =
                database
                    .accountDao()
                    .observeActive()
                    .first()
                    .filter { it.includeInSourceReconciliation }
                    .map { it.id }
                    .toSet()

            assertEquals(setOf("CASH", "BANK", "CREDIT_CARD"), included)
        }

    @Test
    fun deleteAndRestoreUseOnlyTheStoredEffect() =
        runBlocking {
            val id = post(expense("CASH", 1_000, PaymentType.CASH))
            assertBalances(99_000, 200_000, 50_000)

            repository.deleteRecord(id)
            assertBalances(100_000, 200_000, 50_000)

            repository.restoreRecord(id)
            assertBalances(99_000, 200_000, 50_000)
        }

    @Test
    fun aStoredEffectSurvivesALaterAccountTypeChange() =
        runBlocking {
            val id = post(transfer("CASH", "BANK", 1_000))
            assertBalances(99_000, 201_000, 50_000)
            repository.saveAccount(
                id = "BANK",
                name = "BANK",
                type = "OTHER",
                color = "#000000",
                icon = "wallet",
                currency = "EGP",
                openingMinor = 0,
            )

            repository.deleteRecord(id)

            assertBalances(100_000, 200_000, 50_000)
        }

    @Test
    fun recordsFromBeforeTheTrackerReverseNothingEvenWhenEdited() =
        runBlocking {
            legacyExpense("old", 1_000)

            repository.replaceRecord("old", expense("CASH", 9_000, PaymentType.CASH))
            assertBalances(100_000, 200_000, 50_000)
            val replacement =
                database
                    .ledgerDao()
                    .observeRecent(10)
                    .first()
                    .single()
                    .id

            repository.deleteRecord(replacement)
            repository.restoreRecord(replacement)
            repository.deleteRecord(replacement)
            assertBalances(100_000, 200_000, 50_000)
        }

    @Test
    fun anUnchangedEditChangesNothingAndAChangedOneMovesTheDifference() =
        runBlocking {
            val id = post(expense("CASH", 1_000, PaymentType.CASH))

            val same = expense("CASH", 1_000, PaymentType.CASH)
            repository.replaceRecord(id, same)
            assertBalances(99_000, 200_000, 50_000)

            repository.replaceRecord(same.transaction.id, expense("CASH", 1_500, PaymentType.DEBIT))
            assertBalances(100_000, 198_500, 50_000)
        }

    @Test
    fun changingAnExpenseToInvestmentReturnsNoMoney() =
        runBlocking {
            val id = post(expense("INVESTMENT", 1_000, PaymentType.CASH))
            val investment =
                service.postInvestment(
                    InvestmentRequest("INVESTMENT", "EGP", 1_000, 2, BigDecimal.ONE, now, day, paymentType = PaymentType.CASH),
                )

            repository.replaceRecord(id, investment)

            assertBalances(99_000, 200_000, 50_000)
        }

    @Test
    fun aCardPaymentIsAMarkedTransferThatLowersTheSourceAndTheAmountOwed() =
        runBlocking {
            val id = post(transfer("BANK", "CREDIT_CARD", 20_000))

            assertEquals(true, database.ledgerDao().findTransaction(id)?.isCardPayment)
            assertBalances(100_000, 180_000, 30_000)
            repository.deleteRecord(id)
            assertBalances(100_000, 200_000, 50_000)
        }

    @Test
    fun overpayingACardRestoresExactlyWhatWasThere() =
        runBlocking {
            val id = post(transfer("CASH", "CREDIT_CARD", 60_000))
            assertBalances(40_000, 200_000, 0)

            repository.deleteRecord(id)

            assertBalances(100_000, 200_000, 50_000)
        }

    @Test
    fun splitIncomeFollowsTheReceiptMethod() =
        runBlocking {
            post(
                service.postSplitIncome(
                    SplitIncomeRequest(
                        listOf(IncomeAllocation("CASH", 4_000), IncomeAllocation("BANK", 6_000)),
                        "EGP",
                        2,
                        BigDecimal.ONE,
                        now,
                        day,
                        paymentType = PaymentType.CASH,
                    ),
                ),
            )

            assertBalances(110_000, 200_000, 50_000)
        }

    @Test
    fun aDuplicateMovesTheTrackerLikeAnyNewRecord() =
        runBlocking {
            val id = post(expense("CASH", 1_000, PaymentType.CASH))

            repository.duplicateRecord(id)

            assertBalances(98_000, 200_000, 50_000)
        }

    @Test
    fun aBalanceAdjustmentIsNeverTracked() =
        runBlocking {
            repository.postBalanceAdjustment("CASH", "EGP", 5_000)

            assertBalances(100_000, 200_000, 50_000)
        }

    @Test
    fun assetBuysTakeMoneyOutAndSalesPutItBack() =
        runBlocking {
            repository.saveAsset(Asset("asset", "Gold", AssetType.OTHER, "X", "EGP", "unit"))
            repository.postAssetTrade(trade("buy", AssetTransactionKind.BUY, 30_000), "INVESTMENT", 2, BigDecimal.ONE)
            assertBalances(100_000, 170_000, 50_000)

            repository.postAssetTrade(
                trade("sell", AssetTransactionKind.SELL, 10_000),
                "CASH",
                2,
                BigDecimal.ONE,
                paymentType = PaymentType.CASH,
            )
            assertBalances(110_000, 170_000, 50_000)

            repository.updateAssetBuy("buy", day, BigDecimal.ONE, BigDecimal("250"), BigDecimal("250"), 25_000)
            assertBalances(110_000, 175_000, 50_000)

            val record = requireNotNull(database.assetDao().assetTransaction("buy")?.txnId)
            repository.deleteRecord(record)
            assertBalances(110_000, 200_000, 50_000)
        }

    @Test
    fun savingADebtAgainMovesNothingAndAChangeReplacesTheOldEffect() =
        runBlocking {
            val debt = debt("new", 5_000)
            repository.saveDebt(debt)
            assertBalances(95_000, 200_000, 50_000)

            repository.saveDebt(debt)
            repository.saveDebt(debt.copy(person = "Renamed"))
            assertBalances(95_000, 200_000, 50_000)

            repository.saveDebt(debt.copy(paymentType = "BANK_TRANSFER"))
            assertBalances(100_000, 195_000, 50_000)
            val origin = requireNotNull(database.ledgerDao().findDebtOrigin("new"))
            assertEquals("BANK_TRANSFER", origin.paymentType)

            repository.saveDebt(debt.copy(paymentType = "BANK_TRANSFER", principalMinor = 7_000))
            assertBalances(100_000, 193_000, 50_000)

            repository.repayDebt("new", 2_000, paymentType = PaymentType.CASH)
            assertBalances(102_000, 193_000, 50_000)
        }

    @Test
    fun savingADebtRecordedBeforeTheTrackerMovesNothing() =
        runBlocking {
            database.planningDao().upsertDebt(debt("old", 5_000))
            database.ledgerDao().persistBatch(
                listOf(
                    TxnEntity(
                        "origin",
                        "DEBT_LEND",
                        1,
                        "2026-10-19",
                        note = "",
                        status = "CLEARED",
                        paymentType = "CASH",
                        debtId = "old",
                        createdAt = 1,
                        updatedAt = 1,
                    ),
                ),
                listOf(EntryEntity("originEntry", "origin", "CASH", "EGP", -5_000, "1", -5_000)),
            )

            repository.saveDebt(debt("old", 8_000))

            assertBalances(100_000, 200_000, 50_000)
            assertEquals(
                -8_000L,
                database
                    .ledgerDao()
                    .entriesForTransaction("origin")
                    .single()
                    .amountMinor,
            )
        }

    @Test
    fun savingADebtThatNeverHadACashRecordCreatesNone() =
        runBlocking {
            database.planningDao().upsertDebt(debt("imported", 5_000))

            repository.saveDebt(debt("imported", 5_000))

            assertBalances(100_000, 200_000, 50_000)
            assertEquals(null, database.ledgerDao().findDebtOrigin("imported"))
        }

    @Test
    fun deletingADebtWithItsRecordsReturnsWhatTheyTookAndUndoPutsItBack() =
        runBlocking {
            val id = lendAndRepay()
            assertBalances(97_000, 200_000, 50_000)

            val undo = requireNotNull(repository.deleteDebt(id, keepRecords = false))

            assertBalances(100_000, 200_000, 50_000)
            assertEquals("DELETED", status(id))
            assertEquals(
                0,
                database
                    .ledgerDao()
                    .observeRecent(10)
                    .first()
                    .size,
            )
            assertEquals(null, repository.deleteDebt(id, keepRecords = false))

            repository.undoDeleteDebt(undo)

            assertBalances(97_000, 200_000, 50_000)
            assertEquals("ACTIVE", status(id))
            assertEquals(
                2,
                database
                    .ledgerDao()
                    .observeRecent(10)
                    .first()
                    .size,
            )
        }

    @Test
    fun deletingADebtButKeepingItsRecordsUnlinksThemAndMovesNothing() =
        runBlocking {
            val id = lendAndRepay()

            val undo = requireNotNull(repository.deleteDebt(id, keepRecords = true))

            assertBalances(97_000, 200_000, 50_000)
            assertEquals("DELETED", status(id))
            assertEquals(
                listOf(null, null),
                database
                    .ledgerDao()
                    .observeRecent(10)
                    .first()
                    .map { database.ledgerDao().findTransaction(it.id)?.debtId },
            )

            repository.undoDeleteDebt(undo)

            assertEquals("ACTIVE", status(id))
            assertEquals(2, database.ledgerDao().allTransactionsForDebt(id).size)
        }

    @Test
    fun restoringOneRecordOfADeletedDebtRevivesItWithTheRecordsDeletedTogether() =
        runBlocking {
            val id = lendAndRepay()
            repository.repayDebt(id, 500, paymentType = PaymentType.CASH)
            val origin = requireNotNull(database.ledgerDao().findDebtOrigin(id)).id
            // Deleted on its own, before the debt: it must stay in Trash.
            val alone =
                database
                    .ledgerDao()
                    .allTransactionsForDebt(id)
                    .single {
                        database
                            .ledgerDao()
                            .entriesForTransaction(it.id)
                            .single()
                            .amountMinor == 500L
                    }.id
            repository.deleteRecord(alone)
            repository.deleteDebt(id, keepRecords = false)

            repository.restoreRecord(origin)

            assertEquals("ACTIVE", status(id))
            assertBalances(97_000, 200_000, 50_000)
            assertEquals(null, database.ledgerDao().findTransaction(alone))
            assertEquals(
                2,
                database
                    .ledgerDao()
                    .observeRecent(10)
                    .first()
                    .size,
            )
        }

    @Test
    fun aDeletedDebtCannotBeSavedAgain() =
        runBlocking {
            val debt = debt("gone", 5_000)
            repository.saveDebt(debt)
            repository.deleteDebt("gone", keepRecords = false)

            assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.saveDebt(debt) } }

            assertBalances(100_000, 200_000, 50_000)
            assertEquals(1, database.ledgerDao().allTransactionsForDebt("gone").size)
        }

    @Test
    fun deletingOrRestoringARepaymentReopensOrClosesTheDebt() =
        runBlocking {
            repository.saveDebt(debt("paid", 2_000))
            repository.repayDebt("paid", 2_000, paymentType = PaymentType.CASH)
            assertEquals("CLOSED", status("paid"))
            val repayment =
                database
                    .ledgerDao()
                    .allTransactionsForDebt("paid")
                    .single { it.kind == "DEBT_REPAY_IN" }
                    .id

            repository.deleteRecord(repayment)
            assertEquals("ACTIVE", status("paid"))

            repository.restoreRecord(repayment)
            assertEquals("CLOSED", status("paid"))
        }

    private suspend fun lendAndRepay(): String {
        repository.saveDebt(debt("loan", 5_000))
        repository.repayDebt("loan", 2_000, paymentType = PaymentType.CASH)
        return "loan"
    }

    private suspend fun status(id: String) = database.planningDao().debt(id)?.status

    private fun debt(
        id: String,
        principalMinor: Long,
    ) = DebtEntity(id, "Nadia", "LENT", "EGP", "CASH", principalMinor, "2026-10-19")

    private fun trade(
        id: String,
        kind: AssetTransactionKind,
        totalMinor: Long,
    ) = AssetTransaction(id, "asset", kind, day, BigDecimal.ONE, BigDecimal(totalMinor).movePointLeft(2), 0, totalMinor)

    private fun expense(
        account: String,
        amountMinor: Long,
        method: PaymentType,
    ) = service.postExpense(
        ExpenseRequest(account, "EGP", amountMinor, 2, BigDecimal.ONE, "food", now, day, paymentType = method),
    )

    private fun transfer(
        from: String,
        to: String,
        amountMinor: Long,
    ) = service.postTransfer(
        TransferRequest(from, "EGP", amountMinor, 2, BigDecimal.ONE, to, "EGP", amountMinor, 2, BigDecimal.ONE, now, day),
    )

    private suspend fun post(posting: app.mizan.domain.ledger.LedgerPosting): String {
        repository.post(posting)
        return posting.transaction.id
    }

    private suspend fun legacyExpense(
        id: String,
        amountMinor: Long,
    ) = database.ledgerDao().persistBatch(
        listOf(
            TxnEntity(id, "EXPENSE", 1, "2026-10-19", note = "", status = "CLEARED", paymentType = "CASH", createdAt = 1, updatedAt = 1),
        ),
        listOf(EntryEntity("${id}Entry", id, "CASH", "EGP", -amountMinor, "1", -amountMinor)),
    )

    private suspend fun assertBalances(
        cash: Long,
        bank: Long,
        cardOwed: Long,
    ) {
        val totals = requireNotNull(database.paymentSourceBalanceDao().current())
        assertEquals("cash/bank/card", "$cash/$bank/$cardOwed", "${totals.cashMinor}/${totals.bankMinor}/${totals.creditOwedMinor}")
    }
}
