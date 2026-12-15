// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mizan.data.db.DebtEntity
import app.mizan.data.repository.MizanRepository
import app.mizan.di.RepositoryEntryPoint
import app.mizan.domain.ledger.PaymentType
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** Entry keeps a debt record's kind and debt link, on the app's real Room database. */
@RunWith(AndroidJUnit4::class)
class V2DebtRecordEntryInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    private val dependencies: RepositoryEntryPoint by lazy {
        EntryPointAccessors.fromApplication(ApplicationProvider.getApplicationContext(), RepositoryEntryPoint::class.java)
    }
    private val repository: MizanRepository get() = dependencies.repository()
    private val database get() = dependencies.database()

    @Test
    fun editing_a_repayment_locks_its_kind_and_keeps_its_debt_link() {
        val debtId = UUID.randomUUID().toString()
        val today = LocalDate.now(ZoneId.of("Africa/Cairo"))
        val repaymentId =
            runBlocking {
                repository.seedReferenceData()
                val accountId =
                    repository.saveAccount(
                        name = "Debt entry ${UUID.randomUUID()}",
                        type = "CASH",
                        color = "#F2B84B",
                        icon = "wallet",
                        currency = "EGP",
                        openingMinor = 0,
                    )
                repository.saveDebt(DebtEntity(debtId, "Entry ${UUID.randomUUID()}", "LENT", "EGP", accountId, 5_000, today.toString()))
                repository.repayDebt(debtId, 2_000, accountId, today, PaymentType.CASH)
                database
                    .ledgerDao()
                    .allTransactionsForDebt(debtId)
                    .single { it.kind == "DEBT_REPAY_IN" }
                    .id
            }
        val completed = AtomicInteger()
        compose.setContent {
            MizanTheme {
                V2EntryScreen(
                    repository,
                    "EXPENSE",
                    null,
                    hideAmounts = false,
                    editTransactionId = repaymentId,
                    onDone = { completed.incrementAndGet() },
                )
            }
        }

        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithText("Repayment received").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Repayment received").assertExists()
        assertTrue(compose.onAllNodesWithText("Expense").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("Transfer").fetchSemanticsNodes().isEmpty())

        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("10")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Save"))
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(timeoutMillis = 10_000) { completed.get() == 1 }

        val saved =
            runBlocking {
                database.ledgerDao().allTransactionsForDebt(debtId).single {
                    it.kind == "DEBT_REPAY_IN" &&
                        it.deletedAt == null
                }
            }
        assertEquals(debtId, saved.debtId)
        assertEquals(1_000L, runBlocking { repository.debtRepayments(debtId) })
    }
}
