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
import app.mizan.domain.ledger.InvestmentRequest
import app.mizan.domain.ledger.LedgerService
import app.mizan.domain.ledger.PaymentType
import app.mizan.domain.ledger.TxnStatus
import app.mizan.ui.v2.theme.MizanTheme
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Linking, unlinking and editing an Investment record on the app's real Room database. */
@RunWith(AndroidJUnit4::class)
class InvestmentLinkInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    private val dependencies: RepositoryEntryPoint by lazy {
        EntryPointAccessors.fromApplication(ApplicationProvider.getApplicationContext(), RepositoryEntryPoint::class.java)
    }
    private val repository: MizanRepository get() = dependencies.repository()
    private val today = LocalDate.now(ZoneId.of("Africa/Cairo"))

    private class Fixture(
        val recordId: String,
        val lotId: String,
        val assetId: String,
        val investmentAccountId: String,
    )

    /** An unlinked Investment record of EGP 50.00 and one buy lot of EGP 50.00 in the same currency. */
    private fun fixture(): Fixture =
        runBlocking {
            repository.seedReferenceData()
            val cashId =
                repository.saveAccount(
                    name = "Lot cash ${UUID.randomUUID()}",
                    type = "CASH",
                    color = "#F2B84B",
                    icon = "wallet",
                    currency = "EGP",
                    openingMinor = 100_000,
                )
            val investmentId =
                repository.saveAccount(
                    name = "Invest ${UUID.randomUUID()}",
                    type = "INVESTMENT",
                    color = "#C0A5E8",
                    icon = "savings",
                    currency = "EGP",
                    openingMinor = 100_000,
                )
            val asset = Asset(UUID.randomUUID().toString(), "Link gold ${UUID.randomUUID()}", AssetType.GOLD, "21K", "EGP", "g")
            repository.saveAsset(asset)
            val lotId = UUID.randomUUID().toString()
            repository.postAssetTrade(
                AssetTransaction(lotId, asset.id, AssetTransactionKind.BUY, today, BigDecimal.ONE, BigDecimal("50"), 0, 5_000),
                cashId,
                2,
                BigDecimal.ONE,
            )
            val posting = investmentPosting(investmentId, 5_000)
            repository.post(posting)
            Fixture(posting.transaction.id, lotId, asset.id, investmentId)
        }

    private fun investmentPosting(
        accountId: String,
        amountMinor: Long,
    ) = LedgerService().postInvestment(
        InvestmentRequest(
            accountId,
            "EGP",
            amountMinor,
            2,
            BigDecimal.ONE,
            Instant.now(),
            today,
            null,
            "gold deposit",
            TxnStatus.CLEARED,
            PaymentType.BANK_TRANSFER,
        ),
    )

    private fun linkOf(recordId: String): String? =
        runBlocking {
            repository
                .observeRecordRows(recordId)
                .first()
                .firstOrNull()
                ?.assetTxnId
        }

    private fun balanceOf(accountId: String): Long =
        runBlocking {
            repository.observeAllAccountBalances().first().filter { it.accountId == accountId }.sumOf {
                it.openingMinor +
                    it.entryMinor
            }
        }

    @Test
    fun unlink_removes_only_the_link_and_undo_restores_it() {
        val fixture = fixture()
        runBlocking { repository.linkInvestmentRecordsToLot(fixture.lotId, setOf(fixture.recordId)) }
        assertEquals(fixture.lotId, linkOf(fixture.recordId))
        val before = balanceOf(fixture.investmentAccountId)

        assertEquals(fixture.lotId, runBlocking { repository.unlinkInvestmentRecord(fixture.recordId) })
        assertNull(linkOf(fixture.recordId))
        assertEquals(before, balanceOf(fixture.investmentAccountId))
        assertNull(runBlocking { repository.unlinkInvestmentRecord(fixture.recordId) })

        runBlocking { repository.linkInvestmentRecordsToLot(fixture.lotId, setOf(fixture.recordId)) }
        assertEquals(fixture.lotId, linkOf(fixture.recordId))
        assertTrue(runBlocking { repository.observeAllAssetTransactions().first() }.any { it.id == fixture.lotId })
    }

    @Test
    fun a_linked_record_is_never_replaced_and_keeps_its_link() {
        val fixture = fixture()
        runBlocking { repository.linkInvestmentRecordsToLot(fixture.lotId, setOf(fixture.recordId)) }

        try {
            runBlocking { repository.replaceRecord(fixture.recordId, investmentPosting(fixture.investmentAccountId, 7_000)) }
            fail("A linked record must not be replaced")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("linked"))
        }

        assertEquals(fixture.lotId, linkOf(fixture.recordId))
        assertEquals(
            -5_000L,
            runBlocking {
                repository
                    .observeRecordRows(fixture.recordId)
                    .first()
                    .single()
                    .amountMinor
            },
        )
    }

    @Test
    fun record_detail_unlink_asks_first_and_undo_relinks() {
        val fixture = fixture()
        runBlocking { repository.linkInvestmentRecordsToLot(fixture.lotId, setOf(fixture.recordId)) }
        compose.setContent { MizanTheme { V2RecordDetailScreen(repository, fixture.recordId, false, {}, {}, {}) } }
        scrollTo("Unlink from lot")
        compose.onNodeWithText("Unlink from lot").performClick()
        compose.onNodeWithText("Unlink this record?").assertExists()
        compose.onNodeWithText("Keep link").performClick()
        assertEquals(fixture.lotId, linkOf(fixture.recordId))

        compose.onNodeWithText("Unlink from lot").performClick()
        compose.onNodeWithText("Unlink").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Record unlinked from its lot").fetchSemanticsNodes().isNotEmpty() }
        assertNull(linkOf(fixture.recordId))

        compose.onNodeWithText("Undo").performClick()
        compose.waitUntil(10_000) { linkOf(fixture.recordId) == fixture.lotId }
    }

    @Test
    fun record_detail_lot_chip_follows_hide_amounts() {
        val fixture = fixture()
        val hidden =
            androidx.compose.runtime.mutableStateOf(false)
        compose.setContent { MizanTheme { V2RecordDetailScreen(repository, fixture.recordId, hidden.value, {}, {}, {}) } }
        scrollTo("Link to selected lot")
        assertTrue(compose.onAllNodesWithText("EGP 50.00", substring = true).fetchSemanticsNodes().isNotEmpty())

        compose.runOnIdle { hidden.value = true }
        compose.waitForIdle()
        scrollTo("Link to selected lot")
        assertFalse(compose.onAllNodesWithText("50.00", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun asset_detail_lot_chip_follows_hide_amounts() {
        val fixture = fixture()
        val hidden = androidx.compose.runtime.mutableStateOf(false)
        compose.setContent { MizanTheme { V2AssetDetailScreen(repository, fixture.assetId, hidden.value, { _, _ -> }, {}) } }
        scrollTo("Link selected records to this lot", "Choose a lot and records")
        assertTrue(compose.onAllNodesWithText("EGP 50.00", substring = true).fetchSemanticsNodes().isNotEmpty())

        compose.runOnIdle { hidden.value = true }
        compose.waitForIdle()
        scrollTo("Choose a lot and records")
        assertFalse(compose.onAllNodesWithText("EGP 50.00", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    private fun scrollTo(vararg labels: String) {
        compose.waitUntil(10_000) { labels.any { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() } || scrollable() }
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(labels.map(::hasText).reduce { a, b -> a or b })
    }

    private fun scrollable() = compose.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty()
}
