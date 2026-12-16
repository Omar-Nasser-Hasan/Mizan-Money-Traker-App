// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import app.mizan.data.db.PaymentSourceBalanceEntity
import app.mizan.di.RepositoryEntryPoint
import app.mizan.ui.v2.theme.MizanTheme
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.UUID

/** Card payment, moving between Cash and Bank, and which accounts are reconciled. */
class TrackerScreensInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val dependencies: RepositoryEntryPoint by lazy {
        EntryPointAccessors.fromApplication(ApplicationProvider.getApplicationContext(), RepositoryEntryPoint::class.java)
    }
    private val repository get() = dependencies.repository()

    @Before fun seed() = runBlocking { repository.seedReferenceData() }

    @Test
    fun a_card_payment_offers_only_cash_and_bank_sources_and_is_one_transfer() {
        val suffix = UUID.randomUUID().toString().take(6)
        val card = account("Card $suffix", "CREDIT_CARD", -20_000)
        val investment = account("Fund $suffix", "INVESTMENT", 500_000)
        val cash = account("Wallet $suffix", "CASH", 100_000)
        runBlocking { repository.setPaymentSourceBalances(100_000, 0, 5_000) }
        var saved = 0
        compose.setContent {
            MizanTheme {
                V2EntryScreen(
                    repository = repository,
                    initialKind = "TRANSFER",
                    lastAccountId = investment,
                    hideAmounts = false,
                    presetTransferTargetId = card,
                    onDone = { saved++ },
                )
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Wallet $suffix").fetchSemanticsNodes().isNotEmpty() }
        scrollTo("To account")
        assertEquals(0, compose.onAllNodesWithText("Fund $suffix").fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodesWithText("Card $suffix").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Swap from and to").fetchSemanticsNodes().size)
        tap("Wallet $suffix")
        tap("1")
        tap("0")
        compose.onNodeWithText("Save", useUnmergedTree = true).performClick()
        compose.waitUntil(10_000) { saved == 1 }

        val records =
            runBlocking { repository.observeRecentRecords(20).first() }.filter { it.accountId == card || it.accountId == cash }
        assertEquals(1, records.map { it.id }.distinct().size)
        val record = runBlocking { requireNotNull(dependencies.database().ledgerDao().findTransaction(records.first().id)) }
        assertEquals("TRANSFER", record.kind)
        assertEquals(true, record.isCardPayment)
        val balances = runBlocking { repository.observeAllAccountBalances().first() }
        // The card owed 200.00 and now owes 190.00.
        assertEquals(-19_000L, balances.first { it.accountId == card }.let { it.openingMinor + it.entryMinor })
        assertEquals(-1_000L, balances.first { it.accountId == cash }.entryMinor)
        val tracker = runBlocking { requireNotNull(repository.observePaymentSourceBalances().first()) }
        assertEquals(99_000L, tracker.cashMinor)
        assertEquals(4_000L, tracker.creditOwedMinor)
    }

    @Test
    fun moving_more_than_a_side_holds_shows_an_error_and_cannot_be_saved() {
        runBlocking { repository.setPaymentSourceBalances(2_000, 5_000, 0) }
        compose.setContent {
            MizanTheme { PaymentSourceBalancesCard(repository, PaymentSourceBalanceEntity(cashMinor = 2_000, bankMinor = 5_000), 0, false) }
        }
        compose.onNodeWithText("Move between cash & bank").performClick()
        val action = compose.onNodeWithText("Withdraw from bank to cash")
        action.assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("50.01")
        compose.onNodeWithText("That is more than the Bank balance.").assertExists()
        action.assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("50")
        action.assertIsEnabled()
        action.performClick()
        compose.waitUntil(10_000) {
            runBlocking { repository.observePaymentSourceBalances().first()?.cashMinor == 7_000L }
        }
        assertEquals(0L, runBlocking { repository.observePaymentSourceBalances().first()?.bankMinor })
    }

    @Test
    fun a_new_account_can_be_left_out_of_reconciliation() {
        val name = "Cash box ${UUID.randomUUID().toString().take(6)}"
        var savedId: String? = null
        compose.setContent { MizanTheme { V2AccountForm(repository, null, onSaved = { savedId = it }, onBack = {}) } }
        compose.onNode(hasSetTextAction() and hasText("Name")).performTextInput(name)
        val label = "Include in Cash/Bank/Card reconciliation"
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription(label))
        compose.onNodeWithContentDescription(label).performClick()
        compose.onNodeWithText("Save account", useUnmergedTree = true).performClick()
        compose.waitUntil(10_000) { savedId != null }
        val account = runBlocking { repository.observeAccounts().first().first { it.id == savedId } }
        assertEquals(false, account.includeInSourceReconciliation)
    }

    private fun account(
        name: String,
        type: String,
        openingMinor: Long,
    ) = runBlocking {
        repository.saveAccount(
            id = UUID.randomUUID().toString(),
            name = name,
            type = type,
            color = "#3A924F",
            icon = "account_balance_wallet",
            currency = "EGP",
            openingMinor = openingMinor,
        )
    }

    /** Forms are lazy lists: a row below the fold does not exist until the list scrolls to it. */
    private fun scrollTo(text: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    private fun tap(text: String) {
        scrollTo(text)
        compose.onNodeWithText(text, useUnmergedTree = true).performClick()
    }
}
