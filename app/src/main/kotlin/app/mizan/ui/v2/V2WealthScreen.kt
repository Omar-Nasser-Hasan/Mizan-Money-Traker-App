// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mizan.R
import app.mizan.data.db.AccountBalanceRow
import app.mizan.data.db.AccountEntity
import app.mizan.data.db.AssetEntity
import app.mizan.data.db.AssetTransactionEntity
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.db.DebtEntity
import app.mizan.data.db.DebtRepaymentRow
import app.mizan.data.db.FxRateEntity
import app.mizan.data.db.PriceSnapshotEntity
import app.mizan.data.db.StatsEntryRow
import app.mizan.data.db.WealthEntryRow
import app.mizan.domain.assets.AssetType
import app.mizan.domain.money.MoneyMath
import app.mizan.ui.v2.theme.AccountPalette
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanSpace
import app.mizan.ui.v2.theme.MizanType
import java.math.BigDecimal
import java.time.Instant
import java.time.format.TextStyle
import java.util.Locale

@Composable
@Suppress("ktlint:standard:function-naming")
fun V2WealthScreen(
    viewModel: V2WealthViewModel,
    hideAmounts: Boolean,
    onOpenAccount: (String) -> Unit,
    onOpenHolding: (String) -> Unit,
    onUpdatePrices: () -> Unit,
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val failed by viewModel.failed.collectAsStateWithLifecycle()
    val ui =
        uiState ?: run {
            if (failed) {
                Text(
                    stringResource(R.string.wealth_load_failed),
                    modifier = Modifier.padding(MizanSpace.screen),
                    style = MizanType.body,
                    color = Mizan.colors.warning,
                )
            } else {
                Skeleton(Modifier.fillMaxWidth().height(220.dp))
            }
            return
        }
    val snapshot = ui.snapshot
    val accounts = ui.accounts
    val valuesByAccount = ui.valuesByAccount
    val netWorthTrend = ui.netWorthTrend
    val inflationSnapshot = ui.inflationSnapshot
    val inflationHistory = ui.inflationHistory
    val chips =
        listOf(
            "All" to R.string.wealth_all,
            "Gold" to R.string.wealth_gold,
            "Stocks" to R.string.wealth_stocks,
            "Funds" to R.string.wealth_funds,
            "Other" to R.string.wealth_other,
        )
    val selected =
        androidx.compose.runtime.saveable
            .rememberSaveable { androidx.compose.runtime.mutableStateOf("All") }
    val visible = snapshot.positions.filter { selected.value == "All" || it.asset.type == selected.value.uppercase().removeSuffix("S") }
    var expandedCurrency by remember { mutableStateOf<String?>(null) }
    val tokens = Mizan.colors
    val slices =
        buildList {
            if (snapshot.egpCashMinor >
                0
            ) {
                add(MzDonutSlice(stringResource(R.string.wealth_egp_cash), snapshot.egpCashMinor, Color(0xFF267EB8)))
            }
            if (snapshot.otherCurrenciesEgpMinor >
                0
            ) {
                add(MzDonutSlice(stringResource(R.string.wealth_other_currencies), snapshot.otherCurrenciesEgpMinor, tokens.transfer))
            }
            listOf(
                AssetType.GOLD to stringResource(R.string.wealth_gold),
                AssetType.STOCK to stringResource(R.string.wealth_stocks),
                AssetType.FUND to stringResource(R.string.wealth_funds),
                AssetType.OTHER to stringResource(R.string.wealth_other),
            ).forEach { (type, label) ->
                val amount = snapshot.summary.typeValuesEgpMinor[type] ?: 0L
                if (amount > 0) add(MzDonutSlice(label, amount, if (type == AssetType.GOLD) tokens.primary else tokens.investment))
            }
        }
    val basisPoints = snapshot.summary.monthChange?.percentBasisPoints
    LazyColumn(
        modifier = Modifier.fillMaxSize().then(if (snapshot.positions.isNotEmpty()) Modifier.testTag("wealth-ready") else Modifier),
        contentPadding = PaddingValues(horizontal = MizanSpace.screen, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ListCard(Modifier.fillMaxWidth()) {
                Column {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.wealth_net_worth_caps),
                                style = MizanType.labelCaps,
                                color = Mizan.colors.dim,
                            )
                            if (basisPoints != null) {
                                Text(
                                    stringResource(
                                        R.string.wealth_rate_change_mom,
                                        if (basisPoints >= 0) "+" else "−",
                                        BigDecimal
                                            .valueOf(
                                                kotlin.math.abs(basisPoints),
                                            ).movePointLeft(2)
                                            .stripTrailingZeros()
                                            .toPlainString(),
                                    ),
                                    style = MizanType.bodySmall,
                                    color =
                                        if (basisPoints >=
                                            0
                                        ) {
                                            tokens.income
                                        } else {
                                            tokens.expense
                                        },
                                )
                            }
                        }
                        AmountText(snapshot.summary.netWorthEgpMinor, "EGP", hideAmounts = hideAmounts, textStyle = MizanType.amountHero)
                        if (snapshot.summary.receivablesEgpMinor > 0) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.p15_receivables), style = MizanType.bodySmall)
                                AmountText(
                                    snapshot.summary.receivablesEgpMinor,
                                    "EGP",
                                    hideAmounts = hideAmounts,
                                    textStyle = MizanType.amountSmall,
                                )
                            }
                        }
                        if (snapshot.summary.payablesEgpMinor > 0) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.p15_payables), style = MizanType.bodySmall)
                                AmountText(
                                    snapshot.summary.payablesEgpMinor,
                                    "EGP",
                                    hideAmounts = hideAmounts,
                                    textStyle = MizanType.amountSmall,
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = tokens.line)
                    Row(Modifier.fillMaxWidth()) {
                        WealthSplit(
                            stringResource(R.string.wealth_cash_fx),
                            snapshot.summary.cashEgpMinor,
                            Color(0xFF267EB8),
                            hideAmounts,
                            Modifier.weight(1f),
                        )
                        HorizontalDivider(Modifier.width(1.dp).height(58.dp), color = tokens.line)
                        WealthSplit(
                            stringResource(R.string.wealth_holdings),
                            snapshot.summary.holdingsEgpMinor,
                            tokens.primary,
                            hideAmounts,
                            Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        if (snapshot.noRateCurrencies.isNotEmpty()) {
            item {
                Text(
                    stringResource(R.string.no_rate_excluded_note, snapshot.noRateCurrencies.joinToString(", ")),
                    style = MizanType.bodySmall,
                    color = tokens.warning,
                )
            }
        }
        if (snapshot.inconsistentAssets.isNotEmpty()) {
            item {
                Text(
                    stringResource(R.string.wealth_history_inconsistent_note, snapshot.inconsistentAssets.joinToString(", ")),
                    style = MizanType.bodySmall,
                    color = tokens.warning,
                )
            }
        }
        item {
            if (snapshot.otherCurrencies.isNotEmpty()) {
                ListCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.wealth_other_currencies), style = MizanType.section)
                        Text(
                            stringResource(R.string.wealth_balances_are_valued_at_the_latest),
                            style = MizanType.bodySmall,
                            color = tokens.dim,
                        )
                        snapshot.otherCurrencies.forEach { position ->
                            val key = "${position.accountId}:${position.currency}"
                            Column(
                                Modifier.fillMaxWidth().clickable { expandedCurrency = if (expandedCurrency == key) null else key },
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            "${position.currency} · ${position.accountName}",
                                            style = MizanType.body.copy(fontWeight = FontWeight.SemiBold),
                                        )
                                        Text(position.currencyName, style = MizanType.bodySmall, color = tokens.dim)

                                        Text(
                                            rateAgeLine(position),
                                            style = MizanType.bodySmall,
                                            color = if (position.stale) tokens.warning else tokens.dim,
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        AmountText(
                                            position.amountMinor,
                                            position.currency,
                                            hideAmounts = hideAmounts,
                                            textStyle = MizanType.amountSmall,
                                        )
                                        AmountText(
                                            position.currentValueEgpMinor,
                                            "EGP",
                                            hideAmounts = hideAmounts,
                                            textStyle = MizanType.bodySmall,
                                        )
                                    }
                                }
                                if (expandedCurrency == key) {
                                    Text(
                                        stringResource(R.string.wealth_egp_rate, position.currentRate.rateText()),
                                        style = MizanType.bodySmall,
                                    )
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        CurrencyRateMetric(stringResource(R.string.wealth_average), position.averageRate)
                                        CurrencyRateMetric(stringResource(R.string.wealth_high), position.highRate)
                                        CurrencyRateMetric(stringResource(R.string.wealth_low), position.lowRate)
                                    }
                                    position.changePercent?.let { change ->
                                        Text(
                                            stringResource(R.string.wealth_rate_change_since_first_saved_rate, change.rateText()),
                                            style = MizanType.bodySmall,
                                            color = if (change.signum() >= 0) tokens.income else tokens.expense,
                                        )
                                    }
                                    if (position.history.size > 1) {
                                        MzLineChart(
                                            position.history.map {
                                                it.second
                                                    .movePointRight(6)
                                                    .setScale(0, java.math.RoundingMode.HALF_UP)
                                                    .longValueExact()
                                            },
                                            hideAmounts = hideAmounts,
                                            chartHeight = 120.dp,
                                            xAxisLabels = chartDateLabels(position.history.map { it.first }),
                                            pointLabels = chartPointDateLabels(position.history.map { it.first }),
                                            formatValue = { it.toBigDecimal().movePointLeft(6).rateText() },
                                        )
                                    } else {
                                        Text(
                                            stringResource(R.string.wealth_more_saved_rates_are_needed_to),
                                            style = MizanType.bodySmall,
                                            color = tokens.dim,
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = tokens.line)
                        }
                    }
                }
            }
        }
        item {
            ListCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.wealth_net_worth_trend_30_days), style = MizanType.section)
                    AmountText(
                        snapshot.summary.netWorthEgpMinor,
                        "EGP",
                        hideAmounts = hideAmounts,
                        textStyle = MizanType.amountSmall,
                    )
                    if (netWorthTrend == null) {
                        Skeleton(Modifier.fillMaxWidth().height(160.dp))
                    } else {
                        MzAreaChart(
                            netWorthTrend!!.second,
                            hideAmounts = hideAmounts,
                            chartHeight = 160.dp,
                            xAxisLabels = chartDateLabels(netWorthTrend!!.first),
                            pointLabels = chartPointDateLabels(netWorthTrend!!.first),
                        )
                    }
                    val holdingsPerformance = ui.holdingsPerformance
                    val holdingReturnPercent = holdingsPerformance.percent
                    HorizontalDivider(color = tokens.line)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.wealth_all_holdings_cost_basis),
                            style = MizanType.bodySmall,
                            color = tokens.dim,
                        )
                        AmountText(
                            holdingsPerformance.costEgpMinor,
                            "EGP",
                            hideAmounts = hideAmounts,
                            textStyle = MizanType.bodySmall,
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.wealth_all_holdings_current_value),
                            style = MizanType.bodySmall,
                            color = tokens.dim,
                        )
                        AmountText(
                            holdingsPerformance.valueEgpMinor,
                            "EGP",
                            hideAmounts = hideAmounts,
                            textStyle = MizanType.bodySmall,
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                stringResource(R.string.wealth_net_worth_change),
                                style = MizanType.bodySmall,
                                color = tokens.dim,
                            )
                            Text(
                                stringResource(R.string.wealth_net_worth_change_note),
                                style = MizanType.labelCaps,
                                color = tokens.dim,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                holdingReturnPercent?.let {
                                    (if (it >= BigDecimal.ZERO) "+" else "−") +
                                        it.abs().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() + "%"
                                } ?: stringResource(R.string.wealth_net_worth_change_unavailable),
                                style = MizanType.amountSmall.copy(fontFeatureSettings = "tnum"),
                                color =
                                    when {
                                        holdingReturnPercent == null -> tokens.dim
                                        holdingReturnPercent >= BigDecimal.ZERO -> tokens.income
                                        else -> tokens.expense
                                    },
                                maxLines = 1,
                                softWrap = false,
                            )
                            AmountText(
                                holdingsPerformance.gainLossEgpMinor,
                                "EGP",
                                hideAmounts = hideAmounts,
                                textStyle = MizanType.bodySmall,
                                color = if (holdingsPerformance.gainLossEgpMinor >= 0L) tokens.income else tokens.expense,
                            )
                        }
                    }
                }
            }
        }
        item {
            ListCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.wealth_asset_allocation), style = MizanType.section)
                        Text(stringResource(R.string.wealth_live_split_caps), style = MizanType.labelCaps, color = tokens.dim)
                    }
                    if (slices.isEmpty()) {
                        Text(
                            stringResource(R.string.wealth_add_a_holding_or_fund_an),
                            style = MizanType.bodySmall,
                            color = tokens.dim,
                        )
                    } else {
                        MzDonut(slices, centerText = "${snapshot.summary.investedBasisPoints / 100}%\nINVESTED", hideAmounts = hideAmounts)
                    }
                }
            }
        }
        item {
            ChipRow {
                chips.forEach { (key, label) -> FilterChip(stringResource(label), selected.value == key, { selected.value = key }) }
            }
        }
        if (visible.isEmpty()) {
            item {
                EmptyState(
                    stringResource(R.string.wealth_no_holdings_yet),
                    stringResource(R.string.wealth_buy_or_add_a_holding_to),
                    stringResource(R.string.holding_add_holding),
                    onUpdatePrices,
                )
            }
        } else {
            items(visible, key = { it.asset.id }) { position ->
                HoldingOverviewRow(position, hideAmounts) { onOpenHolding(position.asset.id) }
            }
        }
        item { MizanButton(stringResource(R.string.p13_update_prices), onUpdatePrices, Modifier.fillMaxWidth(), MizanButtonKind.Secondary) }
        item {
            ListCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.wealth_accounts_by_type), style = MizanType.section)
                        Text(
                            stringResource(
                                R.string.wealth_accounts,
                                accounts.count {
                                    it.includeInTotals
                                },
                            ),
                            style = MizanType.bodySmall,
                            color = tokens.dim,
                        )
                    }
                    snapshot.accountTypeTotals.forEach { (type, total) ->
                        val names = accounts.filter { it.includeInTotals && it.type == type }.joinToString(" · ") { it.name }
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    type.lowercase().replaceFirstChar { it.uppercase() },
                                    style = MizanType.body.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(names, style = MizanType.bodySmall, color = tokens.dim, maxLines = 1)
                            }
                            Spacer(Modifier.width(12.dp))
                            AmountText(total, "EGP", hideAmounts = hideAmounts, textStyle = MizanType.bodySmall)
                        }
                    }
                    HorizontalDivider(color = tokens.line)
                    accounts.filter { it.includeInTotals }.forEach { account ->
                        WealthAccountRow(account, valuesByAccount[account.id] ?: 0L, hideAmounts) { onOpenAccount(account.id) }
                    }
                }
            }
        }
        item {
            ListCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val cpiLabel =
                        inflationHistory?.throughMonth?.let { month ->
                            stringResource(
                                R.string.wealth_inflation_cpi,
                                month.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                                month.year,
                            )
                        } ?: stringResource(R.string.wealth_inflation_monthly_cpi)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.wealth_inflation_title), style = MizanType.section)
                        Text(cpiLabel, style = MizanType.labelCaps, color = tokens.dim)
                    }
                    val realReturn = inflationSnapshot?.realInvestmentReturn
                    if (realReturn == null) {
                        val unvaluedInvestment = inflationSnapshot?.unvaluedInvestmentEntriesMinor ?: 0L
                        if (unvaluedInvestment > 0L) {
                            Text(
                                stringResource(R.string.wealth_inflation_unlinked_investments),
                                style = MizanType.bodySmall,
                                color = tokens.warning,
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    stringResource(R.string.wealth_inflation_unlinked_amount),
                                    style = MizanType.bodySmall,
                                    color = tokens.dim,
                                )
                                AmountText(unvaluedInvestment, "EGP", hideAmounts = hideAmounts, textStyle = MizanType.bodySmall)
                            }
                        } else {
                            Text(
                                if (inflationSnapshot == null) {
                                    stringResource(R.string.wealth_inflation_calculating)
                                } else if (inflationHistory == null) {
                                    stringResource(R.string.wealth_inflation_waiting)
                                } else {
                                    stringResource(R.string.wealth_inflation_unavailable)
                                },
                                style = MizanType.bodySmall,
                                color = tokens.dim,
                            )
                        }
                    } else {
                        val returnPct = realReturn.cumulativeRealReturnPct
                        val returnPctText =
                            (if (returnPct >= BigDecimal.ZERO) "+" else "−") +
                                returnPct.abs().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() + "%"
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    stringResource(R.string.wealth_inflation_gain_loss),
                                    style = MizanType.labelCaps,
                                    color = tokens.dim,
                                )
                                AmountText(
                                    kotlin.math.abs(realReturn.realGainMinor),
                                    "EGP",
                                    style = if (realReturn.realGainMinor >= 0) AmountStyle.INCOME else AmountStyle.EXPENSE,
                                    hideAmounts = hideAmounts,
                                    textStyle = MizanType.amountSmall,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    stringResource(R.string.wealth_inflation_cumulative),
                                    style = MizanType.labelCaps,
                                    color = tokens.dim,
                                )
                                Text(
                                    returnPctText,
                                    style = MizanType.amountSmall,
                                    color =
                                        if (realReturn.realGainMinor >= 0) {
                                            tokens.income
                                        } else {
                                            tokens.expense
                                        },
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                stringResource(R.string.wealth_inflation_contributions),
                                style = MizanType.bodySmall,
                                color = tokens.dim,
                            )
                            AmountText(
                                realReturn.inflationAdjustedContributionsMinor,
                                "EGP",
                                hideAmounts = hideAmounts,
                                textStyle = MizanType.bodySmall,
                            )
                        }
                        if (realReturn.inflationAdjustedDistributionsMinor > 0) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    stringResource(R.string.wealth_inflation_withdrawals),
                                    style = MizanType.bodySmall,
                                    color = tokens.dim,
                                )
                                AmountText(
                                    realReturn.inflationAdjustedDistributionsMinor,
                                    "EGP",
                                    hideAmounts = hideAmounts,
                                    textStyle = MizanType.bodySmall,
                                )
                            }
                        }
                        realReturn.annualizedRealXirr?.let { annualized ->
                            val annualizedPct = annualized.movePointRight(2)
                            val annualizedText =
                                (if (annualizedPct >= BigDecimal.ZERO) "+" else "−") +
                                    annualizedPct.abs().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() + "%"
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    stringResource(R.string.wealth_inflation_annualized),
                                    style = MizanType.bodySmall,
                                    color = tokens.dim,
                                )
                                Text(
                                    annualizedText,
                                    style = MizanType.bodySmall,
                                    color = if (annualizedPct >= BigDecimal.ZERO) tokens.income else tokens.expense,
                                )
                            }
                        }
                        if ((inflationSnapshot?.realReturnTrend?.size ?: 0) > 1) {
                            HorizontalDivider(color = tokens.line)
                            Text(stringResource(R.string.wealth_inflation_trend), style = MizanType.bodySmall, color = tokens.dim)
                            MzLineChart(
                                inflationSnapshot!!.realReturnTrend,
                                hideAmounts = hideAmounts,
                                chartHeight = 132.dp,
                                xAxisLabels = chartDateLabels(inflationSnapshot!!.realReturnTrendDates),
                                pointLabels = chartPointDateLabels(inflationSnapshot!!.realReturnTrendDates),
                            )
                        }
                        Text(
                            stringResource(R.string.wealth_inflation_source, realReturn.cpiThroughMonth.toString()),
                            style = MizanType.bodySmall,
                            color = tokens.dim,
                        )
                        if (snapshot.positions.any { it.stale && it.quantity > BigDecimal.ZERO }) {
                            Text(
                                stringResource(R.string.wealth_inflation_stale_quotes),
                                style = MizanType.bodySmall,
                                color = tokens.warning,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun WealthSplit(
    label: String,
    amount: Long,
    dot: Color,
    hideAmounts: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            androidx.compose.foundation.layout
                .Box(Modifier.size(7.dp).background(dot, androidx.compose.foundation.shape.CircleShape))
            Text(label.uppercase(), style = MizanType.labelCaps, color = Mizan.colors.dim)
        }
        AmountText(amount, "EGP", hideAmounts = hideAmounts, textStyle = MizanType.amountSmall)
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun HoldingOverviewRow(
    position: V2WealthPosition,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    ListCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MzIcon(
                when (position.asset.type) {
                    "GOLD" -> "token"
                    "STOCK" -> "trending_up"
                    "FUND" -> "account_balance"
                    else -> "savings"
                },
                position.asset.name,
                tint = if (position.asset.type == "GOLD") Mizan.colors.primary else Mizan.colors.investment,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(position.asset.name, style = MizanType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                Text(
                    "${if (hideAmounts) HIDDEN_AMOUNT else position.quantity.stripTrailingZeros().toPlainString()} ${position.asset.unit}",
                    style = MizanType.bodySmall,
                    color = Mizan.colors.dim,
                )
                if (position.noRate) {
                    Text(
                        stringResource(R.string.no_rate),
                        style = MizanType.bodySmall,
                        color = Mizan.colors.warning,
                    )
                } else if (position.stale) {
                    Text(
                        stringResource(R.string.wealth_h_old_stale, position.ageHours ?: 0L),
                        style = MizanType.bodySmall,
                        color = Mizan.colors.warning,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AmountText(position.valueEgpMinor, "EGP", hideAmounts = hideAmounts, textStyle = MizanType.amountSmall)
                ProfitAmount(position.unrealizedEgpMinor, hideAmounts)
            }
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun WealthAccountRow(
    account: AccountEntity,
    valueEgpMinor: Long,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.foundation.layout.Box(
                Modifier
                    .size(
                        8.dp,
                    ).background(
                        AccountPalette[account.sortOrder.mod(AccountPalette.size)],
                        androidx.compose.foundation.shape.CircleShape,
                    ),
            )
            Column {
                Text(account.name, style = MizanType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                Text(account.type.lowercase().replace('_', ' '), style = MizanType.bodySmall, color = Mizan.colors.dim)
            }
        }
        AmountText(valueEgpMinor, "EGP", hideAmounts = hideAmounts, textStyle = MizanType.amountSmall)
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun ProfitAmount(
    value: Long,
    hideAmounts: Boolean,
) {
    AmountText(
        kotlin.math.abs(value),
        "EGP",
        style = if (value >= 0) AmountStyle.INCOME else AmountStyle.EXPENSE,
        hideAmounts = hideAmounts,
        textStyle = MizanType.bodySmall,
    )
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun CurrencyRateMetric(
    label: String,
    rate: BigDecimal,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MizanType.labelCaps, color = Mizan.colors.dim)
        Text(rate.rateText(), style = MizanType.bodySmall.copy(fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun rateAgeLine(position: V2OtherCurrencyPosition): String {
    val date = position.rateDate ?: return stringResource(R.string.wealth_rate_unknown)
    val age = position.rateAgeHours ?: return stringResource(R.string.wealth_rate_unknown)
    val line = stringResource(R.string.wealth_rate_line, date.toString(), position.rateSource.orEmpty(), age)
    return if (position.stale) stringResource(R.string.wealth_rate_stale, line) else line
}

private fun BigDecimal.rateText(): String = setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
