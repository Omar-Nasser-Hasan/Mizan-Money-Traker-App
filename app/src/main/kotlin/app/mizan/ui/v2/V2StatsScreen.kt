// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mizan.R
import app.mizan.data.db.AccountBalanceRow
import app.mizan.data.db.AccountEntity
import app.mizan.data.db.AssetEntity
import app.mizan.data.db.AssetTransactionEntity
import app.mizan.data.db.CategoryEntity
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.db.DebtEntity
import app.mizan.data.db.DebtRepaymentRow
import app.mizan.data.db.FxRateEntity
import app.mizan.data.db.LabelEntity
import app.mizan.data.db.PayeeEntity
import app.mizan.data.db.PriceSnapshotEntity
import app.mizan.data.db.StatsEntryRow
import app.mizan.data.db.StatsRecordRow
import app.mizan.data.io.StatsImageExport
import app.mizan.data.prices.priceKey
import app.mizan.data.repository.MizanRepository
import app.mizan.data.repository.TrackerSnapshot
import app.mizan.data.repository.safePosition
import app.mizan.data.repository.toDomainTrade
import app.mizan.domain.assets.AssetTransaction
import app.mizan.domain.assets.AssetTransactionKind
import app.mizan.domain.assets.AssetValuation
import app.mizan.domain.ledger.AmountRange
import app.mizan.domain.ledger.EntryAmount
import app.mizan.domain.ledger.EntryCalculator
import app.mizan.domain.money.MoneyMath
import app.mizan.domain.plan.NetWorthMath
import app.mizan.domain.stats.CurrencyAmounts
import app.mizan.domain.stats.Period
import app.mizan.domain.stats.StatKind
import app.mizan.domain.stats.StatPeriods
import app.mizan.domain.stats.StatRecord
import app.mizan.domain.stats.StatsEngine
import app.mizan.domain.stats.compare
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private enum class StatsPage(
    val title: String,
    @StringRes val labelRes: Int,
) {
    CASH_FLOW("Cash flow", R.string.stats_cash_flow),
    SPENDING("Spending", R.string.stats_spending),
    BALANCE("Balance", R.string.stats_balance),
    OUTLOOK("Outlook", R.string.stats_outlook),
    REPORTS("Reports", R.string.stats_reports),
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun V2StatsScreen(
    repository: MizanRepository,
    periodState: PeriodState,
    accountFilterId: String?,
    hideAmounts: Boolean,
    investmentRateTargetBps: Long = 1_500L,
    selectedPage: String,
    onPageSelected: (String) -> Unit,
    onOpenPeriod: () -> Unit,
    onAccountSelected: (String?) -> Unit,
    onGoDeeper: (String) -> Unit,
) {
    val page = StatsPage.entries.firstOrNull { it.title == selectedPage } ?: StatsPage.BALANCE
    val today by produceState(LocalDate.now(ZoneId.of("Africa/Cairo"))) {
        while (true) {
            value = LocalDate.now(ZoneId.of("Africa/Cairo"))
            delay(60_000L)
        }
    }
    val period = remember(periodState, today) { periodState.toStatsPeriod(today) }
    val rows by remember(repository) { repository.observeStatsRows() }.collectAsStateWithLifecycle(emptyList())
    val entries by remember(repository) { repository.observeStatsEntries() }.collectAsStateWithLifecycle(emptyList())
    val balances by remember(repository) { repository.observeAllAccountBalances() }.collectAsStateWithLifecycle(emptyList())
    // Null until every input has loaded, so Unallocated never shows a half-loaded figure.
    val trackerSnapshot by remember(repository) { repository.observeTrackerSnapshot() }.collectAsStateWithLifecycle(null)
    val rates by remember(repository) { repository.observeLatestFxRates() }.collectAsStateWithLifecycle(emptyList())
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val categories by remember(repository) { repository.observeCategories("EXPENSE") }.collectAsStateWithLifecycle(emptyList())
    val categoriesForNames by remember(repository) { repository.observeAllCategories() }.collectAsStateWithLifecycle(emptyList())
    val labels by remember(repository) { repository.observeLabels() }.collectAsStateWithLifecycle(emptyList())
    val payees by remember(repository) { repository.observePayees() }.collectAsStateWithLifecycle(emptyList())
    val assets by remember(repository) { repository.observeAssets() }.collectAsStateWithLifecycle(emptyList())
    val trades by remember(repository) { repository.observeAllAssetTransactions() }.collectAsStateWithLifecycle(emptyList())
    val prices by remember(repository) { repository.observeLatestPrices() }.collectAsStateWithLifecycle(emptyList())
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    val debts by remember(repository) { repository.observeAllDebts() }.collectAsStateWithLifecycle(emptyList())
    val debtRepaymentRows by remember(repository) { repository.observeDebtRepaymentRows() }.collectAsStateWithLifecycle(emptyList())
    val debtRateHistory by remember(repository) { repository.observeFxHistory() }.collectAsStateWithLifecycle(emptyList())
    val debtRepayments by remember(repository) { repository.observeDebtRepaymentTotals() }.collectAsStateWithLifecycle(emptyList())
    val plannedPayments by remember(repository) { repository.observePlannedPayments() }.collectAsStateWithLifecycle(emptyList())
    val plannedOccurrences by remember(repository) { repository.observePlannedOccurrences() }.collectAsStateWithLifecycle(emptyList())
    val incomeCategories by remember(repository) { repository.observeCategories("INCOME") }.collectAsStateWithLifecycle(emptyList())
    val selectedPeriod = period.through(today)
    val outlookEnd = periodState.outlookEnd(today)
    val previous = StatPeriods.previous(selectedPeriod, periodState.shape).through(today)
    val lastYear = StatPeriods.lastYear(selectedPeriod).through(today)
    val fullPrevious = StatPeriods.previous(period, periodState.shape)
    val fullLastYear = StatPeriods.lastYear(period)
    val inputKey = "${rows.size}-${entries.size}-${accounts.size}-${balances.size}"
    var snapshotKey by remember { mutableStateOf<String?>(null) }
    var outlookKey by remember { mutableStateOf<String?>(null) }
    var reportsKey by remember { mutableStateOf<String?>(null) }
    var snapshotReady by remember { mutableStateOf(false) }
    val snapshot by produceState(
        StatsSnapshot.empty(),
        page != StatsPage.OUTLOOK && page != StatsPage.REPORTS,
        rows,
        entries,
        balances,
        rates,
        accounts,
        categories,
        categoriesForNames,
        labels,
        payees,
        assets,
        trades,
        prices,
        currencies,
        debts,
        debtRepaymentRows,
        debtRateHistory,
        selectedPeriod,
        previous,
        lastYear,
        fullPrevious,
        fullLastYear,
        accountFilterId,
    ) {
        snapshotReady = false
        if (page == StatsPage.OUTLOOK || page == StatsPage.REPORTS) return@produceState
        value =
            withContext(Dispatchers.Default) {
                StatsSnapshot.create(
                    rows,
                    entries,
                    balances,
                    rates,
                    accounts,
                    categoriesForNames,
                    labels,
                    payees,
                    assets,
                    trades,
                    prices,
                    currencies,
                    debts,
                    selectedPeriod,
                    previous,
                    lastYear,
                    accountFilterId,
                    debtRepaymentRows,
                    debtRateHistory,
                    fullPrevious,
                    fullLastYear,
                    period.days,
                )
            }
        snapshotKey = inputKey
        snapshotReady = true
    }
    val context = LocalContext.current
    val hostView = LocalView.current
    val scope = rememberCoroutineScope()
    val tokens = Mizan.colors
    var includeTypicalIncome by rememberSaveable { mutableStateOf(false) }
    val outlook by produceState<OutlookStats?>(
        null,
        page,
        rows,
        balances,
        accounts,
        categories,
        plannedPayments,
        plannedOccurrences,
        debts,
        debtRepayments,
        entries,
        currencies,
        rates,
        selectedPeriod,
        outlookEnd,
        today,
        accountFilterId,
        includeTypicalIncome,
    ) {
        value = null
        if (page != StatsPage.OUTLOOK) return@produceState
        value =
            withContext(Dispatchers.Default) {
                OutlookStats.create(
                    rows,
                    balances,
                    accounts,
                    categories,
                    plannedPayments,
                    plannedOccurrences,
                    entries,
                    currencies,
                    rates,
                    selectedPeriod,
                    outlookEnd,
                    today,
                    accountFilterId,
                    includeTypicalIncome,
                    debts,
                    debtRepayments,
                )
            }
        outlookKey = inputKey
    }
    val reports by produceState<ReportsStats?>(
        null,
        page,
        rows,
        entries,
        balances,
        accounts,
        categories,
        incomeCategories,
        selectedPeriod,
        today,
        accountFilterId,
    ) {
        value = null
        if (page != StatsPage.REPORTS) return@produceState
        value =
            withContext(Dispatchers.Default) {
                ReportsStats.create(
                    rows,
                    entries,
                    balances,
                    accounts,
                    categories,
                    incomeCategories,
                    selectedPeriod,
                    today,
                    accountFilterId,
                    periodState.shape,
                )
            }
        reportsKey = inputKey
    }
    val share: (String, androidx.compose.ui.geometry.Rect) -> Unit = { title, bounds ->
        scope.launch { shareCard(context, hostView, title, bounds) }
    }

    val ready =
        when (page) {
            StatsPage.OUTLOOK -> outlook != null && outlookKey == inputKey
            StatsPage.REPORTS -> reports != null && reportsKey == inputKey
            else -> snapshotReady && snapshotKey == inputKey
        }
    Column(
        Modifier
            .fillMaxSize()
            .background(
                tokens.bg,
            ).then(if (ready) Modifier.testTag("stats-ready-${page.title}-$inputKey") else Modifier),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            StatsPage.entries.forEach { item ->
                val pageLabel = stringResource(item.labelRes)
                Column(
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clickable(role = Role.Tab) { onPageSelected(item.title) }
                        .semantics { contentDescription = pageLabel },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(pageLabel, color = if (page == item) tokens.primary else tokens.dim, style = MizanType.bodySmall)
                    if (page == item) Spacer(Modifier.padding(top = 4.dp).size(width = 28.dp, height = 2.dp).background(tokens.primary))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilterChip(label = "${period.start} – ${period.end}", selected = false, onClick = onOpenPeriod)
            AccountFilter(accounts, accountFilterId, onAccountSelected, Modifier.weight(1f))
        }
        when (page) {
            StatsPage.CASH_FLOW -> {
                CashFlowPage(snapshot, hideAmounts, share, period)
            }

            StatsPage.SPENDING -> {
                SpendingPage(snapshot, hideAmounts, onGoDeeper, share)
            }

            StatsPage.BALANCE -> {
                BalancePage(
                    snapshot = snapshot,
                    hide = hideAmounts,
                    period = selectedPeriod,
                    chartPeriod = period,
                    repository = repository,
                    trackerSnapshot = trackerSnapshot,
                    share = share,
                )
            }

            StatsPage.OUTLOOK -> {
                outlook?.let { data ->
                    V2StatsOutlookPage(data, hideAmounts, includeTypicalIncome, { includeTypicalIncome = it }, share)
                } ?: StatsLoadingPage(stringResource(R.string.stats_loading_forecast))
            }

            StatsPage.REPORTS -> {
                reports?.let { data -> V2StatsReportsPage(data, selectedPeriod, investmentRateTargetBps, hideAmounts, onGoDeeper, share) }
                    ?: StatsLoadingPage(stringResource(R.string.stats_loading_reports))
            }
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun AccountFilter(
    accounts: List<AccountEntity>,
    selected: String?,
    onSelected: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = accounts.firstOrNull { it.id == selected }?.name ?: stringResource(R.string.period_all_accounts)
    Box(modifier) {
        FilterChip(label = label, selected = false, onClick = { expanded = true })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.period_all_accounts)) }, onClick = {
                onSelected(null)
                expanded = false
            })
            accounts.filterNot { it.archived }.forEach { account ->
                DropdownMenuItem(text = { Text(account.name) }, onClick = {
                    onSelected(account.id)
                    expanded = false
                })
            }
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
internal fun PaymentSourceBalancesCard(
    repository: MizanRepository,
    snapshot: TrackerSnapshot,
    hideAmounts: Boolean,
) {
    var editing by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    val amounts = snapshot.amounts
    val reconciliation = snapshot.reconciliation
    val held = amounts.currencies.keys.sortedWith(compareBy({ it != "EGP" }, { it }))
    val foreign = held.filter { it != "EGP" }
    Column(Modifier.padding(horizontal = 16.dp)) {
        ListCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.stats_cash_bank_card), style = MizanType.body)
                    MizanButton(stringResource(R.string.p13_edit), { editing = true }, kind = MizanButtonKind.Ghost)
                }
                SourceBalanceRow(
                    stringResource(R.string.trade_method_cash),
                    held.map { it to amounts.cash(it) },
                    reconciliation.cashEgpMinor.takeIf { foreign.isNotEmpty() },
                    reconciliation.noRateCurrencies,
                    hideAmounts,
                )
                SourceBalanceRow(
                    stringResource(R.string.trade_method_bank),
                    held.map { it to amounts.bank(it) },
                    reconciliation.bankEgpMinor.takeIf { foreign.isNotEmpty() },
                    reconciliation.noRateCurrencies,
                    hideAmounts,
                )
                SourceBalanceRow(
                    stringResource(R.string.stats_card_owed),
                    listOf("EGP" to amounts.creditOwedMinor),
                    null,
                    emptySet(),
                    hideAmounts,
                )
                foreign.forEach { code ->
                    val fetchedAt = snapshot.rateFetchedAt[code] ?: return@forEach
                    val hours = ((System.currentTimeMillis() - fetchedAt).coerceAtLeast(0) / 3_600_000)
                    Text(
                        stringResource(R.string.payment_source_rate_age, code, hours),
                        style = MizanType.bodySmall,
                        color = Mizan.colors.dim,
                    )
                }
                if (reconciliation.noRateCurrencies.isNotEmpty()) {
                    Text(
                        stringResource(R.string.no_rate_excluded_note, reconciliation.noRateCurrencies.joinToString(", ")),
                        style = MizanType.bodySmall,
                        color = Mizan.colors.warning,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        stringResource(R.string.payment_source_unallocated),
                        style = MizanType.labelCaps,
                        color = Mizan.colors.dim,
                    )
                    AmountText(
                        reconciliation.unallocatedMinor,
                        "EGP",
                        hideAmounts = hideAmounts,
                        textStyle = MizanType.bodySmall,
                        color = Mizan.colors.dim,
                    )
                }
                Text(stringResource(R.string.payment_source_unallocated_help), style = MizanType.bodySmall, color = Mizan.colors.dim)
                MizanButton(stringResource(R.string.move_title), { moving = true }, Modifier.fillMaxWidth(), MizanButtonKind.Secondary)
            }
        }
    }
    if (moving) MoveMoneySheet(repository, snapshot, hideAmounts) { moving = false }
    if (editing) EditTrackerSheet(repository, snapshot, hideAmounts) { editing = false }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun EditTrackerSheet(
    repository: MizanRepository,
    snapshot: TrackerSnapshot,
    hideAmounts: Boolean,
    onDismiss: () -> Unit,
) {
    val amounts = snapshot.amounts
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    var currency by remember { mutableStateOf("EGP") }
    val decimals = snapshot.decimals[currency] ?: 2
    var cash by remember(
        currency,
        hideAmounts,
    ) { mutableStateOf(if (hideAmounts) "" else sourceAmountText(amounts.cash(currency), decimals)) }
    var bank by remember(
        currency,
        hideAmounts,
    ) { mutableStateOf(if (hideAmounts) "" else sourceAmountText(amounts.bank(currency), decimals)) }
    var credit by remember(hideAmounts) { mutableStateOf(if (hideAmounts) "" else sourceAmountText(amounts.creditOwedMinor, 2)) }
    val scope = rememberCoroutineScope()
    val cashMinor = (cashOrBankAmount(cash, decimals) as? EntryAmount.Valid)?.minor
    val bankMinor = (cashOrBankAmount(bank, decimals) as? EntryAmount.Valid)?.minor
    val creditMinor = (cardOwedAmount(credit) as? EntryAmount.Valid)?.minor
    val choices =
        (currencies.filter { it.enabled }.map { it.code } + amounts.currencies.keys + "EGP").distinct().sortedWith(
            compareBy({
                it !=
                    "EGP"
            }, { it }),
        )
    BottomSheet(onDismissRequest = onDismiss) {
        Text(stringResource(R.string.stats_edit_cash_bank_card), style = MizanType.section)
        Text(stringResource(R.string.payment_source_edit_help), style = MizanType.bodySmall)
        ChipRow { choices.forEach { code -> FilterChip(code, currency == code, { currency = code }) } }
        Field(
            cash,
            { cash = it },
            stringResource(R.string.stats_cash_on_hand, currency),
            errorText = amountInputError(cashOrBankAmount(cash, decimals), currency, decimals, numberOnly = true),
            masked = hideAmounts,
        )
        Field(
            bank,
            { bank = it },
            stringResource(R.string.stats_bank_balance, currency),
            errorText = amountInputError(cashOrBankAmount(bank, decimals), currency, decimals, numberOnly = true),
            masked = hideAmounts,
        )
        Field(
            credit,
            { credit = it },
            stringResource(R.string.stats_credit_card_owed_egp),
            errorText = amountInputError(cardOwedAmount(credit), "EGP", 2, numberOnly = true),
            masked = hideAmounts,
        )
        MizanButton(
            stringResource(R.string.stats_save_balances),
            {
                val cashValue = cashMinor ?: return@MizanButton
                val bankValue = bankMinor ?: return@MizanButton
                val creditValue = creditMinor ?: return@MizanButton
                scope.launch {
                    repository.setPaymentSourceBalances(
                        amounts.withCurrency(currency, CurrencyAmounts(cashValue, bankValue)).withCreditOwed(creditValue),
                    )
                    onDismiss()
                }
            },
            Modifier.fillMaxWidth(),
            enabled = cashMinor != null && bankMinor != null && creditMinor != null,
        )
        MizanButton(stringResource(R.string.payment_source_cancel), onDismiss, Modifier.fillMaxWidth(), MizanButtonKind.Ghost)
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun MoveMoneySheet(
    repository: MizanRepository,
    snapshot: TrackerSnapshot,
    hideAmounts: Boolean,
    onDismiss: () -> Unit,
) {
    val amounts = snapshot.amounts
    var currency by remember { mutableStateOf("EGP") }
    var fromBank by remember { mutableStateOf(true) }
    var amount by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var failed by remember(amount, fromBank, currency) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val decimals = snapshot.decimals[currency] ?: 2
    val parsed = EntryCalculator.parseNumber(amount, decimals, AmountRange.POSITIVE)
    val value = (parsed as? EntryAmount.Valid)?.minor
    val tooMuch = value != null && value > if (fromBank) amounts.bank(currency) else amounts.cash(currency)
    val tooMuchError = stringResource(if (fromBank) R.string.move_more_than_bank else R.string.move_more_than_cash)
    val failedError = stringResource(R.string.move_failed)
    val error =
        amountInputError(parsed, currency, decimals, numberOnly = true)
            ?: tooMuchError.takeIf { tooMuch }
            ?: failedError.takeIf { failed }
    val choices = (amounts.currencies.keys + "EGP").sortedWith(compareBy({ it != "EGP" }, { it }))
    BottomSheet(onDismissRequest = onDismiss) {
        Text(stringResource(R.string.move_title), style = MizanType.section)
        if (choices.size > 1) ChipRow { choices.forEach { code -> FilterChip(code, currency == code, { currency = code }) } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(stringResource(R.string.move_withdraw), fromBank, { fromBank = true }, Modifier.weight(1f))
            FilterChip(stringResource(R.string.move_deposit), !fromBank, { fromBank = false }, Modifier.weight(1f))
        }
        Field(
            amount,
            { amount = it },
            stringResource(R.string.move_amount_label, currency),
            errorText = error,
            masked = hideAmounts,
        )
        MizanButton(
            stringResource(if (fromBank) R.string.move_withdraw_action else R.string.move_deposit_action),
            {
                val minor = value ?: return@MizanButton
                saving = true
                scope.launch {
                    runCatching { repository.moveTrackedCashBank(currency, minor, fromBank) }
                        .onSuccess { onDismiss() }
                        .onFailure {
                            failed = true
                            saving = false
                        }
                }
            },
            Modifier.fillMaxWidth(),
            enabled = !saving && value != null && !tooMuch,
        )
    }
}

/** One of Cash, Bank or Card owed: a line per currency, each in its own currency, and the optional EGP total. */
@Composable
@Suppress("ktlint:standard:function-naming")
private fun SourceBalanceRow(
    label: String,
    lines: List<Pair<String, Long>>,
    egpTotalMinor: Long?,
    noRateCurrencies: Set<String>,
    hideAmounts: Boolean,
) {
    val shown = lines.filter { it.second != 0L }.ifEmpty { listOf("EGP" to 0L) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MizanType.labelCaps, color = Mizan.colors.dim, maxLines = 1)
        Column(horizontalAlignment = Alignment.End) {
            shown.forEach { (currency, minor) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (currency in noRateCurrencies) NoRatePill()
                    AmountText(minor, currency, hideAmounts = hideAmounts, textStyle = MizanType.bodySmall)
                }
            }
            egpTotalMinor?.let {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.payment_source_in_egp), style = MizanType.bodySmall, color = Mizan.colors.dim)
                    AmountText(it, "EGP", hideAmounts = hideAmounts, textStyle = MizanType.bodySmall, color = Mizan.colors.dim)
                }
            }
        }
    }
}

private fun sourceAmountText(
    minor: Long,
    decimals: Int,
) = BigDecimal.valueOf(minor, decimals).setScale(decimals, RoundingMode.HALF_UP).toPlainString()

/** Cash and bank portions may be negative. */
internal fun cashOrBankAmount(
    value: String,
    decimals: Int,
): EntryAmount = EntryCalculator.parseNumber(value, decimals, AmountRange.ANY)

internal fun cardOwedAmount(value: String): EntryAmount = EntryCalculator.parseNumber(value, 2, AmountRange.ZERO_OR_MORE)

@Composable
@Suppress("ktlint:standard:function-naming")
internal fun CashFlowPage(
    snapshot: StatsSnapshot,
    hide: Boolean,
    share: (String, androidx.compose.ui.geometry.Rect) -> Unit,
    chartPeriod: Period,
) {
    var cumulative by rememberSaveable { mutableStateOf(true) }
    var metric by remember { mutableStateOf("Cash flow") }
    var compareLastYear by remember { mutableStateOf(false) }
    val tokens = Mizan.colors
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding =
            androidx.compose.foundation.layout
                .PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ShareableCard(stringResource(R.string.stats_cash_flow), share) {
                Text(stringResource(R.string.stats_am_i_spending_less_than_i), color = tokens.dim, style = MizanType.bodySmall)
                Spacer(Modifier.height(10.dp))
                Text(
                    if (hide) HIDDEN_AMOUNT else signedAmount(snapshot.current.netMinor),
                    color = tokens.income,
                    style = MizanType.amountLarge,
                )
                Text(changeText(snapshot.cashFlowChange, hide), color = tokens.income, style = MizanType.bodySmall)
                Spacer(Modifier.height(14.dp))
                MetricBar(
                    stringResource(R.string.home_income),
                    snapshot.current.incomeMinor,
                    snapshot.current.expenseMinor,
                    tokens.income,
                    hide,
                )
                MetricBar(
                    stringResource(R.string.home_expenses),
                    snapshot.current.expenseMinor,
                    snapshot.current.incomeMinor,
                    tokens.expense,
                    hide,
                )
            }
        }
        item {
            ShareableCard(stringResource(R.string.stats_cash_flow_trend), share) {
                ChipRow {
                    FilterChip(stringResource(R.string.stats_trend), !cumulative, { cumulative = false })
                    FilterChip(stringResource(R.string.stats_cumulative), cumulative, { cumulative = true })
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (cumulative) {
                        stringResource(
                            R.string.stats_running_net_cash_flow,
                        )
                    } else {
                        stringResource(R.string.stats_net_cash_flow_by_day)
                    },
                    color = tokens.dim,
                    style = MizanType.bodySmall,
                )
                if (cumulative) {
                    MzAreaChart(
                        snapshot.cumulative,
                        Modifier.fillMaxWidth(),
                        hideAmounts = hide,
                        chartHeight = 160.dp,
                        xAxisLabels = chartDateLabels((0 until chartPeriod.days).map { chartPeriod.start.plusDays(it.toLong()) }),
                        pointLabels = chartPointDateLabels(snapshot.daily.map { it.first }),
                        chartSlotCount = chartPeriod.days,
                    )
                } else {
                    MzLineChart(
                        snapshot.daily.map { it.second.netMinor },
                        Modifier.fillMaxWidth(),
                        hideAmounts = hide,
                        chartHeight = 160.dp,
                        xAxisLabels = chartDateLabels((0 until chartPeriod.days).map { chartPeriod.start.plusDays(it.toLong()) }),
                        pointLabels = chartPointDateLabels(snapshot.daily.map { it.first }),
                        chartSlotCount = chartPeriod.days,
                    )
                }
            }
        }
        item {
            ShareableCard(stringResource(R.string.stats_period_comparison), share) {
                val comparisonAmount =
                    when (metric) {
                        "Income" -> snapshot.current.incomeMinor
                        "Expenses" -> snapshot.current.expenseMinor
                        else -> snapshot.current.netMinor
                    }
                Text(stringResource(R.string.stats_this_period), color = tokens.dim, style = MizanType.labelCaps)
                Text(
                    if (hide) HIDDEN_AMOUNT else amount(comparisonAmount),
                    color = tokens.text,
                    style = MizanType.amountLarge,
                )
                ChipRow {
                    listOf(
                        "Cash flow" to R.string.stats_cash_flow,
                        "Expenses" to R.string.home_expenses,
                        "Income" to R.string.home_income,
                    ).forEach { (key, label) ->
                        FilterChip(stringResource(label), metric == key, { metric = key })
                    }
                }
                MzMultiLine(
                    current = snapshot.series(metric)[0],
                    previous = snapshot.series(metric)[1],
                    lastYear = if (compareLastYear) snapshot.series(metric)[2] else null,
                    modifier = Modifier.fillMaxWidth(),
                    hideAmounts = hide,
                    chartHeight = 160.dp,
                    xAxisLabels = chartDateLabels((0 until chartPeriod.days).map { chartPeriod.start.plusDays(it.toLong()) }),
                    pointLabels = chartPointDateLabels((0 until chartPeriod.days).map { chartPeriod.start.plusDays(it.toLong()) }),
                    chartSlotCount = chartPeriod.days,
                )
                Toggle(compareLastYear, { compareLastYear = it }, stringResource(R.string.stats_compare_with_last_year))
            }
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
internal fun SpendingPage(
    snapshot: StatsSnapshot,
    hide: Boolean,
    goDeeper: (String) -> Unit,
    share: (String, androidx.compose.ui.geometry.Rect) -> Unit,
) {
    var labelsMode by remember { mutableStateOf(false) }
    var selectedSlice by remember { mutableStateOf<String?>(null) }
    val uncategorizedLabel = stringResource(R.string.plan_uncategorized)
    val tokens = Mizan.colors
    val values = if (labelsMode) snapshot.labels else snapshot.categories
    val visible = selectedSlice?.let { selected -> values.filter { it.first == selected } } ?: values
    val total = visible.sumOf { it.second }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding =
            androidx.compose.foundation.layout
                .PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ShareableCard(stringResource(R.string.stats_spending), share) {
                Text(stringResource(R.string.stats_where_does_my_money_go), color = tokens.dim, style = MizanType.bodySmall)
                Text(if (hide) HIDDEN_AMOUNT else amount(snapshot.current.expenseMinor), color = tokens.text, style = MizanType.amountLarge)
                Text(changeText(snapshot.expenseChange, hide), color = tokens.expense, style = MizanType.bodySmall)
                ChipRow {
                    FilterChip(stringResource(R.string.plan_categories), !labelsMode, {
                        labelsMode = false
                        selectedSlice = null
                    })
                    FilterChip(stringResource(R.string.entry_labels), labelsMode, {
                        labelsMode = true
                        selectedSlice = null
                    })
                }
                val slices =
                    visible.mapIndexed { index, row ->
                        MzDonutSlice(
                            if (labelsMode) {
                                snapshot.labelNames[row.first] ?: row.first
                            } else {
                                categoryDisplayName(
                                    snapshot,
                                    row.first,
                                    uncategorizedLabel,
                                )
                            },
                            row.second,
                            listOf(tokens.primary, tokens.income, tokens.transfer, Color(0xffA67BD8), tokens.expense, Color(0xffd17842))[
                                index %
                                    6,
                            ],
                        )
                    }
                MzDonut(
                    slices,
                    centerText = if (hide) "••••" else amount(total),
                    hideAmounts = hide,
                    changeText = stringResource(R.string.stats_egp_total_caps),
                    selectedIndex =
                        selectedSlice?.let { key ->
                            visible
                                .indexOfFirst {
                                    it.first ==
                                        key
                                }.takeIf { it >= 0 }
                        },
                    onSliceSelected = { index ->
                        val key = visible.getOrNull(index)?.first
                        selectedSlice =
                            if (selectedSlice == key) null else key
                    },
                )
                if (labelsMode) {
                    Text(
                        stringResource(R.string.stats_labels_overlap_records_with_multiple_labels),
                        color = tokens.dim,
                        style = MizanType.bodySmall,
                    )
                }
            }
        }
        items(visible, key = { it.first }) { (name, value) ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        selectedSlice =
                            if (selectedSlice ==
                                name
                            ) {
                                null
                            } else {
                                name
                            }
                    }.padding(horizontal = 4.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (labelsMode) snapshot.labelNames[name] ?: name else categoryDisplayName(snapshot, name, uncategorizedLabel),
                        Modifier.weight(1f),
                        style = MizanType.body,
                    )
                    Text(if (hide) "••••" else amount(value), style = MizanType.amountSmall)
                    Text(
                        "  ${changeText(if (labelsMode) snapshot.labelChanges[name] else snapshot.categoryChanges[name], hide)}",
                        color = tokens.dim,
                        style = MizanType.bodySmall,
                    )
                }
                Text(
                    if (hide) {
                        stringResource(
                            R.string.stats_of_spending,
                        )
                    } else {
                        stringResource(R.string.stats_of_spending_2, sharePercent(value, snapshot.current.expenseMinor))
                    },
                    color = tokens.dim,
                    style = MizanType.bodySmall,
                )
            }
        }
        item {
            ShareableCard(stringResource(R.string.stats_top_payees), share) {
                snapshot.payees.forEach {
                    Text(
                        "${snapshot.payeeNames[it.first] ?: it.first} · ${if (hide) "••••" else amount(it.second)}",
                        style = MizanType.body,
                    )
                }
            }
        }
        item {
            ShareableCard(stringResource(R.string.stats_weekday_profile), share) {
                val max = snapshot.weekdays.maxOfOrNull { it.second } ?: 0L
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    snapshot.weekdays.forEach { (day, value) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Spacer(
                                Modifier.size(22.dp, ((72L * value / max.coerceAtLeast(1L)).toInt()).dp).background(
                                    if (value ==
                                        max
                                    ) {
                                        tokens.primary
                                    } else {
                                        tokens.raised
                                    },
                                ),
                            )
                            Text(day.name.take(3), color = tokens.dim, style = MizanType.labelCaps)
                        }
                    }
                }
                Text(
                    stringResource(
                        R.string.stats_peak,
                        snapshot.weekdays.maxByOrNull { it.second }?.first?.name?.lowercase()?.replaceFirstChar(
                            Char::uppercase,
                        ) ?: "—",
                    ),
                    color = tokens.accentText,
                    style = MizanType.bodySmall,
                )
            }
        }
        item { Text(stringResource(R.string.stats_largest_expenses), style = MizanType.section) }
        items(snapshot.largest, key = { it.id }) { record ->
            ListRow(
                "receipt_long",
                stringResource(R.string.stats_expense),
                record.categoryId?.let { categoryDisplayName(snapshot, it, uncategorizedLabel) }
                    ?: stringResource(R.string.plan_uncategorized),
                record.date.toString(),
                trailing = {
                    Text(
                        if (hide) "••••" else amount(kotlin.math.abs(record.baseMinor)),
                        color = tokens.expense,
                        style = MizanType.amountSmall,
                    )
                },
                modifier =
                    Modifier.clickable {
                        goDeeper(record.categoryId ?: "uncategorized")
                    },
            )
        }
        item {
            MizanButton(
                stringResource(R.string.stats_go_deeper),
                {
                    goDeeper(
                        if (!labelsMode) {
                            selectedSlice ?: snapshot.categories
                                .firstOrNull()
                                ?.first
                                .orEmpty()
                        } else {
                            snapshot.categories
                                .firstOrNull()
                                ?.first
                                .orEmpty()
                        },
                    )
                },
                Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
internal fun BalancePage(
    snapshot: StatsSnapshot,
    hide: Boolean,
    period: Period,
    chartPeriod: Period = period,
    repository: MizanRepository? = null,
    trackerSnapshot: TrackerSnapshot? = null,
    share: (String, androidx.compose.ui.geometry.Rect) -> Unit,
) {
    var netWorth by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf<String?>(null) }
    val tokens = Mizan.colors
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding =
            androidx.compose.foundation.layout
                .PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (repository != null && trackerSnapshot != null) {
            item {
                PaymentSourceBalancesCard(repository, trackerSnapshot, hide)
            }
        }
        item {
            ShareableCard(stringResource(R.string.stats_balance_trend), share) {
                Text(stringResource(R.string.stats_do_i_have_more_money_than), color = tokens.dim, style = MizanType.bodySmall)
                ChipRow {
                    FilterChip(stringResource(R.string.stats_cash_only), !netWorth, { netWorth = false })
                    FilterChip(stringResource(R.string.home_net_worth), netWorth, { netWorth = true })
                }
                val shownTrend = if (netWorth) snapshot.netWorthTrend else snapshot.balanceTrend
                val shownChange = if (netWorth) snapshot.netWorthChange else snapshot.balanceChange
                Text(if (hide) HIDDEN_AMOUNT else amount(shownTrend.lastOrNull() ?: 0L), style = MizanType.amountLarge)
                Text(
                    stringResource(R.string.stats_vs_same_day_last_month, changeText(shownChange, hide)),
                    color = tokens.income,
                    style = MizanType.bodySmall,
                )
                val trendDates = (0 until shownTrend.size).map { period.start.plusDays(it.toLong()) }
                MzAreaChart(
                    shownTrend,
                    Modifier.fillMaxWidth(),
                    hideAmounts = hide,
                    chartHeight = 160.dp,
                    xAxisLabels = chartDateLabels((0 until chartPeriod.days).map { chartPeriod.start.plusDays(it.toLong()) }),
                    pointLabels = chartPointDateLabels(trendDates),
                    chartSlotCount = chartPeriod.days,
                )
                Text(
                    stringResource(R.string.stats_unrealized_exchange_gain_or_loss_is),
                    color = tokens.dim,
                    style = MizanType.bodySmall,
                )
            }
        }
        item {
            ShareableCard(stringResource(R.string.stats_balance_by_account), share) {
                val total = snapshot.accountBalances.sumOf { it.amount }
                Text(
                    snapshot.rateUpdatedAt?.let {
                        stringResource(
                            R.string.stats_rates_updated,
                            java.time.Instant
                                .ofEpochMilli(it)
                                .atZone(ZoneId.of("Africa/Cairo"))
                                .toLocalDate(),
                        )
                    }
                        ?: stringResource(R.string.stats_rates_update_pending),
                    color = tokens.dim,
                    style = MizanType.bodySmall,
                )
                MzCompositionBar(
                    snapshot.accountBalances.mapIndexed { index, row ->
                        MzDonutSlice(
                            row.name,
                            row.amount.coerceAtLeast(0L),
                            listOf(tokens.primary, tokens.income, tokens.transfer, tokens.investment, tokens.expense)[
                                index %
                                    5,
                            ],
                        )
                    },
                    hideAmounts = hide,
                )
                snapshot.accountBalances.forEach { (account, value, buckets) ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                expanded =
                                    if (expanded ==
                                        account
                                    ) {
                                        null
                                    } else {
                                        account
                                    }
                            }.padding(vertical = 8.dp),
                    ) {
                        Row {
                            Text(account, Modifier.weight(1f), style = MizanType.body)
                            Text(if (hide) "••••" else amount(value), style = MizanType.amountSmall)
                            Text(
                                if (hide) "  •••" else "  ${sharePercent(value, total)}%",
                                color = tokens.dim,
                                style = MizanType.bodySmall,
                            )
                        }
                        if (expanded ==
                            account
                        ) {
                            buckets.forEach {
                                Text(
                                    "${it.currency}  ${if (hide) {
                                        "••••"
                                    } else {
                                        amount(
                                            it.amountMinor,
                                        )
                                    }}  ≈ ${if (hide) "••••" else amount(it.baseMinor)} EGP",
                                    color = tokens.dim,
                                    style = MizanType.bodySmall,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
internal fun ShareableCard(
    title: String,
    share: (String, androidx.compose.ui.geometry.Rect) -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    var bounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    ListCard(Modifier.fillMaxWidth().onGloballyPositioned { bounds = it.boundsInRoot() }) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 14.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MizanType.section)
            androidx.compose.material3.IconButton(onClick = {
                share(title, bounds)
            }) { MzIcon("ios_share", stringResource(R.string.stats_share_as_image, title), tint = Mizan.colors.dim) }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), content = content)
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun MetricBar(
    label: String,
    value: Long,
    other: Long,
    color: Color,
    hide: Boolean,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MizanType.body)
        Text(if (hide) "••••" else amount(value), color = color, style = MizanType.amountSmall)
    }
    Spacer(Modifier.fillMaxWidth().height(8.dp).background(Mizan.colors.raised))
    Spacer(Modifier.fillMaxWidth((value.toFloat() / maxOf(value, other, 1L)).coerceIn(0.02f, 1f)).height(6.dp).background(color))
    Spacer(Modifier.height(8.dp))
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun StatsLoadingPage(label: String) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(3) {
            ListCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(label, color = Mizan.colors.dim, style = MizanType.bodySmall)
                    Spacer(Modifier.fillMaxWidth().height(20.dp).background(Mizan.colors.raised))
                    Spacer(Modifier.fillMaxWidth(0.7f).height(14.dp).background(Mizan.colors.raised))
                }
            }
        }
    }
}

private suspend fun shareCard(
    context: android.content.Context,
    view: android.view.View,
    title: String,
    bounds: androidx.compose.ui.geometry.Rect,
) {
    if (bounds.width <= 0f || bounds.height <= 0f) return
    val cropped = captureCardBitmap(view, bounds) ?: return
    val file = StatsImageExport.write(context, cropped)
    cropped.recycle()
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.backup", file)
    context.startActivity(
        Intent.createChooser(
            Intent(
                Intent.ACTION_SEND,
            ).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            context.getString(R.string.stats_share_title, title),
        ),
    )
}

internal fun captureCardBitmap(
    view: android.view.View,
    bounds: androidx.compose.ui.geometry.Rect,
): Bitmap? {
    if (bounds.width <= 0f || bounds.height <= 0f || view.width <= 0 || view.height <= 0) return null
    val whole = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    view.draw(Canvas(whole))
    val left = bounds.left.toInt().coerceIn(0, whole.width - 1)
    val top = bounds.top.toInt().coerceIn(0, whole.height - 1)
    val width =
        bounds.width
            .toInt()
            .coerceAtMost(whole.width - left)
            .coerceAtLeast(1)
    val height =
        bounds.height
            .toInt()
            .coerceAtMost(whole.height - top)
            .coerceAtLeast(1)
    val cropped = Bitmap.createBitmap(whole, left, top, width, height)
    whole.recycle()
    return cropped
}

internal fun amount(minor: Long): String =
    "EGP " +
        java.text
            .DecimalFormat(
                "#,##0.00",
                java.text.DecimalFormatSymbols(java.util.Locale.US),
            ).format(BigDecimal.valueOf(minor).movePointLeft(2))

private fun categoryDisplayName(
    snapshot: StatsSnapshot,
    id: String,
    uncategorized: String,
): String = snapshot.categoryNames[id] ?: uncategorized

private fun signedAmount(minor: Long): String = (if (minor >= 0) "+" else "−") + amount(kotlin.math.abs(minor))

private fun sharePercent(
    value: Long,
    total: Long,
): Long = if (total == 0L) 0L else (value * 100 / total).coerceAtLeast(0L)

@Composable
internal fun changeText(
    change: app.mizan.domain.stats.Change?,
    hideAmounts: Boolean,
): String {
    val resources = LocalContext.current.resources
    return changeText(change, hideAmounts) { id, args -> resources.getString(id, *args) }
}

/** The caption under a Stats figure. [text] resolves a string resource, so the choice of caption is testable without Android. */
internal fun changeText(
    change: app.mizan.domain.stats.Change?,
    hideAmounts: Boolean,
    text: (Int, Array<out Any>) -> String,
): String =
    when {
        hideAmounts -> {
            HIDDEN_AMOUNT
        }

        change == null -> {
            text(R.string.stats_vs_previous_period, emptyArray())
        }

        change.absoluteChange -> {
            text(R.string.stats_absolute_change, arrayOf(amount(kotlin.math.abs(change.currentMinor - change.previousMinor))))
        }

        change.percentBasisPoints == null -> {
            text(R.string.stats_vs_previous_period, emptyArray())
        }

        else -> {
            val percent = requireNotNull(change.percentBasisPoints)
            text(
                R.string.stats_percent_change,
                arrayOf<Any>(
                    if (percent >= 0) "↑" else "↓",
                    kotlin.math.abs(percent) / 100,
                    (kotlin.math.abs(percent) % 100).toString().padStart(2, '0'),
                ),
            )
        }
    }

internal data class AccountBalancePresentation(
    val name: String,
    val amount: Long,
    val buckets: List<BucketPresentation>,
)

internal data class BucketPresentation(
    val currency: String,
    val amountMinor: Long,
    val baseMinor: Long,
    val hasRate: Boolean = true,
)

internal data class StatsSnapshot(
    val current: app.mizan.domain.stats.CashFlow,
    val cashFlowChange: app.mizan.domain.stats.Change,
    val expenseChange: app.mizan.domain.stats.Change,
    val daily: List<Pair<LocalDate, app.mizan.domain.stats.CashFlow>>,
    val cumulative: List<Long>,
    val seriesSets: List<List<Long>>,
    val categories: List<Pair<String, Long>>,
    val labels: List<Pair<String, Long>>,
    val categoryNames: Map<String, String>,
    val labelNames: Map<String, String>,
    val payeeNames: Map<String, String>,
    val categoryChanges: Map<String, app.mizan.domain.stats.Change>,
    val labelChanges: Map<String, app.mizan.domain.stats.Change>,
    val payees: List<Pair<String, Long>>,
    val weekdays: List<Pair<DayOfWeek, Long>>,
    val largest: List<StatRecord>,
    val balanceTrend: List<Long>,
    val balanceChange: app.mizan.domain.stats.Change,
    val accountBalances: List<AccountBalancePresentation>,
    val rateUpdatedAt: Long?,
    val netWorthTrend: List<Long> = emptyList(),
    val netWorthChange: app.mizan.domain.stats.Change = compare(0L, 0L),
) {
    fun series(metric: String): List<List<Long>> =
        when (metric) {
            "Income" -> seriesSets.subList(3, 6)
            "Expenses" -> seriesSets.subList(6, 9)
            else -> seriesSets.subList(0, 3)
        }

    companion object {
        fun empty() =
            StatsSnapshot(
                app.mizan.domain.stats
                    .CashFlow(0, 0),
                compare(0, 0),
                compare(0, 0),
                emptyList(),
                emptyList(),
                List(9) {
                    emptyList()
                },
                emptyList(),
                emptyList(),
                emptyMap(),
                emptyMap(),
                emptyMap(),
                emptyMap(),
                emptyMap(),
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
                compare(
                    0,
                    0,
                ),
                emptyList(),
                null,
            )

        fun create(
            rows: List<StatsRecordRow>,
            entries: List<StatsEntryRow>,
            balances: List<AccountBalanceRow>,
            rates: List<FxRateEntity>,
            accounts: List<AccountEntity>,
            categoriesRef: List<CategoryEntity>,
            labelsRef: List<LabelEntity>,
            payeesRef: List<PayeeEntity>,
            assets: List<AssetEntity>,
            trades: List<AssetTransactionEntity>,
            prices: List<PriceSnapshotEntity>,
            currencies: List<CurrencyEntity>,
            debts: List<DebtEntity>,
            period: Period,
            previous: Period,
            lastYear: Period,
            accountFilter: String?,
            debtRepayments: List<DebtRepaymentRow> = emptyList(),
            debtRates: List<FxRateEntity> = rates,
            fullPrevious: Period = previous,
            fullLastYear: Period = lastYear,
            chartDays: Int = period.days,
        ): StatsSnapshot {
            val selectedAccounts = accountFilter?.split('|')?.toSet()
            val entriesByTransaction = entries.groupBy { it.txnId }
            val records =
                rows.mapNotNull { row ->
                    val selectedEntries =
                        entriesByTransaction[row.id].orEmpty().filter {
                            selectedAccounts == null ||
                                it.accountId in selectedAccounts
                        }
                    if (selectedAccounts != null && selectedEntries.isEmpty()) return@mapNotNull null
                    val selectedAmount = if (selectedAccounts == null) row.baseMinor else selectedEntries.sumOf { it.baseMinor }
                    StatRecord(
                        row.id,
                        LocalDate.parse(row.bookedDate),
                        StatKind.fromLedgerKind(row.kind),
                        selectedAmount,
                        selectedEntries.firstOrNull()?.accountId ?: row.accountId,
                        row.categoryId,
                        row.payeeId,
                        row.labels
                            .split('|')
                            .filter(String::isNotBlank)
                            .toSet(),
                    )
                }
            val current = StatsEngine.cashFlow(records, period)
            val previousFlow = StatsEngine.cashFlow(records, previous)
            val lyFlow = StatsEngine.cashFlow(records, lastYear)
            val dayFlows = StatsEngine.dailyCashFlow(records, period).toList()
            val previousFullDays = StatsEngine.dailyCashFlow(records, fullPrevious).values.toList()
            val lastYearFullDays = StatsEngine.dailyCashFlow(records, fullLastYear).values.toList()
            val categories = StatsEngine.byCategory(records, period).toList().sortedByDescending { it.second }
            val previousCategories = StatsEngine.byCategory(records, previous)
            val categoryChanges = categories.associate { it.first to compare(it.second, previousCategories[it.first] ?: 0L) }
            val labelAmounts = StatsEngine.byLabel(records, period)
            val previousLabels = StatsEngine.byLabel(records, previous)
            val labelChanges = labelAmounts.mapValues { (key, value) -> compare(value, previousLabels[key] ?: 0L) }
            val includedAccountIds = accounts.filter { it.includeInTotals && !it.archived }.map { it.id }.toSet()
            val scopedEntries =
                entries.filter {
                    (if (selectedAccounts == null) it.accountId in includedAccountIds else it.accountId in selectedAccounts) &&
                        LocalDate.parse(it.bookedDate) <= period.end
                }
            val balance =
                balances.filter {
                    if (selectedAccounts ==
                        null
                    ) {
                        it.accountId in includedAccountIds
                    } else {
                        it.accountId in selectedAccounts
                    }
                }
            val opening = balance.sumOf { it.openingEgpMinorOrNull(it.openingMinor) ?: 0L }
            var running = opening + scopedEntries.filter { LocalDate.parse(it.bookedDate) < period.start }.sumOf { it.baseMinor }
            val deltasByDate = scopedEntries.groupBy { it.bookedDate }.mapValues { (_, dayRows) -> dayRows.sumOf { it.baseMinor } }
            val dailyBalance =
                (0 until period.days).map { offset ->
                    val date = period.start.plusDays(offset.toLong())
                    running += deltasByDate[date.toString()] ?: 0L
                    running
                }
            val priorBalanceIndex =
                (previous.start.plusDays((period.days - 1).coerceAtLeast(0).toLong())).let { date ->
                    val priorOpening = balance.sumOf { it.openingEgpMinorOrNull(it.openingMinor) ?: 0L }
                    priorOpening + scopedEntries.filter { LocalDate.parse(it.bookedDate) <= date }.sumOf { it.baseMinor }
                }
            val byAccount =
                balance
                    .groupBy { it.accountId }
                    .mapNotNull { (id, buckets) ->
                        val name = buckets.firstOrNull()?.accountName ?: return@mapNotNull null
                        val bucketList =
                            buckets.map {
                                BucketPresentation(it.currency, it.balanceMinor, it.currentEgpMinor ?: 0L, it.hasRate)
                            }
                        AccountBalancePresentation(name, bucketList.sumOf { it.baseMinor }, bucketList)
                    }.sortedByDescending { it.amount }

            fun cumulative(
                flows: List<app.mizan.domain.stats.CashFlow>,
                selector: (app.mizan.domain.stats.CashFlow) -> Long,
            ) = flows
                .runningFold(0L) { total, flow ->
                    total +
                        selector(flow)
                }.drop(1)

            fun overDays(
                flows: List<app.mizan.domain.stats.CashFlow>,
                selector: (app.mizan.domain.stats.CashFlow) -> Long,
            ) = app.mizan.domain.stats.DayAlignment
                .cumulativeOverDays(cumulative(flows, selector), chartDays)
            val series =
                listOf(
                    cumulative(dayFlows.map { it.second }, { it.netMinor }),
                    overDays(previousFullDays, { it.netMinor }),
                    overDays(lastYearFullDays, { it.netMinor }),
                    cumulative(
                        dayFlows.map {
                            it.second
                        },
                        { it.incomeMinor },
                    ),
                    overDays(previousFullDays, { it.incomeMinor }),
                    overDays(lastYearFullDays, { it.incomeMinor }),
                    cumulative(
                        dayFlows.map {
                            it.second
                        },
                        { it.expenseMinor },
                    ),
                    overDays(previousFullDays, { it.expenseMinor }),
                    overDays(lastYearFullDays, { it.expenseMinor }),
                )
            val tradesByAsset = trades.filter { it.deletedAt == null }.groupBy { it.assetId }

            fun netWorthAt(
                date: LocalDate,
                cash: Long,
            ): Long {
                val holdings =
                    assets.filterNot { it.archived }.sumOf { asset ->
                        val history = tradesByAsset[asset.id].orEmpty().filter { LocalDate.parse(it.date) <= date }
                        val key = asset.priceKey()
                        val price =
                            prices
                                .filter {
                                    it.key == key &&
                                        java.time.Instant
                                            .ofEpochMilli(it.asOf)
                                            .atZone(ZoneId.of("Africa/Cairo"))
                                            .toLocalDate() <= date
                                }.maxByOrNull { it.asOf } ?: return@sumOf 0L
                        val decimals = currencies.firstOrNull { it.code == price.currency }?.decimals ?: return@sumOf 0L
                        val position = safePosition(history.map { it.toDomainTrade() }) ?: return@sumOf 0L
                        val quoteMinor =
                            AssetValuation.valueMinor(
                                position.quantity,
                                BigDecimal(price.price),
                                decimals,
                                BigDecimal(asset.resaleDeductionPct),
                            )
                        val rate =
                            if (price.currency ==
                                "EGP"
                            ) {
                                BigDecimal.ONE
                            } else {
                                rates.firstOrNull { it.currency == price.currency }?.egpPerUnit?.let(::BigDecimal)
                                    ?: return@sumOf 0L
                            }
                        MoneyMath.baseMinor(quoteMinor, decimals, rate)
                    }
                val valuedDebts =
                    valuedDebtBalances(
                        debts.filter {
                            selectedAccounts == null || it.accountId in selectedAccounts
                        },
                        debtRepayments,
                        currencies,
                        debtRates,
                        date,
                    )
                val receivables = valuedDebts.filter { it.direction == "LENT" }.sumOf { it.principalMinor }
                val payables = valuedDebts.filter { it.direction == "BORROWED" }.sumOf { it.principalMinor }
                return NetWorthMath.total(cash, holdings, receivables, payables)
            }
            val netWorthTrend = dailyBalance.mapIndexed { index, cash -> netWorthAt(period.start.plusDays(index.toLong()), cash) }
            val priorNetWorth =
                netWorthAt(
                    previous.start.plusDays((period.days - 1).coerceAtLeast(0).toLong()),
                    priorBalanceIndex,
                )
            return StatsSnapshot(
                current,
                compare(current.netMinor, previousFlow.netMinor, true),
                compare(current.expenseMinor, previousFlow.expenseMinor),
                dayFlows,
                StatsEngine.cumulativeTrend(records, period).values.toList(),
                series,
                categories,
                labelAmounts.toList().sortedByDescending {
                    it.second
                },
                categoriesRef.associate { it.id to it.name },
                labelsRef.associate { it.id to it.name },
                payeesRef.associate { it.id to it.name },
                categoryChanges,
                labelChanges,
                StatsEngine.topPayees(records, period),
                StatsEngine.weekdayProfile(records, period.end).entries.sortedBy { it.key.value }.map {
                    it.key to
                        it.value
                },
                StatsEngine.largestExpenses(records, period),
                dailyBalance,
                compare(dailyBalance.lastOrNull() ?: 0L, priorBalanceIndex),
                byAccount,
                rates.maxOfOrNull {
                    it.fetchedAt
                },
                netWorthTrend,
                compare(netWorthTrend.lastOrNull() ?: 0L, priorNetWorth),
            )
        }
    }
}

/** The period Stats shows on [today]. A Month period is the whole calendar month, so the charts reserve the days still to come. */
internal fun PeriodState.toStatsPeriod(today: LocalDate): Period {
    val pair =
        when (kind) {
            PeriodKind.DAY -> {
                (start ?: today) to (start ?: today)
            }

            PeriodKind.WEEK -> {
                val anchor =
                    start ?: today
                val weekStart = startOfWeek(anchor)
                weekStart to
                    weekStart.plusDays(6)
            }

            PeriodKind.YEAR -> {
                today.withDayOfYear(1) to today
            }

            PeriodKind.ALL -> {
                LocalDate.of(2000, 1, 1) to today
            }

            PeriodKind.CUSTOM -> {
                (start ?: today.withDayOfMonth(1)) to (end ?: today)
            }

            PeriodKind.MONTH -> {
                today.withDayOfMonth(1) to today.withDayOfMonth(today.lengthOfMonth())
            }
        }
    return Period(pair.first, pair.second)
}

private fun PeriodState.outlookEnd(today: LocalDate): LocalDate =
    when (kind) {
        PeriodKind.DAY -> {
            start ?: today
        }

        PeriodKind.WEEK -> {
            val anchor = start ?: today
            startOfWeek(anchor).plusDays(6)
        }

        PeriodKind.MONTH, PeriodKind.ALL -> {
            today.withDayOfMonth(today.lengthOfMonth())
        }

        PeriodKind.YEAR -> {
            today.withMonth(12).withDayOfMonth(31)
        }

        PeriodKind.CUSTOM -> {
            end ?: today
        }
    }
