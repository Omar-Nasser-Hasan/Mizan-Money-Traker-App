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
import app.mizan.data.repository.MizanRepository
import app.mizan.di.RepositoryEntryPoint
import app.mizan.domain.assets.Asset
import app.mizan.domain.assets.AssetTransaction
import app.mizan.domain.assets.AssetTransactionKind
import app.mizan.domain.assets.AssetType
import app.mizan.ui.v2.theme.MizanTheme
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

private const val BLOCKED = "A record linked to a holding lot cannot be edited here. Edit the lot from the holding."

/** A record linked to a holding lot is never opened for editing in Entry, on the app's real Room database. */
@RunWith(AndroidJUnit4::class)
class V2AssetLinkedRecordInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    private val dependencies: RepositoryEntryPoint by lazy {
        EntryPointAccessors.fromApplication(ApplicationProvider.getApplicationContext(), RepositoryEntryPoint::class.java)
    }
    private val repository: MizanRepository get() = dependencies.repository()

    private fun linkedRecord(): String =
        runBlocking {
            repository.seedReferenceData()
            val accountId =
                repository.saveAccount(
                    name = "Lot account ${UUID.randomUUID()}",
                    type = "CASH",
                    color = "#F2B84B",
                    icon = "wallet",
                    currency = "EGP",
                    openingMinor = 100_000,
                )
            val asset = Asset(UUID.randomUUID().toString(), "Lot gold", AssetType.GOLD, "21K", "EGP", "g")
            repository.saveAsset(asset)
            val tradeId = UUID.randomUUID().toString()
            repository.postAssetTrade(
                AssetTransaction(
                    tradeId,
                    asset.id,
                    AssetTransactionKind.BUY,
                    LocalDate.now(ZoneId.of("Africa/Cairo")),
                    BigDecimal.ONE,
                    BigDecimal("50"),
                    0,
                    5_000,
                ),
                accountId,
                2,
                BigDecimal.ONE,
            )
            requireNotNull(
                repository
                    .observeAllAssetTransactions()
                    .first()
                    .single { it.id == tradeId }
                    .txnId,
            )
        }

    @Test
    fun record_detail_edit_explains_instead_of_opening_entry() {
        val recordId = linkedRecord()
        val edits = AtomicInteger()
        compose.setContent {
            MizanTheme { V2RecordDetailScreen(repository, recordId, false, { edits.incrementAndGet() }, {}, {}) }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText("Edit record").fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithText("Duplicate record").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Edit record"))
        compose.onNodeWithText("Edit record").performClick()

        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithText(BLOCKED).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(0, edits.get())
    }

    @Test
    fun entry_shows_the_message_and_no_fields_for_a_linked_record() {
        val recordId = linkedRecord()
        val done = AtomicInteger()
        compose.setContent {
            MizanTheme {
                V2EntryScreen(
                    repository,
                    "EXPENSE",
                    null,
                    hideAmounts = false,
                    editTransactionId = recordId,
                    onDone = { done.incrementAndGet() },
                )
            }
        }

        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithText(BLOCKED).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(compose.onAllNodesWithText("Save").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Back").performClick()
        assertEquals(1, done.get())
    }
}
