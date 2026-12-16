// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mizan.data.db.DebtEntity
import app.mizan.data.repository.MizanRepository
import app.mizan.di.RepositoryEntryPoint
import app.mizan.domain.ledger.PaymentType
import app.mizan.ui.v2.theme.MizanTheme
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.UUID

/** "Delete debt, keep records" leaves the repayment as a plain record with no debt; no screen may fail on it. */
@RunWith(AndroidJUnit4::class)
class KeptDebtRepaymentInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    private val dependencies: RepositoryEntryPoint by lazy {
        EntryPointAccessors.fromApplication(ApplicationProvider.getApplicationContext(), RepositoryEntryPoint::class.java)
    }
    private val repository: MizanRepository get() = dependencies.repository()

    private class Fixture(
        val debtId: String,
        val accountId: String,
        val repaymentId: String,
        val balanceBefore: Long,
    )

    private val keptRepayments = mutableListOf<String>()

    /** The kept repayments belong to no debt, so nothing else would remove them from the shared database. */
    @After
    fun moveKeptRepaymentsToTrash() = runBlocking { keptRepayments.forEach { repository.deleteRecord(it) } }

    private fun cashBalance(accountId: String): Long =
        runBlocking { repository.observeAllAccountBalances().first() }
            .filter { it.accountId == accountId }
            .sumOf { it.openingMinor + it.entryMinor }

    private fun debtWithKeptRepayment(): Fixture =
        runBlocking {
            repository.seedReferenceData()
            val accountId =
                repository.saveAccount(
                    name = "Kept ${UUID.randomUUID()}",
                    type = "CASH",
                    color = "#3A924F",
                    icon = "wallet",
                    currency = "EGP",
                    openingMinor = 500_000,
                )
            val debtId = "kept-${UUID.randomUUID()}"
            val today = LocalDate.now()
            repository.saveDebt(DebtEntity(debtId, "Kept person", "LENT", "EGP", accountId, 20_000, today.toString()))
            repository.repayDebt(debtId, 5_000, accountId, today, PaymentType.CASH)
            val repaymentId =
                dependencies
                    .database()
                    .ledgerDao()
                    .allTransactionsForDebt(debtId)
                    .single { it.kind == "DEBT_REPAY_IN" }
                    .id
            val before = cashBalance(accountId)
            val undo = repository.deleteDebt(debtId, keepRecords = true)
            assertNotNull(undo)
            keptRepayments += repaymentId
            Fixture(debtId, accountId, repaymentId, before)
        }

    @Test
    fun the_repayment_totals_ignore_a_repayment_whose_debt_was_deleted() {
        val fixture = debtWithKeptRepayment()
        val totals = runBlocking { repository.observeDebtRepaymentTotals().first() }
        assertNull(totals.firstOrNull { it.debtId == fixture.debtId })
    }

    @Test
    fun the_kept_repayment_stays_a_plain_record_counted_once() {
        val fixture = debtWithKeptRepayment()
        val record = runBlocking { dependencies.database().ledgerDao().allTransactionsForDebt(fixture.debtId) }
        assertEquals(0, record.size)
        assertEquals(fixture.balanceBefore, cashBalance(fixture.accountId))
        val stillThere =
            runBlocking { dependencies.database().ledgerDao().exportRows() }.any { it.id == fixture.repaymentId }
        assertEquals(true, stillThere)
    }

    @Test
    fun the_debts_list_opens_with_a_kept_repayment() {
        debtWithKeptRepayment()
        compose.setContent { MizanTheme { V2DebtsScreen(repository, false) {} } }
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Debts", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun wealth_opens_with_a_kept_repayment() {
        debtWithKeptRepayment()
        compose.setContent {
            MizanTheme { V2WealthScreen(rememberWealthViewModel(repository), false, {}, {}, {}) }
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithText("NET WORTH").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun home_opens_with_a_kept_repayment() {
        debtWithKeptRepayment()
        compose.setContent { MizanTheme { V2HomeScreen(repository, false) {} } }
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("Net worth", substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
