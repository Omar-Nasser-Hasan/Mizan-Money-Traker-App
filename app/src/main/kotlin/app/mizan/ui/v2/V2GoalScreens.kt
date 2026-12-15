// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:function-naming", "ktlint:standard:max-line-length")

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mizan.R
import app.mizan.data.db.GoalContributionEntity
import app.mizan.data.db.GoalEntity
import app.mizan.data.db.GoalLinkEntity
import app.mizan.data.repository.MizanRepository
import app.mizan.domain.ledger.EntryAmount
import app.mizan.domain.ledger.EntryCalculator
import app.mizan.domain.money.MoneyMath
import app.mizan.domain.plan.GoalMath
import app.mizan.domain.plan.GoalProgress
import app.mizan.domain.plan.GoalStatus
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private val goalTones =
    listOf(
        "#D8AF5A",
        "#8BBAA0",
        "#6DA9C8",
        "#9B8AC8",
        "#D98274",
        "#D99B65",
        "#76B9AE",
        "#B58FA9",
        "#91A76B",
        "#7F98C8",
        "#D6C169",
        "#E7C89A",
    )
private val goalIcons =
    listOf(
        "flag",
        "flight",
        "shield",
        "laptop",
        "home",
        "school",
        "savings",
        "directions_car",
        "favorite",
        "star",
        "diamond",
        "account_balance",
    )

@Composable
fun V2GoalsScreen(
    repository: MizanRepository,
    hideAmounts: Boolean,
    onNavigate: (V2Route) -> Unit,
) {
    val goals by remember(repository) { repository.observeGoals() }.collectAsStateWithLifecycle(emptyList())
    val links by remember(repository) { repository.observeAllGoalLinks() }.collectAsStateWithLifecycle(emptyList())
    val balances by remember(repository) { repository.observeAccountBalances() }.collectAsStateWithLifecycle(emptyList())
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val assets by remember(repository) { repository.observeAssets() }.collectAsStateWithLifecycle(emptyList())
    val trades by remember(repository) { repository.observeAllAssetTransactions() }.collectAsStateWithLifecycle(emptyList())
    val prices by remember(repository) { repository.observeLatestPrices() }.collectAsStateWithLifecycle(emptyList())
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    val egpDecimals = currencies.firstOrNull { it.code == "EGP" }?.decimals ?: 2
    val rates by remember(repository) { repository.observeLatestFxRates() }.collectAsStateWithLifecycle(emptyList())
    val cashFlows by remember(repository) { repository.observeStatsEntries() }.collectAsStateWithLifecycle(emptyList())
    val allContributions by remember(repository) { repository.observeAllGoalContributions() }.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    val today = LocalDate.now(ZoneId.of("Africa/Cairo"))
    val cards =
        remember(goals, links, balances, accounts, assets, trades, prices, currencies, rates, cashFlows, today) {
            GoalDebtCalculations.goals(
                goals,
                links,
                allContributions,
                balances,
                accounts,
                assets,
                trades,
                prices,
                currencies,
                rates,
                today,
                cashFlows,
            )
        }
    var tab by rememberSaveable { mutableStateOf("ACTIVE") }
    var selected by remember { mutableStateOf<String?>(null) }
    val selectedContributionsFlow = remember(selected) { selected?.let(repository::observeGoalContributions) }
    val selectedContributionsState = selectedContributionsFlow?.collectAsStateWithLifecycle(emptyList())
    val contributions = selectedContributionsState?.value.orEmpty()
    val visible = cards.filter { it.goal.status == tab }
    Column(Modifier.fillMaxSize()) {
        MzSegmented(
            listOf(
                stringResource(R.string.home_budgets),
                stringResource(R.string.stats_waterfall_planned),
                stringResource(R.string.debt_goals),
                stringResource(R.string.debt_debts),
            ),
            2,
            { index ->
                onNavigate(
                    if (index ==
                        0
                    ) {
                        V2Route.Budgets
                    } else if (index ==
                        1
                    ) {
                        V2Route.PlannedPayments
                    } else if (index ==
                        2
                    ) {
                        V2Route.Goals
                    } else {
                        V2Route.Debts
                    },
                )
            },
            Modifier.padding(horizontal = MzSpacing.sideMargin, vertical = 8.dp),
        )
        MzSegmented(
            listOf(
                stringResource(R.string.goal_active),
                stringResource(R.string.goal_paused),
                stringResource(R.string.goal_reached),
            ),
            listOf("ACTIVE", "PAUSED", "REACHED").indexOf(tab),
            {
                tab =
                    listOf("ACTIVE", "PAUSED", "REACHED")[it]
            },
            Modifier.padding(horizontal = MzSpacing.sideMargin),
        )
        LazyColumn(
            Modifier.weight(1f).padding(horizontal = MzSpacing.sideMargin),
            verticalArrangement = Arrangement.spacedBy(MzSpacing.gutter),
            contentPadding =
                androidx.compose.foundation.layout
                    .PaddingValues(vertical = 12.dp),
        ) {
            val active = cards.filter { it.goal.status == "ACTIVE" }
            item {
                MzCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.goal_saved_of_target), style = MzTypography.labelCaps)
                        GoalAmountLine(stringResource(R.string.goal_saved), active.sumOf { it.progress.progressMinor }, hideAmounts)
                        GoalAmountLine(stringResource(R.string.goal_target), active.sumOf { it.goal.targetMinor }, hideAmounts)
                        val pct =
                            active.sumOf { it.progress.progressMinor }.takeIf { active.isNotEmpty() }?.let { saved ->
                                val target = active.sumOf { it.goal.targetMinor }
                                if (target > 0) (saved * 100 / target).coerceAtMost(100) else 0
                            } ?: 0
                        MzBudgetBar(pct / 100f)
                        Text(
                            stringResource(R.string.goal_across_active, if (hideAmounts) "•••" else "$pct%", active.size),
                            style = MzTypography.bodySmall,
                        )
                    }
                }
            }
            if (visible.isEmpty()) {
                item {
                    MzCard(Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(
                                when (tab) {
                                    "PAUSED" -> R.string.goal_none_paused
                                    "REACHED" -> R.string.goal_none_reached
                                    else -> R.string.goal_none_active
                                },
                            ),
                            Modifier.padding(18.dp),
                            style = MzTypography.bodySmall,
                        )
                    }
                }
            }
            items(visible, key = { it.goal.id }) { card ->
                MzCard(Modifier.fillMaxWidth().clickable { selected = card.goal.id }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(
                                        38.dp,
                                    ).clip(
                                        CircleShape,
                                    ).background(
                                        androidx.compose.ui.graphics
                                            .Color(android.graphics.Color.parseColor(card.goal.color)),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                MzIcon(card.goal.icon, card.goal.name, tint = LocalMzTokens.current.canvas)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(card.goal.name, style = MzTypography.title)
                                Text(
                                    card.sources.firstOrNull()?.let { stringResource(R.string.goal_backed_by, it.name) }
                                        ?: stringResource(R.string.goal_manual_contributions),
                                    style = MzTypography.bodySmall,
                                )
                            }
                            Text(
                                if (hideAmounts) {
                                    "•••"
                                } else {
                                    "${card.progress.progressMinor
                                        .takeIf { card.goal.targetMinor > 0 }
                                        ?.let { it * 100 / card.goal.targetMinor } ?: 0}%"
                                },
                                style = MzTypography.title,
                            )
                        }
                        MzBudgetBar(if (card.goal.targetMinor > 0) card.progress.progressMinor.toFloat() / card.goal.targetMinor else 0f)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            AmountText(card.progress.progressMinor, "EGP", hideAmounts = hideAmounts)
                            AmountText(card.goal.targetMinor, "EGP", hideAmounts = hideAmounts)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                card.goal.targetDate?.let { target ->
                                    stringResource(
                                        R.string.goal_target_eta,
                                        target,
                                        card.estimatedFinish ?: "—",
                                    )
                                }
                                    ?: stringResource(R.string.goal_no_target_date),
                                style = MzTypography.bodySmall,
                            )
                            Text(stringResource(R.string.goal_monthly_needed), style = MzTypography.bodySmall)
                            AmountText(
                                card.progress.monthlyNeeded(today),
                                "EGP",
                                hideAmounts = hideAmounts,
                                textStyle = MzTypography.bodySmall,
                            )
                        }
                        if (card.goal.status == "ACTIVE" && card.progress.needsReachedPrompt) {
                            MzButton(
                                stringResource(R.string.goal_mark_as_reached),
                                { scope.launch { repository.setGoalStatus(card.goal.id, "REACHED") } },
                                Modifier.fillMaxWidth(),
                            )
                        } else if (card.goal.status == "ACTIVE" && card.monthsBehind > 0L) {
                            Text(
                                stringResource(R.string.goal_behind_by_months, card.monthsBehind),
                                style = MzTypography.bodySmall,
                                color = LocalMzTokens.current.warning,
                            )
                        } else if (card.goal.status == "ACTIVE") {
                            Text(stringResource(R.string.goal_on_track), style = MzTypography.bodySmall)
                        }
                    }
                }
            }
        }
    }
    selected?.let { id ->
        val card = cards.firstOrNull { it.goal.id == id }
        if (card != null) {
            MzSheet(onDismissRequest = { selected = null }) {
                Text(card.goal.name, style = MzTypography.title)
                Text(stringResource(R.string.goal_linked_sources), style = MzTypography.labelCaps)
                if (card.sources.isEmpty()) Text(stringResource(R.string.goal_no_linked_sources), style = MzTypography.bodySmall)
                card.sources.forEach { source ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${source.name} · ${if (hideAmounts) "•••" else "${source.allocationPct}%"}", style = MzTypography.bodySmall)
                        AmountText(
                            MoneyMath.percentOf(source.valueMinor, source.allocationPct),
                            "EGP",
                            hideAmounts = hideAmounts,
                            textStyle = MzTypography.bodySmall,
                        )
                    }
                }
                Text(stringResource(R.string.goal_manual_contributions), style = MzTypography.labelCaps)
                contributions.forEach { contribution ->
                    Text("${contribution.date} · ${contribution.note}", style = MzTypography.bodySmall)
                    AmountText(contribution.amountMinor, "EGP", hideAmounts = hideAmounts)
                }
                var amount by rememberSaveable(id) { mutableStateOf("") }
                var note by rememberSaveable(id) { mutableStateOf("") }
                val contribution = EntryCalculator.parse(amount, egpDecimals)
                MzInput(
                    amount,
                    { amount = it },
                    stringResource(R.string.goal_add_contribution_egp),
                    errorText = amountInputError(contribution, "EGP", egpDecimals),
                    masked = hideAmounts,
                )
                MzInput(note, { note = it }, stringResource(R.string.p13_note))
                MzButton(stringResource(R.string.goal_add_contribution), {
                    val minor = (contribution as? EntryAmount.Valid)?.minor
                    if (minor != null) {
                        scope.launch {
                            repository.saveGoalContribution(
                                GoalContributionEntity(UUID.randomUUID().toString(), id, today.toString(), minor, note),
                            )
                            amount =
                                ""
                            note = ""
                        }
                    }
                }, Modifier.fillMaxWidth(), enabled = contribution is EntryAmount.Valid)
                MzButton(stringResource(R.string.goal_edit_goal), {
                    selected = null
                    onNavigate(V2Route.EditGoal(id))
                }, Modifier.fillMaxWidth(), MzButtonStyle.GHOST)
                MzButton(
                    if (card.goal.status ==
                        "PAUSED"
                    ) {
                        stringResource(R.string.goal_resume_goal)
                    } else {
                        stringResource(R.string.goal_pause_goal)
                    },
                    {
                        scope.launch {
                            repository.setGoalStatus(
                                id,
                                if (card.goal.status ==
                                    "PAUSED"
                                ) {
                                    "ACTIVE"
                                } else {
                                    "PAUSED"
                                },
                            )
                            ; selected = null
                        }
                    },
                    Modifier.fillMaxWidth(),
                    MzButtonStyle.GHOST,
                )
                var deleted by rememberSaveable(id) { mutableStateOf(card.goal.status == "DELETED") }
                var restoreStatus by rememberSaveable(id) { mutableStateOf("ACTIVE") }
                if (deleted) {
                    Text(stringResource(R.string.goal_goal_deleted), style = MzTypography.bodySmall)
                    MzButton(stringResource(R.string.p13_undo), {
                        scope.launch {
                            repository.setGoalStatus(id, restoreStatus)
                            deleted = false
                            selected = null
                        }
                    }, Modifier.fillMaxWidth())
                } else {
                    MzButton(stringResource(R.string.goal_delete_goal), {
                        restoreStatus = card.goal.status
                        scope.launch {
                            repository.setGoalStatus(id, "DELETED")
                            deleted = true
                        }
                    }, Modifier.fillMaxWidth(), MzButtonStyle.GHOST)
                }
            }
        }
    }
}

@Composable
fun V2GoalForm(
    repository: MizanRepository,
    goalId: String?,
    hideAmounts: Boolean = false,
    onSaved: () -> Unit,
    onBack: () -> Unit,
) {
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val balances by remember(repository) { repository.observeAccountBalances() }.collectAsStateWithLifecycle(emptyList())
    val assets by remember(repository) { repository.observeAssets() }.collectAsStateWithLifecycle(emptyList())
    val trades by remember(repository) { repository.observeAllAssetTransactions() }.collectAsStateWithLifecycle(emptyList())
    val prices by remember(repository) { repository.observeLatestPrices() }.collectAsStateWithLifecycle(emptyList())
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    val egpDecimals = currencies.firstOrNull { it.code == "EGP" }?.decimals ?: 2
    val rates by remember(repository) { repository.observeLatestFxRates() }.collectAsStateWithLifecycle(emptyList())
    val cashFlows by remember(repository) { repository.observeStatsEntries() }.collectAsStateWithLifecycle(emptyList())
    val allLinks by remember(repository) { repository.observeAllGoalLinks() }.collectAsStateWithLifecycle(emptyList())
    val existingLinks by goalId?.let(repository::observeGoalLinks)?.collectAsStateWithLifecycle(emptyList())
        ?: remember { mutableStateOf(emptyList()) }
    val scope = rememberCoroutineScope()
    var name by rememberSaveable(goalId) { mutableStateOf("") }
    var icon by rememberSaveable(goalId) { mutableStateOf("flag") }
    var color by rememberSaveable(goalId) { mutableStateOf(goalTones.first()) }
    var target by rememberSaveable(goalId) { mutableStateOf("") }
    var targetDate by rememberSaveable(goalId) { mutableStateOf("") }
    var deposit by rememberSaveable(goalId) { mutableStateOf("") }
    var status by rememberSaveable(goalId) { mutableStateOf("ACTIVE") }
    var selectedSources by rememberSaveable(goalId) { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(goalId, existingLinks) {
        if (goalId != null) {
            val goal = repository.goal(goalId) ?: return@LaunchedEffect
            name = goal.name
            icon = goal.icon
            color = goal.color
            target = BigDecimal.valueOf(goal.targetMinor, egpDecimals).toPlainString()
            targetDate = goal.targetDate.orEmpty()
            status = goal.status
            selectedSources =
                existingLinks.associate {
                    (if (it.assetId.isNotBlank()) "asset:${it.assetId}" else "account:${it.accountId}") to
                        it.allocationPct.toString()
                }
        }
    }
    val targetResult = EntryCalculator.parse(target, egpDecimals)
    val targets = (targetResult as? EntryAmount.Valid)?.minor ?: 0L
    val validTargetDate = targetDate.isBlank() || runCatching { LocalDate.parse(targetDate) }.isSuccess
    val depositResult = EntryCalculator.parse(deposit, egpDecimals)
    val amount = (depositResult as? EntryAmount.Valid)?.minor ?: 0L
    val validDeposit = deposit.isBlank() || depositResult is EntryAmount.Valid
    val today = LocalDate.now(ZoneId.of("Africa/Cairo"))
    val linked =
        GoalDebtCalculations
            .goals(
                listOf(
                    GoalEntity(
                        "preview",
                        name,
                        targets,
                        targetDate.ifBlank {
                            null
                        },
                        icon,
                        color,
                        createdAt = 0,
                    ),
                ),
                existingLinks,
                emptyList(),
                balances,
                accounts,
                assets,
                trades,
                prices,
                currencies,
                rates,
                today,
                cashFlows,
            ).firstOrNull()
            ?.progress
            ?.linkedMinor
            ?: 0L
    val preview =
        GoalProgress(
            targets,
            linked,
            amount,
            targetDate.takeIf(String::isNotBlank)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        )
    val otherAllocations =
        allLinks
            .filter {
                it.goalId != goalId
            }.groupBy { if (it.assetId.isNotBlank()) "asset:${it.assetId}" else "account:${it.accountId}" }
            .mapValues { (_, values) ->
                values.sumOf { it.allocationPct }
            }

    fun validAllocations() =
        selectedSources.all { (key, value) ->
            GoalMath.allocationIsValid(
                otherAllocations[key] ?: 0L,
                value.toLongOrNull() ?: -1L,
            )
        }
    val sources = accounts.map { "account:${it.id}" to it.name } + assets.map { "asset:${it.id}" to it.name }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = MzSpacing.sideMargin),
            verticalArrangement = Arrangement.spacedBy(MzSpacing.gutter),
            contentPadding =
                androidx.compose.foundation.layout
                    .PaddingValues(vertical = 12.dp),
        ) {
            item { MzInput(name, { name = it }, stringResource(R.string.goal_goal_name)) }
            item {
                Text(stringResource(R.string.goal_emblem), style = MzTypography.labelCaps)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    goalIcons.forEach { candidate ->
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (candidate ==
                                        icon
                                    ) {
                                        LocalMzTokens.current.champagne
                                    } else {
                                        LocalMzTokens.current.raisedSurface
                                    },
                                ).clickable { icon = candidate },
                            contentAlignment = Alignment.Center,
                        ) {
                            MzIcon(
                                candidate,
                                stringResource(R.string.goal_choose_emblem, candidate),
                                tint =
                                    if (candidate ==
                                        icon
                                    ) {
                                        LocalMzTokens.current.onChampagne
                                    } else {
                                        LocalMzTokens.current.textDim
                                    },
                            )
                        }
                    }
                }
                Text(stringResource(R.string.goal_palette_tone), style = MzTypography.labelCaps)
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    goalTones.forEach { tone ->
                        Box(
                            Modifier
                                .size(
                                    34.dp,
                                ).clip(
                                    CircleShape,
                                ).background(
                                    androidx.compose.ui.graphics
                                        .Color(android.graphics.Color.parseColor(tone)),
                                ).clickable {
                                    color =
                                        tone
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (tone ==
                                color
                            ) {
                                Text("✓", color = androidx.compose.ui.graphics.Color.Black)
                            }
                        }
                    }
                }
            }
            item {
                MzInput(
                    target,
                    { target = it },
                    stringResource(R.string.goal_target_amount_egp),
                    errorText = amountInputError(targetResult, "EGP", egpDecimals),
                    masked = hideAmounts,
                )
                MzInput(targetDate, { targetDate = it }, stringResource(R.string.goal_target_date_yyyy_mm_dd))
                Text(stringResource(R.string.goal_a_target_a_few_years_ahead), style = MzTypography.bodySmall)
            }
            item { Text(stringResource(R.string.goal_funding_sources), style = MzTypography.labelCaps) }
            items(sources, key = { it.first }) { (key, label) ->
                val selected = key in selectedSources
                Column {
                    MzChip(if (selected) "✓  $label" else label, selected, {
                        selectedSources =
                            if (selected) selectedSources - key else selectedSources + (key to "100")
                    })
                    if (selected) {
                        MzInput(selectedSources[key].orEmpty(), { value ->
                            selectedSources =
                                selectedSources + (key to value.filter(Char::isDigit))
                        }, stringResource(R.string.goal_allocation_other_goals_use, otherAllocations[key] ?: 0))
                    }
                }
            }
            if (!validAllocations()) {
                item {
                    Text(
                        stringResource(R.string.goal_a_source_can_be_allocated_at),
                        color = LocalMzTokens.current.warning,
                        style = MzTypography.bodySmall,
                    )
                }
            }
            item {
                MzInput(
                    deposit,
                    { deposit = it },
                    stringResource(R.string.goal_one_time_initial_deposit_egp),
                    errorText = amountInputError(depositResult, "EGP", egpDecimals),
                    masked = hideAmounts,
                )
            }
            item {
                MzCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.goal_projection), style = MzTypography.title)
                        GoalAmountLine(stringResource(R.string.goal_monthly_needed), preview.monthlyNeeded(today), hideAmounts)
                        Text(
                            stringResource(
                                R.string.goal_estimated_finish,
                                preview.eta(today, preview.monthlyNeeded(today))
                                    ?: targetDate.ifBlank { stringResource(R.string.goal_set_a_target_date) },
                            ),
                            style = MzTypography.bodySmall,
                        )
                    }
                }
            }
        }
        MzActionBar {
            MzButton(
                if (goalId == null) stringResource(R.string.goal_create_goal) else stringResource(R.string.asset_save_changes),
                {
                    val blocked = name.isBlank() || targets <= 0L || !validDeposit
                    if (blocked || !validTargetDate || !validAllocations()) return@MzButton
                    val id = goalId ?: UUID.randomUUID().toString()
                    val entity =
                        GoalEntity(
                            id,
                            name.trim(),
                            targets,
                            targetDate.takeIf(String::isNotBlank),
                            icon.ifBlank {
                                "flag"
                            },
                            color,
                            status,
                            System.currentTimeMillis(),
                        )
                    val links =
                        selectedSources.map { (key, pct) ->
                            val value = key.removePrefix("account:").takeIf { key.startsWith("account:") }
                            val asset = key.removePrefix("asset:").takeIf { key.startsWith("asset:") }
                            GoalLinkEntity(id, value.orEmpty(), asset.orEmpty(), pct.toLongOrNull() ?: 0L)
                        }
                    scope.launch {
                        repository.saveGoal(entity)
                        repository.replaceGoalLinks(id, links)
                        if (goalId == null &&
                            amount > 0L
                        ) {
                            repository.saveGoalContribution(
                                GoalContributionEntity(UUID.randomUUID().toString(), id, today.toString(), amount, "Initial deposit"),
                            )
                        }
                        onSaved()
                    }
                },
                Modifier.fillMaxWidth(),
                enabled =
                    name.isNotBlank() && targets > 0L && validDeposit && validTargetDate && validAllocations(),
            )
            MzButton(stringResource(R.string.p13_cancel), onBack, Modifier.fillMaxWidth(), MzButtonStyle.GHOST)
        }
    }
}

@Composable
private fun GoalAmountLine(
    label: String,
    amount: Long,
    hideAmounts: Boolean,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MzTypography.bodySmall)
        AmountText(amount, "EGP", hideAmounts = hideAmounts, textStyle = MzTypography.bodySmall)
    }
}
