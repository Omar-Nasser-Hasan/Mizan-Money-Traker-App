// Copyright (c) 2026 Mizan contributors
package app.mizan.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mizan.data.db.AppDatabase
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.db.DebtEntity
import app.mizan.data.db.EntryEntity
import app.mizan.data.db.FxRateEntity
import app.mizan.data.db.PlannedPaymentEntity
import app.mizan.data.db.TrackerEffectEntity
import app.mizan.data.db.TxnEntity
import app.mizan.data.repository.AssetLotRefusedException
import app.mizan.data.repository.MizanRepository
import app.mizan.data.repository.RestoreRefusal
import app.mizan.data.repository.RestoreRefusedException
import app.mizan.domain.assets.Asset
import app.mizan.domain.assets.AssetTransaction
import app.mizan.domain.assets.AssetTransactionKind
import app.mizan.domain.assets.AssetType
import app.mizan.domain.ledger.DebtRequest
import app.mizan.domain.ledger.ExpenseRequest
import app.mizan.domain.ledger.IncomeAllocation
import app.mizan.domain.ledger.InvestmentRequest
import app.mizan.domain.ledger.LedgerService
import app.mizan.domain.ledger.PaymentType
import app.mizan.domain.ledger.SplitIncomeRequest
import app.mizan.domain.ledger.TransferRequest
import app.mizan.domain.ledger.TxnKind
import app.mizan.domain.ports.GoldPriceProvider
import app.mizan.domain.stats.TrackerAmounts
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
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
            database.currencyDao().upsertAll(
                listOf(
                    CurrencyEntity("EGP", "Pound", "EGP", 2, true),
                    CurrencyEntity("USD", "Dollar", "$", 2, true),
                    CurrencyEntity("EUR", "Euro", "E", 2, true),
                ),
            )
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
            listOf("CASH", "BANK", "CREDIT_CARD").forEach { repository.addBucket(it, "USD", 0) }
            repository.setPaymentSourceBalances(egpTracker(100_000, 200_000, 50_000))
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
    fun changingAnExpenseToInvestmentFromAnExcludedAccountPutsTheMoneyBack() =
        runBlocking {
            val id = post(expense("CASH", 1_000, PaymentType.CASH))
            assertBalances(99_000, 200_000, 50_000)
            val investment =
                service.postInvestment(
                    InvestmentRequest("INVESTMENT", "EGP", 1_000, 2, BigDecimal.ONE, now, day, paymentType = PaymentType.CASH),
                )

            repository.replaceRecord(id, investment)

            // The investment account is outside Unallocated, so the record moves nothing and the expense's cash is returned.
            assertBalances(100_000, 200_000, 50_000)
        }

    @Test
    fun recordsInAnExcludedAccountMoveOnlyWhatLandsInIncludedAccounts() =
        runBlocking {
            post(
                service.postInvestment(
                    InvestmentRequest("INVESTMENT", "EGP", 7_000, 2, BigDecimal.ONE, now, day, paymentType = PaymentType.CASH),
                ),
            )
            post(expense("INVESTMENT", 1_000, PaymentType.CASH))
            assertBalances(100_000, 200_000, 50_000)

            // 14,000 split 4,000 to the bank and 10,000 to investments: Cash gains the full 14,000 (the receipt method).
            post(
                service.postSplitIncome(
                    SplitIncomeRequest(
                        listOf(IncomeAllocation("BANK", 4_000), IncomeAllocation("INVESTMENT", 10_000)),
                        "EGP",
                        2,
                        BigDecimal.ONE,
                        now,
                        day,
                        paymentType = PaymentType.CASH,
                    ),
                ),
            )
            assertBalances(114_000, 200_000, 50_000)

            repository.saveAsset(Asset("asset", "Gold", AssetType.OTHER, "X", "EGP", "unit"))
            repository.postAssetTrade(trade("buy", AssetTransactionKind.BUY, 30_000), "INVESTMENT", 2, BigDecimal.ONE)
            repository.saveDebt(DebtEntity("loan", "Nadia", "LENT", "EGP", "INVESTMENT", 5_000, "2026-10-19"))
            assertBalances(114_000, 200_000, 50_000)
        }

    @Test
    fun anAccountSwitchedOutOfReconciliationLaterStillReversesWhatItApplied() =
        runBlocking {
            val id = post(expense("CASH", 1_000, PaymentType.CASH))
            repository.saveAccount("CASH", "CASH", "CASH", "#000000", "wallet", "EGP", 0, includeInSourceReconciliation = false)

            val same = expense("CASH", 1_000, PaymentType.CASH)
            repository.replaceRecord(id, same)
            assertBalances(99_000, 200_000, 50_000)
            repository.deleteRecord(same.transaction.id)
            assertBalances(100_000, 200_000, 50_000)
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
            repository.postAssetTrade(trade("buy", AssetTransactionKind.BUY, 30_000), "BANK", 2, BigDecimal.ONE)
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

            // The sale relies on this purchase, so the purchase cannot be deleted first and nothing moves.
            val record = requireNotNull(database.assetDao().assetTransaction("buy")?.txnId)
            assertThrows(AssetLotRefusedException::class.java) { runBlocking { repository.deleteRecord(record) } }
            assertBalances(110_000, 175_000, 50_000)

            repository.deleteRecord(requireNotNull(database.assetDao().assetTransaction("sell")?.txnId))
            assertBalances(100_000, 175_000, 50_000)
            repository.deleteRecord(record)
            assertBalances(100_000, 200_000, 50_000)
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

    // Planned payments and edit history.

    private val dueDate = "2026-10-19"

    private fun dollars(
        account: String,
        amountMinor: Long,
        method: PaymentType,
        rate: String = "50",
    ) = service.postExpense(
        ExpenseRequest(account, "USD", amountMinor, 2, BigDecimal(rate), "food", now, day, paymentType = method),
    )

    private suspend fun amounts() = repository.observePaymentSourceBalances().first()

    @Test
    fun aDollarCashRecordMovesOnlyTheDollarLineAndReversesExactly() =
        runBlocking {
            val id = post(dollars("CASH", 1_000, PaymentType.CASH))

            assertEquals(-1_000L, amounts().cash("USD"))
            assertBalances(100_000, 200_000, 50_000)
            repository.deleteRecord(id)
            assertEquals(egpTracker(100_000, 200_000, 50_000), amounts())
            repository.restoreRecord(id)
            assertEquals(-1_000L, amounts().cash("USD"))
        }

    @Test
    fun aCardPurchaseInDollarsAddsToCardOwedInEgpAtTheRateStoredOnTheRecord() =
        runBlocking {
            val id = post(dollars("CREDIT_CARD", 1_000, PaymentType.CREDIT, rate = "50"))
            // 10.00 USD at 50 is 500.00 EGP, whatever today's rate is.
            database.fxRateDao().upsertAll(listOf(FxRateEntity("2026-10-19", "USD", "52", "test", 1)))

            assertEquals(100_000L, amounts().creditOwedMinor)
            assertEquals(0L, amounts().cash("USD"))
            repository.deleteRecord(id)
            assertEquals(50_000L, amounts().creditOwedMinor)
        }

    @Test
    fun movingBetweenCashAndBankWorksInOneCurrencyAndNeverMoreThanTheSideHolds() =
        runBlocking {
            repository.setPaymentSourceBalances(
                egpTracker(100_000, 200_000, 0) + TrackerAmounts.cash("USD", 500) + TrackerAmounts.bank("USD", 1_000),
            )

            repository.moveTrackedCashBank("USD", 400, fromBank = true)

            assertEquals(900L, amounts().cash("USD"))
            assertEquals(600L, amounts().bank("USD"))
            assertBalances(100_000, 200_000, 0)
            assertThrows(
                IllegalArgumentException::class.java,
            ) { runBlocking { repository.moveTrackedCashBank("USD", 601, fromBank = true) } }
            assertEquals(900L, amounts().cash("USD"))
        }

    private fun dollarSplit() =
        service.postSplitIncome(
            SplitIncomeRequest(
                listOf(IncomeAllocation("BANK", 2_600), IncomeAllocation("BANK", 10_500), IncomeAllocation("INVESTMENT", 13_150)),
                "USD",
                2,
                BigDecimal("50"),
                now,
                day,
                paymentType = PaymentType.BANK_TRANSFER,
            ),
        )

    @Test
    fun aDollarSplitIncomeAcrossIncludedAndExcludedAccountsMovesBankUsdByTheFullAmount() =
        runBlocking {
            repository.addBucket("INVESTMENT", "USD", 0)
            database.fxRateDao().upsertAll(listOf(FxRateEntity("2026-10-19", "USD", "50", "test", 1)))
            val before =
                repository
                    .observeTrackerSnapshot()
                    .first()
                    .reconciliation.unallocatedMinor
            post(dollarSplit())

            val snapshot = repository.observeTrackerSnapshot().first()

            assertEquals(26_250L, snapshot.amounts.bank("USD"))
            assertEquals(1_312_500L, snapshot.reconciliation.bankEgpMinor - 200_000L)
            // The 131.50 that went to the excluded Investments account is money the tracker already counts.
            assertEquals(before, snapshot.reconciliation.unallocatedMinor)

            // Including that account later must not count the share twice.
            repository.saveAccount(
                "INVESTMENT",
                "INVESTMENT",
                "INVESTMENT",
                "#000000",
                "wallet",
                "EGP",
                0,
                includeInSourceReconciliation = true,
            )
            assertEquals(
                before,
                repository
                    .observeTrackerSnapshot()
                    .first()
                    .reconciliation.unallocatedMinor,
            )
        }

    @Test
    fun incomeFromBeforeTheTrackerAndStaleEffectsAreNotKnownMoney() =
        runBlocking {
            repository.addBucket("INVESTMENT", "USD", 0)
            database.fxRateDao().upsertAll(listOf(FxRateEntity("2026-10-19", "USD", "50", "test", 1)))
            val baseline =
                repository
                    .observeTrackerSnapshot()
                    .first()
                    .reconciliation.unallocatedMinor
            // An EGP 1,600.00 income saved before the tracker existed: no stored effect, 1,000.00 of it to the excluded account.
            database.ledgerDao().persistBatch(
                listOf(
                    TxnEntity(
                        "oldIncome",
                        "INCOME",
                        1,
                        "2026-10-19",
                        note = "",
                        status = "CLEARED",
                        paymentType = "CASH",
                        createdAt = 1,
                        updatedAt = 1,
                    ),
                ),
                listOf(
                    EntryEntity("oldIncomeA", "oldIncome", "BANK", "EGP", 60_000, "1", 60_000),
                    EntryEntity("oldIncomeB", "oldIncome", "INVESTMENT", "EGP", 100_000, "1", 100_000),
                ),
            )
            val before =
                repository
                    .observeTrackerSnapshot()
                    .first()
                    .reconciliation.unallocatedMinor

            // Only its included 600.00 is in the ledger; its excluded 1,000.00 was never in the tracker and is not known money.
            assertEquals(baseline + 60_000, before)

            post(dollarSplit())

            // Only the dollar split's excluded 131.50 is known money; the old EGP income's excluded share is not.
            assertEquals(
                before,
                repository
                    .observeTrackerSnapshot()
                    .first()
                    .reconciliation.unallocatedMinor,
            )
        }

    @Test
    fun theOneTimeCorrectionCompletesAPartialIncomeEffectOnceAndLeavesLegacyRecordsAlone() =
        runBlocking {
            repository.addBucket("INVESTMENT", "USD", 0)
            val partial = dollarSplit()
            val id = post(partial)
            // As 0.0.3 stored it: only the included 131.00 of the 262.50.
            database.paymentSourceBalanceDao().clearEffects(id)
            database.paymentSourceBalanceDao().saveEffects(listOf(TrackerEffectEntity(id, "USD", 0, 13_100, 0)))
            repository.setPaymentSourceBalances(egpTracker(100_000, 200_000, 50_000) + TrackerAmounts.bank("USD", 13_100))
            // An older record kept as an EGP effect for a dollar record, and one that is already complete.
            val legacy = post(dollarSplit())
            database.paymentSourceBalanceDao().clearEffects(legacy)
            database.paymentSourceBalanceDao().saveEffects(listOf(TrackerEffectEntity(legacy, "EGP", 0, 1_312_500, 0)))
            repository.setPaymentSourceBalances(egpTracker(100_000, 200_000 + 1_312_500, 50_000) + TrackerAmounts.bank("USD", 13_100))
            val complete = post(dollarSplit())

            assertEquals(1, repository.applyIncomeCompletion())

            val after = repository.observePaymentSourceBalances().first()
            assertEquals(13_100L + 13_150L + 26_250L, after.bank("USD"))
            assertEquals(1_512_500L, after.bank("EGP") - 0L)
            assertEquals(listOf(26_250L), database.paymentSourceBalanceDao().effects(id).map { it.bankMinor })
            assertEquals(listOf(1_312_500L), database.paymentSourceBalanceDao().effects(legacy).map { it.bankMinor })
            assertEquals(
                26_250L,
                database
                    .paymentSourceBalanceDao()
                    .effects(complete)
                    .single()
                    .bankMinor,
            )
            assertEquals(0, repository.applyIncomeCompletion())
        }

    @Test
    fun aDollarCardKeepsUnallocatedStillWhenOnlyTodaysRateChanges() =
        runBlocking {
            database.fxRateDao().upsertAll(listOf(FxRateEntity("2026-10-19", "USD", "50", "test", 1)))
            post(dollars("CREDIT_CARD", 1_000, PaymentType.CREDIT, rate = "50"))
            val before =
                repository
                    .observeTrackerSnapshot()
                    .first()
                    .reconciliation.unallocatedMinor

            database.fxRateDao().upsertAll(listOf(FxRateEntity("2026-10-20", "USD", "52", "test", 2)))
            val after =
                repository
                    .observeTrackerSnapshot()
                    .first()
                    .reconciliation.unallocatedMinor

            assertEquals(before, after)
        }

    @Test
    fun theSnapshotCompares_includedAccountsPerCurrencyAndFlagsACurrencyWithNoRate() =
        runBlocking {
            repository.setPaymentSourceBalances(TrackerAmounts.ZERO)
            database.fxRateDao().upsertAll(listOf(FxRateEntity("2026-10-19", "USD", "50", "test", 1)))
            repository.addBucket("BANK", "EUR", 0)
            post(
                service.postIncome(
                    app.mizan.domain.ledger.IncomeRequest(
                        "BANK",
                        "USD",
                        2_000,
                        2,
                        BigDecimal("50"),
                        now,
                        day,
                        paymentType = PaymentType.BANK_TRANSFER,
                    ),
                ),
            )
            post(
                service.postIncome(
                    app.mizan.domain.ledger.IncomeRequest(
                        "BANK",
                        "EUR",
                        900,
                        2,
                        BigDecimal("60"),
                        now,
                        day,
                        paymentType = PaymentType.BANK_TRANSFER,
                    ),
                ),
            )

            val snapshot = repository.observeTrackerSnapshot().first()

            assertEquals(2_000L, snapshot.amounts.bank("USD"))
            assertEquals(0L, snapshot.reconciliation.unallocatedMinor)
            assertEquals(100_000L, snapshot.reconciliation.bankEgpMinor)
            assertEquals(setOf("EUR"), snapshot.reconciliation.noRateCurrencies)

            // The rate moves; both sides are in dollars, so nothing is unallocated and only the EGP value changes.
            database.fxRateDao().upsertAll(listOf(FxRateEntity("2026-10-20", "USD", "52", "test", 2)))
            val later = repository.observeTrackerSnapshot().first()
            assertEquals(0L, later.reconciliation.unallocatedMinor)
            assertEquals(104_000L, later.reconciliation.bankEgpMinor)
        }

    private fun planned(
        id: String,
        kind: String,
        account: String,
        to: String? = null,
        amountMinor: Long = 1_000,
        currency: String = "EGP",
    ) = PlannedPaymentEntity(id, kind, "Planned", null, account, to, currency, amountMinor, null, "CASH", "MONTHLY", 1, dueDate, null, 0)

    private suspend fun occurrence(id: String) = database.planningDao().occurrence(id, dueDate)

    private suspend fun onlyRecordId() =
        database
            .ledgerDao()
            .observeRecent(10)
            .first()
            .single()
            .id

    @Test
    fun markPaidFromANotificationMovesTheTrackerAndKeepsThePlannedLink() =
        runBlocking {
            repository.savePlannedPayment(planned("rent", "EXPENSE", "CASH"))

            repository.markPlannedPaid("rent", dueDate)

            assertBalances(99_000, 200_000, 50_000)
            val id = onlyRecordId()
            val record = requireNotNull(database.ledgerDao().findTransaction(id))
            assertEquals("rent", record.plannedId)
            assertEquals(dueDate, record.plannedDueDate)
            assertEquals("PAID", occurrence("rent")?.status)
            assertEquals(id, occurrence("rent")?.txnId)
            assertTrue(database.paymentSourceBalanceDao().effects(id).isNotEmpty())
        }

    @Test
    fun markPaidOnAnIncomeFollowsItsPaymentMethodInTheTracker() =
        runBlocking {
            repository.savePlannedPayment(planned("pay", "INCOME", "BANK", amountMinor = 5_000))

            repository.markPlannedPaid("pay", dueDate)

            assertBalances(105_000, 200_000, 50_000)
        }

    @Test
    fun markPaidOnACardPaymentIsMarkedAndLowersTheAmountOwed() =
        runBlocking {
            repository.savePlannedPayment(planned("card", "TRANSFER", "BANK", "CREDIT_CARD", amountMinor = 20_000))

            repository.markPlannedPaid("card", dueDate)

            assertEquals(true, database.ledgerDao().findTransaction(requireNotNull(occurrence("card")?.txnId))?.isCardPayment)
            assertBalances(100_000, 180_000, 30_000)
        }

    @Test
    fun markPaidTwiceCreatesOneRecord() =
        runBlocking {
            repository.savePlannedPayment(planned("rent", "EXPENSE", "CASH"))

            repository.markPlannedPaid("rent", dueDate)
            repository.markPlannedPaid("rent", dueDate)

            assertBalances(99_000, 200_000, 50_000)
            assertEquals(
                1,
                database
                    .ledgerDao()
                    .observeRecent(10)
                    .first()
                    .size,
            )
        }

    @Test
    fun aPlannedTransferAcrossCurrenciesIsRefusedWhereverItIsMade() =
        runBlocking {
            database.currencyDao().upsertAll(listOf(CurrencyEntity("USD", "Dollar", "$", 2, true)))
            repository.saveAccount("USD", "USD", "BANK", "#000000", "wallet", "USD", 0)

            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { repository.savePlannedPayment(planned("fx", "TRANSFER", "CASH", "USD")) }
            }
            // One saved before the rule existed is refused when it comes due and posts nothing.
            database.planningDao().upsertPlanned(planned("old-fx", "TRANSFER", "CASH", "USD"))
            assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.markPlannedPaid("old-fx", dueDate) } }
            assertBalances(100_000, 200_000, 50_000)
            assertNull(occurrence("old-fx"))
        }

    @Test
    fun anEntryMarkPaidKeepsThePlannedLinkOnTheRecord() =
        runBlocking {
            val posting = expense("CASH", 1_000, PaymentType.CASH)

            repository.post(posting, plannedOccurrence = "rent" to dueDate)

            val record = requireNotNull(database.ledgerDao().findTransaction(posting.transaction.id))
            assertEquals("rent" to dueDate, record.plannedId to record.plannedDueDate)
            assertEquals(posting.transaction.id, occurrence("rent")?.txnId)
        }

    @Test
    fun editingAPaidRecordKeepsItPaidAndLinkedToTheReplacement() =
        runBlocking {
            val original = expense("CASH", 1_000, PaymentType.CASH)
            repository.post(original, plannedOccurrence = "rent" to dueDate)

            val edit = repository.replaceRecord(original.transaction.id, expense("CASH", 1_500, PaymentType.CASH))

            val replacement = requireNotNull(database.ledgerDao().findTransaction(edit.newId))
            assertEquals("rent" to dueDate, replacement.plannedId to replacement.plannedDueDate)
            assertEquals("PAID", occurrence("rent")?.status)
            assertEquals(edit.newId, occurrence("rent")?.txnId)
            assertBalances(98_500, 200_000, 50_000)
        }

    @Test
    fun deletingAPaidRecordReopensItAndUndoMarksItPaidAgain() =
        runBlocking {
            repository.savePlannedPayment(planned("rent", "EXPENSE", "CASH"))
            repository.markPlannedPaid("rent", dueDate)
            val id = onlyRecordId()

            repository.deleteRecord(id)

            assertNull(occurrence("rent"))
            assertBalances(100_000, 200_000, 50_000)
            repository.restoreRecord(id)
            assertEquals("PAID", occurrence("rent")?.status)
            assertEquals(id, occurrence("rent")?.txnId)
            assertBalances(99_000, 200_000, 50_000)
        }

    @Test
    fun aRecordPaidBeforeTheDueDateWasStoredStillReopensAndComesBack() =
        runBlocking {
            val posting = expense("CASH", 1_000, PaymentType.CASH)
            repository.post(posting)
            database.planningDao().upsertOccurrence(
                app.mizan.data.db
                    .PlannedOccurrenceEntity("rent", dueDate, "PAID", posting.transaction.id),
            )

            repository.deleteRecord(posting.transaction.id)
            assertNull(occurrence("rent"))
            repository.restoreRecord(posting.transaction.id)

            assertEquals("PAID", occurrence("rent")?.status)
        }

    @Test
    fun anEditedOriginalIsNotInTrashAndCannotBeRestoredOnItsOwn() =
        runBlocking {
            val original = expense("CASH", 1_000, PaymentType.CASH)
            repository.post(original)

            repository.replaceRecord(original.transaction.id, expense("CASH", 1_500, PaymentType.CASH))

            assertTrue(
                database
                    .ledgerDao()
                    .observeTrash()
                    .first()
                    .isEmpty(),
            )
            val refused =
                assertThrows(RestoreRefusedException::class.java) { runBlocking { repository.restoreRecord(original.transaction.id) } }
            assertEquals(RestoreRefusal.REPLACED_ORIGINAL, refused.reason)
            assertEquals(
                1,
                database
                    .ledgerDao()
                    .observeRecent(10)
                    .first()
                    .size,
            )
            assertBalances(98_500, 200_000, 50_000)
        }

    @Test
    fun undoingAnEditBringsBackTheOriginalAndTheTracker() =
        runBlocking {
            val original = expense("CASH", 1_000, PaymentType.CASH)
            repository.post(original)

            val edit = repository.replaceRecord(original.transaction.id, expense("BANK", 1_500, PaymentType.DEBIT))
            assertBalances(100_000, 198_500, 50_000)
            repository.undoReplace(edit)

            assertBalances(99_000, 200_000, 50_000)
            assertEquals(original.transaction.id, onlyRecordId())
            assertNull(database.ledgerDao().findTransaction(edit.newId))
            assertNull(requireNotNull(database.ledgerDao().findTransaction(original.transaction.id)).replacedById)
        }

    @Test
    fun undoingAnEditOfAPaidRecordRelinksTheOccurrenceToTheOriginal() =
        runBlocking {
            val original = expense("CASH", 1_000, PaymentType.CASH)
            repository.post(original, plannedOccurrence = "rent" to dueDate)

            repository.undoReplace(repository.replaceRecord(original.transaction.id, expense("CASH", 1_500, PaymentType.CASH)))

            assertEquals(original.transaction.id, occurrence("rent")?.txnId)
            assertEquals("PAID", occurrence("rent")?.status)
        }

    @Test
    fun undoingAnEditOfADebtOriginPutsThePrincipalBack() =
        runBlocking {
            repository.saveDebt(debt("loan", 5_000))
            val origin = database.ledgerDao().allTransactionsForDebt("loan").single { it.kind == "DEBT_LEND" }
            val edited =
                service.postDebt(
                    DebtRequest("BANK", "EGP", 7_000, 2, BigDecimal.ONE, TxnKind.DEBT_LEND, now, day, "edited", PaymentType.BANK_TRANSFER),
                )

            val edit = repository.replaceRecord(origin.id, edited)
            assertEquals(7_000L, repository.debt("loan")?.principalMinor)
            repository.undoReplace(edit)

            assertEquals(5_000L, repository.debt("loan")?.principalMinor)
            assertEquals("CASH", repository.debt("loan")?.accountId)
            assertBalances(95_000, 200_000, 50_000)
        }

    @Test
    fun restoringARepaymentThatNoLongerFitsTheDebtIsRefused() =
        runBlocking {
            repository.saveDebt(debt("loan", 5_000))
            repository.repayDebt("loan", 3_000, paymentType = PaymentType.CASH)
            val first =
                database
                    .ledgerDao()
                    .allTransactionsForDebt("loan")
                    .single { it.kind == "DEBT_REPAY_IN" }
                    .id
            repository.deleteRecord(first)
            repository.repayDebt("loan", 4_000, paymentType = PaymentType.CASH)

            val refused = assertThrows(RestoreRefusedException::class.java) { runBlocking { repository.restoreRecord(first) } }

            assertEquals(RestoreRefusal.OVER_REPAYMENT, refused.reason)
            assertEquals(4_000L, repository.debtRepayments("loan"))
            assertEquals("ACTIVE", status("loan"))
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
        val totals = repository.observePaymentSourceBalances().first()
        assertEquals("cash/bank/card", "$cash/$bank/$cardOwed", "${totals.cash("EGP")}/${totals.bank("EGP")}/${totals.creditOwedMinor}")
    }
}
