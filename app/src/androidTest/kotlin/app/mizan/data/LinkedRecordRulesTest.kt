// Copyright (c) 2026 Mizan contributors
package app.mizan.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mizan.data.db.AppDatabase
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.db.DebtEntity
import app.mizan.data.db.TxnEntity
import app.mizan.data.repository.MizanRepository
import app.mizan.domain.assets.Asset
import app.mizan.domain.assets.AssetTransaction
import app.mizan.domain.assets.AssetTransactionKind
import app.mizan.domain.assets.AssetType
import app.mizan.domain.ledger.DebtRequest
import app.mizan.domain.ledger.ExpenseRequest
import app.mizan.domain.ledger.LedgerPosting
import app.mizan.domain.ledger.LedgerService
import app.mizan.domain.ledger.PaymentType
import app.mizan.domain.ledger.TxnKind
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

/** What editing, duplicating and deleting records linked to a debt or a holding does, on a real Room database. */
@RunWith(AndroidJUnit4::class)
class LinkedRecordRulesTest {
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
                    Clock.fixed(now, ZoneOffset.UTC),
                )
            database.currencyDao().upsertAll(listOf(CurrencyEntity("EGP", "Pound", "EGP", 2, true)))
            listOf("CASH", "BANK").forEach { type ->
                repository.saveAccount(type, type, type, "#000000", "wallet", "EGP", 0)
            }
            repository.setPaymentSourceBalances(100_000, 200_000, 50_000)
        }

    @After
    fun close() = database.close()

    @Test
    fun editingARepaymentKeepsItsKindAndDebtAndMovesTheBalanceAndTracker() =
        runBlocking {
            repository.saveDebt(debt("d", 5_000))
            repository.repayDebt("d", 2_000, "CASH", day, PaymentType.CASH)
            assertBalances(97_000)
            val repayment = record("d", "DEBT_REPAY_IN")

            repository.replaceRecord(repayment.id, debtPosting(TxnKind.DEBT_REPAY_IN, 1_000))

            val edited = record("d", "DEBT_REPAY_IN")
            assertEquals("d", edited.debtId)
            assertEquals(1_000L, repository.debtRepayments("d"))
            assertEquals("ACTIVE", requireNotNull(repository.debt("d")).status)
            assertBalances(96_000)
        }

    @Test
    fun editingTheOriginMovesThePrincipalTheAccountAndTheTracker() =
        runBlocking {
            repository.saveDebt(debt("d", 5_000))
            assertBalances(95_000)
            val origin = record("d", "DEBT_LEND")

            repository.replaceRecord(origin.id, debtPosting(TxnKind.DEBT_LEND, 7_000, "BANK", PaymentType.BANK_TRANSFER))

            val debt = requireNotNull(repository.debt("d"))
            assertEquals(7_000L, debt.principalMinor)
            assertEquals("BANK", debt.accountId)
            assertEquals("BANK_TRANSFER", debt.paymentType)
            assertEquals("d", record("d", "DEBT_LEND").debtId)
            assertEquals(100_000L, requireNotNull(database.paymentSourceBalanceDao().current()).cashMinor)
            assertEquals(193_000L, requireNotNull(database.paymentSourceBalanceDao().current()).bankMinor)
        }

    @Test
    fun aDebtRecordCannotBeEditedIntoAnotherKindOrCurrencyOrBelowItsLimits() =
        runBlocking {
            repository.saveDebt(debt("d", 5_000))
            repository.repayDebt("d", 2_000, "CASH", day, PaymentType.CASH)
            val origin = record("d", "DEBT_LEND")
            val repayment = record("d", "DEBT_REPAY_IN")

            assertThrows(IllegalArgumentException::class.java) {
                runBlocking {
                    repository.replaceRecord(
                        repayment.id,
                        service.postExpense(ExpenseRequest("CASH", "EGP", 1_000, 2, BigDecimal.ONE, "food", now, day)),
                    )
                }
            }
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { repository.replaceRecord(repayment.id, debtPosting(TxnKind.DEBT_REPAY_OUT, 1_000)) }
            }
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { repository.replaceRecord(origin.id, debtPosting(TxnKind.DEBT_LEND, 1_999)) }
            }
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { repository.replaceRecord(repayment.id, debtPosting(TxnKind.DEBT_REPAY_IN, 5_001)) }
            }

            assertEquals(origin.id, record("d", "DEBT_LEND").id)
            assertEquals(repayment.id, record("d", "DEBT_REPAY_IN").id)
            assertEquals(5_000L, requireNotNull(repository.debt("d")).principalMinor)
            assertBalances(97_000)
        }

    @Test
    fun editingARepaymentClosesAndReopensTheDebt() =
        runBlocking {
            repository.saveDebt(debt("d", 5_000))
            repository.repayDebt("d", 2_000, "CASH", day, PaymentType.CASH)

            repository.replaceRecord(record("d", "DEBT_REPAY_IN").id, debtPosting(TxnKind.DEBT_REPAY_IN, 5_000))
            assertEquals("CLOSED", requireNotNull(repository.debt("d")).status)

            repository.replaceRecord(record("d", "DEBT_REPAY_IN").id, debtPosting(TxnKind.DEBT_REPAY_IN, 3_000))
            assertEquals("ACTIVE", requireNotNull(repository.debt("d")).status)

            repository.replaceRecord(record("d", "DEBT_LEND").id, debtPosting(TxnKind.DEBT_LEND, 3_000))
            assertEquals("CLOSED", requireNotNull(repository.debt("d")).status)
        }

    @Test
    fun aRecordLinkedToAHoldingLotCannotBeReplaced() =
        runBlocking {
            val asset = Asset("gold", "Gold", AssetType.GOLD, "21K", "EGP", "g")
            repository.saveAsset(asset)
            repository.postAssetTrade(
                AssetTransaction("buy", asset.id, AssetTransactionKind.BUY, day, BigDecimal.ONE, BigDecimal("50"), 0, 5_000),
                "CASH",
                2,
                BigDecimal.ONE,
            )
            val cashRecord =
                requireNotNull(
                    repository
                        .observeAllAssetTransactions()
                        .first()
                        .single()
                        .txnId,
                )
            assertEquals("buy", requireNotNull(database.ledgerDao().findTransaction(cashRecord)).assetTxnId)
            val cashBefore = requireNotNull(database.paymentSourceBalanceDao().current()).cashMinor

            assertThrows(IllegalArgumentException::class.java) {
                runBlocking {
                    repository.replaceRecord(
                        cashRecord,
                        service.postExpense(ExpenseRequest("CASH", "EGP", 5_000, 2, BigDecimal.ONE, "food", now, day)),
                    )
                }
            }

            assertEquals(null, requireNotNull(database.ledgerDao().findTransaction(cashRecord)).deletedAt)
            assertEquals(cashBefore, requireNotNull(database.paymentSourceBalanceDao().current()).cashMinor)
        }

    @Test
    fun aRecordLinkedToADebtOrAHoldingLotCannotBeDuplicatedButAPlainOneCan() =
        runBlocking {
            repository.saveDebt(debt("d", 5_000))
            repository.repayDebt("d", 2_000, "CASH", day, PaymentType.CASH)
            val asset = Asset("gold", "Gold", AssetType.GOLD, "21K", "EGP", "g")
            repository.saveAsset(asset)
            repository.postAssetTrade(
                AssetTransaction("buy", asset.id, AssetTransactionKind.BUY, day, BigDecimal.ONE, BigDecimal("50"), 0, 1_000),
                "CASH",
                2,
                BigDecimal.ONE,
            )
            val lotRecord =
                requireNotNull(
                    repository
                        .observeAllAssetTransactions()
                        .first()
                        .single()
                        .txnId,
                )
            val before = liveRecords()
            val cashBefore = requireNotNull(database.paymentSourceBalanceDao().current()).cashMinor

            listOf(record("d", "DEBT_LEND").id, record("d", "DEBT_REPAY_IN").id, lotRecord).forEach { id ->
                assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.duplicateRecord(id) } }
            }

            assertEquals(before, liveRecords())
            assertEquals(2_000L, repository.debtRepayments("d"))
            assertEquals("ACTIVE", requireNotNull(repository.debt("d")).status)
            assertEquals(cashBefore, requireNotNull(database.paymentSourceBalanceDao().current()).cashMinor)

            val plain = service.postExpense(ExpenseRequest("CASH", "EGP", 100, 2, BigDecimal.ONE, "food", now, day))
            repository.post(plain)
            val copy = requireNotNull(repository.duplicateRecord(plain.transaction.id))
            assertEquals(null, requireNotNull(database.ledgerDao().findTransaction(copy)).debtId)
            assertEquals(before.size + 2, liveRecords().size)
        }

    @Test
    fun savingADebtClosesItWhenFullyRepaidAndReopensItWhenThePrincipalGrows() =
        runBlocking {
            repository.saveDebt(debt("d", 5_000))
            assertEquals("ACTIVE", requireNotNull(repository.debt("d")).status)
            repository.repayDebt("d", 5_000, "CASH", day, PaymentType.CASH)
            assertEquals("CLOSED", requireNotNull(repository.debt("d")).status)

            repository.saveDebt(debt("d", 8_000))
            assertEquals("ACTIVE", requireNotNull(repository.debt("d")).status)

            repository.saveDebt(debt("d", 5_000))
            assertEquals("CLOSED", requireNotNull(repository.debt("d")).status)
            assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.saveDebt(debt("d", 4_999)) } }
            assertEquals("CLOSED", requireNotNull(repository.debt("d")).status)
        }

    @Test
    fun aRefusedDuplicateOfARepaymentLeavesAClosedDebtClosedAndItsRepaymentsUnchanged() =
        runBlocking {
            repository.saveDebt(debt("d", 5_000))
            repository.repayDebt("d", 5_000, "CASH", day, PaymentType.CASH)

            assertThrows(
                IllegalArgumentException::class.java,
            ) { runBlocking { repository.duplicateRecord(record("d", "DEBT_REPAY_IN").id) } }

            assertEquals(5_000L, repository.debtRepayments("d"))
            assertEquals("CLOSED", requireNotNull(repository.debt("d")).status)
            assertEquals(2, database.ledgerDao().allTransactionsForDebt("d").size)
        }

    private suspend fun liveRecords(): Set<String> =
        database
            .ledgerDao()
            .observeStatsRows()
            .first()
            .map { it.id }
            .toSet()

    private fun debt(
        id: String,
        principalMinor: Long,
    ) = DebtEntity(id, "Nadia", "LENT", "EGP", "CASH", principalMinor, "2026-10-19")

    private fun debtPosting(
        kind: TxnKind,
        amountMinor: Long,
        account: String = "CASH",
        method: PaymentType = PaymentType.CASH,
    ): LedgerPosting = service.postDebt(DebtRequest(account, "EGP", amountMinor, 2, BigDecimal.ONE, kind, now, day, "edited", method))

    private suspend fun record(
        debtId: String,
        kind: String,
    ): TxnEntity = database.ledgerDao().allTransactionsForDebt(debtId).single { it.kind == kind && it.deletedAt == null }

    private suspend fun assertBalances(cash: Long) {
        assertEquals(cash, requireNotNull(database.paymentSourceBalanceDao().current()).cashMinor)
    }
}
