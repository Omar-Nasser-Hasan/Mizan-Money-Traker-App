// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:function-naming", "ktlint:standard:max-line-length")

package app.mizan.ui.v2

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mizan.R
import app.mizan.data.db.AccountEntity
import app.mizan.data.db.BudgetEntity
import app.mizan.data.db.CategoryEntity
import app.mizan.data.db.LabelEntity
import app.mizan.data.db.PlannedPaymentEntity
import app.mizan.data.db.RecordTemplateEntity
import app.mizan.data.repository.MizanRepository
import app.mizan.data.repository.RecordEdit
import app.mizan.domain.ledger.AccountType
import app.mizan.domain.ledger.DebtRequest
import app.mizan.domain.ledger.EntryAmount
import app.mizan.domain.ledger.EntryCalculator
import app.mizan.domain.ledger.EntryPreset
import app.mizan.domain.ledger.EntrySave
import app.mizan.domain.ledger.ExpenseRequest
import app.mizan.domain.ledger.IncomeAllocation
import app.mizan.domain.ledger.IncomeRequest
import app.mizan.domain.ledger.IncomeSplitCalculator
import app.mizan.domain.ledger.InvestmentRequest
import app.mizan.domain.ledger.LedgerService
import app.mizan.domain.ledger.PaymentType
import app.mizan.domain.ledger.SplitIncomeRequest
import app.mizan.domain.ledger.SplitLine
import app.mizan.domain.ledger.SplitMode
import app.mizan.domain.ledger.TransferRequest
import app.mizan.domain.ledger.TxnKind
import app.mizan.domain.ledger.TxnStatus
import app.mizan.domain.money.MoneyMath
import app.mizan.domain.plan.BudgetPeriod
import app.mizan.domain.plan.DEFAULT_WEEK_START
import app.mizan.domain.plan.budgetWindow
import app.mizan.domain.stats.TrackerRules
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanSpace
import app.mizan.ui.v2.theme.MizanType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

@Composable
fun V2EntryScreen(
    repository: MizanRepository,
    initialKind: String,
    lastAccountId: String?,
    hideAmounts: Boolean,
    editTransactionId: String? = null,
    inboxDraftId: String? = null,
    presetTransferTargetId: String? = null,
    zakatPayment: Boolean = false,
    plannedPaymentId: String? = null,
    plannedDueDate: String? = null,
    modifier: Modifier = Modifier,
    onOpenVoice: () -> Unit = {},
    onEdited: (RecordEdit) -> Unit = {},
    onDone: () -> Unit,
) {
    val uiResources = LocalContext.current.resources
    val investmentAccountRequired = stringResource(app.mizan.R.string.entry_investment_account_required)
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    val sources by remember(repository) { repository.observeIncomeSources() }.collectAsStateWithLifecycle(emptyList())
    val templates by remember(repository) { repository.observeSplitTemplates() }.collectAsStateWithLifecycle(emptyList())
    val budgets by remember(repository) { repository.observeBudgets() }.collectAsStateWithLifecycle(emptyList())
    val payees by remember(repository) { repository.observePayees() }.collectAsStateWithLifecycle(emptyList())
    val labels by remember(repository) { repository.observeLabels() }.collectAsStateWithLifecycle(emptyList())
    val learnedPayeeCategories by remember(
        repository,
    ) { repository.observeLearnedPayeeCategories() }.collectAsStateWithLifecycle(emptyMap())
    val scope = rememberCoroutineScope()
    var kind by remember(initialKind) { mutableStateOf(initialKind) }
    // A debt record keeps its kind and its debt; Entry edits only its amount, date, note, account and method.
    val debtRecord = editTransactionId != null && kind in DEBT_RECORD_KINDS
    val recordTemplates by remember(repository, kind) { repository.observeRecordTemplates(kind) }.collectAsStateWithLifecycle(emptyList())
    val categories by repository
        .observeCategories(if (kind == "INCOME") "INCOME" else "EXPENSE")
        .collectAsStateWithLifecycle(emptyList())
    // Null until the user picks an account or a record is loaded, so late data never replaces either.
    var chosenAccountId by remember { mutableStateOf<String?>(null) }
    var chosenTargetId by remember { mutableStateOf<String?>(null) }
    // A card payment comes from one Cash or Bank account and goes to that card.
    val paysCard = presetTransferTargetId != null && kind == "TRANSFER"
    val paymentAccounts =
        accounts.filter { account ->
            !account.archived &&
                (!paysCard || AccountType.entries.firstOrNull { it.name == account.type } in TrackerRules.MONEY_ACCOUNTS)
        }
    val accountId =
        chosenAccountId?.takeIf { chosen -> !paysCard || paymentAccounts.any { it.id == chosen } }
            ?: lastAccountId?.takeIf { last -> paymentAccounts.any { it.id == last } }
            ?: paymentAccounts.firstOrNull()?.id.orEmpty()
    val targetId =
        presetTransferTargetId.takeIf { paysCard }
            ?: chosenTargetId
            ?: presetTransferTargetId
            ?: accounts.firstOrNull { it.id != accountId }?.id.orEmpty()
    var categoryId by remember(categories) {
        mutableStateOf(
            if (zakatPayment) {
                categories.firstOrNull { it.name.contains("Zakat", true) }?.id
                    ?: MizanRepository.UNCATEGORIZED_ID
            } else {
                categories.firstOrNull()?.id ?: MizanRepository.UNCATEGORIZED_ID
            },
        )
    }
    var sourceId by remember { mutableStateOf<String?>(null) }
    var templateId by remember { mutableStateOf<String?>(null) }
    val persistedLines by remember(repository, templateId ?: "") {
        repository.observeSplitLines(templateId ?: "")
    }.collectAsStateWithLifecycle(emptyList())
    var customSplitLines by remember { mutableStateOf<List<SplitLine>?>(null) }
    var showSplitSheet by remember { mutableStateOf(false) }
    var showRecordTemplates by remember { mutableStateOf(false) }
    var customSplitMode by remember { mutableStateOf(SplitMode.PERCENT) }
    var expression by remember { mutableStateOf("") }
    var feeExpression by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var duplicateConfirmed by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var confirmDiscardEdit by remember(editTransactionId) { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var expandedCategoryParentId by remember { mutableStateOf<String?>(null) }
    var categorySearch by remember { mutableStateOf("") }
    var newCategoryName by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var payeeQuery by remember { mutableStateOf("") }
    var selectedLabelIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    androidx.compose.runtime.LaunchedEffect(zakatPayment, labels) {
        if (zakatPayment) selectedLabelIds = labels.filter { it.name == "Zakat" }.map { it.id }.toSet()
    }
    var newLabelName by remember { mutableStateOf("") }
    var receiptUris by remember { mutableStateOf<List<String>>(emptyList()) }
    var bookingRateOverride by remember(editTransactionId) { mutableStateOf<BigDecimal?>(null) }
    var targetBookingRateOverride by remember(editTransactionId) { mutableStateOf<BigDecimal?>(null) }
    var editLoaded by remember(editTransactionId) { mutableStateOf(false) }
    val receiptPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
            receiptUris = receiptUris + uris.map { it.toString() }
        }
    var paymentType by remember { mutableStateOf(PaymentType.CASH) }
    var status by remember { mutableStateOf(TxnStatus.CLEARED) }
    var bookedDate by remember { mutableStateOf(LocalDate.now(ZoneId.of("Africa/Cairo"))) }
    var timeText by remember {
        mutableStateOf(
            LocalTime
                .now(ZoneId.of("Africa/Cairo"))
                .withSecond(0)
                .withNano(0)
                .toString(),
        )
    }
    val account = accounts.firstOrNull { it.id == accountId }
    val entryKinds =
        if (account?.type ==
            "INVESTMENT"
        ) {
            listOf("EXPENSE", "INVESTMENT", "INCOME", "TRANSFER")
        } else {
            listOf("EXPENSE", "INCOME", "TRANSFER")
        }
    androidx.compose.runtime.LaunchedEffect(account?.id, account?.type) {
        if (account?.type != "INVESTMENT" && kind == "INVESTMENT") kind = "EXPENSE"
    }
    val target = accounts.firstOrNull { it.id == targetId }
    val buckets by remember(repository, accountId) { repository.observeBuckets(accountId) }.collectAsStateWithLifecycle(emptyList())
    val bucketDeltas by remember(
        repository,
        accountId,
    ) { repository.observeBucketDeltas(accountId) }.collectAsStateWithLifecycle(emptyList())
    val targetBuckets by remember(repository, targetId) { repository.observeBuckets(targetId) }.collectAsStateWithLifecycle(emptyList())
    // An account's default currency applies only until a currency is chosen or loaded from a record.
    var chosenCurrency by remember { mutableStateOf<String?>(null) }
    var chosenTargetCurrency by remember { mutableStateOf<String?>(null) }
    val currency = chosenCurrency ?: account?.defaultCurrency ?: "EGP"
    // A card is paid in the currency the money leaves in, so Cash or Bank and Card owed move together.
    val paysTrackedCard = paysCard && target?.type == AccountType.CREDIT_CARD.name
    val targetCurrency = if (paysTrackedCard) currency else chosenTargetCurrency ?: target?.defaultCurrency ?: "EGP"
    val decimalsOrNull = currencies.firstOrNull { it.code == currency }?.decimals
    val targetDecimalsOrNull = currencies.firstOrNull { it.code == targetCurrency }?.decimals
    val sourceMarketRateFlow = remember(currency) { repository.observeMarketRate(currency) }
    val targetMarketRateFlow = remember(targetCurrency) { repository.observeMarketRate(targetCurrency) }
    val sourceMarketRate by sourceMarketRateFlow.collectAsStateWithLifecycle(null)
    val targetMarketRate by targetMarketRateFlow.collectAsStateWithLifecycle(null)
    val amountResult = entryField(expression, decimalsOrNull)
    val amount = (amountResult as? EntryAmount.Valid)?.minor ?: 0L
    val feeResult = entryField(feeExpression, decimalsOrNull)
    val suggestedReceived =
        if (amount > 0L && decimalsOrNull != null && targetDecimalsOrNull != null &&
            sourceMarketRate != null && targetMarketRate != null
        ) {
            runCatching {
                MoneyMath.convertMinor(
                    amount,
                    decimalsOrNull,
                    sourceMarketRate!!.egpPerUnit,
                    targetDecimalsOrNull,
                    targetMarketRate!!.egpPerUnit,
                )
            }.getOrNull()
        } else {
            null
        }
    // The amount received belongs to one pair of currencies; it is blank for any other pair.
    var received by remember { mutableStateOf(Triple("", "", "")) }
    val receivedExpression = received.third.takeIf { received.first == currency && received.second == targetCurrency }.orEmpty()
    val editRows by remember(repository, editTransactionId.orEmpty()) {
        repository.observeRecordRows(editTransactionId.orEmpty())
    }.collectAsStateWithLifecycle(emptyList())
    val inboxDraft by remember(repository, inboxDraftId.orEmpty()) {
        repository.observeInboxDraft(inboxDraftId.orEmpty())
    }.collectAsStateWithLifecycle(null)
    val receivedResult = entryField(receivedExpression, targetDecimalsOrNull)
    val save =
        EntrySave.of(
            kind == "TRANSFER",
            amountResult,
            feeResult,
            receivedResult,
            suggestedReceived,
            decimalsKnown = decimalsOrNull != null && (kind != "TRANSFER" || targetDecimalsOrNull != null),
        )
    val amountError = amountInputError(amountResult, currency, decimalsOrNull ?: 0)
    val feeError = amountInputError(feeResult, currency, decimalsOrNull ?: 0)
    val receivedError =
        amountInputError(receivedResult, targetCurrency, targetDecimalsOrNull ?: 0)
            ?: if (save.needsReceived) stringResource(R.string.entry_received_required) else null
    val activeSplitLines =
        customSplitLines
            ?: persistedLines.map { SplitLine(it.id, it.templateId, it.accountId, SplitMode.valueOf(it.mode), it.value) }
    val split = splitAllocations(amount, activeSplitLines, templates.firstOrNull { it.id == templateId }?.remainderAccountId)
    val allocations = split.allocations
    val splitInvalid = kind == "INCOME" && split.invalid
    val selectedBucketBalance =
        (buckets.firstOrNull { it.currency == currency }?.openingMinor ?: 0L) +
            (bucketDeltas.firstOrNull { it.currency == currency }?.amountMinor ?: 0L)
    val wouldOverdraw = kind in setOf("EXPENSE", "INVESTMENT") && amount > 0L && selectedBucketBalance - amount < 0L

    androidx.compose.runtime.LaunchedEffect(plannedPaymentId, accounts, currencies, categories, payees) {
        val id = plannedPaymentId ?: return@LaunchedEffect
        val planned = repository.activePlannedPayment(id) ?: return@LaunchedEffect
        val amountDecimals = currencies.firstOrNull { it.code == planned.currency }?.decimals ?: return@LaunchedEffect
        kind = planned.kind
        chosenAccountId = planned.accountId
        chosenTargetId = planned.toAccountId
        chosenCurrency = planned.currency
        categoryId = planned.categoryId ?: MizanRepository.UNCATEGORIZED_ID
        expression = BigDecimal.valueOf(planned.amountMinor).movePointLeft(amountDecimals).toPlainString()
        note = planned.name
        payeeQuery = payees.firstOrNull { it.id == planned.payeeId }?.name.orEmpty()
        paymentType = runCatching { PaymentType.valueOf(planned.paymentType) }.getOrDefault(PaymentType.CASH)
        bookedDate = plannedDueDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.parse(planned.startDate)
    }

    androidx.compose.runtime.LaunchedEffect(editTransactionId, editRows, currencies, labels) {
        if (editTransactionId == null || editLoaded || editRows.isEmpty()) return@LaunchedEffect
        val first = editRows.first()
        val sourceRow = editRows.firstOrNull { it.amountMinor < 0L } ?: first
        val destinationRow = editRows.firstOrNull { it.amountMinor > 0L }
        val sourceDecimals = currencies.firstOrNull { it.code == sourceRow.currency }?.decimals ?: return@LaunchedEffect
        val destinationDecimals =
            destinationRow?.let { row ->
                currencies.firstOrNull { it.code == row.currency }?.decimals ?: return@LaunchedEffect
            }
        kind = first.kind
        chosenAccountId = sourceRow.accountId
        chosenCurrency = sourceRow.currency
        categoryId = first.categoryId ?: MizanRepository.UNCATEGORIZED_ID
        expression =
            BigDecimal
                .valueOf(sourceRow.amountMinor)
                .abs()
                .movePointLeft(sourceDecimals)
                .toPlainString()
        note = first.note
        payeeQuery = first.payeeName.orEmpty()
        status = TxnStatus.valueOf(first.status)
        paymentType = PaymentType.valueOf(first.paymentType)
        bookedDate = LocalDate.parse(first.bookedDate)
        timeText =
            Instant
                .ofEpochMilli(first.bookedAt)
                .atZone(ZoneId.of("Africa/Cairo"))
                .toLocalTime()
                .withSecond(0)
                .withNano(0)
                .toString()
        bookingRateOverride = BigDecimal(sourceRow.rateToBase)
        selectedLabelIds = labels.filter { it.name in first.labels.split('|') }.mapTo(linkedSetOf()) { it.id }
        receiptUris = first.attachments.split('|').filter(String::isNotBlank)
        if (first.kind == "INCOME" && editRows.size > 1) {
            customSplitMode = SplitMode.FIXED
            customSplitLines =
                editRows.map { row ->
                    SplitLine("edit-${row.entryId}", "edit", row.accountId, SplitMode.FIXED, row.amountMinor)
                }
        }
        if (first.kind == "TRANSFER" && destinationRow != null) {
            chosenTargetId = destinationRow.accountId
            chosenTargetCurrency = destinationRow.currency
            received =
                Triple(
                    sourceRow.currency,
                    destinationRow.currency,
                    BigDecimal.valueOf(destinationRow.amountMinor).movePointLeft(requireNotNull(destinationDecimals)).toPlainString(),
                )
            targetBookingRateOverride = BigDecimal(destinationRow.rateToBase)
        }
        editLoaded = true
    }
    androidx.compose.runtime.LaunchedEffect(inboxDraftId, inboxDraft, currencies, accounts, categories, learnedPayeeCategories) {
        val draft = inboxDraft ?: return@LaunchedEffect
        if (editTransactionId != null || editLoaded) return@LaunchedEffect
        val draftDecimals = currencies.firstOrNull { it.code == draft.currency }?.decimals ?: return@LaunchedEffect
        kind = if (draft.kind == "INCOME" || draft.kind == "REVERSAL") "INCOME" else draft.kind
        chosenCurrency = draft.currency
        draft.merchant?.trim()?.lowercase()?.let { learnedPayeeCategories[it] }?.let { suggested ->
            if (categories.any { it.id == suggested }) categoryId = suggested
        }
        // A message whose amount was not read leaves the field blank.
        expression = draft.amountMinor?.let { BigDecimal.valueOf(it).movePointLeft(draftDecimals).toPlainString() }.orEmpty()
        payeeQuery = draft.merchant.orEmpty()
        bookedDate = Instant.ofEpochMilli(draft.occurredAt).atZone(ZoneId.of("Africa/Cairo")).toLocalDate()
        timeText =
            Instant
                .ofEpochMilli(draft.occurredAt)
                .atZone(ZoneId.of("Africa/Cairo"))
                .toLocalTime()
                .withSecond(0)
                .withNano(0)
                .toString()
        if (draft.kind == "TRANSFER") {
            chosenTargetId =
                accounts
                    .firstOrNull { it.name.equals(if (draft.merchant == "ATM") "Cash" else "Investment", true) }
                    ?.id
                    .orEmpty()
        }
        editLoaded = true
    }

    fun applyPreset(preset: RecordTemplateEntity) {
        val chosen = preset.accountId?.let { candidate -> accounts.firstOrNull { it.id == candidate } }
        val fill =
            EntryPreset.fill(
                preset.currency,
                preset.amountMinor,
                chosen?.takeIf { it.id != accountId }?.defaultCurrency ?: currency,
            ) { code -> currencies.firstOrNull { it.code == code }?.decimals }
        chosen?.let { chosenAccountId = it.id }
        chosenCurrency = fill.currency
        preset.categoryId?.let { categoryId = it }
        templateId = preset.splitTemplateId
        customSplitLines = null
        fill.expression?.let { expression = it }
    }

    fun clearForAnother() {
        expression = ""
        feeExpression = ""
        received = Triple("", "", "")
        note = ""
        payeeQuery = ""
        selectedLabelIds = emptySet()
        receiptUris = emptyList()
        paymentType = PaymentType.CASH
        status = TxnStatus.CLEARED
        duplicateConfirmed = false
        message = uiResources.getString(R.string.entry_ready_for_another, kind.lowercase())
    }

    val debtAccountCurrencyMessage = stringResource(R.string.entry_debt_account_currency, currency)

    suspend fun saveEntry(keepOpen: Boolean) {
        // Save stays disabled until the currency is loaded, so this never assumes its decimals.
        val decimals = decimalsOrNull ?: return
        val current =
            account ?: run {
                message = uiResources.getString(R.string.entry_choose_an_account_for_this_payment)
                return
            }
        val rate = bookingRateOverride ?: repository.effectiveRate(currency, bookedDate)
        if (rate == null) {
            message = uiResources.getString(R.string.p15_voice_missing_rate, currency, bookedDate)
            return
        }
        val bookedAt =
            runCatching {
                LocalDateTime.of(bookedDate, LocalTime.parse(timeText)).atZone(ZoneId.of("Africa/Cairo")).toInstant()
            }.getOrElse {
                message = uiResources.getString(R.string.entry_enter_time_as_hh_mm)
                return
            }
        val payeeId = payees.firstOrNull { it.name.equals(payeeQuery.trim(), ignoreCase = true) }?.id
        if (editTransactionId == null && kind != "TRANSFER" && !duplicateConfirmed &&
            repository.isPossibleDuplicate(current.id, amount, payeeId, bookedAt, currency)
        ) {
            duplicateConfirmed = true
            message = uiResources.getString(R.string.entry_possible_duplicate_tap_save_again_to)
            return
        }
        duplicateConfirmed = false
        val posting =
            when (kind) {
                "EXPENSE" -> {
                    LedgerService().postExpense(
                        ExpenseRequest(
                            current.id,
                            currency,
                            amount,
                            decimals,
                            rate,
                            categoryId,
                            bookedAt,
                            bookedDate,
                            payeeId,
                            note,
                            status,
                            paymentType,
                        ),
                    )
                }

                in DEBT_RECORD_KINDS -> {
                    if (buckets.none { it.currency == currency }) {
                        message = debtAccountCurrencyMessage
                        return
                    }
                    LedgerService().postDebt(
                        DebtRequest(
                            current.id,
                            currency,
                            amount,
                            decimals,
                            rate,
                            TxnKind.valueOf(kind),
                            bookedAt,
                            bookedDate,
                            note,
                            paymentType,
                        ),
                    )
                }

                "INVESTMENT" -> {
                    if (current.type != "INVESTMENT") {
                        message = investmentAccountRequired
                        return
                    }
                    LedgerService().postInvestment(
                        InvestmentRequest(
                            current.id,
                            currency,
                            amount,
                            decimals,
                            rate,
                            bookedAt,
                            bookedDate,
                            payeeId,
                            note,
                            status,
                            paymentType,
                        ),
                    )
                }

                "INCOME" -> {
                    if (splitInvalid) {
                        message = uiResources.getString(R.string.entry_split_invalid)
                        return
                    }
                    if (allocations.isEmpty()) {
                        LedgerService().postIncome(
                            IncomeRequest(
                                current.id,
                                currency,
                                amount,
                                decimals,
                                rate,
                                bookedAt,
                                bookedDate,
                                categoryId,
                                payeeId,
                                note,
                                status,
                                paymentType,
                            ),
                        )
                    } else {
                        LedgerService().postSplitIncome(
                            SplitIncomeRequest(
                                allocations,
                                currency,
                                decimals,
                                rate,
                                bookedAt,
                                bookedDate,
                                categoryId,
                                payeeId,
                                note,
                                status,
                                paymentType,
                            ),
                        )
                    }
                }

                else -> {
                    val destination =
                        target ?: run {
                            message = uiResources.getString(R.string.entry_choose_another_account)
                            return
                        }
                    if (paysTrackedCard && targetBuckets.none { it.currency == currency }) {
                        message = uiResources.getString(R.string.entry_pay_card_currency, currency)
                        return
                    }
                    if (current.id == destination.id && currency == targetCurrency) {
                        message = uiResources.getString(R.string.entry_choose_a_different_account_or_currency)
                        return
                    }
                    val targetRate =
                        targetBookingRateOverride ?: repository.effectiveRate(targetCurrency, bookedDate) ?: run {
                            message = uiResources.getString(R.string.entry_no_booking_rate_is_available_for, targetCurrency)
                            return
                        }
                    val targetDecimals = targetDecimalsOrNull ?: return
                    LedgerService().postTransfer(
                        TransferRequest(
                            current.id,
                            currency,
                            amount,
                            decimals,
                            rate,
                            destination.id,
                            targetCurrency,
                            save.receivedMinor,
                            targetDecimals,
                            targetRate,
                            bookedAt,
                            bookedDate,
                            note,
                            status,
                            paymentType,
                            fee =
                                if (save.feeMinor > 0L) {
                                    ExpenseRequest(
                                        current.id,
                                        currency,
                                        save.feeMinor,
                                        decimals,
                                        rate,
                                        categoryId,
                                        bookedAt,
                                        bookedDate,
                                        payeeId,
                                        "Transfer fee${if (note.isBlank()) "" else ": $note"}",
                                        status,
                                        paymentType,
                                    )
                                } else {
                                    null
                                },
                        ),
                    )
                }
            }
        if (editTransactionId == null) {
            if (inboxDraftId != null) {
                repository.postInboxDraft(inboxDraftId, posting, selectedLabelIds, receiptUris)
            } else {
                repository.post(
                    posting,
                    selectedLabelIds,
                    receiptUris,
                    plannedPaymentId?.let { it to (plannedDueDate ?: bookedDate.toString()) },
                )
            }
        } else {
            onEdited(repository.replaceRecord(editTransactionId, posting, selectedLabelIds, receiptUris))
        }
        repository.setLastUsedAccountId(current.id)
        if (keepOpen) clearForAnother() else onDone()
    }

    // Set before the coroutine starts, so a second tap in the same frame cannot post the record twice.
    fun submit(keepOpen: Boolean) {
        if (saving) return
        saving = true
        scope.launch {
            try {
                saveEntry(keepOpen)
            } finally {
                saving = false
            }
        }
    }

    if (editRows.firstOrNull()?.assetTxnId != null) {
        // Records linked to a holding lot are edited from the holding; Entry would turn them into something else.
        Column(
            modifier = modifier.fillMaxSize().padding(horizontal = MizanSpace.screen),
            verticalArrangement = Arrangement.spacedBy(MizanSpace.inCard),
        ) {
            Text(
                stringResource(
                    if (editRows.first().kind == "INVESTMENT") {
                        R.string.record_investment_linked_edit_blocked
                    } else {
                        R.string.record_asset_linked_edit_blocked
                    },
                ),
                style = MizanType.body,
            )
            MizanButton(stringResource(R.string.entry_blocked_back), onDone, Modifier.fillMaxWidth(), MizanButtonKind.Secondary)
        }
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        // The form is one lazy item so every control is composed (and reachable by scroll-to-node) while the list still scrolls.
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = MizanSpace.screen)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(MizanSpace.inCard)) {
                    Column {
                        MizanButton(
                            stringResource(R.string.entry_mic_voice_entry),
                            onOpenVoice,
                            Modifier.fillMaxWidth(),
                            MizanButtonKind.Ghost,
                        )
                    }
                    Column {
                        if (debtRecord) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(stringResource(debtKindLabel(kind)), style = MizanType.section)
                                Text(
                                    stringResource(R.string.entry_debt_locked_note),
                                    color = Mizan.colors.dim,
                                    style = MizanType.bodySmall,
                                )
                            }
                        } else {
                            Segmented(
                                options =
                                    entryKinds.map {
                                        if (it ==
                                            "INVESTMENT"
                                        ) {
                                            stringResource(app.mizan.R.string.entry_kind_investment)
                                        } else {
                                            it.lowercase().replaceFirstChar(Char::uppercase)
                                        }
                                    },
                                selectedIndex = entryKinds.indexOf(kind).coerceAtLeast(0),
                                onSelected = { kind = entryKinds[it] },
                            )
                        }
                    }
                    if (kind == "INVESTMENT") {
                        Column {
                            Text(
                                stringResource(app.mizan.R.string.entry_kind_investment_description),
                                style = MizanType.bodySmall,
                                color = Mizan.colors.dim,
                            )
                        }
                    }
                    if (recordTemplates.isNotEmpty()) {
                        Column {
                            FilterChip(stringResource(R.string.p13_templates), false, { showRecordTemplates = true })
                        }
                    }
                    Column {
                        Field(
                            expression,
                            { expression = it },
                            stringResource(R.string.entry_amount_label),
                            errorText = amountError,
                            masked = hideAmounts,
                        )
                    }
                    Column {
                        AmountText(
                            amount,
                            currency,
                            when (kind) {
                                "EXPENSE" -> AmountStyle.EXPENSE
                                "INVESTMENT" -> AmountStyle.INVESTMENT
                                else -> AmountStyle.NEUTRAL
                            },
                            hideAmounts,
                            textStyle = MizanType.amountHero,
                        )
                    }
                    Column {
                        Keypad(onKey = { key ->
                            when (key) {
                                "⌫" -> {
                                    expression = expression.dropLast(1)
                                }

                                "=" -> {
                                    decimalsOrNull?.let { known ->
                                        EntryCalculator.resultText(expression, known)?.let { expression = it }
                                    }
                                }

                                else -> {
                                    expression += key
                                }
                            }
                        })
                    }
                    if (kind == "EXPENSE" || kind == "INVESTMENT") {
                        Column { Text(stringResource(R.string.trade_paid_with), style = MizanType.labelCaps) }
                        Column {
                            ChipRow {
                                listOf(
                                    PaymentType.CASH to stringResource(R.string.trade_method_cash),
                                    PaymentType.DEBIT to stringResource(R.string.entry_debit_card),
                                    PaymentType.CREDIT to stringResource(R.string.entry_credit_card),
                                ).forEach { (candidate, label) ->
                                    FilterChip(label, paymentType == candidate, { paymentType = candidate })
                                }
                            }
                        }
                    } else if (debtRecord) {
                        Column {
                            ChipRow {
                                listOf(PaymentType.CASH, PaymentType.BANK_TRANSFER).forEach { option ->
                                    FilterChip(
                                        stringResource(
                                            if (option ==
                                                PaymentType.CASH
                                            ) {
                                                R.string.trade_method_cash
                                            } else {
                                                R.string.trade_method_bank
                                            },
                                        ),
                                        paymentType == option,
                                        { paymentType = option },
                                    )
                                }
                            }
                        }
                    } else if (kind == "INCOME") {
                        Column { Text(stringResource(R.string.trade_received_into), style = MizanType.labelCaps) }
                        Column {
                            ChipRow {
                                listOf(
                                    PaymentType.CASH to stringResource(R.string.trade_method_cash),
                                    PaymentType.DEBIT to stringResource(R.string.trade_method_bank),
                                ).forEach { (candidate, label) ->
                                    FilterChip(label, paymentType == candidate, { paymentType = candidate })
                                }
                            }
                        }
                    }
                    Column {
                        Text(stringResource(R.string.p13_account), style = MizanType.labelCaps)
                    }
                    Column {
                        if (paymentAccounts.isEmpty() && (kind == "EXPENSE" || paysCard)) {
                            Text(
                                stringResource(app.mizan.R.string.entry_add_account),
                                style = MizanType.bodySmall,
                                color = Mizan.colors.dim,
                            )
                        } else {
                            AccountChips(paymentAccounts, accountId) {
                                chosenAccountId = it
                                if (!debtRecord) chosenCurrency = null
                            }
                        }
                    }
                    if (buckets.size > 1 && !debtRecord) {
                        Column {
                            CurrencyChips(buckets.map { it.currency }, currency) { chosenCurrency = it }
                        }
                    }
                    if (kind == "EXPENSE") {
                        Column { Text(stringResource(R.string.p13_category), style = MizanType.labelCaps) }
                        Column {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ChipRow {
                                    categories.take(6).forEach { category ->
                                        FilterChip(category.name, category.id == categoryId, { categoryId = category.id })
                                    }
                                }
                                MizanButton(
                                    stringResource(R.string.entry_browse_all_categories),
                                    { showCategoryPicker = true },
                                    Modifier.fillMaxWidth(),
                                    MizanButtonKind.Ghost,
                                )
                            }
                        }
                        if (wouldOverdraw) {
                            Column {
                                Text(
                                    stringResource(
                                        R.string.entry_account_below_zero,
                                        account?.name ?: stringResource(R.string.entry_this_account),
                                    ),
                                    color = Mizan.colors.warning,
                                    style = MizanType.bodySmall,
                                )
                            }
                        }
                        Column {
                            V2EntryBudgetLine(
                                repository = repository,
                                budgets = budgets,
                                accountId = accountId,
                                categoryId = categoryId,
                                bookedDate = bookedDate,
                                hideAmounts = hideAmounts,
                            )
                        }
                    }
                    Column {
                        ChipRow {
                            FilterChip(bookedDate.toString(), false, { showDatePicker = true })
                            FilterChip(stringResource(R.string.p13_more), showMore, { showMore = true })
                        }
                    }
                    if (kind == "INCOME") {
                        Column { Text(stringResource(R.string.entry_source), style = MizanType.labelCaps) }
                        Column {
                            ChipRow {
                                sources.forEach { source ->
                                    FilterChip(
                                        source.name,
                                        source.id == sourceId,
                                        {
                                            sourceId = source.id
                                            templateId = source.defaultTemplateId
                                            source.defaultCategoryId?.let { categoryId = it }
                                        },
                                    )
                                }
                            }
                        }
                        Column { Text(stringResource(R.string.entry_split), style = MizanType.labelCaps) }
                        Column {
                            ChipRow {
                                FilterChip(
                                    templates.firstOrNull { it.id == templateId }?.name
                                        ?: if (customSplitLines !=
                                            null
                                        ) {
                                            stringResource(R.string.entry_custom)
                                        } else {
                                            stringResource(
                                                R.string.entry_all_to,
                                                account?.name ?: stringResource(R.string.entry_account_fallback),
                                            )
                                        },
                                    true,
                                    { showSplitSheet = true },
                                )
                                FilterChip(stringResource(R.string.p13_templates), false, { showSplitSheet = true })
                            }
                        }
                        if (allocations.isNotEmpty()) {
                            Column {
                                allocations.forEach { allocation ->
                                    Text(
                                        stringResource(
                                            R.string.entry_split_allocation,
                                            accounts.firstOrNull { it.id == allocation.accountId }?.name.orEmpty(),
                                            amountLabel(allocation.amountMinor, currency, AmountStyle.NEUTRAL, hideAmounts),
                                        ),
                                        style = MizanType.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                    if (kind == "TRANSFER") {
                        Column { Text(stringResource(R.string.asset_to_account), style = MizanType.labelCaps) }
                        Column {
                            AccountChips(accounts.filter { !paysCard || it.id == targetId }, targetId) {
                                chosenTargetId = it
                                chosenTargetCurrency = null
                            }
                        }
                        if (!paysCard) {
                            Column {
                                FilterChip(stringResource(R.string.entry_swap_from_and_to), false, onClick = {
                                    val previousAccountId = accountId
                                    val previousCurrency = currency
                                    chosenAccountId = targetId
                                    chosenTargetId = previousAccountId
                                    chosenCurrency = targetCurrency
                                    chosenTargetCurrency = previousCurrency
                                })
                            }
                        }
                        if (targetBuckets.size > 1 && !paysTrackedCard) {
                            Column {
                                CurrencyChips(targetBuckets.map { it.currency }, targetCurrency) { chosenTargetCurrency = it }
                            }
                        }
                        Column {
                            Field(
                                value = receivedExpression,
                                onValueChange = { received = Triple(currency, targetCurrency, it) },
                                label =
                                    stringResource(
                                        R.string.entry_received_label,
                                        targetCurrency,
                                        suggestedReceived?.let { amountLabel(it, targetCurrency, AmountStyle.NEUTRAL, hideAmounts) }
                                            ?: stringResource(R.string.entry_market_unavailable),
                                    ),
                                errorText = receivedError,
                                masked = hideAmounts,
                            )
                        }
                        Column {
                            Field(
                                value = feeExpression,
                                onValueChange = { feeExpression = it },
                                label = stringResource(R.string.entry_optional_fee_in, currency),
                                errorText = feeError,
                                masked = hideAmounts,
                            )
                        }
                        Column {
                            val quote =
                                if (sourceMarketRate != null && targetMarketRate != null) {
                                    MoneyMath
                                        .destinationUnitsPerSourceUnit(
                                            sourceMarketRate!!.egpPerUnit,
                                            targetMarketRate!!.egpPerUnit,
                                        ).stripTrailingZeros()
                                        .toPlainString()
                                } else {
                                    "unavailable"
                                }
                            val ageHours =
                                sourceMarketRate?.fetchedAt?.let { fetchedAt ->
                                    Duration.between(Instant.ofEpochMilli(fetchedAt), Instant.now()).toHours().coerceAtLeast(0)
                                }
                            Text(
                                if (ageHours != null) {
                                    stringResource(R.string.entry_market_rate_aged, currency, quote, targetCurrency, ageHours)
                                } else {
                                    stringResource(R.string.entry_market_rate, currency, quote, targetCurrency)
                                },
                                style = MizanType.bodySmall,
                            )
                        }
                        Column {
                            Text(
                                stringResource(R.string.entry_not_income_or_expense),
                                color = Mizan.colors.dim,
                                style = MizanType.bodySmall,
                            )
                        }
                    }
                }
            }
        }
        FormActionBar {
            if (splitInvalid) {
                Text(
                    stringResource(R.string.entry_split_invalid),
                    color = Mizan.colors.expense,
                    style = MizanType.bodySmall,
                )
            }
            if (message.isNotBlank()) Text(message, color = Mizan.colors.warning, style = MizanType.bodySmall)
            MizanButton(
                stringResource(R.string.p13_save),
                { submit(keepOpen = false) },
                modifier = Modifier.fillMaxWidth(),
                enabled = save.allowed && !splitInvalid && !saving,
            )
            MizanButton(
                stringResource(R.string.entry_save_and_add_another),
                { submit(keepOpen = true) },
                modifier = Modifier.fillMaxWidth(),
                kind = MizanButtonKind.Secondary,
                enabled = save.allowed && !splitInvalid && !saving,
            )
            if (editTransactionId != null) {
                MizanButton(
                    stringResource(R.string.entry_discard_action),
                    { confirmDiscardEdit = true },
                    modifier = Modifier.fillMaxWidth(),
                    kind = MizanButtonKind.Ghost,
                )
            }
        }
    }
    if (confirmDiscardEdit) {
        AlertDialog(
            onDismissRequest = { confirmDiscardEdit = false },
            title = { Text(stringResource(R.string.entry_discard_title)) },
            text = { Text(stringResource(R.string.entry_discard_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscardEdit = false
                    onDone()
                }) { Text(stringResource(R.string.entry_discard_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscardEdit = false }) { Text(stringResource(R.string.entry_discard_keep)) }
            },
        )
    }
    if (showDatePicker) {
        DatePickerSheet(
            date = bookedDate,
            onDismissRequest = { showDatePicker = false },
            onDateSelected = {
                bookedDate = it
                showDatePicker = false
            },
        )
    }
    if (showMore) {
        BottomSheet(onDismissRequest = { showMore = false }) {
            Text(stringResource(R.string.entry_more_details), style = MizanType.section)
            Field(note, { note = it }, stringResource(R.string.p13_note), singleLine = false)
            Field(payeeQuery, { payeeQuery = it }, stringResource(R.string.p13_payee))
            payees.filter { it.name.contains(payeeQuery, ignoreCase = true) }.take(4).forEach { payee ->
                FilterChip(payee.name, payee.name.equals(payeeQuery, ignoreCase = true), onClick = { payeeQuery = payee.name })
            }
            Text(stringResource(R.string.entry_labels), style = MizanType.labelCaps)
            labels.forEach { label ->
                FilterChip(label.name, label.id in selectedLabelIds, onClick = {
                    selectedLabelIds = if (label.id in selectedLabelIds) selectedLabelIds - label.id else selectedLabelIds + label.id
                })
            }
            Field(newLabelName, { newLabelName = it }, stringResource(R.string.entry_create_label))
            MizanButton(stringResource(R.string.entry_add_label), onClick = {
                val name = newLabelName.trim()
                if (name.isNotEmpty()) {
                    scope.launch {
                        val id = UUID.randomUUID().toString()
                        repository.saveLabel(LabelEntity(id, name, "#F2B84B"))
                        selectedLabelIds += id
                        newLabelName = ""
                    }
                }
            }, kind = MizanButtonKind.Ghost)
            Text(stringResource(R.string.entry_receipts), style = MizanType.labelCaps)
            MizanButton(
                stringResource(R.string.entry_add_receipt),
                onClick = {
                    receiptPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                kind = MizanButtonKind.Secondary,
            )
            receiptUris.forEachIndexed { index, uri ->
                ReceiptThumbnail(
                    uri = uri,
                    ordinal = index + 1,
                    onRemove = { receiptUris = receiptUris - uri },
                )
            }
            if (kind != "EXPENSE") {
                Text(stringResource(R.string.entry_payment_type), style = MizanType.labelCaps)
                ChipRow {
                    PaymentType.entries.forEach { candidate ->
                        FilterChip(candidate.name.lowercase().replace('_', ' '), paymentType == candidate, { paymentType = candidate })
                    }
                }
            }
            Text(stringResource(R.string.entry_status), style = MizanType.labelCaps)
            ChipRow {
                TxnStatus.entries.forEach { candidate ->
                    FilterChip(candidate.name.lowercase(), status == candidate, { status = candidate })
                }
            }
            Field(timeText, { timeText = it }, stringResource(R.string.entry_time_hh_mm))
            MizanButton(stringResource(R.string.entry_done), { showMore = false }, modifier = Modifier.fillMaxWidth())
        }
    }
    if (showSplitSheet) {
        BottomSheet(onDismissRequest = { showSplitSheet = false }) {
            Text(stringResource(R.string.entry_income_split), style = MizanType.section)
            Text(stringResource(R.string.entry_saved_templates), style = MizanType.labelCaps)
            templates.forEach { template ->
                FilterChip(template.name, template.id == templateId && customSplitLines == null, onClick = {
                    templateId = template.id
                    customSplitLines = null
                })
            }
            FilterChip(
                stringResource(R.string.entry_all_to, account?.name ?: stringResource(R.string.entry_account_fallback)),
                templateId == null && customSplitLines == null,
                onClick = {
                    templateId = null
                    customSplitLines = null
                },
            )
            FilterChip(stringResource(R.string.entry_custom), customSplitLines != null, onClick = {
                templateId = null
                customSplitMode = SplitMode.PERCENT
                customSplitLines =
                    accounts.mapIndexed { index, candidate ->
                        SplitLine("custom-${candidate.id}", "custom", candidate.id, SplitMode.PERCENT, if (index == 0) 10_000 else 0)
                    }
            })
            customSplitLines?.let { customLines ->
                Text(stringResource(R.string.entry_custom_allocation), style = MizanType.labelCaps)
                ChipRow {
                    FilterChip(stringResource(R.string.entry_percent), customSplitMode == SplitMode.PERCENT, {
                        customSplitMode = SplitMode.PERCENT
                        customSplitLines = customLines.map { it.copy(mode = SplitMode.PERCENT) }
                    })
                    FilterChip(stringResource(R.string.p13_fixed), customSplitMode == SplitMode.FIXED, {
                        customSplitMode = SplitMode.FIXED
                        customSplitLines = customLines.map { it.copy(mode = SplitMode.FIXED) }
                    })
                }
                customLines.forEach { line ->
                    val accountName = accounts.firstOrNull { it.id == line.accountId }?.name ?: line.accountId
                    // Percent lines hold hundredths of a percent and fixed lines hold the currency's minor units; both are typed in whole units.
                    val shift = if (customSplitMode == SplitMode.PERCENT) 2 else decimalsOrNull ?: 2
                    val value =
                        BigDecimal
                            .valueOf(line.value)
                            .movePointLeft(shift)
                            .stripTrailingZeros()
                            .toPlainString()
                    Field(
                        value = value,
                        onValueChange = { entered ->
                            val nextValue = runCatching { BigDecimal(entered).movePointRight(shift).longValueExact() }.getOrDefault(0)
                            customSplitLines =
                                customLines.map {
                                    if (it.accountId ==
                                        line.accountId
                                    ) {
                                        it.copy(mode = customSplitMode, value = nextValue)
                                    } else {
                                        it.copy(mode = customSplitMode)
                                    }
                                }
                        },
                        label =
                            stringResource(
                                if (customSplitMode ==
                                    SplitMode.PERCENT
                                ) {
                                    R.string.entry_split_percent_label
                                } else {
                                    R.string.entry_split_fixed_label
                                },
                                accountName,
                                currency,
                            ),
                        masked = hideAmounts && customSplitMode == SplitMode.FIXED,
                    )
                }
            }
            val splitNow = splitAllocations(amount, activeSplitLines, templates.firstOrNull { it.id == templateId }?.remainderAccountId)
            val live = splitNow.allocations
            if (splitNow.invalid) {
                Text(stringResource(R.string.entry_split_invalid), color = Mizan.colors.expense, style = MizanType.bodySmall)
            }
            Text(
                stringResource(
                    R.string.entry_split_remainder,
                    amountLabel(amount - live.sumOf { it.amountMinor }, currency, AmountStyle.NEUTRAL, hideAmounts),
                ),
                style = MizanType.bodySmall,
            )
            live.forEach { allocation ->
                Text(
                    stringResource(
                        R.string.entry_split_allocation,
                        accounts.firstOrNull { it.id == allocation.accountId }?.name ?: allocation.accountId,
                        amountLabel(allocation.amountMinor, currency, AmountStyle.NEUTRAL, hideAmounts),
                    ),
                )
            }
            MizanButton(stringResource(R.string.entry_apply_split), { showSplitSheet = false }, modifier = Modifier.fillMaxWidth())
        }
    }
    if (showRecordTemplates) {
        BottomSheet(onDismissRequest = { showRecordTemplates = false }) {
            Text(stringResource(R.string.entry_one_tap_templates), style = MizanType.section)
            recordTemplates.forEach { preset ->
                FilterChip(preset.name, false, onClick = {
                    applyPreset(preset)
                    showRecordTemplates = false
                })
            }
        }
    }
    if (showCategoryPicker) {
        BottomSheet(onDismissRequest = { showCategoryPicker = false }, expanded = true) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.entry_choose_category), style = MizanType.section)
                Field(categorySearch, { categorySearch = it }, stringResource(R.string.setup_categories_search))
                Text(stringResource(R.string.entry_frequent), style = MizanType.labelCaps)
                categories.take(6).forEach { category ->
                    FilterChip(category.name, category.id == categoryId, onClick = {
                        categoryId = category.id
                        showCategoryPicker = false
                    })
                }
                Text(stringResource(R.string.entry_all_categories), style = MizanType.labelCaps)
                categories.filter { it.parentId == null && it.name.contains(categorySearch, ignoreCase = true) }.forEach { parent ->
                    FilterChip(
                        label = if (expandedCategoryParentId == parent.id) "⌄ ${parent.name}" else "› ${parent.name}",
                        selected = parent.id == categoryId,
                        onClick = {
                            val children = categories.filter { it.parentId == parent.id }
                            if (children.isEmpty()) {
                                categoryId = parent.id
                                showCategoryPicker = false
                            } else {
                                expandedCategoryParentId = if (expandedCategoryParentId == parent.id) null else parent.id
                            }
                        },
                    )
                    if (expandedCategoryParentId == parent.id) {
                        categories.filter { it.parentId == parent.id }.forEach { child ->
                            FilterChip("  ${child.name}", child.id == categoryId, onClick = {
                                categoryId = child.id
                                showCategoryPicker = false
                            })
                        }
                    }
                }
                Field(newCategoryName, { newCategoryName = it }, stringResource(R.string.entry_new_category))
                MizanButton(
                    stringResource(R.string.entry_create_category),
                    onClick = {
                        val name = newCategoryName.trim()
                        if (name.isNotEmpty()) {
                            scope.launch {
                                val id = UUID.randomUUID().toString()
                                repository.saveCategory(
                                    CategoryEntity(
                                        id,
                                        null,
                                        name,
                                        "category",
                                        "#F2B84B",
                                        if (kind == "INCOME") "INCOME" else "EXPENSE",
                                    ),
                                )
                                categoryId = id
                                newCategoryName = ""
                                showCategoryPicker = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private val DEBT_RECORD_KINDS = setOf("DEBT_LEND", "DEBT_BORROW", "DEBT_REPAY_IN", "DEBT_REPAY_OUT")

private fun debtKindLabel(kind: String): Int =
    when (kind) {
        "DEBT_LEND" -> R.string.entry_debt_kind_lend
        "DEBT_BORROW" -> R.string.entry_debt_kind_borrow
        "DEBT_REPAY_IN" -> R.string.entry_debt_kind_repay_in
        else -> R.string.entry_debt_kind_repay_out
    }

@Composable
private fun AccountChips(
    accounts: List<AccountEntity>,
    selectedId: String,
    onSelected: (String) -> Unit,
) {
    ChipRow {
        accounts.forEach { account ->
            FilterChip(account.name, account.id == selectedId, { onSelected(account.id) })
        }
    }
}

@Composable
private fun CurrencyChips(
    currencies: List<String>,
    selected: String,
    onSelected: (String) -> Unit,
) {
    ChipRow {
        currencies.forEach { currency ->
            FilterChip(currency, currency == selected, { onSelected(currency) })
        }
    }
}

/** [invalid] means a split is set but cannot be applied; the income is then not saved at all, never posted to one account. */
private data class SplitAllocations(
    val allocations: List<IncomeAllocation>,
    val invalid: Boolean = false,
)

private fun splitAllocations(
    amount: Long,
    lines: List<SplitLine>,
    remainderAccountId: String?,
): SplitAllocations =
    if (amount <= 0L || lines.isEmpty()) {
        SplitAllocations(emptyList())
    } else {
        runCatching { IncomeSplitCalculator.allocate(amount, lines, remainderAccountId).allocations }
            .fold({ SplitAllocations(it) }, { SplitAllocations(emptyList(), invalid = true) })
    }

@Composable
private fun ReceiptThumbnail(
    uri: String,
    ordinal: Int,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    var image by remember(uri) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    androidx.compose.runtime.LaunchedEffect(uri) {
        image =
            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver
                        .openInputStream(Uri.parse(uri))
                        ?.use(BitmapFactory::decodeStream)
                        ?.asImageBitmap()
                }.getOrNull()
            }
    }
    ListCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onRemove),
    ) {
        Row(
            modifier = Modifier.padding(MizanSpace.inCard),
            horizontalArrangement = Arrangement.spacedBy(MizanSpace.inCard),
        ) {
            image?.let {
                Image(
                    bitmap = it,
                    contentDescription = stringResource(R.string.entry_receipt_tap_to_remove, ordinal),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp),
                )
            }
            Text(
                if (image ==
                    null
                ) {
                    stringResource(R.string.entry_receipt_loading, ordinal)
                } else {
                    stringResource(R.string.entry_receipt_tap_to_remove_2, ordinal)
                },
                style = MizanType.bodySmall,
            )
        }
    }
}

@Composable
private fun V2EntryBudgetLine(
    repository: MizanRepository,
    budgets: List<BudgetEntity>,
    accountId: String,
    categoryId: String,
    bookedDate: LocalDate,
    hideAmounts: Boolean,
) {
    val weekStart by remember(repository) { repository.observeWeekStart() }.collectAsStateWithLifecycle(DEFAULT_WEEK_START)
    val applicable =
        budgets.filter { budget ->
            when (budget.scope) {
                "ALL" -> true
                "ACCOUNT" -> accountId in budget.scopeIds.split(',')
                "CATEGORY" -> categoryId in budget.scopeIds.split(',')
                else -> false
            }
        }
    var summary by remember(applicable, bookedDate) { mutableStateOf<Pair<String, Long>?>(null) }
    androidx.compose.runtime.LaunchedEffect(applicable, bookedDate, weekStart) {
        summary =
            applicable.firstOrNull()?.let { budget ->
                val window =
                    runCatching {
                        budgetWindow(
                            BudgetPeriod.valueOf(budget.period),
                            bookedDate,
                            weekStart,
                            budget.startDate?.let(LocalDate::parse),
                            budget.endDate?.let(LocalDate::parse),
                        )
                    }.getOrNull() ?: return@let null
                val spent =
                    repository.budgetSpent(
                        window.start.toString(),
                        minOf(bookedDate, window.end).toString(),
                        budget.scope,
                        budget.scopeIds,
                    )
                val remaining = budget.limitMinor - spent
                budget.name to remaining
            }
    }
    summary?.let { (name, remaining) ->
        // Budgets are kept in the base currency, EGP.
        Text(
            stringResource(
                if (remaining >= 0L) R.string.entry_budget_left else R.string.entry_budget_over,
                name,
                amountLabel(kotlin.math.abs(remaining), "EGP", AmountStyle.NEUTRAL, hideAmounts),
            ),
            color = Mizan.colors.dim,
            style = MizanType.bodySmall,
        )
    }
}

/** Without the currency's decimals nothing can be read yet, so the field counts as empty. */
private fun entryField(
    text: String,
    decimals: Int?,
): EntryAmount = decimals?.let { EntryCalculator.parse(text, it) } ?: EntryAmount.Invalid(EntryAmount.Error.EMPTY)
