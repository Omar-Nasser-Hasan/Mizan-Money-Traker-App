// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mizan.data.db.BudgetEntity
import app.mizan.data.db.FxRateEntity
import app.mizan.data.repository.MizanRepository
import app.mizan.di.RepositoryEntryPoint
import app.mizan.ui.v2.theme.MizanTheme
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Amounts that screens used to print as raw numbers now follow Hide amounts. */
@RunWith(AndroidJUnit4::class)
class V2HideAmountsInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    private val dependencies: RepositoryEntryPoint by lazy {
        EntryPointAccessors.fromApplication(ApplicationProvider.getApplicationContext(), RepositoryEntryPoint::class.java)
    }
    private val repository: MizanRepository get() = dependencies.repository()
    private val today: LocalDate = LocalDate.now(ZoneId.of("Africa/Cairo"))

    private fun texts(token: String): List<String> =
        compose
            .onAllNodesWithText(token, substring = true, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .flatMap { node ->
                node.config
                    .getOrNull(SemanticsProperties.Text)
                    .orEmpty()
                    .map { it.text }
            }

    private fun account(
        name: String,
        openingMinor: Long,
        buckets: Map<String, Long> = mapOf("EGP" to openingMinor),
        currency: String = "EGP",
    ): String =
        runBlocking {
            repository.seedReferenceData()
            repository.saveAccount(
                name = name,
                type = "CASH",
                color = "#3A924F",
                icon = "wallet",
                currency = currency,
                openingMinor = openingMinor,
                buckets = buckets,
            )
        }

    /** Wealth is a lazy list: the card does not exist until the list scrolls to it. */
    private fun showOtherCurrencies() {
        compose.waitUntil(15_000) {
            runCatching {
                compose
                    .onAllNodes(
                        hasScrollToNodeAction(),
                    ).onFirst()
                    .performScrollToNode(hasText("Other currencies"))
            }.isSuccess &&
                texts("Stale feed").isNotEmpty()
        }
    }

    @Test
    fun transfer_market_suggestion_follows_hide_amounts() {
        val hidden = mutableStateOf(true)
        runBlocking {
            repository.seedReferenceData()
            dependencies.database().fxRateDao().upsertAll(
                listOf(FxRateEntity(today.toString(), "USD", "50", "Suggestion test", System.currentTimeMillis())),
            )
        }
        val from = account("Suggest from ${UUID.randomUUID()}", 900_000)
        val to = account("Suggest to ${UUID.randomUUID()}", 0, mapOf("USD" to 0L), "USD")
        compose.setContent {
            MizanTheme { V2EntryScreen(repository, "TRANSFER", from, hideAmounts = hidden.value, presetTransferTargetId = to, onDone = {}) }
        }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasSetTextAction() and hasContentDescription("Amount or calculation")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasSetTextAction() and hasContentDescription("Amount or calculation")).performTextInput("5000")
        compose.waitUntil(10_000) { texts("market suggestion").isNotEmpty() }
        compose.waitUntil(10_000) { texts("market suggestion").none { it.contains("unavailable") } }
        assertTrue(texts("market suggestion").all { it.contains("••••") })
        assertTrue(texts("market suggestion").none { line -> line.any(Char::isDigit) && line.contains("100") })

        compose.runOnIdle { hidden.value = false }
        compose.waitUntil(10_000) { texts("market suggestion").any { it.contains("USD 100.00") } }
    }

    @Test
    fun entry_budget_line_follows_hide_amounts() {
        val hidden = mutableStateOf(true)
        val name =
            "Budget " +
                UUID
                    .randomUUID()
                    .toString()
                    .filter(Char::isLetter)
                    .take(8)
        runBlocking {
            repository.seedReferenceData()
            repository.saveBudget(BudgetEntity(UUID.randomUUID().toString(), name, "ALL", "", "MONTHLY", null, null, 123_456, "NONE"))
        }
        val accountId = account("Budget account ${UUID.randomUUID()}", 100_000)
        compose.setContent { MizanTheme { V2EntryScreen(repository, "EXPENSE", accountId, hideAmounts = hidden.value, onDone = {}) } }
        compose.waitUntil(10_000) { texts(name).isNotEmpty() }
        assertTrue(texts(name).all { it.contains("••••") && it.removePrefix(name).none(Char::isDigit) })

        compose.runOnIdle { hidden.value = false }
        compose.waitUntil(10_000) { texts(name).any { it.contains("EGP") && it.removePrefix(name).any(Char::isDigit) } }
    }

    @Test
    fun debt_settlement_account_chip_follows_hide_amounts() {
        val hidden = mutableStateOf(true)
        val name = "Settle " + UUID.randomUUID().toString().filter(Char::isLetter)
        account(name, 123_456)
        compose.setContent { MizanTheme { V2DebtForm(repository, null, {}, {}, hidden.value, {}) } }
        compose.waitUntil(10_000) { texts(name).isNotEmpty() }
        assertFalse(texts(name).any { it.contains("1,234.56") || it.contains("1234.56") })
        assertTrue(texts(name).all { it.contains("••••") })

        compose.runOnIdle { hidden.value = false }
        compose.waitUntil(10_000) { texts(name).any { it.contains("EGP 1,234.56") } }
    }

    @Test
    fun other_currency_rows_show_the_rate_date_source_and_a_stale_mark() {
        val hidden = mutableStateOf(true)
        val rateDate = today
        val name = "Stale rate " + UUID.randomUUID().toString().filter(Char::isLetter)
        runBlocking {
            repository.seedReferenceData()
            dependencies.database().fxRateDao().upsertAll(
                listOf(FxRateEntity(rateDate.toString(), "SAR", "13", "Stale feed", System.currentTimeMillis() - 72 * 3_600_000L)),
            )
        }
        account(name, 0, mapOf("SAR" to 123_456L))
        compose.setContent { MizanTheme { V2WealthScreen(rememberWealthViewModel(repository), hidden.value, {}, {}, {}) } }
        showOtherCurrencies()
        val line = texts("Stale feed").first { it.contains(rateDate.toString()) }
        assertTrue(line.contains("72 h old") && line.contains("stale"))
        assertFalse(texts("1,234.56").isNotEmpty())

        compose.runOnIdle { hidden.value = false }
        compose.waitUntil(10_000) { texts("SAR 1,234.56").isNotEmpty() }
    }
}
