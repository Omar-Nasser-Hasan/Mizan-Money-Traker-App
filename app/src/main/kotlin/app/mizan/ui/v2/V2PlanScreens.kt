// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:function-naming", "ktlint:standard:max-line-length")

package app.mizan.ui.v2

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mizan.R
import app.mizan.data.db.BudgetEntity
import app.mizan.data.db.PlannedPaymentEntity
import app.mizan.data.repository.MizanRepository
import app.mizan.domain.ledger.EntryAmount
import app.mizan.domain.ledger.EntryCalculator
import app.mizan.domain.plan.BudgetPeriod
import app.mizan.domain.plan.BudgetStatus
import app.mizan.domain.plan.DEFAULT_WEEK_START
import app.mizan.domain.plan.Frequency
import app.mizan.domain.plan.Rollover
import app.mizan.notify.ReminderActionReceiver
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanSpace
import app.mizan.ui.v2.theme.MizanType
import app.mizan.worker.PlanningReminderScheduler
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

@Composable
fun V2PlanScreen(
    repository: MizanRepository,
    section: V2Route,
    hideAmounts: Boolean,
    onOpenPeriod: () -> Unit,
    onNavigate: (V2Route) -> Unit,
    onSelectPlanTab: (V2Route) -> Unit,
) {
    val uiResources = LocalContext.current.resources
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val budgets by remember(repository) { repository.observeBudgets() }.collectAsStateWithLifecycle(emptyList())
    val payments by remember(repository) { repository.observePlannedPayments() }.collectAsStateWithLifecycle(emptyList())
    val occurrences by remember(repository) { repository.observePlannedOccurrences() }.collectAsStateWithLifecycle(emptyList())
    val debts by remember(repository) { repository.observeDebts() }.collectAsStateWithLifecycle(emptyList())
    val debtRepayments by remember(repository) { repository.observeDebtRepaymentTotals() }.collectAsStateWithLifecycle(emptyList())
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val rows by remember(repository) { repository.observeStatsRows() }.collectAsStateWithLifecycle(emptyList())
    val entries by remember(repository) { repository.observeStatsEntries() }.collectAsStateWithLifecycle(emptyList())
    val balances by remember(repository) { repository.observeAccountBalances() }.collectAsStateWithLifecycle(emptyList())
    val categories by remember(repository, "EXPENSE") { repository.observeCategories("EXPENSE") }.collectAsStateWithLifecycle(emptyList())
    val payees by remember(repository) { repository.observePayees() }.collectAsStateWithLifecycle(emptyList())
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    val rates by remember(repository) { repository.observeLatestFxRates() }.collectAsStateWithLifecycle(emptyList())
    val weekStart by remember(repository) { repository.observeWeekStart() }.collectAsStateWithLifecycle(DEFAULT_WEEK_START)
    var budgetPeriod by rememberSaveable { mutableStateOf(BudgetPeriod.MONTHLY.name) }
    var anchor by rememberSaveable { mutableStateOf(LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).toString()) }
    val today = LocalDate.now(java.time.ZoneId.of("Africa/Cairo"))
    val uncategorizedLabel = stringResource(R.string.plan_uncategorized)
    val unknownPayeeLabel = stringResource(R.string.plan_unknown_payee)
    val page =
        remember(
            budgets,
            rows,
            entries,
            payments,
            occurrences,
            categories,
            payees,
            currencies,
            rates,
            budgetPeriod,
            anchor,
            today,
            weekStart,
        ) {
            PlanCalculations.budgets(
                budgets,
                rows,
                entries,
                payments,
                occurrences,
                categories,
                payees,
                currencies,
                rates,
                BudgetPeriod.valueOf(budgetPeriod),
                LocalDate.parse(anchor),
                today,
                uncategorizedLabel,
                unknownPayeeLabel,
                weekStart,
            )
        }
    val plannedPage =
        remember(payments, occurrences, debts, debtRepayments, balances, accounts, rows, entries, categories, currencies, rates, today) {
            PlanCalculations.planned(
                payments,
                occurrences,
                debts,
                balances,
                accounts,
                rows,
                entries,
                categories,
                currencies,
                rates,
                today,
                debtRepayments,
            )
        }

    Column(Modifier.fillMaxSize()) {
        Segmented(
            options =
                listOf(
                    stringResource(R.string.home_budgets),
                    stringResource(R.string.stats_waterfall_planned),
                    stringResource(R.string.debt_goals),
                    stringResource(R.string.debt_debts),
                ),
            selectedIndex =
                listOf(
                    V2Route.Budgets,
                    V2Route.PlannedPayments,
                    V2Route.Goals,
                    V2Route.Debts,
                ).indexOf(section).coerceAtLeast(0),
            onSelected = { onSelectPlanTab(listOf(V2Route.Budgets, V2Route.PlannedPayments, V2Route.Goals, V2Route.Debts)[it]) },
            modifier = Modifier.padding(horizontal = MizanSpace.screen, vertical = 8.dp),
        )
        if (section == V2Route.Budgets) {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding =
                    androidx.compose.foundation.layout
                        .PaddingValues(horizontal = MizanSpace.screen, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(MizanSpace.inCard),
            ) {
                item {
                    ChipRow {
                        BudgetPeriod.entries.forEach { period ->
                            FilterChip(period.name.lowercase().replaceFirstChar(Char::uppercase), budgetPeriod == period.name, {
                                budgetPeriod =
                                    period.name
                            })
                        }
                    }
                }
                item {
                    ListCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                if (hideAmounts) {
                                    stringResource(R.string.plan_spent)
                                } else {
                                    stringResource(
                                        R.string.plan_spent_2,
                                        page.percentBasisPoints / 100,
                                    )
                                },
                                style = MizanType.section,
                            )
                            Text(
                                stringResource(R.string.plan_this_tracks_expenses_against_budget_limits),
                                style = MizanType.bodySmall,
                                color = Mizan.colors.dim,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                AmountLine(stringResource(R.string.budget_spent), page.spentMinor, hideAmounts)
                                AmountLine(stringResource(R.string.plan_left), page.leftMinor, hideAmounts)
                            }
                            ProgressBar(if (page.limitMinor == 0L) 0f else page.percentBasisPoints / 10_000f)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.plan_pace), style = MizanType.bodySmall)
                                AmountText(page.paceMinor, "EGP", hideAmounts = hideAmounts, textStyle = MizanType.bodySmall)
                                Text(stringResource(R.string.plan_days_to_go, page.remainingDays), style = MizanType.bodySmall)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                FilterChip("‹", false, {
                                    anchor =
                                        stepAnchor(LocalDate.parse(anchor), BudgetPeriod.valueOf(budgetPeriod), -1).toString()
                                })
                                Text(
                                    anchorCaption(LocalDate.parse(anchor), BudgetPeriod.valueOf(budgetPeriod)),
                                    style = MizanType.bodySmall,
                                )
                                FilterChip("›", false, {
                                    anchor =
                                        stepAnchor(LocalDate.parse(anchor), BudgetPeriod.valueOf(budgetPeriod), 1).toString()
                                })
                            }
                        }
                    }
                }
                if (page.cards.isEmpty()) {
                    item {
                        ListCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.plan_no_budgets_yet), style = MizanType.section)
                                Text(stringResource(R.string.plan_use_to_add_a_limit_and), style = MizanType.bodySmall)
                            }
                        }
                    }
                }
                items(page.cards, key = { it.budget.id }) { card ->
                    var expanded by rememberSaveable(card.budget.id) { mutableStateOf(false) }
                    ListCard(Modifier.fillMaxWidth().clickable { onNavigate(V2Route.EditBudget(card.budget.id)) }) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(card.budget.name, style = MizanType.section)
                                Text(statusLabel(card.status), style = MizanType.labelCaps)
                            }
                            AmountLine(stringResource(R.string.budget_spent), card.spentMinor, hideAmounts)
                            AmountLine(stringResource(R.string.account_limit), card.result.effectiveLimitMinor, hideAmounts)
                            AmountLine(stringResource(R.string.plan_forecast), card.result.forecastMinor, hideAmounts)
                            ProgressBar(card.result.percentBasisPoints / 10_000f)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AmountText(
                                    (card.result.effectiveLimitMinor - card.spentMinor).coerceAtLeast(0),
                                    "EGP",
                                    hideAmounts = hideAmounts,
                                    textStyle = MizanType.bodySmall,
                                )
                                Text(stringResource(R.string.plan_days_left, card.remainingDays), style = MizanType.bodySmall)
                            }
                            MizanButton(
                                if (expanded) {
                                    stringResource(
                                        R.string.plan_hide_what_it_was_spent_on,
                                    )
                                } else {
                                    stringResource(R.string.plan_what_it_was_spent_on)
                                },
                                {
                                    expanded = !expanded
                                },
                                Modifier.fillMaxWidth(),
                                MizanButtonKind.Ghost,
                            )
                            if (expanded) {
                                Text(stringResource(R.string.plan_categories), style = MizanType.labelCaps)
                                if (card.categories.isEmpty()) {
                                    Text(
                                        stringResource(R.string.plan_no_category_spending_yet),
                                        style = MizanType.bodySmall,
                                    )
                                }
                                card.categories.forEach {
                                    AmountLine(it.name, it.amountMinor, hideAmounts, MizanType.bodySmall)
                                }
                                Text(stringResource(R.string.plan_payees), style = MizanType.labelCaps)
                                if (card.payees.isEmpty()) {
                                    Text(
                                        stringResource(R.string.plan_no_payee_spending_yet),
                                        style = MizanType.bodySmall,
                                    )
                                }
                                card.payees.forEach {
                                    AmountLine(it.name, it.amountMinor, hideAmounts, MizanType.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        } else if (section == V2Route.PlannedPayments) {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding =
                    androidx.compose.foundation.layout
                        .PaddingValues(horizontal = MizanSpace.screen, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(MizanSpace.inCard),
            ) {
                item {
                    ListCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(R.string.home_next_7_days), style = MizanType.section)
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                AmountLine(stringResource(R.string.plan_out), plannedPage.next7OutMinor, hideAmounts)
                                AmountLine(stringResource(R.string.plan_in), plannedPage.next7InMinor, hideAmounts)
                            }
                            Text("${plannedPage.overdueCount} overdue", style = MizanType.bodySmall)
                        }
                    }
                }
                item { Text(stringResource(R.string.plan_forecasted_liquidity_after_scheduled_commitments), style = MizanType.section) }
                item {
                    ListCard(
                        Modifier.fillMaxWidth(),
                    ) {
                        AmountText(
                            plannedPage.forecastEndMinor,
                            "EGP",
                            hideAmounts = hideAmounts,
                            modifier = Modifier.padding(16.dp),
                            textStyle = MizanType.section,
                        )
                    }
                }
                listOf(
                    uiResources.getString(R.string.debt_overdue) to plannedPage.overdue,
                    uiResources.getString(R.string.home_next_7_days) to plannedPage.next7,
                    uiResources.getString(R.string.plan_later) to plannedPage.later,
                ).forEach { (title, occurrencesInGroup) ->
                    item { Text(title, style = MizanType.section) }
                    if (occurrencesInGroup.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.plan_nothing_scheduled),
                                style = MizanType.bodySmall,
                            )
                        }
                    }
                    items(occurrencesInGroup, key = { "${it.payment?.id ?: it.debt?.id}:${it.dueDate}" }) { occurrence ->
                        ListCard(
                            Modifier.fillMaxWidth().clickable(enabled = occurrence.payment != null) {
                                occurrence.payment?.let { onNavigate(V2Route.EditPlannedPayment(it.id)) }
                            },
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        if (occurrence.isDebt) stringResource(R.string.stats_debt, occurrence.name) else occurrence.name,
                                        style = MizanType.body,
                                    )
                                    AmountText(occurrence.amountMinor, "EGP", hideAmounts = hideAmounts, textStyle = MizanType.body)
                                }
                                Text(
                                    "${occurrence.dueDate} · ${if (occurrence.isIncome) "In" else "Out"}${if (occurrence.isReadOnly) " · Expected debt payment" else ""}",
                                    style = MizanType.bodySmall,
                                )
                                if (!occurrence.isReadOnly && occurrence.payment != null) {
                                    ChipRow {
                                        FilterChip(
                                            stringResource(R.string.plan_mark_paid),
                                            false,
                                            { onNavigate(V2Route.PlannedEntry(occurrence.payment.id, occurrence.dueDate.toString())) },
                                        )
                                        FilterChip(stringResource(R.string.plan_skip), false, {
                                            scope.launch {
                                                repository.markPlannedOccurrence(
                                                    occurrence.payment.id,
                                                    occurrence.dueDate.toString(),
                                                    "SKIPPED",
                                                )
                                            }
                                        })
                                        FilterChip(stringResource(R.string.plan_snooze_1h), false, {
                                            val plannedId = occurrence.payment.id
                                            val dueDate = occurrence.dueDate.toString()
                                            val intent =
                                                Intent(context, ReminderActionReceiver::class.java).apply {
                                                    action = ReminderActionReceiver.ACTION_SNOOZE
                                                    putExtra(
                                                        ReminderActionReceiver.EXTRA_PLANNED_ID,
                                                        plannedId,
                                                    )
                                                    putExtra(
                                                        ReminderActionReceiver.EXTRA_DUE_DATE,
                                                        dueDate,
                                                    )
                                                }
                                            context.sendBroadcast(intent)
                                        })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun V2BudgetForm(
    repository: MizanRepository,
    budgetId: String?,
    hideAmounts: Boolean = false,
    onSaved: (String) -> Unit,
    onBack: () -> Unit,
) {
    val categories by remember(repository, "EXPENSE") { repository.observeCategories("EXPENSE") }.collectAsStateWithLifecycle(emptyList())
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    // Budget limits are EGP; nothing is read or saved until its decimals are loaded.
    val egpDecimals = currencies.firstOrNull { it.code == "EGP" }?.decimals
    val scope = rememberCoroutineScope()
    var loaded by rememberSaveable(budgetId) { mutableStateOf(budgetId == null) }
    var name by rememberSaveable(budgetId) { mutableStateOf("") }
    var budgetScope by rememberSaveable(budgetId) { mutableStateOf("ALL") }
    var scopeIds by rememberSaveable(budgetId) { mutableStateOf(setOf<String>()) }
    var period by rememberSaveable(budgetId) { mutableStateOf(BudgetPeriod.MONTHLY.name) }
    var amount by rememberSaveable(budgetId) { mutableStateOf("") }
    var start by rememberSaveable(budgetId) { mutableStateOf(LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).toString()) }
    var end by rememberSaveable(budgetId) {
        mutableStateOf(
            LocalDate
                .now(
                    java.time.ZoneId.of("Africa/Cairo"),
                ).withDayOfMonth(LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).lengthOfMonth())
                .toString(),
        )
    }
    var rollover by rememberSaveable(budgetId) { mutableStateOf(Rollover.NONE.name) }
    var alert80 by rememberSaveable(budgetId) { mutableStateOf(true) }
    var alert100 by rememberSaveable(budgetId) { mutableStateOf(true) }
    var archived by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(budgetId, egpDecimals) {
        if (loaded || egpDecimals == null) return@LaunchedEffect
        val existing = budgetId?.let { repository.activeBudgets().firstOrNull { budget -> budget.id == it } } ?: return@LaunchedEffect
        name = existing.name
        budgetScope = existing.scope
        scopeIds =
            existing.scopeIds
                .split(',')
                .filter(String::isNotBlank)
                .toSet()
        period =
            existing.period
        amount = BigDecimal.valueOf(existing.limitMinor, egpDecimals).toPlainString()
        start = existing.startDate ?: start
        end =
            existing.endDate ?: end
        rollover = existing.rollover
        alert80 = "80" in existing.alertPcts.split(',')
        alert100 = "100" in existing.alertPcts.split(',')
        loaded = true
    }
    val limitResult =
        egpDecimals?.let { EntryCalculator.parse(amount, it) } ?: EntryAmount.Invalid(EntryAmount.Error.EMPTY)
    val cents = (limitResult as? EntryAmount.Valid)?.minor ?: 0L
    val selectedPeriod = BudgetPeriod.valueOf(period)
    val days =
        when (selectedPeriod) {
            BudgetPeriod.WEEKLY -> {
                7
            }

            BudgetPeriod.MONTHLY -> {
                30
            }

            BudgetPeriod.YEARLY -> {
                365
            }

            BudgetPeriod.ONE_TIME -> {
                runCatching {
                    ChronoUnit.DAYS.between(LocalDate.parse(start), LocalDate.parse(end)).toInt() +
                        1
                }.getOrDefault(1).coerceAtLeast(1)
            }
        }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = MizanSpace.screen),
            verticalArrangement = Arrangement.spacedBy(MizanSpace.inCard),
            contentPadding =
                androidx.compose.foundation.layout
                    .PaddingValues(vertical = 12.dp),
        ) {
            item { Field(name, { name = it }, stringResource(R.string.p13_name)) }
            item {
                Text(stringResource(R.string.plan_applies_to), style = MizanType.labelCaps)
                ChipRow {
                    listOf(
                        "CATEGORY" to stringResource(R.string.plan_categories),
                        "ACCOUNT" to stringResource(R.string.account_accounts),
                        "ALL" to stringResource(R.string.plan_everything),
                    ).forEach { (value, title) ->
                        FilterChip(
                            title,
                            budgetScope == value,
                            {
                                budgetScope = value
                                scopeIds = emptySet()
                            },
                        )
                    }
                }
            }
            if (budgetScope ==
                "CATEGORY"
            ) {
                items(categories, key = { it.id }) { item ->
                    ScopePicker(item.name, item.id in scopeIds) {
                        scopeIds =
                            scopeIds.toggle(item.id)
                    }
                }
            }
            if (budgetScope ==
                "ACCOUNT"
            ) {
                items(accounts, key = { it.id }) { item ->
                    ScopePicker(item.name, item.id in scopeIds) {
                        scopeIds =
                            scopeIds.toggle(item.id)
                    }
                }
            }
            item {
                Text(stringResource(R.string.plan_period), style = MizanType.labelCaps)
                ChipRow {
                    BudgetPeriod.entries.forEach { candidate ->
                        FilterChip(
                            candidate.name.lowercase().replaceFirstChar(Char::uppercase),
                            period == candidate.name,
                            { period = candidate.name },
                        )
                    }
                }
            }
            if (period ==
                BudgetPeriod.ONE_TIME.name
            ) {
                item {
                    Field(start, { start = it }, stringResource(R.string.plan_start_date_yyyy_mm_dd))
                    Field(end, { end = it }, stringResource(R.string.plan_end_date_yyyy_mm_dd))
                }
            }
            item {
                Field(
                    amount,
                    { amount = it },
                    stringResource(R.string.plan_limit_egp),
                    errorText = amountInputError(limitResult, "EGP", egpDecimals ?: 0),
                    masked = hideAmounts,
                )
                AmountLine(
                    stringResource(R.string.plan_daily_allowance),
                    if (days >
                        0
                    ) {
                        cents / days
                    } else {
                        0
                    },
                    hideAmounts,
                    MizanType.bodySmall,
                )
            }
            item {
                Text(stringResource(R.string.plan_rollover), style = MizanType.labelCaps)
                ChipRow {
                    listOf(
                        Rollover.NONE to stringResource(R.string.p13_none),
                        Rollover.UNDER to stringResource(R.string.plan_unused_only),
                        Rollover.BOTH to stringResource(R.string.plan_over_and_under),
                    ).forEach { (value, label) ->
                        FilterChip(
                            label,
                            rollover == value.name,
                            { rollover = value.name },
                        )
                    }
                }
                Text(
                    when (rollover) {
                        "NONE" -> stringResource(R.string.plan_the_budget_resets_to_its_limit)
                        "UNDER" -> stringResource(R.string.plan_unused_budget_carries_forward_overspending_does)
                        else -> stringResource(R.string.plan_both_unused_budget_and_overspending_carry)
                    },
                    style = MizanType.bodySmall,
                )
            }
            item {
                Toggle(alert80, { alert80 = it }, stringResource(R.string.plan_alert_at_80))
                AmountLine(stringResource(R.string.p13_amount), cents * 80 / 100, hideAmounts, MizanType.bodySmall)
                Toggle(alert100, { alert100 = it }, stringResource(R.string.plan_alert_at_100))
                AmountLine(stringResource(R.string.p13_amount), cents, hideAmounts, MizanType.bodySmall)
            }
        }
        FormActionBar {
            MizanButton(stringResource(R.string.plan_save_budget), {
                if (name.isBlank() || cents <= 0 || (budgetScope != "ALL" && scopeIds.isEmpty())) return@MizanButton
                val id = budgetId ?: UUID.randomUUID().toString()
                val entity =
                    BudgetEntity(
                        id,
                        name.trim(),
                        budgetScope,
                        scopeIds.sorted().joinToString(","),
                        period,
                        start.takeIf {
                            period ==
                                "ONE_TIME"
                        },
                        end.takeIf {
                            period == "ONE_TIME"
                        },
                        cents,
                        rollover,
                        listOfNotNull(if (alert80) "80" else null, if (alert100) "100" else null).joinToString(","),
                        false,
                        LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).toString(),
                    )
                scope.launch {
                    repository.saveBudget(entity)
                    onSaved(id)
                }
            }, Modifier.fillMaxWidth(), enabled = loaded && name.isNotBlank() && cents > 0)
            if (budgetId !=
                null
            ) {
                MizanButton(stringResource(R.string.plan_delete_budget), {
                    scope.launch {
                        repository.setBudgetArchived(budgetId, true)
                        archived = true
                    }
                }, Modifier.fillMaxWidth(), MizanButtonKind.Ghost)
            }
        }
    }
    if (archived &&
        budgetId != null
    ) {
        BottomSheet(onDismissRequest = { onBack() }) {
            Text(stringResource(R.string.plan_budget_deleted), style = MizanType.section)
            MizanButton(stringResource(R.string.p13_undo), {
                scope.launch {
                    repository.setBudgetArchived(budgetId, false)
                    archived =
                        false
                    onBack()
                }
            }, Modifier.fillMaxWidth())
            MizanButton(stringResource(R.string.entry_done), onBack, Modifier.fillMaxWidth(), MizanButtonKind.Ghost)
        }
    }
}

@Composable
fun V2PlannedPaymentForm(
    repository: MizanRepository,
    paymentId: String?,
    onSaved: () -> Unit,
    onBack: () -> Unit,
    hideAmounts: Boolean = false,
) {
    val context = LocalContext.current
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    val categories by remember(repository, "EXPENSE") { repository.observeCategories("EXPENSE") }.collectAsStateWithLifecycle(emptyList())
    val incomeCategories by remember(
        repository,
        "INCOME",
    ) { repository.observeCategories("INCOME") }.collectAsStateWithLifecycle(emptyList())
    val payees by remember(repository) { repository.observePayees() }.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var kind by rememberSaveable(paymentId) { mutableStateOf("EXPENSE") }
    var name by rememberSaveable(paymentId) { mutableStateOf("") }
    var amount by rememberSaveable(paymentId) { mutableStateOf("") }
    var currency by rememberSaveable(paymentId) { mutableStateOf("EGP") }
    var accountId by rememberSaveable(paymentId) { mutableStateOf("") }
    var targetId by rememberSaveable(paymentId) { mutableStateOf("") }
    // One currency, because the destination is credited with the same amount that leaves the source.
    val transferCurrencyMismatch =
        kind == "TRANSFER" && accounts.firstOrNull { it.id == targetId }?.let { it.defaultCurrency != currency } == true
    var categoryId by rememberSaveable(paymentId) { mutableStateOf<String?>(null) }
    var payeeId by rememberSaveable(paymentId) { mutableStateOf<String?>(null) }
    var paymentType by rememberSaveable(paymentId) { mutableStateOf("CASH") }
    var frequency by rememberSaveable(paymentId) { mutableStateOf(Frequency.MONTHLY.name) }
    var interval by rememberSaveable(paymentId) { mutableStateOf("1") }
    var firstDate by rememberSaveable(paymentId) { mutableStateOf(LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).toString()) }
    var endDate by rememberSaveable(paymentId) { mutableStateOf("") }
    var lead by rememberSaveable(paymentId) { mutableStateOf("0") }
    var archived by rememberSaveable { mutableStateOf(false) }
    var loaded by rememberSaveable(paymentId) { mutableStateOf(paymentId == null) }
    // Loaded once, so later data never overwrites what the user has typed.
    LaunchedEffect(paymentId, currencies) {
        if (loaded) return@LaunchedEffect
        val existing = paymentId?.let { repository.activePlannedPayment(it) } ?: return@LaunchedEffect
        val existingDecimals = currencies.firstOrNull { it.code == existing.currency }?.decimals ?: return@LaunchedEffect
        kind = existing.kind
        name = existing.name
        amount = BigDecimal.valueOf(existing.amountMinor, existingDecimals).toPlainString()
        currency = existing.currency
        accountId = existing.accountId
        targetId = existing.toAccountId.orEmpty()
        categoryId =
            existing.categoryId
        payeeId = existing.payeeId
        paymentType = existing.paymentType
        frequency = existing.frequency
        interval = existing.interval.toString()
        firstDate = existing.startDate
        endDate =
            existing.endDate.orEmpty()
        lead = existing.remindDaysBefore.toString()
        loaded = true
    }
    LaunchedEffect(accounts) {
        if (accountId.isBlank()) accountId = accounts.firstOrNull()?.id.orEmpty()
        if (targetId.isBlank()) {
            targetId =
                accounts.firstOrNull { it.id != accountId }?.id.orEmpty()
        }
    }
    val decimals = currencies.firstOrNull { it.code == currency }?.decimals
    val amountResult =
        decimals?.let { EntryCalculator.parse(amount, it) } ?: EntryAmount.Invalid(EntryAmount.Error.EMPTY)
    val minor = (amountResult as? EntryAmount.Valid)?.minor ?: 0L
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = MizanSpace.screen),
            verticalArrangement = Arrangement.spacedBy(MizanSpace.inCard),
            contentPadding =
                androidx.compose.foundation.layout
                    .PaddingValues(vertical = 12.dp),
        ) {
            item {
                Segmented(
                    listOf(
                        stringResource(R.string.home_income),
                        stringResource(R.string.stats_expense),
                        stringResource(R.string.record_transfer),
                    ),
                    listOf("INCOME", "EXPENSE", "TRANSFER").indexOf(kind),
                    {
                        kind =
                            listOf("INCOME", "EXPENSE", "TRANSFER")[it]
                    },
                )
            }
            item {
                Field(name, { name = it }, stringResource(R.string.p13_name))
                Field(
                    amount,
                    { amount = it },
                    stringResource(R.string.p13_amount),
                    errorText = amountInputError(amountResult, currency, decimals ?: 0),
                    masked = hideAmounts,
                )
            }
            item {
                Text(stringResource(R.string.p13_currency), style = MizanType.labelCaps)
                ChipRow {
                    currencies.filter { it.enabled }.forEach { candidate ->
                        FilterChip(
                            candidate.code,
                            currency == candidate.code,
                            { currency = candidate.code },
                        )
                    }
                }
            }
            item {
                Text(stringResource(R.string.p13_account), style = MizanType.labelCaps)
                ChipRow {
                    accounts.forEach { candidate ->
                        FilterChip(
                            candidate.name,
                            accountId == candidate.id,
                            { accountId = candidate.id },
                        )
                    }
                }
            }
            if (kind ==
                "TRANSFER"
            ) {
                item {
                    Text(stringResource(R.string.asset_to_account), style = MizanType.labelCaps)
                    ChipRow {
                        accounts
                            .filter {
                                it.id !=
                                    accountId
                            }.forEach { candidate -> FilterChip(candidate.name, targetId == candidate.id, { targetId = candidate.id }) }
                    }
                }
            }
            if (kind !=
                "TRANSFER"
            ) {
                item {
                    Text(stringResource(R.string.p13_category), style = MizanType.labelCaps)
                    ChipRow {
                        (
                            if (kind ==
                                "INCOME"
                            ) {
                                incomeCategories
                            } else {
                                categories
                            }
                        ).forEach { candidate ->
                            FilterChip(candidate.name, categoryId == candidate.id, {
                                categoryId =
                                    candidate.id
                            })
                        }
                    }
                }
            }
            item {
                Text(stringResource(R.string.p13_payee), style = MizanType.labelCaps)
                ChipRow {
                    FilterChip(
                        stringResource(R.string.p13_none),
                        payeeId == null,
                        { payeeId = null },
                    )
                    ; payees.forEach { candidate ->
                        FilterChip(candidate.name, payeeId == candidate.id, {
                            payeeId =
                                candidate.id
                        })
                    }
                }
            }
            item {
                Text(stringResource(R.string.plan_payment_method), style = MizanType.labelCaps)
                ChipRow {
                    listOf("CASH", "CARD", "BANK_TRANSFER", "OTHER").forEach { candidate ->
                        FilterChip(
                            candidate.replace('_', ' ').lowercase(),
                            paymentType == candidate,
                            { paymentType = candidate },
                        )
                    }
                }
            }
            if (transferCurrencyMismatch) {
                item {
                    Text(
                        stringResource(R.string.planned_transfer_one_currency),
                        color = Mizan.colors.expense,
                        style = MizanType.bodySmall,
                    )
                }
            }
            item {
                Text(stringResource(R.string.plan_recurrence), style = MizanType.labelCaps)
                ChipRow {
                    Frequency.entries.forEach { candidate ->
                        FilterChip(
                            candidate.name.lowercase().replaceFirstChar(Char::uppercase),
                            frequency == candidate.name,
                            { frequency = candidate.name },
                        )
                    }
                }
                Field(interval, {
                    interval =
                        it.filter(Char::isDigit).ifEmpty { "1" }
                }, stringResource(R.string.plan_every_interval))
            }
            item {
                Field(firstDate, { firstDate = it }, stringResource(R.string.plan_first_date_yyyy_mm_dd))
                Field(endDate, { endDate = it }, stringResource(R.string.plan_end_date_optional))
                Field(lead, {
                    lead =
                        it.filter(Char::isDigit)
                }, stringResource(R.string.plan_notify_days_before))
            }
        }
        FormActionBar {
            Text(stringResource(R.string.plan_planned_payments_never_post_automatically), style = MizanType.bodySmall)
            MizanButton(
                stringResource(R.string.plan_save_planned_payment),
                {
                    if (name.isBlank() || minor <= 0L || accountId.isBlank() || transferCurrencyMismatch) return@MizanButton
                    val entity =
                        PlannedPaymentEntity(
                            paymentId ?: UUID.randomUUID().toString(),
                            kind,
                            name.trim(),
                            categoryId.takeIf {
                                kind !=
                                    "TRANSFER"
                            },
                            accountId,
                            targetId.takeIf { kind == "TRANSFER" },
                            currency,
                            minor,
                            payeeId,
                            paymentType,
                            frequency,
                            interval.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                            firstDate,
                            endDate.ifBlank { null },
                            lead.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                            autoPost = false,
                            active = true,
                        )
                    scope.launch {
                        repository.savePlannedPayment(entity)
                        PlanningReminderScheduler.refresh(context)
                        onSaved()
                    }
                },
                Modifier.fillMaxWidth(),
                enabled =
                    loaded && name.isNotBlank() && minor > 0 && accountId.isNotBlank() && !transferCurrencyMismatch,
            )
            if (paymentId !=
                null
            ) {
                MizanButton(stringResource(R.string.plan_delete_planned_payment), {
                    scope.launch {
                        repository.setPlannedActive(paymentId, false)
                        archived = true
                    }
                }, Modifier.fillMaxWidth(), MizanButtonKind.Ghost)
            }
        }
    }
    if (archived &&
        paymentId != null
    ) {
        BottomSheet(onDismissRequest = onBack) {
            Text(stringResource(R.string.plan_planned_payment_deleted), style = MizanType.section)
            MizanButton(stringResource(R.string.p13_undo), {
                scope.launch {
                    repository.setPlannedActive(paymentId, true)
                    archived =
                        false
                    onBack()
                }
            }, Modifier.fillMaxWidth())
            MizanButton(stringResource(R.string.entry_done), onBack, Modifier.fillMaxWidth(), MizanButtonKind.Ghost)
        }
    }
}

@Composable
private fun ScopePicker(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(name, selected, onClick)
}

private fun Set<String>.toggle(value: String): Set<String> = if (value in this) this - value else this + value

@Composable
private fun AmountLine(
    label: String,
    minor: Long,
    hideAmounts: Boolean,
    textStyle: androidx.compose.ui.text.TextStyle = MizanType.body,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = textStyle)
        AmountText(minor, "EGP", hideAmounts = hideAmounts, textStyle = textStyle)
    }
}

@Composable
private fun statusLabel(status: BudgetStatus): String =
    when (status) {
        BudgetStatus.ON_PACE -> stringResource(R.string.budget_on_pace)
        BudgetStatus.TRENDING_OVER -> stringResource(R.string.budget_trending_over)
        BudgetStatus.OVER -> stringResource(R.string.budget_over)
    }

private fun stepAnchor(
    date: LocalDate,
    period: BudgetPeriod,
    amount: Long,
): LocalDate =
    when (period) {
        BudgetPeriod.WEEKLY -> date.plusWeeks(amount)
        BudgetPeriod.MONTHLY -> date.plusMonths(amount)
        BudgetPeriod.YEARLY -> date.plusYears(amount)
        BudgetPeriod.ONE_TIME -> date.plusMonths(amount)
    }

@Composable
private fun anchorCaption(
    date: LocalDate,
    period: BudgetPeriod,
): String =
    when (period) {
        BudgetPeriod.WEEKLY -> {
            stringResource(R.string.plan_week_of, date.minusDays((date.dayOfWeek.value % 7).toLong()))
        }

        BudgetPeriod.MONTHLY -> {
            date.month.name
                .lowercase()
                .replaceFirstChar(Char::uppercase) +
                " ${date.year}"
        }

        BudgetPeriod.YEARLY -> {
            date.year.toString()
        }

        BudgetPeriod.ONE_TIME -> {
            date.toString()
        }
    }
