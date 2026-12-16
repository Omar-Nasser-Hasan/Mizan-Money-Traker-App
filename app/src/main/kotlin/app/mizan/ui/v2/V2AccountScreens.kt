// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:function-naming", "ktlint:standard:max-line-length", "ktlint:standard:no-wildcard-imports")

package app.mizan.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mizan.R
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.repository.MizanRepository
import app.mizan.domain.ledger.reconciledByDefault
import app.mizan.domain.money.MoneyMath
import app.mizan.domain.plan.CreditCardBalance
import app.mizan.domain.plan.CreditMath
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanSpace
import app.mizan.ui.v2.theme.MizanType
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.absoluteValue

private val accountTypes = listOf("CASH", "BANK", "EWALLET", "SAVINGS", "INVESTMENT", "CREDIT_CARD", "OTHER")
private val accountPalette =
    listOf(
        "#3A924F",
        "#059093",
        "#0785DB",
        "#717BCB",
        "#9A6EC2",
        "#CE588B",
        "#C45AAC",
        "#DA535F",
        "#CA642F",
        "#AA7818",
        "#7A882F",
        "#188ABB",
    )

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun V2AccountDetailScreen(
    repository: MizanRepository,
    accountId: String,
    hideAmounts: Boolean,
    onNavigate: (V2Route) -> Unit,
    onBack: () -> Unit,
) {
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val buckets by remember(repository, accountId) { repository.observeBuckets(accountId) }.collectAsStateWithLifecycle(emptyList())
    val fx by remember(repository) { repository.observeLatestFxRates() }.collectAsStateWithLifecycle(emptyList())
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    val accountRecordsFlow = remember(accountId) { repository.observeRecentRecordsForAccount(accountId, 8) }
    val accountRecords by accountRecordsFlow.collectAsStateWithLifecycle(emptyList())
    val deltaFlow = remember(accountId) { repository.observeBucketDeltas(accountId) }
    val deltas by deltaFlow.collectAsStateWithLifecycle(emptyList())
    val dailyFlow =
        remember(accountId) {
            repository.observeDailyDeltas(accountId, LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).minusDays(29).toString())
        }
    val dailyDeltas by dailyFlow.collectAsStateWithLifecycle(emptyList())
    val account = accounts.firstOrNull { it.id == accountId }
    var fixOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val balances =
        buckets.map { bucket ->
            bucket to
                (bucket.openingMinor + (deltas.firstOrNull { it.currency == bucket.currency }?.amountMinor ?: 0L))
        }
    val totalEgp =
        balances.sumOf { (bucket, minor) ->
            val rate = fx.firstOrNull { it.currency == bucket.currency }?.egpPerUnit ?: if (bucket.currency == "EGP") "1" else null
            rate?.let { MoneyMath.baseMinor(minor, enabledCurrencyDecimals(currencies, bucket.currency), BigDecimal(it)) } ?: 0L
        }
    val card = account?.type == "CREDIT_CARD"
    val today = LocalDate.now(java.time.ZoneId.of("Africa/Cairo"))
    val rawTrendValues =
        remember(totalEgp, dailyDeltas, today) {
            val byDay = dailyDeltas.associate { it.date to it.baseMinor }
            val start = totalEgp - dailyDeltas.sumOf { it.baseMinor }
            (0L..29L).scan(start) { running, index -> running + (byDay[today.minusDays(29L - index).toString()] ?: 0L) }.drop(1)
        }
    val trendValues = remember(rawTrendValues, card) { if (card) rawTrendValues.map { -it } else rawTrendValues }
    val changePct =
        if (trendValues.firstOrNull()?.let { it != 0L } == true) {
            BigDecimal
                .valueOf(
                    trendValues.last() - trendValues.first(),
                ).multiply(
                    BigDecimal(100),
                ).divide(BigDecimal.valueOf(trendValues.first().absoluteValue), 0, java.math.RoundingMode.HALF_UP)
                .toPlainString()
        } else {
            "0"
        }
    val dueIn =
        account?.dueDay?.let { day ->
            val currentDue = today.withDayOfMonth(minOf(day, today.lengthOfMonth()))
            val nextDue =
                if (currentDue.isBefore(
                        today,
                    )
                ) {
                    today.plusMonths(1).withDayOfMonth(minOf(day, today.plusMonths(1).lengthOfMonth()))
                } else {
                    currentDue
                }
            ChronoUnit.DAYS.between(today, nextDue)
        }
    val currentUtil = account?.let { CreditMath.perCardUtilization(CreditCardBalance(it.creditLimitMinor ?: 0L, totalEgp)) }
    val dailyUtil =
        (0L..29L).map { offset ->
            val date = today.minusDays(29L - offset)
            val futureDelta =
                dailyDeltas
                    .filter {
                        runCatching {
                            LocalDate
                                .parse(
                                    it.date,
                                ).isAfter(date)
                        }.getOrDefault(false)
                    }.sumOf { it.baseMinor }
            account?.let { CreditMath.perCardUtilization(CreditCardBalance(it.creditLimitMinor ?: 0L, totalEgp - futureDelta)) }
        }
    val averageUtil = CreditMath.averageUtilization(dailyUtil) ?: currentUtil
    val peakUtil = CreditMath.maximumUtilization(dailyUtil) ?: currentUtil
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = MizanSpace.screen, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "hero") {
            ListCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(account?.name ?: stringResource(R.string.p13_account), style = MizanType.section)
                    Text(
                        if (card) stringResource(R.string.account_amount_owed) else stringResource(R.string.account_total_at_today_s_rates),
                        style = MizanType.bodySmall,
                        color = Mizan.colors.dim,
                    )
                    AmountText(
                        if (card) (-totalEgp).coerceAtLeast(0L) else totalEgp,
                        "EGP",
                        hideAmounts = hideAmounts,
                        textStyle = MizanType.amountHero,
                    )
                    if (card) {
                        val limit = account?.creditLimitMinor ?: 0L
                        val utilization = CreditMath.perCardUtilization(CreditCardBalance(limit, totalEgp)) ?: 0L
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.account_limit), style = MizanType.bodySmall)
                            AmountText(limit, "EGP", hideAmounts = hideAmounts, textStyle = MizanType.bodySmall)
                            Text(stringResource(R.string.account_available), style = MizanType.bodySmall)
                            AmountText(
                                (limit + totalEgp).coerceAtLeast(0L),
                                "EGP",
                                hideAmounts = hideAmounts,
                                textStyle = MizanType.bodySmall,
                            )
                        }
                        Text(
                            if (hideAmounts) {
                                stringResource(R.string.account_utilization_average_peak)
                            } else {
                                stringResource(
                                    R.string.account_utilization_average_peak_2,
                                    (averageUtil ?: utilization) / 100,
                                    (peakUtil ?: utilization) / 100,
                                )
                            },
                            style = MizanType.bodySmall,
                        )
                        Text(
                            if (dueIn != null) {
                                stringResource(
                                    R.string.account_statement_days_due_in,
                                    account?.statementDay ?: "—",
                                    account?.dueDay ?: "—",
                                    dueIn,
                                )
                            } else {
                                stringResource(R.string.account_statement_days, account?.statementDay ?: "—", account?.dueDay ?: "—")
                            },
                            style = MizanType.bodySmall,
                        )
                    }
                }
            }
        }
        item(key = "trend") {
            ListCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (card) {
                            stringResource(
                                R.string.account_owed_last_30_days,
                            )
                        } else {
                            stringResource(R.string.account_balance_last_30_days)
                        },
                        style = MizanType.section,
                    )
                    MzLineChart(
                        trendValues,
                        hideAmounts = hideAmounts,
                        chartHeight = 150.dp,
                        xAxisLabels = chartDateLabels((0L..29L).map { today.minusDays(29L - it) }),
                        pointLabels = chartPointDateLabels((0L..29L).map { today.minusDays(29L - it) }),
                    )
                    Text(
                        if (hideAmounts) {
                            stringResource(
                                R.string.account_30_day_change,
                            )
                        } else {
                            stringResource(R.string.account_30_day_change_2, changePct)
                        },
                        style = MizanType.bodySmall,
                        color = Mizan.colors.dim,
                    )
                }
            }
        }
        item(key = "bucket_heading") {
            Text(
                if (card) stringResource(R.string.account_card_buckets) else stringResource(R.string.account_currencies),
                style = MizanType.section,
            )
        }
        items(balances, key = { it.first.currency }) { (bucket, minor) ->
            val rate = fx.firstOrNull { it.currency == bucket.currency }
            ListRow(
                iconName = "currency_exchange",
                iconDescription = bucket.currency,
                title = bucket.currency,
                subtitle =
                    if (hideAmounts) {
                        HIDDEN_AMOUNT
                    } else {
                        "${formatAccountMinor(
                            minor,
                            enabledCurrencyDecimals(currencies, bucket.currency),
                        )} ${bucket.currency} · ${rate?.egpPerUnit?.let {
                            "≈ ${BigDecimal.valueOf(
                                minor,
                                enabledCurrencyDecimals(currencies, bucket.currency),
                            ).multiply(
                                BigDecimal(it),
                            ).setScale(2, java.math.RoundingMode.HALF_UP)} EGP"
                        } ?: "EGP value unavailable"}"
                    },
                trailing = {
                    Text(
                        rate?.date?.let { stringResource(R.string.account_updated, it) }
                            ?: if (bucket.currency ==
                                "EGP"
                            ) {
                                stringResource(R.string.account_base_rate)
                            } else {
                                stringResource(R.string.account_unavailable)
                            },
                        style = MizanType.bodySmall,
                        color = Mizan.colors.dim,
                    )
                },
            )
        }
        item(key = "actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MizanButton(
                    stringResource(R.string.account_fix_balance),
                    { fixOpen = true },
                    Modifier.weight(1f),
                    MizanButtonKind.Secondary,
                )
                MizanButton(stringResource(R.string.p13_edit), { onNavigate(V2Route.EditAccount(accountId)) }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MizanButton(
                    stringResource(R.string.account_see_all),
                    { onNavigate(V2Route.Records) },
                    Modifier.weight(1f),
                    MizanButtonKind.Secondary,
                )
                if (card) {
                    MizanButton(
                        stringResource(R.string.account_pay_card),
                        { onNavigate(V2Route.CardPayment(accountId)) },
                        Modifier.weight(1f),
                    )
                } else {
                    MizanButton(stringResource(R.string.ui_add_record), { onNavigate(V2Route.ExpenseEntry) }, Modifier.weight(1f))
                }
            }
        }
        item(key = "recent_heading") { Text(stringResource(R.string.account_recent_records), style = MizanType.section) }
        items(accountRecords, key = {
            it.id
        }) { row ->
            ListRow(
                iconName = "receipt_long",
                iconDescription = row.kind,
                title =
                    row.note.ifBlank {
                        row.kind
                            .replace('_', ' ')
                            .lowercase()
                            .replaceFirstChar(Char::uppercase)
                    },
                subtitle = "${row.bookedDate} · ${row.accountName}",
                modifier =
                    Modifier.clickable {
                        onNavigate(V2Route.RecordDetail(row.id))
                    },
                trailing = { AmountText(row.amountMinor, row.currency, hideAmounts = hideAmounts) },
            )
        }
    }
    if (fixOpen) {
        FixBalanceSheet(balances, currencies, hideAmounts, { currency, delta ->
            scope.launch {
                repository.postBalanceAdjustment(accountId, currency, delta)
                fixOpen =
                    false
            }
        }, { fixOpen = false })
    }
}

@Composable
fun V2WealthAccountsScreen(
    repository: MizanRepository,
    hideAmounts: Boolean,
    onOpenAccount: (String) -> Unit,
) {
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val rows by remember(repository) { repository.observeAllAccountBalances() }.collectAsStateWithLifecycle(emptyList())
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(MizanSpace.screen, 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text(stringResource(R.string.ui_wealth), style = MizanType.section) }
        item { Text(stringResource(R.string.account_accounts), style = MizanType.bodySmall, color = Mizan.colors.dim) }
        items(accounts, key = { it.id }) { account ->
            val accountRows = rows.filter { it.accountId == account.id }
            val current = accountRows.sumOf { it.currentEgpMinor ?: 0L }
            ListCard(Modifier.fillMaxWidth().clickable { onOpenAccount(account.id) }) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(account.name, style = MizanType.section)
                        AmountText(current, "EGP", hideAmounts = hideAmounts)
                    }
                    accountRows.forEach { row ->
                        val amount = row.balanceMinor
                        val value = row.currentEgpMinor
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(row.currency, style = MizanType.bodySmall)
                            AmountText(amount, row.currency, hideAmounts = hideAmounts, textStyle = MizanType.bodySmall)
                            if (value == null) {
                                Text(
                                    stringResource(R.string.no_rate),
                                    style = MizanType.bodySmall,
                                    color = Mizan.colors.warning,
                                )
                            } else {
                                AmountText(value, "EGP", hideAmounts = hideAmounts, textStyle = MizanType.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun FixBalanceSheet(
    balances: List<Pair<app.mizan.data.db.AccountBucketEntity, Long>>,
    currencies: List<CurrencyEntity>,
    hideAmounts: Boolean,
    onSave: (String, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var currency by remember {
        mutableStateOf(
            balances
                .firstOrNull()
                ?.first
                ?.currency
                .orEmpty(),
        )
    }
    var actual by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.account_fix_balance), style = MizanType.section)
            balances.forEach { (bucket, balance) ->
                FilterChip(
                    "${bucket.currency} · ${if (hideAmounts) {
                        HIDDEN_AMOUNT
                    } else {
                        formatAccountMinor(
                            balance,
                            enabledCurrencyDecimals(currencies, bucket.currency),
                        )
                    }}",
                    currency == bucket.currency,
                    { currency = bucket.currency },
                )
            }
            OutlinedTextField(actual, {
                actual = it
            }, label = { Text(stringResource(R.string.account_actual_balance, currency)) }, modifier = Modifier.fillMaxWidth())
            val current = balances.firstOrNull { it.first.currency == currency }?.second ?: 0L
            val decimals = enabledCurrencyDecimals(currencies, currency)
            val delta =
                actual
                    .toBigDecimalOrNull()
                    ?.movePointRight(decimals)
                    ?.setScale(0, java.math.RoundingMode.HALF_UP)
                    ?.longValueExact()
                    ?.minus(current)
            MizanButton(
                stringResource(R.string.account_save_adjustment),
                { delta?.let { onSave(currency, it) } },
                Modifier.fillMaxWidth(),
                enabled =
                    delta != null && delta != 0L,
            )
        }
    }
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun V2AccountForm(
    repository: MizanRepository,
    accountId: String?,
    onSaved: (String) -> Unit,
    onBack: () -> Unit,
) {
    val uiResources = LocalContext.current.resources
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    val existing = accounts.firstOrNull { it.id == accountId }
    val existingBuckets by remember(repository, accountId.orEmpty()) {
        repository.observeBuckets(accountId.orEmpty())
    }.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var type by remember(existing) { mutableStateOf(existing?.type ?: "CASH") }
    var color by remember(existing) { mutableStateOf(existing?.color ?: accountPalette.first()) }
    var icon by remember(existing) { mutableStateOf(existing?.icon ?: "account_balance_wallet") }
    var include by remember(existing) { mutableStateOf(existing?.includeInTotals ?: true) }
    // Null until the user chooses, so a new account follows its type's default.
    var reconciliationChoice by remember(existing) { mutableStateOf(existing?.includeInSourceReconciliation) }
    var openingDate by remember(existing) {
        mutableStateOf(existing?.openingDate ?: LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).toString())
    }
    var creditLimit by remember(existing) {
        mutableStateOf(
            existing?.creditLimitMinor?.let {
                formatAccountMinor(it, enabledCurrencyDecimals(currencies, existing.defaultCurrency))
            } ?: "",
        )
    }
    var statement by remember(existing) { mutableStateOf(existing?.statementDay?.toString() ?: "") }
    var due by remember(existing) { mutableStateOf(existing?.dueDay?.toString() ?: "") }
    var bucketAmounts by remember(existingBuckets) {
        mutableStateOf(
            if (existingBuckets.isEmpty()) {
                mapOf("EGP" to "0")
            } else {
                existingBuckets.associate {
                    it.currency to formatAccountMinor(it.openingMinor, enabledCurrencyDecimals(currencies, it.currency))
                }
            },
        )
    }
    var showCurrencySheet by remember { mutableStateOf(false) }
    val enabled = currencies.filter { it.enabled }
    val firstCurrency = bucketAmounts.keys.firstOrNull() ?: "EGP"
    val creditDecimals = enabledCurrencyDecimals(currencies, firstCurrency)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(MizanSpace.screen),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        if (existing ==
                            null
                        ) {
                            stringResource(R.string.account_new_account)
                        } else {
                            stringResource(R.string.account_edit_account)
                        },
                        style = MizanType.section,
                    )
                }
                item {
                    OutlinedTextField(
                        name,
                        { name = it },
                        label = { Text(stringResource(R.string.p13_name)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item { Text(stringResource(R.string.account_type), style = MizanType.bodySmall) }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        accountTypes.chunked(3).forEach { row ->
                            ChipRow {
                                row.forEach { value ->
                                    FilterChip(
                                        value.replace('_', ' '),
                                        type == value,
                                        { type = value },
                                    )
                                }
                            }
                        }
                    }
                }
                item { Text(stringResource(R.string.account_color), style = MizanType.bodySmall) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        accountPalette.take(6).forEach { swatch ->
                            Box(
                                Modifier
                                    .size(32.dp)
                                    .background(Color(android.graphics.Color.parseColor(swatch)), CircleShape)
                                    .then(
                                        if (color ==
                                            swatch
                                        ) {
                                            Modifier.border(2.dp, Mizan.colors.primary, CircleShape)
                                        } else {
                                            Modifier
                                        },
                                    ).clickable { color = swatch },
                            )
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        accountPalette.drop(6).forEach { swatch ->
                            Box(
                                Modifier
                                    .size(32.dp)
                                    .background(Color(android.graphics.Color.parseColor(swatch)), CircleShape)
                                    .then(
                                        if (color ==
                                            swatch
                                        ) {
                                            Modifier.border(2.dp, Mizan.colors.primary, CircleShape)
                                        } else {
                                            Modifier
                                        },
                                    ).clickable { color = swatch },
                            )
                        }
                    }
                }
                item { Text(stringResource(R.string.account_icon_emblem), style = MizanType.bodySmall) }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "account_balance_wallet",
                            "account_balance",
                            "savings",
                            "credit_card",
                            "payments",
                            "currency_exchange",
                        ).chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { emblem ->
                                    Surface(
                                        modifier = Modifier.size(48.dp).clickable { icon = emblem },
                                        shape = CircleShape,
                                        color =
                                            if (icon ==
                                                emblem
                                            ) {
                                                Mizan.colors.primary
                                            } else {
                                                Mizan.colors.raised
                                            },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            MzIcon(
                                                emblem,
                                                stringResource(R.string.account_select_icon, emblem.replace('_', ' ')),
                                                tint =
                                                    if (icon ==
                                                        emblem
                                                    ) {
                                                        Mizan.colors.onPrimary
                                                    } else {
                                                        Mizan.colors.dim
                                                    },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                items(bucketAmounts.toList(), key = { it.first }) { (code, amount) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(code, Modifier.width(50.dp))
                        OutlinedTextField(amount, { value ->
                            bucketAmounts =
                                bucketAmounts + (code to value)
                        }, label = { Text(stringResource(R.string.account_opening_balance)) }, modifier = Modifier.weight(1f))
                    }
                }
                item {
                    MizanButton(
                        stringResource(R.string.account_add_currency),
                        { showCurrencySheet = true },
                        Modifier.fillMaxWidth(),
                        MizanButtonKind.Secondary,
                    )
                }
                item {
                    OutlinedTextField(
                        openingDate,
                        { openingDate = it },
                        label = { Text(stringResource(R.string.account_opening_date_yyyy_mm_dd)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item { Toggle(include, { include = it }, stringResource(R.string.account_include_in_totals), Modifier.fillMaxWidth()) }
                item {
                    Toggle(
                        reconciliationChoice
                            ?: (include && reconciledByDefault(type)),
                        { reconciliationChoice = it },
                        stringResource(app.mizan.R.string.account_source_reconciliation_toggle),
                        Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Text(
                        stringResource(app.mizan.R.string.account_source_reconciliation_help),
                        style = MizanType.labelCaps,
                        color = Mizan.colors.dim,
                    )
                }
                if (type == "CREDIT_CARD") {
                    item {
                        OutlinedTextField(
                            creditLimit,
                            { creditLimit = it },
                            label = { Text(stringResource(R.string.account_credit_limit_egp)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item {
                        OutlinedTextField(
                            statement,
                            { statement = it },
                            label = { Text(stringResource(R.string.account_statement_day)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item {
                        OutlinedTextField(due, {
                            due = it
                        }, label = { Text(stringResource(R.string.account_payment_due_day)) }, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (existing !=
                    null
                ) {
                    item {
                        TextButton(onClick = {
                            scope.launch {
                                repository.archiveAccount(existing.id, true)
                                if (snackbar.showSnackbar(
                                        uiResources.getString(R.string.account_account_archived),
                                        uiResources.getString(R.string.p13_undo),
                                    ) ==
                                    SnackbarResult.ActionPerformed
                                ) {
                                    repository.archiveAccount(existing.id, false)
                                } else {
                                    onBack()
                                }
                            }
                        }) { Text(stringResource(R.string.account_archive_account)) }
                    }
                }
            }
            FormActionBar {
                MizanButton(
                    stringResource(R.string.account_save_account),
                    {
                        scope.launch {
                            val bucketMap =
                                bucketAmounts.mapValues { (code, value) ->
                                    requireNotNull(accountMinorFromInput(value, enabledCurrencyDecimals(currencies, code)))
                                }
                            val savedId =
                                repository.saveAccount(
                                    id =
                                        accountId ?: java.util.UUID
                                            .randomUUID()
                                            .toString(),
                                    name = name.trim(),
                                    type = type,
                                    color = color,
                                    icon = icon,
                                    currency = firstCurrency,
                                    openingMinor =
                                        bucketMap[firstCurrency] ?: 0L,
                                    includeInTotals = include,
                                    includeInSourceReconciliation = reconciliationChoice,
                                    creditLimitMinor =
                                        if (type == "CREDIT_CARD") {
                                            accountMinorFromInput(creditLimit, creditDecimals)
                                        } else {
                                            null
                                        },
                                    statementDay = if (type == "CREDIT_CARD") statement.toIntOrNull() else null,
                                    dueDay = if (type == "CREDIT_CARD") due.toIntOrNull() else null,
                                    openingDate = openingDate,
                                    buckets = bucketMap,
                                )
                            onSaved(savedId)
                        }
                    },
                    Modifier.fillMaxWidth(),
                    enabled =
                        name.isNotBlank() && bucketAmounts.isNotEmpty() && runCatching { LocalDate.parse(openingDate) }.isSuccess &&
                            bucketAmounts.all { (code, value) ->
                                accountMinorFromInput(value, enabledCurrencyDecimals(currencies, code)) !=
                                    null
                            } &&
                            (
                                type != "CREDIT_CARD" ||
                                    (
                                        (
                                            accountMinorFromInput(
                                                creditLimit,
                                                creditDecimals,
                                            ) ?: 0L
                                        ) > 0L && statement.toIntOrNull() in 1..31 &&
                                            due.toIntOrNull() in 1..31
                                    )
                            ),
                )
            }
        }
        UndoSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    if (showCurrencySheet) {
        ModalBottomSheet(onDismissRequest = { showCurrencySheet = false }) {
            LazyColumn(contentPadding = PaddingValues(20.dp)) {
                item { Text(stringResource(R.string.account_add_currency), style = MizanType.section) }
                items(enabled.filter { it.code !in bucketAmounts }, key = CurrencyEntity::code) { currency ->
                    ListRow(
                        "currency_exchange",
                        currency.code,
                        currency.code,
                        currency.name,
                        Modifier.clickable {
                            bucketAmounts =
                                bucketAmounts + (currency.code to "0")
                            ; showCurrencySheet = false
                        },
                    )
                }
            }
        }
    }
}

private fun enabledCurrencyDecimals(
    currencies: List<CurrencyEntity>,
    code: String,
): Int = currencies.firstOrNull { it.code == code }?.decimals ?: 2

private fun formatAccountMinor(
    minor: Long,
    decimals: Int,
): String = BigDecimal.valueOf(minor, decimals).toPlainString()

private fun accountMinorFromInput(
    value: String,
    decimals: Int,
): Long? =
    value
        .toBigDecimalOrNull()
        ?.let { amount ->
            runCatching {
                amount.movePointRight(decimals).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
            }.getOrNull()
        }
