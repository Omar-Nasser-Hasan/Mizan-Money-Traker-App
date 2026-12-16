// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mizan.data.db.DebtEntity
import app.mizan.data.repository.MizanRepository
import app.mizan.di.RepositoryEntryPoint
import app.mizan.domain.ledger.PaymentType
import app.mizan.ui.v2.theme.MizanTheme
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** Duplicate on a debt record explains itself and posts nothing, on the app's real Room database. */
@RunWith(AndroidJUnit4::class)
class V2BlockedDuplicateInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    private val dependencies: RepositoryEntryPoint by lazy {
        EntryPointAccessors.fromApplication(ApplicationProvider.getApplicationContext(), RepositoryEntryPoint::class.java)
    }
    private val repository: MizanRepository get() = dependencies.repository()
    private val database get() = dependencies.database()

    @Test
    fun duplicate_on_a_debt_repayment_shows_a_message_and_posts_nothing() {
        val debtId = UUID.randomUUID().toString()
        val today = LocalDate.now(ZoneId.of("Africa/Cairo"))
        val repaymentId =
            runBlocking {
                repository.seedReferenceData()
                val accountId =
                    repository.saveAccount(
                        name = "Dup account ${UUID.randomUUID()}",
                        type = "CASH",
                        color = "#F2B84B",
                        icon = "wallet",
                        currency = "EGP",
                        openingMinor = 0,
                    )
                repository.saveDebt(DebtEntity(debtId, "Dup ${UUID.randomUUID()}", "LENT", "EGP", accountId, 5_000, today.toString()))
                repository.repayDebt(debtId, 2_000, accountId, today, PaymentType.CASH)
                database
                    .ledgerDao()
                    .allTransactionsForDebt(debtId)
                    .single { it.kind == "DEBT_REPAY_IN" }
                    .id
            }
        val duplicated = AtomicInteger()
        compose.setContent {
            MizanTheme { V2RecordDetailScreen(repository, repaymentId, false, {}, {}, { duplicated.incrementAndGet() }) }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText("Duplicate record").fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty()
        }

        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Duplicate record"))
        compose.onNodeWithText("Duplicate record").performClick()

        compose.waitUntil(timeoutMillis = 10_000) {
            compose
                .onAllNodesWithText(
                    "A record linked to a debt or a holding lot cannot be duplicated.",
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertEquals(0, duplicated.get())
        assertEquals(2, runBlocking { database.ledgerDao().allTransactionsForDebt(debtId) }.size)
    }
}
