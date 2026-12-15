// Copyright (c) 2026 Mizan contributors
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@file:Suppress("ktlint:standard:function-naming")

package app.mizan.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import app.mizan.R
import app.mizan.data.db.AccountBalanceRow
import app.mizan.data.db.AccountEntity
import app.mizan.data.db.AssetEntity
import app.mizan.data.db.AssetTransactionEntity
import app.mizan.data.db.BudgetEntity
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.db.DebtEntity
import app.mizan.data.db.DebtRepaymentRow
import app.mizan.data.db.FxRateEntity
import app.mizan.data.db.PlannedOccurrenceEntity
import app.mizan.data.db.PlannedPaymentEntity
import app.mizan.data.db.PriceSnapshotEntity
import app.mizan.data.db.RecordRow
import app.mizan.data.db.StatsEntryRow
import app.mizan.data.db.StatsRecordRow
import app.mizan.data.repository.MizanRepository
import app.mizan.domain.assets.AssetTransaction
import app.mizan.domain.assets.AssetTransactionKind
import app.mizan.domain.assets.AssetValuation
import app.mizan.domain.assets.AverageCost
import app.mizan.domain.money.MoneyMath
import app.mizan.domain.plan.BudgetStatus
import app.mizan.domain.plan.DEFAULT_WEEK_START
import app.mizan.domain.plan.Frequency
import app.mizan.domain.plan.Recurrence
import app.mizan.domain.plan.RecurrenceEngine
import app.mizan.domain.stats.HomeAccountValue
import app.mizan.domain.stats.HomeBanners
import app.mizan.domain.stats.HomeCashEntry
import app.mizan.domain.stats.HomeDebtValue
import app.mizan.domain.stats.HomeSummary
import app.mizan.domain.stats.HomeSummaryCalculator
import app.mizan.domain.stats.Period
import app.mizan.domain.stats.PeriodShape
import app.mizan.domain.stats.StatKind
import app.mizan.domain.stats.StatPeriods
import app.mizan.domain.stats.StatRecord
import app.mizan.worker.FxRefreshWorker
import app.mizan.worker.PriceRefreshWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

private val cairoZone: ZoneId = ZoneId.of("Africa/Cairo")

@Composable
@Suppress("ktlint:standard:function-naming")
fun V2HomeScreen(
    repository: MizanRepository,
    hideAmounts: Boolean,
    onNavigate: (V2Route) -> Unit,
) {
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val balanceRows by remember(repository) { repository.observeAccountBalances() }.collectAsStateWithLifecycle(emptyList())
    val records by remember(repository) { repository.observeStatsRows() }.collectAsStateWithLifecycle(emptyList())
    val entries by remember(repository) { repository.observeStatsEntries() }.collectAsStateWithLifecycle(emptyList())
    val recent by remember(repository) { repository.observeRecentRecords(5) }.collectAsStateWithLifecycle(emptyList())
    val inboxDrafts by remember(repository) { repository.observeInboxDrafts() }.collectAsStateWithLifecycle(emptyList())
    val assets by remember(repository) { repository.observeAssets() }.collectAsStateWithLifecycle(emptyList())
    val trades by remember(repository) { repository.observeAllAssetTransactions() }.collectAsStateWithLifecycle(emptyList())
    val prices by remember(repository) { repository.observeLatestPrices() }.collectAsStateWithLifecycle(emptyList())
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    val rates by remember(repository) { repository.observeLatestFxRates() }.collectAsStateWithLifecycle(emptyList())
    val weekStart by remember(repository) { repository.observeWeekStart() }.collectAsStateWithLifecycle(DEFAULT_WEEK_START)
    val budgets by remember(repository) { repository.observeBudgets() }.collectAsStateWithLifecycle(emptyList())
    val planned by remember(repository) { repository.observePlannedPayments() }.collectAsStateWithLifecycle(emptyList())
    val occurrences by remember(repository) { repository.observePlannedOccurrences() }.collectAsStateWithLifecycle(emptyList())
    val debts by remember(repository) { repository.observeAllDebts() }.collectAsStateWithLifecycle(emptyList())
    val debtRepayments by remember(repository) { repository.observeDebtRepaymentRows() }.collectAsStateWithLifecycle(emptyList())
    val today = LocalDate.now(cairoZone)
    var renderedRecordCount by remember { mutableStateOf(-1) }
    val data by produceState<HomeUiData?>(
        null,
        accounts,
        balanceRows,
        records,
        entries,
        recent,
        assets,
        trades,
        prices,
        currencies,
        rates,
        budgets,
        planned,
        occurrences,
        debts,
        debtRepayments,
        today,
        weekStart,
    ) {
        renderedRecordCount = -1
        value =
            withContext(Dispatchers.Default) {
                HomeUiData.from(
                    accounts,
                    balanceRows,
                    records,
                    recent,
                    assets,
                    trades,
                    prices,
                    currencies,
                    rates,
                    budgets,
                    planned,
                    debts,
                    today,
                    debtRepayments,
                    entries,
                    occurrences,
                    weekStart,
                )
            }
        renderedRecordCount = if (accounts.isNotEmpty() && balanceRows.isNotEmpty()) records.size else -1
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val refresh = {
        val work = WorkManager.getInstance(context)
        val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        work.enqueueUniqueWork(
            "home-fx-refresh",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<FxRefreshWorker>().setConstraints(network).build(),
        )
        work.enqueueUniqueWork(
            "home-price-refresh",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<PriceRefreshWorker>().setConstraints(network).build(),
        )
    }
    val refreshConnection =
        remember(refresh) {
            object : NestedScrollConnection {
                private var downwardDistance = 0f

                override fun onPreScroll(
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source == NestedScrollSource.UserInput && available.y > 0f) downwardDistance += available.y
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (downwardDistance >= 120f) refresh()
                    downwardDistance = 0f
                    return Velocity.Zero
                }
            }
        }
    Box(
        Modifier.fillMaxSize().nestedScroll(refreshConnection).testTag("home-data-$renderedRecordCount"),
    ) {
        when {
            data == null -> {
                HomeLoading()
            }

            data!!.accounts.isEmpty() -> {
                MzEmptyState(
                    title = stringResource(R.string.home_your_money_starts_here),
                    description = stringResource(R.string.home_add_an_account_then_record_your),
                    actionLabel = stringResource(R.string.setup_add_account),
                    onAction = { onNavigate(V2Route.NewAccount) },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            else -> {
                HomeContent(data!!, inboxDrafts.size, hideAmounts, today, onNavigate)
            }
        }
    }
}

@Composable
private fun HomeLoading() {
    Column(Modifier.fillMaxSize().padding(MzSpacing.sideMargin), verticalArrangement = Arrangement.spacedBy(MzSpacing.gutter)) {
        MzSkeleton(Modifier.fillMaxWidth(), 190.dp)
        MzSkeleton(Modifier.fillMaxWidth(), 72.dp)
        MzSkeleton(Modifier.fillMaxWidth(), 150.dp)
        MzSkeleton(Modifier.fillMaxWidth(), 150.dp)
    }
}

@Composable
private fun HomeContent(
    data: HomeUiData,
    inboxDraftCount: Int,
    hideAmounts: Boolean,
    today: LocalDate,
    onNavigate: (V2Route) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("home-ready"),
        contentPadding =
            androidx.compose.foundation.layout
                .PaddingValues(horizontal = MzSpacing.sideMargin, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(MzSpacing.gutter),
    ) {
        item { NetWorthHero(data.summary, hideAmounts, today) }
        item {
            MzButton(stringResource(R.string.entry_mic_voice_entry), {
                onNavigate(V2Route.VoiceReview)
            }, Modifier.fillMaxWidth(), MzButtonStyle.SECONDARY)
        }
        if (inboxDraftCount > 0) {
            item {
                MzBanner(
                    pluralStringResource(R.plurals.home_drafts_need_review, inboxDraftCount, inboxDraftCount),
                    onClick = { onNavigate(V2Route.Inbox) },
                )
            }
        }
        if (HomeBanners.showUncategorized(data.summary.uncategorizedExpenseCount)) {
            item {
                MzBanner(stringResource(R.string.home_records_need_a_category, data.summary.uncategorizedExpenseCount), onClick = {
                    onNavigate(V2Route.Records)
                })
            }
        }
        if (HomeBanners.showStaleGold(data.goldAgeHours)) {
            item {
                MzBanner(
                    stringResource(R.string.home_gold_prices_are_h_old, data.goldAgeHours ?: 0L),
                    onClick = { onNavigate(V2Route.Prices) },
                )
            }
        }
        item {
            SectionTitle(
                stringResource(R.string.account_accounts),
                stringResource(R.string.setup_add_account),
            ) { onNavigate(V2Route.NewAccount) }
        }
        item { AccountsCarousel(data.accounts, data.accountBuckets, hideAmounts, onNavigate) }
        if (data.recent.isEmpty()) {
            item {
                MzEmptyState(
                    title = stringResource(R.string.home_ready_for_your_first_record),
                    description = stringResource(R.string.home_your_accounts_are_set_up_add),
                    actionLabel = stringResource(R.string.home_add_a_record),
                    onAction = { onNavigate(V2Route.ExpenseEntry) },
                )
            }
        }
        item { ThisMonthCard(data.summary, hideAmounts) }
        if (data.budgets.isNotEmpty()) {
            item {
                SectionTitle(
                    stringResource(R.string.home_budgets),
                    stringResource(R.string.account_see_all),
                ) { onNavigate(V2Route.Budgets) }
            }
            items(data.budgets, key = { it.budget.id }) { budget -> BudgetCard(budget, hideAmounts) }
        }
        if (data.upcoming.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.home_next_7_days)) }
            items(data.upcoming, key = { it.id }) { item ->
                MzListRow(
                    iconName = item.icon,
                    iconDescription = item.title,
                    title = item.title,
                    subtitle = if (item.isDebt) stringResource(R.string.debt_due, item.date) else item.date.toString(),
                    modifier = Modifier.clickable { onNavigate(item.destination) },
                    iconColor = if (item.amountMinor < 0) LocalMzTokens.current.expense else LocalMzTokens.current.income,
                    trailing = {
                        AmountText(
                            item.amountMinor,
                            "EGP",
                            if (item.amountMinor <
                                0
                            ) {
                                AmountStyle.EXPENSE
                            } else {
                                AmountStyle.INCOME
                            },
                            hideAmounts,
                            textStyle = MzTypography.amountSmall,
                            showCurrency = false,
                        )
                    },
                )
            }
        }
        if (data.recent.isNotEmpty()) {
            item {
                SectionTitle(
                    stringResource(R.string.home_recent),
                    stringResource(R.string.home_see_all_records),
                ) { onNavigate(V2Route.Records) }
            }
            items(
                data.recent,
                key = { it.entryId },
            ) { record -> RecentRow(record, hideAmounts) { onNavigate(V2Route.RecordDetail(record.id)) } }
        }
    }
}

@Composable
private fun NetWorthHero(
    summary: HomeSummary,
    hideAmounts: Boolean,
    today: LocalDate,
) {
    val tokens = LocalMzTokens.current
    MzCard(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(tokens.champagne.copy(alpha = 0.20f), Color.Transparent)), MzShapes.exterior),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            androidx.compose.material3.Text(
                stringResource(R.string.home_cash_available).uppercase(),
                color = tokens.textDim,
                style = MzTypography.labelCaps,
            )
            AmountText(summary.cashMinor, "EGP", hideAmounts = hideAmounts, textStyle = MzTypography.hero)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Text(
                    stringResource(R.string.home_net_worth).uppercase(),
                    color = tokens.textDim,
                    style = MzTypography.labelCaps,
                )
                Spacer(Modifier.width(8.dp))
                AmountText(summary.netWorthMinor, "EGP", hideAmounts = hideAmounts, textStyle = MzTypography.amountSmall)
            }
            androidx.compose.material3.Text(
                stringResource(R.string.home_cash_history),
                color = tokens.textDim,
                style = MzTypography.bodySmall,
            )
            MzAreaChart(
                summary.cashSparkline,
                Modifier.fillMaxWidth(),
                hideAmounts = hideAmounts,
                chartHeight = 100.dp,
                xAxisLabels =
                    chartDateLabels(
                        (0 until summary.cashSparkline.size).map { today.minusDays((summary.cashSparkline.lastIndex - it).toLong()) },
                    ),
                pointLabels =
                    chartPointDateLabels(
                        (0 until summary.cashSparkline.size).map { today.minusDays((summary.cashSparkline.lastIndex - it).toLong()) },
                    ),
            )
            androidx.compose.material3.Text(
                stringResource(R.string.home_cash_flow_change, changeText(summary.cashFlowChange, hideAmounts)),
                color = tokens.textDim,
                style = MzTypography.bodySmall,
            )
        }
    }
}

@Composable
private fun SectionTitle(
    title: String,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Text(title, style = MzTypography.title, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) MzButton(action, onAction, style = MzButtonStyle.GHOST)
    }
}

@Composable
private fun AccountsCarousel(
    accounts: List<AccountEntity>,
    buckets: Map<String, List<AccountBucket>>,
    hideAmounts: Boolean,
    onNavigate: (V2Route) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(MzSpacing.gutter)) {
        items(accounts, key = { it.id }) { account ->
            val accountBuckets = buckets[account.id].orEmpty()
            MzCard(Modifier.width(244.dp).clickable { onNavigate(V2Route.AccountDetail(account.id)) }) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.Text(account.name, style = MzTypography.title)
                    AmountText(accountBuckets.sumOf { it.egpMinor }, "EGP", hideAmounts = hideAmounts)
                    MzChipRow {
                        accountBuckets.forEach {
                            MzChip(
                                if (it.hasRate) it.currency else "${it.currency} · ${stringResource(R.string.no_rate)}",
                                false,
                                {},
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThisMonthCard(
    summary: HomeSummary,
    hideAmounts: Boolean,
) {
    MzCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.material3.Text(stringResource(R.string.home_this_month), style = MzTypography.title)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                HomeAmount(stringResource(R.string.home_income), summary.cashFlow.incomeMinor, AmountStyle.INCOME, hideAmounts)
                HomeAmount(stringResource(R.string.home_expenses), summary.cashFlow.expenseMinor, AmountStyle.EXPENSE, hideAmounts)
                HomeAmount(stringResource(R.string.home_net), summary.cashFlow.netMinor, AmountStyle.NEUTRAL, hideAmounts)
            }
            MzCompositionBar(
                listOf(
                    MzDonutSlice(stringResource(R.string.home_income), summary.cashFlow.incomeMinor, LocalMzTokens.current.income),
                    MzDonutSlice(stringResource(R.string.home_expenses), summary.cashFlow.expenseMinor, LocalMzTokens.current.expense),
                ),
                hideAmounts = hideAmounts,
            )
            androidx.compose.material3.Text(
                changeText(summary.cashFlowChange, hideAmounts),
                color = LocalMzTokens.current.textDim,
                style = MzTypography.bodySmall,
            )
            if (summary.investedMinor > 0) {
                MzChip(stringResource(R.string.home_invested), false, {})
                AmountText(summary.investedMinor, "EGP", AmountStyle.INVESTMENT, hideAmounts, textStyle = MzTypography.amountSmall)
            }
        }
    }
}

@Composable
private fun HomeAmount(
    label: String,
    minor: Long,
    style: AmountStyle,
    hideAmounts: Boolean,
) {
    Column {
        androidx.compose.material3.Text(label, color = LocalMzTokens.current.textDim, style = MzTypography.bodySmall)
        AmountText(minor, "EGP", style, hideAmounts, textStyle = MzTypography.amountSmall)
    }
}

@Composable
private fun BudgetCard(
    budget: BudgetCardData,
    hideAmounts: Boolean,
) {
    val tokens = LocalMzTokens.current
    val spentColor =
        when (budget.status) {
            BudgetStatus.ON_PACE -> tokens.text
            BudgetStatus.TRENDING_OVER -> tokens.warning
            BudgetStatus.OVER -> tokens.expense
        }
    MzCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth()) {
                androidx.compose.material3.Text(
                    budget.budget.name,
                    modifier = Modifier.weight(1f),
                    style = MzTypography.body.copy(fontWeight = FontWeight.SemiBold),
                )
                androidx.compose.material3.Text(
                    stringResource(
                        when (budget.status) {
                            BudgetStatus.ON_PACE -> R.string.budget_on_pace
                            BudgetStatus.TRENDING_OVER -> R.string.budget_trending_over
                            BudgetStatus.OVER -> R.string.budget_over
                        },
                    ),
                    color = tokens.textDim,
                    style = MzTypography.bodySmall,
                )
            }
            MzBudgetBar(budget.result.percentBasisPoints / 10_000f)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    androidx.compose.material3.Text(
                        stringResource(R.string.budget_spent),
                        style = MzTypography.bodySmall,
                        color = tokens.textDim,
                    )
                    AmountText(
                        budget.spentMinor,
                        "EGP",
                        hideAmounts = hideAmounts,
                        textStyle = MzTypography.amountSmall,
                        color = spentColor,
                    )
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    androidx.compose.material3.Text(
                        stringResource(R.string.budget_limit),
                        style = MzTypography.bodySmall,
                        color = tokens.textDim,
                    )
                    AmountText(budget.result.effectiveLimitMinor, "EGP", hideAmounts = hideAmounts, textStyle = MzTypography.amountSmall)
                }
            }
        }
    }
}

@Composable
private fun RecentRow(
    record: RecordRow,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    val style =
        when (record.kind) {
            "EXPENSE" -> AmountStyle.EXPENSE
            "INCOME", "ASSET_INCOME" -> AmountStyle.INCOME
            "TRANSFER" -> AmountStyle.TRANSFER
            "ASSET_BUY", "ASSET_SELL", "INVESTMENT" -> AmountStyle.INVESTMENT
            else -> AmountStyle.NEUTRAL
        }
    MzListRow(
        iconName = if (record.kind == "TRANSFER") "swap_horiz" else "receipt_long",
        iconDescription = record.kind,
        title = record.categoryName ?: record.payeeName ?: record.kind.replace('_', ' '),
        subtitle = "${record.accountName} · ${record.bookedDate}",
        modifier = Modifier.clickable(onClick = onClick),
        trailing = {
            AmountText(
                record.amountMinor,
                record.currency,
                style,
                hideAmounts,
                textStyle = MzTypography.amountSmall,
                showCurrency = record.currency != "EGP",
            )
        },
    )
}

@Composable
private fun changeText(
    change: app.mizan.domain.stats.Change,
    hideAmounts: Boolean,
): String =
    when {
        hideAmounts -> {
            "••••••"
        }

        change.absoluteChange -> {
            stringResource(R.string.home_vs_same_days_last_month_absolute)
        }

        change.percentBasisPoints == null -> {
            stringResource(R.string.home_vs_same_days_last_month)
        }

        else -> {
            val percentage = requireNotNull(change.percentBasisPoints)
            val sign = if (percentage >= 0) "+" else "−"
            val value = abs(percentage)
            stringResource(R.string.home_vs_same_days_last_month_2, sign, value / 100, (value % 100).toString().padStart(2, '0'))
        }
    }

private data class AccountBucket(
    val currency: String,
    val egpMinor: Long,
    val hasRate: Boolean,
)

private data class UpcomingHomeItem(
    val id: String,
    val title: String,
    val date: LocalDate,
    val isDebt: Boolean,
    val amountMinor: Long,
    val icon: String,
    val destination: V2Route,
)

private data class HomeUiData(
    val summary: HomeSummary,
    val accounts: List<AccountEntity>,
    val accountBuckets: Map<String, List<AccountBucket>>,
    val budgets: List<BudgetCardData>,
    val upcoming: List<UpcomingHomeItem>,
    val recent: List<RecordRow>,
    val goldAgeHours: Long?,
) {
    companion object {
        fun from(
            accounts: List<AccountEntity>,
            balanceRows: List<AccountBalanceRow>,
            rows: List<StatsRecordRow>,
            recent: List<RecordRow>,
            assets: List<AssetEntity>,
            trades: List<AssetTransactionEntity>,
            prices: List<PriceSnapshotEntity>,
            currencies: List<CurrencyEntity>,
            rates: List<FxRateEntity>,
            budgets: List<BudgetEntity>,
            planned: List<PlannedPaymentEntity>,
            debts: List<DebtEntity>,
            today: LocalDate,
            debtRepayments: List<DebtRepaymentRow>,
            entries: List<StatsEntryRow>,
            occurrences: List<PlannedOccurrenceEntity>,
            weekStart: Int,
        ): HomeUiData {
            val accountBuckets =
                balanceRows.groupBy { it.accountId }.mapValues { (_, values) ->
                    values.map {
                        AccountBucket(it.currency, it.currentEgpMinor ?: 0L, it.hasRate)
                    }
                }
            val statRows =
                rows.map {
                    StatRecord(
                        it.id,
                        LocalDate.parse(it.bookedDate),
                        StatKind.fromLedgerKind(it.kind),
                        it.baseMinor,
                        it.accountId,
                        it.categoryId,
                        it.payeeId,
                        it.labels
                            .split('|')
                            .filter(String::isNotBlank)
                            .toSet(),
                    )
                }
            val holdings = holdings(assets, trades, prices, currencies, rates)
            val debtValues = valuedDebtBalances(debts, debtRepayments, currencies, rates, today)
            val month = Period(today.withDayOfMonth(1), today)
            val summary =
                HomeSummaryCalculator.calculate(
                    statRows,
                    accounts.filter { it.includeInTotals }.map { account ->
                        HomeAccountValue(account.id, account.name, accountBuckets[account.id].orEmpty().sumOf { it.egpMinor })
                    },
                    entries.map { HomeCashEntry(LocalDate.parse(it.bookedDate), it.accountId, it.baseMinor) },
                    holdings,
                    debtValues,
                    rows
                        .filter {
                            it.kind in setOf("ASSET_BUY", "INVESTMENT") &&
                                LocalDate.parse(it.bookedDate) in month.start..month.end
                        }.sumOf { abs(it.baseMinor) },
                    month,
                    StatPeriods.previous(month, PeriodShape.MONTH),
                    Period(today.minusDays(29), today),
                )
            val homeBudgets =
                PlanCalculations.homeBudgets(
                    budgets,
                    rows,
                    entries,
                    planned,
                    occurrences,
                    currencies,
                    rates,
                    today,
                    weekStart,
                )
            val upcoming = upcoming(planned, debts, today, currencies, rates, debtRepayments)
            val gold = prices.firstOrNull { it.key == "GOLD_24K" }
            val age = gold?.let { ((Instant.now().toEpochMilli() - it.asOf).coerceAtLeast(0L) / 3_600_000L) }
            return HomeUiData(summary, accounts, accountBuckets, homeBudgets, upcoming, recent, age)
        }

        private fun upcoming(
            planned: List<PlannedPaymentEntity>,
            debts: List<DebtEntity>,
            today: LocalDate,
            currencies: List<CurrencyEntity>,
            rates: List<FxRateEntity>,
            debtRepayments: List<DebtRepaymentRow>,
        ): List<UpcomingHomeItem> {
            val through = today.plusDays(7)
            val payments =
                planned.flatMap { item ->
                    RecurrenceEngine
                        .occurrences(
                            Recurrence(
                                Frequency.valueOf(item.frequency),
                                item.interval,
                                LocalDate.parse(item.startDate),
                                item.endDate?.let(LocalDate::parse),
                            ),
                            today,
                            through,
                        ).map { date ->
                            UpcomingHomeItem(
                                "${item.id}:$date",
                                item.name,
                                date,
                                false,
                                if (item.kind ==
                                    "EXPENSE"
                                ) {
                                    -item.amountMinor
                                } else {
                                    item.amountMinor
                                },
                                "event",
                                V2Route.PlannedPayments,
                            )
                        }
                }
            val debtRows =
                debts.filter { it.status == "ACTIVE" }.mapNotNull { debt ->
                    debt.dueDate?.let(LocalDate::parse)?.takeIf { it in today..through }?.let { date ->
                        val outstanding =
                            valuedDebtBalances(listOf(debt), debtRepayments, currencies, rates, today).firstOrNull()?.principalMinor ?: 0L
                        ; UpcomingHomeItem(
                            debt.id,
                            debt.person,
                            date,
                            true,
                            if (debt.direction ==
                                "BORROWED"
                            ) {
                                -outstanding
                            } else {
                                outstanding
                            },
                            "handshake",
                            V2Route.Debts,
                        )
                    }
                }
            return (payments + debtRows).sortedBy { it.date }.take(7)
        }

        private fun holdings(
            assets: List<AssetEntity>,
            trades: List<AssetTransactionEntity>,
            prices: List<PriceSnapshotEntity>,
            currencies: List<CurrencyEntity>,
            rates: List<FxRateEntity>,
        ): Long =
            assets.sumOf { asset ->
                val position =
                    AverageCost.position(
                        trades
                            .filter {
                                it.assetId == asset.id && it.deletedAt == null
                            }.map {
                                AssetTransaction(
                                    it.id,
                                    it.assetId,
                                    AssetTransactionKind.valueOf(it.kind),
                                    LocalDate.parse(it.date),
                                    BigDecimal(it.quantity),
                                    BigDecimal(it.unitPrice),
                                    it.feeMinor,
                                    it.totalMinor,
                                    it.txnId,
                                    it.note,
                                )
                            },
                    )
                val key =
                    if (asset.type == "GOLD") {
                        if (asset.goldForm == "COIN") "GOLD_POUND" else "GOLD_${asset.symbolOrKarats.uppercase()}"
                    } else {
                        "MANUAL:${asset.id}"
                    }
                val price = prices.firstOrNull { it.key == key }
                val lastTrade = trades.filter { it.assetId == asset.id && it.deletedAt == null }.maxByOrNull { it.date }
                val unitPrice = price?.price?.let(::BigDecimal) ?: lastTrade?.unitPrice?.let(::BigDecimal) ?: return@sumOf 0L
                val quoteCurrency = price?.currency ?: asset.quoteCurrency
                val decimals = currencies.firstOrNull { it.code == quoteCurrency }?.decimals ?: return@sumOf 0L
                val quote =
                    AssetValuation.valueMinor(
                        position.quantity.coerceAtLeast(BigDecimal.ZERO),
                        unitPrice,
                        decimals,
                        BigDecimal(asset.resaleDeductionPct),
                    )
                MoneyMath.baseMinor(
                    quote,
                    decimals,
                    if (quoteCurrency ==
                        "EGP"
                    ) {
                        BigDecimal.ONE
                    } else {
                        rates.firstOrNull { it.currency == quoteCurrency }?.egpPerUnit?.let(::BigDecimal)
                            ?: return@sumOf 0L
                    },
                )
            }
    }
}
