// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mizan.data.db.FxRateEntity
import app.mizan.data.db.PlannedPaymentEntity
import app.mizan.data.egpTracker
import app.mizan.data.repository.MizanRepository
import app.mizan.di.RepositoryEntryPoint
import app.mizan.domain.ledger.ExpenseRequest
import app.mizan.domain.ledger.IncomeRequest
import app.mizan.domain.ledger.LedgerService
import app.mizan.domain.ledger.PaymentType
import app.mizan.domain.ledger.TransferRequest
import app.mizan.ui.v2.theme.MizanTheme
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** Exercises the actual Compose entry flow against the app's Room database. */
@RunWith(AndroidJUnit4::class)
class V2ExpenseEntryInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    private val dependencies: RepositoryEntryPoint by lazy {
        EntryPointAccessors.fromApplication(
            ApplicationProvider.getApplicationContext(),
            RepositoryEntryPoint::class.java,
        )
    }
    private val repository get() = dependencies.repository()
    private val database get() = dependencies.database()
    private lateinit var accountId: String
    private lateinit var accountName: String

    @Before
    fun seedEntryData() {
        runBlocking {
            repository.seedReferenceData()
            accountName = "Tap test ${UUID.randomUUID()}"
            accountId =
                repository.saveAccount(
                    name = accountName,
                    type = "CASH",
                    color = "#F2B84B",
                    icon = "wallet",
                    currency = "EGP",
                    openingMinor = 0,
                )
            repository.setLastUsedAccountId(accountId)
        }
    }

    @Test
    fun expense_uses_three_primary_actions_and_persists_one_negative_entry() {
        val completed = AtomicInteger()
        compose.setContent {
            MizanTheme {
                V2EntryScreen(repository, "EXPENSE", accountId, hideAmounts = false, onDone = { completed.incrementAndGet() })
            }
        }

        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText("Groceries", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        var primaryActions = 0

        fun tap(label: String) {
            primaryActions++
            val node = compose.onNodeWithText(label, substring = false, useUnmergedTree = true)
            if (label != "Save") node.performScrollTo()
            node.performClick()
        }

        // The defined three conceptual actions are amount, category, then Save. Calculator digits
        // are deliberately represented by one amount interaction, as documented in the product spec.
        tap("1")
        tap("Groceries")
        // Account chips scroll sideways, so performScrollTo moves only that row; the form scrolls to the warning below it first.
        compose
            .onNodeWithText("$accountName will go below zero. Allowed", substring = false, useUnmergedTree = true)
            .performScrollTo()
        compose.onNodeWithText(accountName, substring = false, useUnmergedTree = true).performScrollTo()
        compose.onNodeWithText(accountName, substring = false, useUnmergedTree = true).assertIsDisplayed()
        compose
            .onNodeWithText("$accountName will go below zero. Allowed", substring = false, useUnmergedTree = true)
            .assertIsDisplayed()
        assertTrue(
            runBlocking {
                database
                    .ledgerDao()
                    .observeRecent(100)
                    .first()
                    .none { it.accountId == accountId }
            },
        )
        tap("Save")

        compose.waitUntil(timeoutMillis = 10_000) { completed.get() == 1 }
        assertEquals(3, primaryActions)
        val inserted =
            runBlocking {
                database
                    .ledgerDao()
                    .observeRecent(100)
                    .first()
                    .single { it.accountId == accountId && it.kind == "EXPENSE" && it.amountMinor == -100L }
            }
        val rows = runBlocking { database.ledgerDao().observeRowsForTransaction(inserted.id).first() }
        assertEquals("EXPENSE", inserted.kind)
        assertEquals(-100L, rows.single().amountMinor)
        assertEquals(-100L, rows.single().baseMinor)
    }

    @Test
    fun two_taps_on_save_in_one_frame_post_one_record_and_move_the_tracker_once() {
        val before = runBlocking { repository.observePaymentSourceBalances().first().cash("EGP") }
        val completed = AtomicInteger()
        compose.setContent {
            MizanTheme {
                V2EntryScreen(repository, "EXPENSE", accountId, hideAmounts = false, onDone = { completed.incrementAndGet() })
            }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText("Groceries", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("7", useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("Groceries", useUnmergedTree = true).performScrollTo().performClick()
        val click =
            compose
                .onNode(
                    hasText("Save") and
                        androidx.compose.ui.test
                            .hasClickAction(),
                ).fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsActions.OnClick]
                .action
        compose.runOnUiThread {
            requireNotNull(click).invoke()
            click.invoke()
        }

        compose.waitUntil(timeoutMillis = 10_000) { completed.get() >= 1 }
        val posted =
            runBlocking {
                database
                    .ledgerDao()
                    .observeRecent(100)
                    .first()
                    .filter { it.accountId == accountId && it.kind == "EXPENSE" }
            }
        assertEquals(1, posted.size)
        assertEquals(before - 700L, runBlocking { repository.observePaymentSourceBalances().first().cash("EGP") })
    }

    @Test
    fun paying_by_card_preserves_the_selected_allocation_account_and_only_increases_card_owed() {
        runBlocking { repository.setPaymentSourceBalances(egpTracker(50_000, 70_000, 0)) }
        val beforeAccountBalance =
            runBlocking {
                database.ledgerDao().observeAllAccountBalances().first().filter { it.accountId == accountId }.sumOf {
                    it.openingMinor + it.entryMinor
                }
            }
        val completed = AtomicInteger()
        compose.setContent {
            MizanTheme {
                V2EntryScreen(repository, "EXPENSE", accountId, hideAmounts = false, onDone = { completed.incrementAndGet() })
            }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(accountName).fetchSemanticsNodes().isNotEmpty()
        }
        listOf("Debit card", "Cash", "Credit card").forEach { method ->
            compose.onNodeWithText(method).performScrollTo().performClick()
            compose.onNodeWithText(accountName).performScrollTo().assertIsDisplayed()
        }
        compose.onNodeWithText("1", substring = false, useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("Groceries", substring = false, useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("Save", substring = false, useUnmergedTree = true).performClick()
        compose.waitUntil(timeoutMillis = 10_000) { completed.get() == 1 }
        runBlocking {
            val inserted =
                database.ledgerDao().observeRecent(100).first().single {
                    it.accountId == accountId && it.kind == "EXPENSE"
                }
            assertEquals("CREDIT", inserted.paymentType)
            assertEquals(-100L, inserted.amountMinor)
            val totals = repository.observePaymentSourceBalances().first()
            assertEquals(50_000L, totals.cash("EGP"))
            assertEquals(70_000L, totals.bank("EGP"))
            assertEquals(100L, totals.creditOwedMinor)
            val accountBalance =
                database.ledgerDao().observeAllAccountBalances().first().filter { it.accountId == accountId }.sumOf {
                    it.openingMinor + it.entryMinor
                }
            assertEquals(beforeAccountBalance - 100L, accountBalance)
        }
    }

    @Test
    fun debit_expense_reduces_only_the_bank_source_total() {
        runBlocking { repository.setPaymentSourceBalances(egpTracker(200_000, 300_000, 40_000)) }
        val completed = AtomicInteger()
        compose.setContent {
            MizanTheme {
                V2EntryScreen(repository, "EXPENSE", accountId, hideAmounts = false, onDone = { completed.incrementAndGet() })
            }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(accountName).fetchSemanticsNodes().isNotEmpty()
        }
        tapInList("Debit card")
        tapInList("1")
        tapInList("Groceries")
        compose.onNodeWithText("Save", useUnmergedTree = true).performClick()
        compose.waitUntil(timeoutMillis = 10_000) { completed.get() == 1 }

        val totals = runBlocking { repository.observePaymentSourceBalances().first() }
        assertEquals(200_000L, totals.cash("EGP"))
        assertEquals(299_900L, totals.bank("EGP"))
        assertEquals(40_000L, totals.creditOwedMinor)
    }

    @Test
    fun category_picker_is_reachable_below_the_quick_category_chips() {
        compose.setContent {
            MizanTheme {
                V2EntryScreen(repository, "EXPENSE", accountId, hideAmounts = false, onDone = {})
            }
        }

        compose.onNodeWithText("Browse all categories").performScrollTo().performClick()
        // The sheet opens half expanded, so the user drags it up by its handle before scrolling its list.
        val titleTop =
            compose
                .onNodeWithText("Choose category")
                .fetchSemanticsNode()
                .boundsInRoot.top
        compose.onAllNodes(isRoot()).onLast().performTouchInput { swipe(Offset(centerX, titleTop - 40f), Offset(centerX, 200f), 400) }
        compose.onNodeWithText("All categories").performScrollTo().assertIsDisplayed()
        // Parent categories in the list carry a "› " marker.
        compose.onNodeWithText("› Others").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun payment_source_totals_follow_confirmed_records_and_manual_edits_do_not_change_accounts() {
        val bankId =
            runBlocking {
                repository.saveAccount(
                    name = "Source bank ${UUID.randomUUID()}",
                    type = "BANK",
                    color = "#537A9A",
                    icon = "bank",
                    currency = "EGP",
                    openingMinor = 0,
                )
            }
        val cardId =
            runBlocking {
                repository.saveAccount(
                    name = "Source card ${UUID.randomUUID()}",
                    type = "CREDIT_CARD",
                    color = "#537A9A",
                    icon = "card",
                    currency = "EGP",
                    openingMinor = 0,
                    creditLimitMinor = 100_000,
                )
            }
        val today = LocalDate.now(ZoneId.of("Africa/Cairo"))
        val accountTotal = {
            runBlocking {
                database.ledgerDao().observeAllAccountBalances().first().filter { it.accountId == accountId }.sumOf {
                    it.openingMinor + it.entryMinor
                }
            }
        }
        val beforeAccountBalance = accountTotal()
        runBlocking {
            repository.setPaymentSourceBalances(egpTracker(50_000, 70_000, 30_000))
            assertEquals(beforeAccountBalance, accountTotal())
            val service = LedgerService()
            repository.post(
                service.postExpense(
                    ExpenseRequest(
                        accountId,
                        "EGP",
                        100,
                        2,
                        BigDecimal.ONE,
                        MizanRepository.UNCATEGORIZED_ID,
                        Instant.now(),
                        today,
                        paymentType = PaymentType.CASH,
                    ),
                ),
            )
            repository.post(
                service.postIncome(
                    IncomeRequest(bankId, "EGP", 5_000, 2, BigDecimal.ONE, Instant.now(), today, paymentType = PaymentType.DEBIT),
                ),
            )
            repository.post(
                service.postExpense(
                    ExpenseRequest(
                        cardId,
                        "EGP",
                        20_000,
                        2,
                        BigDecimal.ONE,
                        MizanRepository.UNCATEGORIZED_ID,
                        Instant.now(),
                        today,
                        paymentType = PaymentType.CREDIT,
                    ),
                ),
            )
            repository.post(
                service.postTransfer(
                    TransferRequest(
                        bankId,
                        "EGP",
                        1_000,
                        2,
                        BigDecimal.ONE,
                        cardId,
                        "EGP",
                        1_000,
                        2,
                        BigDecimal.ONE,
                        Instant.now(),
                        today,
                    ),
                ),
            )
        }
        val totals = runBlocking { repository.observePaymentSourceBalances().first() }
        assertEquals(49_900L, totals.cash("EGP"))
        assertEquals(74_000L, totals.bank("EGP"))
        assertEquals(49_000L, totals.creditOwedMinor)
    }

    @Test
    fun duplicate_expense_displays_warning_without_posting() {
        runBlocking {
            val first =
                app.mizan.domain.ledger.LedgerService().postExpense(
                    app.mizan.domain.ledger.ExpenseRequest(
                        accountId = accountId,
                        currency = "EGP",
                        amountMinor = 100,
                        currencyDecimals = 2,
                        rateToBase = java.math.BigDecimal.ONE,
                        categoryId = "groceries",
                        bookedAt = java.time.Instant.now(),
                        bookedDate = java.time.LocalDate.now(java.time.ZoneId.of("Africa/Cairo")),
                    ),
                )
            repository.post(first)
        }
        val completed = AtomicInteger()
        compose.setContent {
            MizanTheme {
                V2EntryScreen(repository, "EXPENSE", accountId, hideAmounts = false, onDone = { completed.incrementAndGet() })
            }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText("Groceries", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("1", useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("Groceries", useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("Save", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Possible duplicate", substring = true, useUnmergedTree = true).assertIsDisplayed()
        assertEquals(0, completed.get())
        assertTrue(
            runBlocking {
                database
                    .ledgerDao()
                    .observeRecent(100)
                    .first()
                    .count { it.accountId == accountId && it.kind == "EXPENSE" && it.amountMinor == -100L } == 1
            },
        )
    }

    @Test
    fun edit_mode_prefills_and_replaces_the_original_record_as_edit_history() {
        val original =
            runBlocking {
                val posting =
                    app.mizan.domain.ledger.LedgerService().postExpense(
                        app.mizan.domain.ledger.ExpenseRequest(
                            accountId = accountId,
                            currency = "EGP",
                            amountMinor = 100,
                            currencyDecimals = 2,
                            rateToBase = java.math.BigDecimal.ONE,
                            categoryId = "groceries",
                            bookedAt = java.time.Instant.now(),
                            bookedDate = java.time.LocalDate.now(java.time.ZoneId.of("Africa/Cairo")),
                        ),
                    )
                repository.post(posting)
                posting
            }
        val completed = AtomicInteger()
        compose.setContent {
            MizanTheme {
                V2EntryScreen(
                    repository = repository,
                    initialKind = "EXPENSE",
                    lastAccountId = accountId,
                    hideAmounts = false,
                    editTransactionId = original.transaction.id,
                    onDone = { completed.incrementAndGet() },
                )
            }
        }

        compose.waitUntil(timeoutMillis = 10_000) {
            compose
                .onAllNodesWithContentDescription("EGP − 1.00", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithText("Save", useUnmergedTree = true).performClick()
        compose.waitUntil(timeoutMillis = 10_000) { completed.get() == 1 }

        val current =
            runBlocking {
                database
                    .ledgerDao()
                    .observeRecent(100)
                    .first()
                    .single { it.accountId == accountId }
            }
        assertEquals("EXPENSE", current.kind)
        assertEquals(-100L, runBlocking { database.ledgerDao().observeRowsForTransaction(current.id).first() }.single().amountMinor)
        // The original is edit history: replaced by the new record, and not listed in Trash.
        assertEquals(current.id, runBlocking { database.ledgerDao().findDeletedTransaction(original.transaction.id) }?.replacedById)
        assertTrue(
            runBlocking {
                database
                    .ledgerDao()
                    .observeTrash()
                    .first()
                    .none { it.id == original.transaction.id }
            },
        )
    }

    @Test
    fun editing_a_record_keeps_its_currency_instead_of_the_account_default() {
        val (account, original) =
            runBlocking {
                val account = twoCurrencyAccount()
                val posting =
                    LedgerService().postExpense(
                        ExpenseRequest(account, "USD", 500, 2, BigDecimal("50"), "groceries", Instant.now(), today()),
                    )
                repository.post(posting)
                account to posting.transaction.id
            }
        val completed = AtomicInteger()
        compose.setContent {
            MizanTheme {
                V2EntryScreen(repository, "EXPENSE", account, false, editTransactionId = original, onDone = { completed.incrementAndGet() })
            }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithContentDescription("USD − 5.00", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Save", useUnmergedTree = true).performClick()
        compose.waitUntil(timeoutMillis = 10_000) { completed.get() == 1 }

        assertEquals(listOf("USD" to -500L), runBlocking { entriesOf(account) })
    }

    @Test
    fun a_planned_payment_keeps_its_currency_instead_of_the_account_default() {
        val (account, planned) =
            runBlocking {
                val account = twoCurrencyAccount()
                database.fxRateDao().upsertAll(listOf(FxRateEntity("2026-01-01", "USD", "50", "TEST", 1)))
                val id = "planned-usd-${UUID.randomUUID()}"
                repository.savePlannedPayment(
                    PlannedPaymentEntity(
                        id,
                        "EXPENSE",
                        "USD subscription",
                        "groceries",
                        account,
                        null,
                        "USD",
                        700,
                        null,
                        "CASH",
                        "MONTHLY",
                        1,
                        today().toString(),
                        null,
                        0,
                    ),
                )
                account to id
            }
        val completed = AtomicInteger()
        compose.setContent {
            MizanTheme {
                V2EntryScreen(repository, "EXPENSE", account, false, plannedPaymentId = planned, onDone = { completed.incrementAndGet() })
            }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithContentDescription("USD − 7.00", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Save", useUnmergedTree = true).performClick()
        compose.waitUntil(timeoutMillis = 10_000) { completed.get() == 1 }

        assertEquals(listOf("USD" to -700L), runBlocking { entriesOf(account) })
    }

    /** Entry is a lazy list: a row below the fold does not exist until the list scrolls to it. */
    private fun tapInList(text: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
        compose.onNodeWithText(text, useUnmergedTree = true).performClick()
    }

    private suspend fun twoCurrencyAccount(): String =
        repository.saveAccount(
            name = "Two currencies ${UUID.randomUUID()}",
            type = "CASH",
            color = "#F2B84B",
            icon = "wallet",
            currency = "EGP",
            openingMinor = 0,
            buckets = mapOf("EGP" to 0L, "USD" to 0L),
        )

    private suspend fun entriesOf(account: String): List<Pair<String, Long>> =
        database
            .ledgerDao()
            .observeRecent(100)
            .first()
            .filter { it.accountId == account }
            .map { database.ledgerDao().entriesForTransaction(it.id).single() }
            .map { it.currency to it.amountMinor }

    private fun today() = LocalDate.now(ZoneId.of("Africa/Cairo"))

    @Test
    fun cancel_edit_keeps_the_original_record_and_does_not_create_trash() {
        val original =
            runBlocking {
                val posting =
                    app.mizan.domain.ledger.LedgerService().postExpense(
                        app.mizan.domain.ledger.ExpenseRequest(
                            accountId = accountId,
                            currency = "EGP",
                            amountMinor = 100,
                            currencyDecimals = 2,
                            rateToBase = java.math.BigDecimal.ONE,
                            categoryId = "groceries",
                            bookedAt = java.time.Instant.now(),
                            bookedDate = java.time.LocalDate.now(java.time.ZoneId.of("Africa/Cairo")),
                        ),
                    )
                repository.post(posting)
                posting
            }
        val completed = AtomicInteger()
        compose.setContent {
            MizanTheme {
                V2EntryScreen(
                    repository = repository,
                    initialKind = "EXPENSE",
                    lastAccountId = accountId,
                    hideAmounts = false,
                    editTransactionId = original.transaction.id,
                    onDone = { completed.incrementAndGet() },
                )
            }
        }

        compose.waitUntil(timeoutMillis = 10_000) {
            compose
                .onAllNodesWithContentDescription("EGP − 1.00", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNode(hasSetTextAction() and hasContentDescription("Amount or calculation")).performTextReplacement("5")
        compose.onNodeWithText("Discard changes", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Discard", useUnmergedTree = true).performClick()
        compose.waitUntil(timeoutMillis = 10_000) { completed.get() == 1 }

        val current = runBlocking { database.ledgerDao().observeRowsForTransaction(original.transaction.id).first() }
        assertEquals(1, current.size)
        assertEquals(-100L, current.single().amountMinor)
        assertTrue(
            runBlocking {
                database
                    .ledgerDao()
                    .observeTrash()
                    .first()
                    .none { it.id == original.transaction.id }
            },
        )
    }

    @Test
    fun typed_thousands_separator_saves_one_thousand_pounds() {
        val completed = AtomicInteger()
        compose.setContent {
            MizanTheme {
                V2EntryScreen(repository, "EXPENSE", accountId, hideAmounts = false, onDone = { completed.incrementAndGet() })
            }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(accountName).fetchSemanticsNodes().isNotEmpty()
        }

        amountField().performTextInput("1,000")
        compose.onNodeWithContentDescription("EGP − 1,000.00", useUnmergedTree = true).assertExists()
        scrollTo(hasText("Groceries"))
        compose.onNodeWithText("Groceries").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(timeoutMillis = 10_000) { completed.get() == 1 }

        val saved =
            runBlocking {
                database
                    .ledgerDao()
                    .observeRecent(100)
                    .first()
                    .single { it.accountId == accountId }
            }
        assertEquals(-100_000L, saved.amountMinor)
    }

    @Test
    fun invalid_grouping_disables_save_and_reports_the_error() {
        compose.setContent {
            MizanTheme {
                V2EntryScreen(repository, "EXPENSE", accountId, hideAmounts = false, onDone = {})
            }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(accountName).fetchSemanticsNodes().isNotEmpty()
        }

        amountField().performTextInput("1,5")
        compose.onNodeWithText("Use commas only for thousands, as in 1,000 or 12,500.").assertExists()
        amountField().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("Save and add another").assertIsNotEnabled()

        scrollTo(hasContentDescription("Amount or calculation"))
        amountField().performTextReplacement("١٬٠٠٠")
        compose.onNodeWithContentDescription("EGP − 1,000.00", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Save").assertIsEnabled()
    }

    @Test
    fun invalid_transfer_fee_disables_save() {
        compose.setContent {
            MizanTheme {
                V2EntryScreen(repository, "TRANSFER", accountId, hideAmounts = false, onDone = {})
            }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(accountName).fetchSemanticsNodes().isNotEmpty()
        }
        val fee = hasSetTextAction() and hasContentDescription("Optional fee in EGP")

        amountField().performTextInput("100")
        scrollTo(fee)
        compose.onNode(fee).performTextInput("1,5")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("Save and add another").assertIsNotEnabled()

        scrollTo(fee)
        compose.onNode(fee).performTextReplacement("1.50")
        compose.onNodeWithText("Save").assertIsEnabled()
    }

    @Test
    fun hide_amounts_masks_the_typed_amount() {
        compose.setContent {
            MizanTheme {
                V2EntryScreen(repository, "EXPENSE", accountId, hideAmounts = true, onDone = {})
            }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(accountName).fetchSemanticsNodes().isNotEmpty()
        }

        amountField().performTextInput("1,000")
        amountField().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
    }

    private fun amountField() = compose.onNode(hasSetTextAction() and hasContentDescription("Amount or calculation"))

    private fun scrollTo(matcher: SemanticsMatcher) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)
    }
}
