// Copyright (c) 2026 Mizan contributors
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@file:Suppress("ktlint:standard:function-naming")

package app.mizan.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import androidx.paging.insertSeparators
import androidx.paging.map
import app.mizan.R
import app.mizan.data.db.AccountEntity
import app.mizan.data.db.CategoryEntity
import app.mizan.data.db.PagedRecordRow
import app.mizan.data.repository.MizanRepository
import app.mizan.domain.ledger.AmountRange
import app.mizan.domain.ledger.EntryAmount
import app.mizan.domain.ledger.EntryCalculator
import app.mizan.domain.ports.RecordQuery
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanShape
import app.mizan.ui.v2.theme.MizanSpace
import app.mizan.ui.v2.theme.MizanType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
fun V2RecordsScreen(
    repository: MizanRepository,
    period: PeriodState,
    selectedAccountId: String?,
    hideAmounts: Boolean,
    onOpenPeriod: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onEdit: (String) -> Unit,
    onOpenInbox: () -> Unit,
    onAddExpense: () -> Unit,
    onManageLabels: () -> Unit,
    onAccountSelected: (String?) -> Unit,
    initialCategoryId: String? = null,
) {
    val uiResources = LocalContext.current.resources
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val categories by remember(repository, "EXPENSE") { repository.observeCategories("EXPENSE") }.collectAsStateWithLifecycle(emptyList())
    val incomeCategories by remember(
        repository,
        "INCOME",
    ) { repository.observeCategories("INCOME") }.collectAsStateWithLifecycle(emptyList())
    val labels by remember(repository) { repository.observeLabels() }.collectAsStateWithLifecycle(emptyList())
    val drafts by remember(repository) { repository.observeInboxDrafts() }.collectAsStateWithLifecycle(emptyList())
    val uncategorized by remember(repository) { repository.observeUncategorizedExpenseCount() }.collectAsStateWithLifecycle(0)
    var query by remember(period, selectedAccountId) {
        mutableStateOf(
            RecordQuery(
                accountId = selectedAccountId?.takeUnless { '|' in it },
                accountIds = selectedAccountId?.takeIf { '|' in it },
                categoryId = initialCategoryId,
                dateStart = periodBounds(period).first,
                dateEnd = periodBounds(period).second,
            ),
        )
    }
    val dailyNet by remember(query) { repository.observeDailyRecordNet(query) }.collectAsStateWithLifecycle(emptyList())
    var searchText by remember { mutableStateOf("") }
    var showFilters by remember { mutableStateOf(false) }
    var showAccountMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val pageFlow =
        remember(query) {
            Pager(
                PagingConfig(
                    pageSize = 40,
                    initialLoadSize = 80,
                    prefetchDistance = 40,
                    enablePlaceholders = false,
                    maxSize = 400,
                    jumpThreshold = 400,
                ),
            ) { repository.records(query) }
                .flow
                .map { page ->
                    page
                        .map<PagedRecordRow, RecordPagingItem> { RecordPagingItem.Entry(it, it.incomeAllocations()) }
                        .insertSeparators { before, after ->
                            val beforeDate = (before as? RecordPagingItem.Entry)?.row?.bookedDate
                            val afterDate = (after as? RecordPagingItem.Entry)?.row?.bookedDate
                            if (afterDate != null && beforeDate != afterDate) {
                                RecordPagingItem.Day(afterDate)
                            } else {
                                null
                            }
                        }
                }.cachedIn(scope)
        }
    val records = pageFlow.collectAsLazyPagingItems()
    val resultCount by remember(query) { repository.observeRecordCount(query) }.collectAsState(initial = 0)

    LaunchedEffect(searchText) {
        delay(300)
        query = query.copy(search = searchText.trim().takeIf(String::isNotEmpty))
    }
    LaunchedEffect(period, selectedAccountId) {
        val (start, end) = periodBounds(period)
        query =
            query.copy(
                accountId = selectedAccountId?.takeUnless { '|' in it },
                accountIds = selectedAccountId?.takeIf { '|' in it },
                dateStart = start,
                dateEnd = end,
            )
    }

    Column(Modifier.fillMaxSize().background(Mizan.colors.bg)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = MizanSpace.screen, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(periodLabel(period), selected = false, onClick = onOpenPeriod, modifier = Modifier.weight(1f))
            FilterChip(
                when {
                    selectedAccountId == null -> stringResource(R.string.period_all_accounts)
                    '|' in selectedAccountId -> "${selectedAccountId.split('|').size} accounts"
                    else -> accounts.firstOrNull { it.id == selectedAccountId }?.name ?: stringResource(R.string.period_all_accounts)
                },
                selected = selectedAccountId != null,
                onClick = { showAccountMenu = !showAccountMenu },
                modifier = Modifier.weight(1f),
            )
        }
        if (showAccountMenu) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = MizanSpace.screen).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(stringResource(R.string.records_all), selectedAccountId == null, { onAccountSelected(null) })
                accounts.forEach { account ->
                    FilterChip(account.name, selectedAccountId == account.id, { onAccountSelected(account.id) })
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = MizanSpace.screen,
                ).padding(bottom = 8.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(stringResource(R.string.records_inbox, uncategorized + drafts.size), false, onOpenInbox)
            FilterChip(stringResource(R.string.records_kind), query.kind != null, { showFilters = true })
            FilterChip(stringResource(R.string.p13_account), query.accountId != null, { showFilters = true })
            FilterChip(stringResource(R.string.p13_category), query.categoryId != null, { showFilters = true })
            FilterChip(stringResource(R.string.records_date), query.dateStart != null || query.dateEnd != null, { showFilters = true })
        }
        Field(searchText, {
            searchText = it
        }, stringResource(R.string.records_search_note_or_payee), Modifier.padding(horizontal = MizanSpace.screen))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = MizanSpace.screen, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$resultCount records", color = Mizan.colors.dim, style = MizanType.bodySmall)
            Spacer(Modifier.weight(1f))
            FilterChip(stringResource(R.string.records_filters), showFilters, { showFilters = true })
        }

        val netByDate = remember(dailyNet) { dailyNet.associate { it.date to it.baseMinor } }
        val accountColors = remember(accounts) { accounts.associate { it.id to it.color } }
        val accountNames = remember(accounts) { accounts.associate { it.id to it.name } }
        val listState = rememberLazyListState()
        Column(Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding =
                    androidx.compose.foundation.layout
                        .PaddingValues(horizontal = MizanSpace.screen, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(
                    count = records.itemCount,
                    key =
                        records.itemKey {
                            when (it) {
                                is RecordPagingItem.Day -> "day-${it.date}"
                                is RecordPagingItem.Entry -> it.row.id
                            }
                        },
                    contentType =
                        records.itemContentType {
                            when (it) {
                                is RecordPagingItem.Day -> "date"
                                is RecordPagingItem.Entry -> "record"
                            }
                        },
                ) { index ->
                    val row = records[index]
                    when (row) {
                        null -> {
                            ListCard(Modifier.fillMaxWidth()) { Skeleton(Modifier.fillMaxWidth().padding(18.dp), 52.dp) }
                        }

                        is RecordPagingItem.Day -> {
                            RecordDayHeader(row.date, netByDate[row.date] ?: 0L, hideAmounts)
                        }

                        is RecordPagingItem.Entry -> {
                            val entry = row.row
                            SwipeRecordRow(
                                row = entry,
                                allocations = row.allocations,
                                accountColors = accountColors,
                                accountNames = accountNames,
                                hideAmounts = hideAmounts,
                                onOpen = { onOpenDetail(entry.id) },
                                onEdit = { onEdit(entry.id) },
                                onDelete = {
                                    scope.launch {
                                        val refused = runCatching { repository.deleteRecord(entry.id) }.exceptionOrNull()
                                        if (refused != null) {
                                            snackbar.showSnackbar(uiResources.getString(restoreErrorMessage(refused)))
                                            return@launch
                                        }
                                        val result =
                                            snackbar.showSnackbar(
                                                uiResources.getString(R.string.record_record_deleted),
                                                actionLabel = uiResources.getString(R.string.p13_undo),
                                            )
                                        if (result ==
                                            androidx.compose.material3.SnackbarResult.ActionPerformed
                                        ) {
                                            runCatching { repository.restoreRecord(entry.id) }.exceptionOrNull()?.let {
                                                snackbar.showSnackbar(uiResources.getString(restoreErrorMessage(it)))
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
                if (records.loadState.refresh is androidx.paging.LoadState.Loading && records.itemCount == 0) {
                    items(5) { ListCard(Modifier.fillMaxWidth()) { Skeleton(Modifier.fillMaxWidth().padding(18.dp), 52.dp) } }
                }
                if (records.loadState.refresh is androidx.paging.LoadState.Error) {
                    item {
                        EmptyState(
                            stringResource(R.string.records_couldn_t_load_records),
                            stringResource(R.string.records_check_your_data_and_try_again),
                            stringResource(R.string.records_retry),
                            records::retry,
                        )
                    }
                }
                if (records.loadState.append.endOfPaginationReached && records.itemCount > 0) {
                    item {
                        Text(
                            "🔒  END OF SETTLED ENTRIES",
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            color = Mizan.colors.dim,
                            style = MizanType.labelCaps,
                        )
                    }
                }
                if (
                    records.itemCount == 0 &&
                    records.loadState.refresh !is androidx.paging.LoadState.Loading &&
                    records.loadState.refresh !is androidx.paging.LoadState.Error
                ) {
                    item {
                        EmptyState(
                            stringResource(R.string.records_no_records_yet),
                            stringResource(R.string.records_records_for_this_period_will_appear),
                            stringResource(R.string.shortcut_add_expense),
                            onAddExpense,
                        )
                    }
                }
            }
        }
        UndoSnackbarHost(snackbar, Modifier.fillMaxWidth())
    }
    if (showFilters) {
        RecordFiltersSheet(
            query = query,
            count = resultCount,
            accounts = accounts,
            categories = categories + incomeCategories,
            labels = labels,
            onChange = { query = it },
            onAddLabel = onManageLabels,
            onDismiss = { showFilters = false },
            hideAmounts = hideAmounts,
        )
    }
}

private sealed interface RecordPagingItem {
    data class Day(
        val date: String,
    ) : RecordPagingItem

    data class Entry(
        val row: PagedRecordRow,
        val allocations: List<IncomeAllocation>,
    ) : RecordPagingItem
}

@Composable
private fun RecordDayHeader(
    date: String,
    netMinor: Long,
    hideAmounts: Boolean,
) {
    val parsed = remember(date) { runCatching { LocalDate.parse(date) }.getOrNull() }
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            parsed?.format(DateTimeFormatter.ofPattern("EEE, d MMM")) ?: date,
            style = MizanType.body.copy(fontWeight = FontWeight.SemiBold),
        )
        AmountText(
            netMinor,
            "EGP",
            if (netMinor <
                0
            ) {
                AmountStyle.EXPENSE
            } else {
                AmountStyle.INCOME
            },
            hideAmounts,
            textStyle = MizanType.bodySmall,
        )
    }
}

@Composable
private fun SwipeRecordRow(
    row: PagedRecordRow,
    allocations: List<IncomeAllocation>,
    accountColors: Map<String, String>,
    accountNames: Map<String, String>,
    hideAmounts: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var drag by remember(row.entryId) { mutableFloatStateOf(0f) }
    val tokens = Mizan.colors
    val actionRevealWidth = 212.dp
    val style =
        when {
            row.kind == "TRANSFER" -> AmountStyle.TRANSFER
            row.kind.startsWith("ASSET_") -> AmountStyle.INVESTMENT
            row.kind == "INVESTMENT" -> AmountStyle.INVESTMENT
            row.amountMinor < 0 -> AmountStyle.EXPENSE
            else -> AmountStyle.INCOME
        }
    val title =
        row.categoryName ?: row.payeeName ?: row.kind
            .replace('_', ' ')
            .lowercase()
            .replaceFirstChar(Char::uppercase)
    val subtitle =
        when {
            row.kind == "TRANSFER" -> {
                if (row.counterAmountMinor == null || row.counterCurrency == null) {
                    stringResource(R.string.records_transfer, row.accountName)
                } else {
                    val rate = impliedTransferRate(row)
                    "${row.accountName} → ${row.counterAccountName.orEmpty()} · 1 ${row.currency} = $rate ${row.counterCurrency}"
                }
            }

            row.kind == "INCOME" && allocations.size > 1 -> {
                val names = allocations.mapNotNull { accountNames[it.accountId] }.distinct().joinToString(" · ")
                stringResource(R.string.records_allocations, allocations.size, names)
            }

            else -> {
                if (row.status == "UNCLEARED") stringResource(R.string.records_account_uncleared, row.accountName) else row.accountName
            }
        }
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        Row(
            Modifier
                .align(Alignment.CenterEnd)
                .background(tokens.bg)
                .padding(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MizanButton(stringResource(R.string.p13_edit), onEdit, Modifier.width(96.dp), MizanButtonKind.Secondary)
            MizanButton(stringResource(R.string.record_delete), onDelete, Modifier.width(104.dp), MizanButtonKind.Secondary)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .offset { IntOffset(drag.roundToInt(), 0) }
                .clip(MizanShape.card)
                .background(tokens.card)
                .border(1.dp, tokens.line, MizanShape.card)
                .pointerInput(row.id) {
                    detectHorizontalDragGestures(
                        onDragStart = { drag = drag.coerceIn(-actionRevealWidth.toPx(), 0f) },
                        onHorizontalDrag = { _, delta -> drag = (drag + delta).coerceIn(-actionRevealWidth.toPx(), 0f) },
                        onDragEnd = {
                            drag = if (drag < -72.dp.toPx()) -actionRevealWidth.toPx() else 0f
                        },
                    )
                }.clickable(onClick = onOpen)
                .padding(horizontal = 12.dp)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val iconColor =
                when (style) {
                    AmountStyle.EXPENSE -> tokens.expense
                    AmountStyle.INCOME -> tokens.income
                    AmountStyle.TRANSFER -> tokens.transfer
                    AmountStyle.INVESTMENT -> tokens.investment
                    AmountStyle.NEUTRAL -> tokens.dim
                }
            val iconName =
                when (style) {
                    AmountStyle.EXPENSE -> "shopping_bag"
                    AmountStyle.INCOME -> "payments"
                    AmountStyle.TRANSFER -> "swap_horiz"
                    AmountStyle.INVESTMENT -> "diamond"
                    AmountStyle.NEUTRAL -> "receipt_long"
                }
            Box(Modifier.size(40.dp).background(iconColor.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
                MzIcon(iconName, row.kind, tint = iconColor, size = 22.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(title, maxLines = 1, style = MizanType.body.copy(fontWeight = FontWeight.SemiBold))
                Text(
                    subtitle +
                        if (row.status ==
                            "UNCLEARED"
                        ) {
                            " · •"
                        } else {
                            ""
                        },
                    maxLines = 1,
                    color = tokens.dim,
                    style = MizanType.bodySmall,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (row.kind == "INCOME" && allocations.size > 1) {
                    IncomeSplitBar(allocations, accountColors, Modifier.width(76.dp).padding(bottom = 4.dp))
                }
                AmountText(
                    row.amountMinor,
                    row.currency,
                    style,
                    hideAmounts,
                    textStyle = MizanType.amountMedium,
                    showCurrency = row.currency != "EGP",
                )
                if (row.kind.startsWith("ASSET_") || row.kind == "INVESTMENT") {
                    Text(
                        stringResource(R.string.records_invested_caps),
                        color = tokens.investment,
                        style = MizanType.labelCaps.copy(fontSize = 9.sp),
                    )
                }
            }
        }
    }
}

private data class IncomeAllocation(
    val accountId: String,
    val amountMinor: Long,
)

private fun PagedRecordRow.incomeAllocations(): List<IncomeAllocation> =
    allocationData.split(',').mapNotNull { allocation ->
        val separator = allocation.lastIndexOf(':')
        if (separator <= 0) {
            null
        } else {
            allocation.substring(separator + 1).toLongOrNull()?.let { amount ->
                IncomeAllocation(allocation.substring(0, separator), amount)
            }
        }
    }

@Composable
private fun IncomeSplitBar(
    rows: List<IncomeAllocation>,
    accountColors: Map<String, String>,
    modifier: Modifier = Modifier,
) {
    val nonZeroRows = rows.filter { it.amountMinor != 0L }
    val total = nonZeroRows.sumOf { kotlin.math.abs(it.amountMinor) }.coerceAtLeast(1L)
    Row(modifier.fillMaxWidth().heightIn(min = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        nonZeroRows.forEach { row ->
            val weight =
                BigDecimal
                    .valueOf(kotlin.math.abs(row.amountMinor))
                    .divide(BigDecimal.valueOf(total), 4, RoundingMode.HALF_UP)
                    .toFloat()
                    .coerceAtLeast(0.01f)
            val color =
                runCatching {
                    androidx.compose.ui.graphics.Color(
                        android.graphics.Color.parseColor(accountColors[row.accountId] ?: "#F2B84B"),
                    )
                }.getOrDefault(Mizan.colors.primary)
            androidx.compose.foundation.layout.Box(
                Modifier.weight(weight).height(4.dp).background(
                    color,
                    androidx.compose.foundation.shape
                        .RoundedCornerShape(2.dp),
                ),
            )
        }
    }
}

private fun impliedTransferRate(row: PagedRecordRow): String {
    val sourceMajor = BigDecimal.valueOf(kotlin.math.abs(row.amountMinor)).movePointLeft(currencyDecimals(row.currency))
    val receivedMajor =
        BigDecimal
            .valueOf(kotlin.math.abs(row.counterAmountMinor ?: return "—"))
            .movePointLeft(currencyDecimals(row.counterCurrency ?: return "—"))
    if (sourceMajor.signum() == 0) return "—"
    return receivedMajor.divide(sourceMajor, 6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
}

@Composable
private fun RecordFiltersSheet(
    query: RecordQuery,
    count: Int,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    labels: List<app.mizan.data.db.LabelEntity>,
    onChange: (RecordQuery) -> Unit,
    onAddLabel: () -> Unit,
    onDismiss: () -> Unit,
    hideAmounts: Boolean,
) {
    // Keyed on the currency only: a rejected bound leaves the query, and its text and error must stay.
    var minimumText by remember(query.currency) {
        mutableStateOf(
            query.amountMin
                ?.let {
                    formatMinorInput(
                        it,
                        query.currency ?: "EGP",
                    )
                }.orEmpty(),
        )
    }
    var maximumText by remember(query.currency) {
        mutableStateOf(
            query.amountMax
                ?.let {
                    formatMinorInput(
                        it,
                        query.currency ?: "EGP",
                    )
                }.orEmpty(),
        )
    }
    var startDateText by remember(query.dateStart) { mutableStateOf(query.dateStart?.toString().orEmpty()) }
    var endDateText by remember(query.dateEnd) { mutableStateOf(query.dateEnd?.toString().orEmpty()) }
    BottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 640.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.records_filter_records), style = MizanType.section)
            Text(stringResource(R.string.records_kind), style = MizanType.labelCaps)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("INCOME", "EXPENSE", "TRANSFER", "INVESTMENT", "DEBT").forEach { kind ->
                    val selected = query.kindGroup == kind || query.kind?.name == kind
                    FilterChip(kind.lowercase().replaceFirstChar(Char::uppercase), selected, {
                        if (selected) {
                            onChange(query.copy(kind = null, kindGroup = null))
                        } else {
                            onChange(query.copy(kind = null, kindGroup = kind))
                        }
                    })
                }
            }
            Text(stringResource(R.string.account_accounts), style = MizanType.labelCaps)
            val activeAccounts =
                query.accountIds
                    ?.split('|')
                    ?.filter(String::isNotBlank)
                    ?.toSet() ?: query.accountId?.let(::setOf).orEmpty()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    stringResource(R.string.records_all),
                    activeAccounts.isEmpty(),
                    { onChange(query.copy(accountId = null, accountIds = null)) },
                )
                accounts.forEach { account ->
                    val checked = account.id in activeAccounts
                    FilterChip(account.name, checked, {
                        val selected = if (checked) activeAccounts - account.id else activeAccounts + account.id
                        onChange(query.copy(accountId = null, accountIds = selected.sorted().takeIf { it.isNotEmpty() }?.joinToString("|")))
                    })
                }
            }
            Text(stringResource(R.string.p13_category), style = MizanType.labelCaps)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(stringResource(R.string.records_all), query.categoryId == null, { onChange(query.copy(categoryId = null)) })
                categories.forEach { category ->
                    FilterChip(category.name, query.categoryId == category.id, { onChange(query.copy(categoryId = category.id)) })
                }
            }
            Text(stringResource(R.string.entry_labels), style = MizanType.labelCaps)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(stringResource(R.string.records_all), query.labelId == null, { onChange(query.copy(labelId = null)) })
                labels.forEach { label -> FilterChip(label.name, query.labelId == label.id, { onChange(query.copy(labelId = label.id)) }) }
                FilterChip(stringResource(R.string.records_add_label), false, onAddLabel)
            }
            Text(stringResource(R.string.entry_status), style = MizanType.labelCaps)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("CLEARED", "UNCLEARED", "RECONCILED").forEach { status ->
                    FilterChip(status, query.status == status, {
                        onChange(
                            query.copy(
                                status =
                                    if (query.status ==
                                        status
                                    ) {
                                        null
                                    } else {
                                        status
                                    },
                            ),
                        )
                    })
                }
            }
            Text(stringResource(R.string.p13_currency), style = MizanType.labelCaps)
            ChipRow {
                listOf("EGP", "USD", "EUR", "KWD", "JPY").forEach { currency ->
                    FilterChip(currency, query.currency == currency, {
                        val selectedCurrency = if (query.currency == currency) null else currency
                        onChange(query.copy(currency = selectedCurrency, amountMin = null, amountMax = null))
                    })
                }
            }
            val amountCurrency = query.currency ?: "EGP"
            Text(stringResource(R.string.records_amount_range, amountCurrency), style = MizanType.labelCaps)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(
                    minimumText,
                    {
                        minimumText = it
                        onChange(query.copy(amountMin = amountFilterBound(it, amountCurrency).minorOrNull()))
                    },
                    stringResource(R.string.records_min),
                    Modifier.weight(1f),
                    errorText = amountFilterError(minimumText, amountCurrency),
                    masked = hideAmounts,
                )
                Field(
                    maximumText,
                    {
                        maximumText = it
                        onChange(query.copy(amountMax = amountFilterBound(it, amountCurrency).minorOrNull()))
                    },
                    stringResource(R.string.records_max),
                    Modifier.weight(1f),
                    errorText = amountFilterError(maximumText, amountCurrency),
                    masked = hideAmounts,
                )
            }
            Text(stringResource(R.string.records_date_range), style = MizanType.labelCaps)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(startDateText, {
                    startDateText = it
                    it.toLocalDateOrNull()?.let { date -> onChange(query.copy(dateStart = date)) }
                }, stringResource(R.string.records_from_yyyy_mm_dd), Modifier.weight(1f))
                Field(endDateText, {
                    endDateText = it
                    it.toLocalDateOrNull()?.let { date -> onChange(query.copy(dateEnd = date)) }
                }, stringResource(R.string.records_to_yyyy_mm_dd), Modifier.weight(1f))
            }
            ChipRow {
                listOf(7, 30, 90).forEach { days ->
                    FilterChip(stringResource(R.string.records_last_days, days), false, {
                        val end = LocalDate.now(ZoneId.of("Africa/Cairo"))
                        onChange(query.copy(dateStart = end.minusDays(days.toLong() - 1), dateEnd = end))
                    })
                }
                FilterChip(stringResource(R.string.records_any_date), false, { onChange(query.copy(dateStart = null, dateEnd = null)) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                MizanButton(stringResource(R.string.records_reset), {
                    minimumText = ""
                    maximumText = ""
                    onChange(RecordQuery())
                }, Modifier.weight(1f), MizanButtonKind.Secondary)
                MizanButton(stringResource(R.string.records_show_records, count), onDismiss, Modifier.weight(2f))
            }
        }
    }
}

private fun formatMinorInput(
    minor: Long,
    currency: String,
): String =
    BigDecimal
        .valueOf(minor)
        .movePointLeft(currencyDecimals(currency))
        .stripTrailingZeros()
        .toPlainString()

/** A filter bound as typed. Only a valid one is applied to the query. */
internal fun amountFilterBound(
    text: String,
    currency: String,
): EntryAmount = EntryCalculator.parseNumber(text, currencyDecimals(currency), AmountRange.ZERO_OR_MORE)

private fun EntryAmount.minorOrNull(): Long? = (this as? EntryAmount.Valid)?.minor

@Composable
private fun amountFilterError(
    text: String,
    currency: String,
): String? = amountInputError(amountFilterBound(text, currency), currency, currencyDecimals(currency), numberOnly = true)

private fun currencyDecimals(currency: String): Int =
    when (currency) {
        "KWD" -> 3
        "JPY" -> 0
        else -> 2
    }

private fun String.toLocalDateOrNull(): LocalDate? = runCatching { LocalDate.parse(this) }.getOrNull()

private fun periodBounds(period: PeriodState): Pair<LocalDate?, LocalDate?> {
    val today = LocalDate.now(ZoneId.of("Africa/Cairo"))
    return when (period.kind) {
        PeriodKind.DAY -> {
            val day = period.start ?: today
            day to day
        }

        PeriodKind.WEEK -> {
            val anchor = period.start ?: today
            val start = period.startOfWeek(anchor)
            start to start.plusDays(6)
        }

        PeriodKind.MONTH -> {
            today.withDayOfMonth(1) to today.withDayOfMonth(today.lengthOfMonth())
        }

        PeriodKind.YEAR -> {
            today.withDayOfYear(1) to today.withDayOfYear(today.lengthOfYear())
        }

        PeriodKind.CUSTOM -> {
            period.start to period.end
        }

        PeriodKind.ALL -> {
            null to null
        }
    }
}

@Composable
private fun periodLabel(period: PeriodState): String =
    when (period.kind) {
        PeriodKind.DAY -> {
            (period.start ?: LocalDate.now(ZoneId.of("Africa/Cairo"))).format(DateTimeFormatter.ofPattern("d MMM yyyy"))
        }

        PeriodKind.WEEK -> {
            val anchor = period.start ?: LocalDate.now(ZoneId.of("Africa/Cairo"))
            val start = period.startOfWeek(anchor)
            "${start.format(DateTimeFormatter.ofPattern("d MMM"))} – ${start.plusDays(6).format(DateTimeFormatter.ofPattern("d MMM yyyy"))}"
        }

        PeriodKind.MONTH -> {
            LocalDate.now(ZoneId.of("Africa/Cairo")).format(DateTimeFormatter.ofPattern("MMMM yyyy"))
        }

        PeriodKind.YEAR -> {
            LocalDate.now(ZoneId.of("Africa/Cairo")).year.toString()
        }

        PeriodKind.CUSTOM -> {
            val start = period.start
            val end = period.end
            when {
                start == null || end == null -> {
                    stringResource(R.string.records_custom_period)
                }

                start.year == end.year && start.dayOfYear == 1 && end.dayOfYear == end.lengthOfYear() -> {
                    start.year.toString()
                }

                start.dayOfMonth == 1 && end == start.withDayOfMonth(start.lengthOfMonth()) -> {
                    start.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
                }

                else -> {
                    "${start.format(DateTimeFormatter.ofPattern("d MMM"))} – ${end.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}"
                }
            }
        }

        PeriodKind.ALL -> {
            stringResource(R.string.records_all_time)
        }
    }
