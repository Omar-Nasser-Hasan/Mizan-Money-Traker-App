// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mizan.data.repository.MizanRepository
import app.mizan.di.RepositoryEntryPoint
import app.mizan.ui.v2.theme.MizanTheme
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Forms keep Save in a fixed bottom bar and every chip row scrolls sideways, at the default size and at 1.3x font. */
@RunWith(AndroidJUnit4::class)
class V2FormBottomBarInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    private val dependencies: RepositoryEntryPoint by lazy {
        EntryPointAccessors.fromApplication(ApplicationProvider.getApplicationContext(), RepositoryEntryPoint::class.java)
    }
    private val repository: MizanRepository get() = dependencies.repository()

    private fun account(name: String): String =
        runBlocking {
            repository.seedReferenceData()
            repository.saveAccount(name = name, type = "CASH", color = "#F2B84B", icon = "wallet", currency = "EGP", openingMinor = 10_000)
        }

    private fun show(
        fontScale: Float,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                MizanTheme { Box(Modifier.fillMaxSize()) { content() } }
            }
        }
    }

    private fun entry(
        fontScale: Float,
        accountId: String,
    ) = show(fontScale) { V2EntryScreen(repository, "EXPENSE", accountId, hideAmounts = false, onDone = {}) }

    @Test
    fun entry_save_actions_are_visible_without_scrolling() {
        val accountId = account("Bar ${UUID.randomUUID()}")
        entry(1f, accountId)
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Save", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Save", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Save and add another", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun entry_save_actions_are_visible_at_large_font() {
        val accountId = account("Bar ${UUID.randomUUID()}")
        entry(1.3f, accountId)
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Save", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Save", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Save and add another", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun the_last_line_of_a_long_form_ends_above_the_bar_at_large_font() {
        val from = account("Bar from ${UUID.randomUUID()}")
        val to =
            runBlocking {
                repository.saveAccount(
                    name = "Bar to ${UUID.randomUUID()}",
                    type = "CASH",
                    color = "#F2B84B",
                    icon = "wallet",
                    currency = "USD",
                    openingMinor = 0,
                    buckets = mapOf("USD" to 0L),
                )
            }
        show(1.3f) { V2EntryScreen(repository, "TRANSFER", from, hideAmounts = false, presetTransferTargetId = to, onDone = {}) }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Not income or expense").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Not income or expense").performScrollTo()
        val lastLine = compose.onNodeWithText("Not income or expense").fetchSemanticsNode().boundsInRoot
        val saveTop =
            compose
                .onNodeWithText("Save", useUnmergedTree = true)
                .fetchSemanticsNode()
                .boundsInRoot.top
        assertTrue("last line bottom ${lastLine.bottom} must be above the Save bar top $saveTop", lastLine.bottom <= saveTop)
        compose.onNodeWithText("Not income or expense").assertIsDisplayed()
    }

    @Test
    fun goal_form_save_is_visible_at_large_font() {
        runBlocking { repository.seedReferenceData() }
        show(1.3f) { V2GoalForm(repository, null, false, {}, {}) }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Create goal", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Create goal", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun planned_payment_form_keeps_its_note_and_save_in_view() {
        runBlocking { repository.seedReferenceData() }
        show(1.3f) { V2PlannedPaymentForm(repository, null, {}, {}) }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Save planned payment", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Planned payments never post automatically", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Save planned payment", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun a_row_of_twelve_account_chips_can_be_scrolled_to_its_last_chip() {
        val stamp = UUID.randomUUID().toString().take(6)
        val ids = (1..12).map { index -> account("Chip $stamp ${"%02d".format(index)}") }
        runBlocking { repository.setLastUsedAccountId(ids.first()) }
        entry(1f, ids.first())
        val last = "Chip $stamp 12"
        compose.waitUntil(10_000) { compose.onAllNodesWithText(last, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        // The form scrolls up and down; only the chip row scrolls sideways, so bring the row on screen first.
        compose.onNodeWithText("Category", useUnmergedTree = true).performScrollTo()
        compose.onNodeWithText(last, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun category_sheet_opens_expanded_with_every_row_reachable() {
        val accountId = account("Sheet ${UUID.randomUUID()}")
        entry(1f, accountId)
        compose.waitUntil(
            10_000,
        ) { compose.onAllNodesWithText("Browse all categories", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Browse all categories", useUnmergedTree = true).performScrollTo().performClick()
        compose.waitUntil(
            10_000,
        ) { compose.onAllNodesWithText("All categories", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("All categories", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Create category", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Choose category", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }
}
