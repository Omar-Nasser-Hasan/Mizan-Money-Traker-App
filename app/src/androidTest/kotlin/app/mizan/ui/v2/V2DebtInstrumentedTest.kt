// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import android.content.ContentValues
import android.graphics.Bitmap
import android.provider.MediaStore
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import app.mizan.data.db.DebtEntity
import app.mizan.data.db.FxRateEntity
import app.mizan.data.repository.DeletedDebtUndo
import app.mizan.di.RepositoryEntryPoint
import app.mizan.ui.v2.theme.MizanTheme
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class V2DebtInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val dependencies by lazy {
        EntryPointAccessors.fromApplication(ApplicationProvider.getApplicationContext(), RepositoryEntryPoint::class.java)
    }
    private val repository by lazy { dependencies.repository() }
    private val database by lazy { dependencies.database() }

    // Each test owns its person, so debts left by earlier tests in the shared database never match.
    private val nadia = "P10 Nadia ${UUID.randomUUID()}"

    @Test fun populated_debts_screen_shows_both_summary_and_person() {
        keepOnly(seedDebt())
        compose.setContent { MizanTheme { V2DebtsScreen(repository, false, {}) } }
        compose.onNodeWithText("You are owed").assertIsDisplayed()
        compose.onNodeWithText(nadia).assertIsDisplayed()
        saveCapture("debts.png")
    }

    @Test fun new_debt_form_shows_lending_semantics() {
        runBlocking { repository.seedReferenceData() }
        compose.setContent { MizanTheme { V2DebtForm(repository, null, {}, {}, onDeleted = {}) } }
        val note = "Lending moves cash out of the account and creates something owed to you. It isn't an expense."
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(note))
        compose.onNodeWithText(note).assertIsDisplayed()
        compose.onNodeWithText("Save debt").assertIsDisplayed()
        saveCapture("new-debt.png")
    }

    @Test fun an_active_debt_card_has_a_remind_button_that_schedules_the_reminder() {
        val id = seedDebt()
        keepOnly(id)
        compose.setContent { MizanTheme { V2DebtsScreen(repository, false, {}) } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(nadia).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Add repayment", useUnmergedTree = true).assertIsDisplayed()

        compose.onNodeWithText("Remind", useUnmergedTree = true).performClick()

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        compose.waitUntil(10_000) {
            WorkManager
                .getInstance(context)
                .getWorkInfosForUniqueWork("debt-reminder-$id")
                .get()
                .isNotEmpty()
        }
    }

    @Test fun a_repaid_debt_card_has_no_remind_button() {
        val id = seedDebt()
        keepOnly(id)
        runBlocking { repository.repayDebt(id, 20_000) }
        compose.setContent { MizanTheme { V2DebtsScreen(repository, false, {}) } }
        compose.onNodeWithText("Closed").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText(nadia).fetchSemanticsNodes().isNotEmpty() }

        assertEquals(0, compose.onAllNodesWithText("Remind", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Add repayment", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test fun edit_debt_form_loads_saved_person_and_principal() {
        val id = seedDebt()
        compose.setContent { MizanTheme { V2DebtForm(repository, id, {}, {}, onDeleted = {}) } }
        compose.waitForIdle()
        compose.onNodeWithText("Save changes").assertIsDisplayed()
        compose.onNodeWithText(nadia).assertIsDisplayed()
        saveCapture("edit-debt.png")
    }

    @Test fun deleting_a_debt_closes_the_form_and_save_cannot_run_again() {
        val id = seedDebt()
        val deleted = mutableListOf<DeletedDebtUndo>()
        compose.setContent { MizanTheme { V2DebtForm(repository, id, {}, {}, onDeleted = { deleted += it }) } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(nadia).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Delete debt").assertIsDisplayed().performClick()
        compose.onNodeWithText("Delete debt, keep records").assertIsDisplayed()
        compose.onNodeWithText("Delete debt and records").performClick()

        compose.waitUntil(10_000) { deleted.isNotEmpty() }
        compose.onNodeWithText("Save changes").assertIsNotEnabled()
        assertEquals("DELETED", runBlocking { requireNotNull(repository.debt(id)).status })
    }

    @Test fun saving_a_debt_again_without_changes_leaves_cash_and_bank_unchanged() {
        val id = seedDebt()
        val before = runBlocking { balances() }
        var saved = 0
        compose.setContent { MizanTheme { V2DebtForm(repository, id, { saved++ }, {}, onDeleted = {}) } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(nadia).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Save changes").performClick()

        compose.waitUntil(10_000) { saved == 1 }
        assertEquals(before, runBlocking { balances() })
    }

    @Test fun a_three_decimal_debt_loads_with_its_real_decimals() {
        val id =
            runBlocking {
                repository.seedReferenceData()
                database.fxRateDao().upsertAll(listOf(FxRateEntity("2026-01-01", "KWD", "160", "TEST", 1)))
                val account =
                    repository.saveAccount(
                        name = "KWD debt cash ${UUID.randomUUID()}",
                        type = "CASH",
                        color = "#D8AF5A",
                        icon = "wallet",
                        currency = "KWD",
                        openingMinor = 500_000,
                    )
                val id = "kwd-debt-${UUID.randomUUID()}"
                repository.saveDebt(DebtEntity(id, "KWD Omar", "LENT", "KWD", account, 1_234, LocalDate.now().toString()))
                id
            }
        var saved = 0
        compose.setContent { MizanTheme { V2DebtForm(repository, id, { saved++ }, {}, onDeleted = {}) } }

        compose.waitUntil(10_000) { compose.onAllNodesWithText("1.234").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Save changes").performClick()
        compose.waitUntil(10_000) { saved == 1 }
        assertEquals(1_234L, runBlocking { requireNotNull(repository.debt(id)).principalMinor })
    }

    @Test fun a_deleted_debt_is_not_listed_as_upcoming_on_home() {
        val deletedId = seedDebt("Upcoming deleted", dueInDays = 0)
        seedDebt("Upcoming kept", dueInDays = 0)
        runBlocking { repository.deleteDebt(deletedId, keepRecords = false) }
        compose.setContent { MizanTheme { V2HomeScreen(repository, false, {}) } }
        compose.waitForIdle()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("home-ready").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("home-ready").performScrollToNode(hasText("Upcoming kept"))

        compose.onNodeWithText("Upcoming kept").assertIsDisplayed()
        compose.onNodeWithText("Upcoming deleted").assertDoesNotExist()
    }

    private suspend fun balances() = repository.observePaymentSourceBalances().first().let { it.cash("EGP") to it.bank("EGP") }

    /**
     * Debts left by earlier tests in the shared database would add their own buttons to the list. Their records go to Trash with them:
     * keeping the records would leave repayments with no debt behind for every later test.
     */
    private fun keepOnly(id: String) =
        runBlocking {
            repository
                .observeAllDebts()
                .first()
                .filter {
                    it.id != id && it.status != "DELETED"
                }.forEach { repository.deleteDebt(it.id, keepRecords = false) }
        }

    private fun seedDebt(
        person: String = nadia,
        dueInDays: Long = 5,
    ): String =
        runBlocking {
            repository.seedReferenceData()
            val account =
                repository
                    .observeAccounts()
                    .first()
                    .firstOrNull { it.defaultCurrency == "EGP" }
                    ?.id ?: repository.saveAccount(
                    name = "P10 debt cash",
                    type = "CASH",
                    color = "#D8AF5A",
                    icon = "wallet",
                    currency = "EGP",
                    openingMinor = 500_000,
                )
            val id = "p10-debt-${UUID.randomUUID()}"
            repository.saveDebt(
                DebtEntity(
                    id,
                    person,
                    "LENT",
                    "EGP",
                    account,
                    20_000,
                    LocalDate.now().toString(),
                    LocalDate.now().plusDays(dueInDays).toString(),
                    "Travel loan",
                ),
            )
            id
        }

    private fun saveCapture(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val values =
            ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MizanP10")
            }
        val uri = requireNotNull(context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        requireNotNull(context.contentResolver.openOutputStream(uri)).use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
    }
}
