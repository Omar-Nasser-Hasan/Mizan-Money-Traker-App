// Copyright (c) 2026 Mizan contributors
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.mizan.ui.v2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mizan.R
import app.mizan.data.db.AssetTransactionEntity
import app.mizan.data.prices.priceKey
import app.mizan.data.repository.AssetLotRefusedException
import app.mizan.data.repository.MizanRepository
import app.mizan.data.repository.toDomainTrade
import app.mizan.domain.assets.Asset
import app.mizan.domain.assets.AssetTransaction
import app.mizan.domain.assets.AssetTransactionKind
import app.mizan.domain.assets.AssetType
import app.mizan.domain.assets.AssetValuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
@Suppress("ktlint:standard:function-naming")
fun V2AssetDetailScreen(
    repository: MizanRepository,
    assetId: String,
    hideAmounts: Boolean,
    onTrade: (String, Boolean) -> Unit,
    onArchive: (String) -> Unit,
) {
    val uiResources = LocalContext.current.resources
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val balances by remember(repository) { repository.observeAllAccountBalances() }.collectAsStateWithLifecycle(emptyList())
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    val assets by remember(repository) { repository.observeAssets() }.collectAsStateWithLifecycle(emptyList())
    val transactions by remember(repository) { repository.observeAllAssetTransactions() }.collectAsStateWithLifecycle(emptyList())
    val prices by remember(repository) { repository.observePriceHistory() }.collectAsStateWithLifecycle(emptyList())
    val fxHistory by remember(repository) { repository.observeFxHistory() }.collectAsStateWithLifecycle(emptyList())
    val statsEntries by remember(repository) { repository.observeStatsEntries() }.collectAsStateWithLifecycle(emptyList())
    var range by rememberSaveable { mutableStateOf("6M") }
    var addOwnedLot by rememberSaveable { mutableStateOf(false) }
    var editAsset by rememberSaveable { mutableStateOf(false) }
    var editType by rememberSaveable(assetId) { mutableStateOf(AssetType.GOLD.name) }
    var editName by rememberSaveable(assetId) { mutableStateOf("") }
    var editIdentifier by rememberSaveable(assetId) { mutableStateOf("") }
    var editQuoteCurrency by rememberSaveable(assetId) { mutableStateOf("EGP") }
    var editGoldForm by rememberSaveable(assetId) { mutableStateOf("GRAM") }
    var editPriceMode by rememberSaveable(assetId) { mutableStateOf("MANUAL") }
    var editResaleDeduction by rememberSaveable(assetId) { mutableStateOf("") }
    var editError by remember(assetId) { mutableStateOf<String?>(null) }
    var editingOwnedLotId by rememberSaveable(assetId) { mutableStateOf<String?>(null) }
    var lotQuantity by rememberSaveable(assetId) { mutableStateOf("") }
    var lotAmountPaid by rememberSaveable(assetId) { mutableStateOf("") }
    var lotUnitCost by rememberSaveable(assetId) { mutableStateOf("") }
    var lotCurrentPrice by rememberSaveable(assetId) { mutableStateOf("") }
    var lotDate by rememberSaveable(assetId) { mutableStateOf(LocalDate.now(ZoneId.of("Africa/Cairo")).toString()) }
    var lotError by remember(assetId) { mutableStateOf<String?>(null) }
    var confirmArchive by rememberSaveable(assetId) { mutableStateOf(false) }
    var selectedInvestmentRecordIds by remember(assetId) { mutableStateOf<Set<String>>(emptySet()) }
    var selectedInvestmentLotId by remember(assetId) { mutableStateOf<String?>(null) }
    var linkingInvestmentRecords by remember(assetId) { mutableStateOf(false) }
    var investmentLinkMessage by remember(assetId) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val linkDoneMessage = stringResource(R.string.investment_link_done, selectedInvestmentRecordIds.size)
    val noneSelectedMessage = stringResource(R.string.investment_link_none_selected)
    val linkFailedMessage = stringResource(R.string.investment_link_failed)
    val snapshot by produceState<V2WealthSnapshot?>(
        null,
        accounts,
        balances,
        currencies,
        assets,
        transactions,
        prices,
        fxHistory,
        statsEntries,
    ) {
        value =
            withContext(Dispatchers.Default) {
                V2WealthModels.build(accounts, balances, currencies, assets, transactions, prices, fxHistory, statsEntries, Instant.now())
            }
    }
    val position = snapshot?.positions?.firstOrNull { it.asset.id == assetId }
    if (position == null) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MzSkeleton(Modifier.fillMaxWidth().height(140.dp))
            MzSkeleton(Modifier.fillMaxWidth().height(220.dp))
            MzSkeleton(Modifier.fillMaxWidth().height(120.dp))
        }
        return
    }
    val asset = position.asset
    val unlinkedInvestmentRecords by remember(repository, asset.quoteCurrency) {
        repository.observeUnlinkedInvestmentRecords(asset.quoteCurrency)
    }.collectAsStateWithLifecycle(emptyList())
    val decimals = currencies.firstOrNull { it.code == position.priceCurrency }?.decimals ?: 2
    val assetTrades = transactions.filter { it.assetId == assetId && it.deletedAt == null }.sortedByDescending { it.date }
    val latestSnapshot = prices.filter { it.key == asset.priceKey() }.maxByOrNull { it.asOf }
    val currentValueMinor =
        position.pricePerUnit?.let { price ->
            AssetValuation.valueMinor(position.quantity, price, decimals, BigDecimal(asset.resaleDeductionPct))
        } ?: 0L
    val today = LocalDate.now(ZoneId.of("Africa/Cairo"))
    val metrics by produceState<V2AssetDetailMetrics?>(null, position, assetTrades, currentValueMinor, today) {
        value =
            withContext(
                Dispatchers.Default,
            ) { V2AssetDetailModels.metrics(position, assetTrades.map { it.toDomainTrade() }, currentValueMinor, today) { ensureActive() } }
    }
    val detailMetrics =
        metrics ?: run {
            MzSkeleton(Modifier.fillMaxWidth().height(140.dp))
            return
        }
    val cutoff =
        remember(range) {
            val today = LocalDate.now(ZoneId.of("Africa/Cairo"))
            when (range) {
                "1M" -> today.minusMonths(1)
                "6M" -> today.minusMonths(6)
                "1Y" -> today.minusYears(1)
                else -> LocalDate.MIN
            }
        }
    val chartPriceKey = asset.priceKey()
    val history =
        remember(prices, assetTrades, chartPriceKey, range, cutoff, decimals) {
            V2AssetDetailModels.chartHistory(
                marketPoints =
                    prices
                        .filter { it.key == chartPriceKey }
                        .map { point ->
                            V2AssetHistoryPoint(
                                Instant.ofEpochMilli(point.asOf).atZone(ZoneId.of("Africa/Cairo")).toLocalDate(),
                                BigDecimal(point.price).movePointRight(decimals).setScale(0, RoundingMode.HALF_UP).longValueExact(),
                            )
                        },
                tradePoints =
                    assetTrades.map { trade ->
                        V2AssetHistoryPoint(
                            LocalDate.parse(trade.date),
                            BigDecimal(trade.unitPrice).movePointRight(decimals).setScale(0, RoundingMode.HALF_UP).longValueExact(),
                        )
                    },
                cutoff = cutoff,
            )
        }
    val tokens = LocalMzTokens.current
    val age = position.ageHours?.let { priceAgeLabel(it) } ?: stringResource(R.string.asset_no_saved_market_price)
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = MzSpacing.sideMargin, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MzIcon(
                        if (asset.type ==
                            "GOLD"
                        ) {
                            "token"
                        } else if (asset.type ==
                            "STOCK"
                        ) {
                            "show_chart"
                        } else {
                            "account_balance"
                        },
                        asset.name,
                        tint = tokens.investment,
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(asset.name, style = MzTypography.title)
                        Spacer(Modifier.width(8.dp))
                        MzButton(
                            stringResource(R.string.p13_edit),
                            {
                                editType = asset.type
                                editName = asset.name
                                editIdentifier = asset.symbolOrKarats
                                editQuoteCurrency = asset.quoteCurrency
                                editGoldForm = asset.goldForm ?: "GRAM"
                                editPriceMode = asset.priceMode
                                editResaleDeduction = asset.resaleDeductionPct
                                editError = null
                                editAsset = true
                            },
                            style = MzButtonStyle.GHOST,
                        )
                    }
                    Text(
                        "${if (hideAmounts) "••••••" else position.quantity.stripTrailingZeros().toPlainString()} ${asset.unit} · ${asset.symbolOrKarats}",
                        style = MzTypography.bodySmall,
                        color = tokens.textDim,
                    )
                    AmountText(position.valueEgpMinor, "EGP", hideAmounts = hideAmounts, textStyle = MzTypography.hero)
                    AssetProfitAmount(detailMetrics.unrealizedProfitEgpMinor, hideAmounts)
                }
            }
            item {
                MzCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "1M" to R.string.range_1m,
                                "6M" to R.string.range_6m,
                                "1Y" to R.string.range_1y,
                                "All" to R.string.range_all,
                            ).forEach { (label, text) ->
                                MzChip(stringResource(text), range == label, { range = label }, Modifier.weight(1f))
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    stringResource(R.string.asset_market_rate_caps),
                                    style = MzTypography.labelCaps,
                                    color = tokens.textDim,
                                )
                                Text(
                                    "${if (hideAmounts) "••••••" else position.pricePerUnit?.stripTrailingZeros()?.toPlainString() ?: "—"} ${position.priceCurrency} / ${asset.unit}",
                                    style = MzTypography.amountSmall,
                                )
                            }
                            if (position.stale) {
                                Text(
                                    stringResource(R.string.asset_stale, age),
                                    style = MzTypography.bodySmall,
                                    color = tokens.warning,
                                )
                            }
                        }
                        if (history.points.isNotEmpty()) {
                            MzAreaChart(
                                history.points.map { it.valueMinor },
                                Modifier.fillMaxWidth(),
                                hideAmounts = hideAmounts,
                                xAxisLabels = chartDateLabels(history.points.map { it.date }),
                                pointLabels = chartPointDateLabels(history.points.map { it.date }),
                                includeZeroBaseline = false,
                            )
                        } else {
                            Text(
                                stringResource(R.string.asset_no_price_history_yet_saved_prices),
                                style = MzTypography.bodySmall,
                                color = tokens.textDim,
                            )
                        }
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                if (history.points.size >
                                    1
                                ) {
                                    range
                                } else {
                                    stringResource(R.string.asset_first_saved_value)
                                },
                                style = MzTypography.bodySmall,
                                color = tokens.textDim,
                            )
                            Text(
                                stringResource(
                                    R.string.asset_history_source,
                                    stringResource(history.sourceLabel),
                                    latestSnapshot?.source ?: stringResource(position.source.label),
                                    age,
                                ),
                                style = MzTypography.bodySmall,
                                color = if (position.stale) tokens.warning else tokens.textDim,
                            )
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssetMetric(
                            stringResource(R.string.asset_average_cost),
                            "${detailMetrics.averageCostEgpPerUnit.stripTrailingZeros().toPlainString()} EGP/${asset.unit}",
                            Modifier.weight(1f),
                            hideAmounts = hideAmounts,
                        )
                        AssetMetric(
                            stringResource(R.string.asset_unrealized_p_l),
                            formatMinor(detailMetrics.unrealizedProfitEgpMinor),
                            Modifier.weight(1f),
                            hideAmounts = hideAmounts,
                            positive =
                                detailMetrics.unrealizedProfitEgpMinor >= 0,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssetMetric(
                            stringResource(R.string.asset_realized_p_l),
                            formatMinor(detailMetrics.realizedProfitEgpMinor),
                            Modifier.weight(1f),
                            hideAmounts = hideAmounts,
                            positive =
                                detailMetrics.realizedProfitEgpMinor >= 0,
                        )
                        AssetMetric(
                            stringResource(R.string.asset_weight),
                            stringResource(R.string.asset_of_holdings, detailMetrics.weightBasisPoints / 100),
                            Modifier.weight(1f),
                            hideAmounts = hideAmounts,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssetMetric(
                            "XIRR",
                            detailMetrics.xirr?.let { "${it.multiply(BigDecimal(100)).setScale(1, RoundingMode.HALF_UP)}% p.a." } ?: "—",
                            Modifier.weight(1f),
                            hideAmounts = hideAmounts,
                        )
                        AssetMetric(
                            stringResource(R.string.asset_price_today),
                            position.pricePerUnit?.let {
                                "${it.stripTrailingZeros().toPlainString()} ${position.priceCurrency}/${asset.unit}"
                            }
                                ?: "—",
                            Modifier.weight(1f),
                            hideAmounts = hideAmounts,
                        )
                    }
                }
            }
            item {
                MzCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.asset_market_source), style = MzTypography.body.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            stringResource(R.string.asset_updated, latestSnapshot?.source ?: stringResource(position.source.label), age),
                            style = MzTypography.bodySmall,
                            color = tokens.textDim,
                        )
                    }
                }
            }
            item {
                if (unlinkedInvestmentRecords.isNotEmpty()) {
                    MzCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.investment_link_title, asset.name), style = MzTypography.title)
                            Text(
                                stringResource(R.string.investment_link_help),
                                style = MzTypography.bodySmall,
                                color = tokens.textDim,
                            )
                            assetTrades.filter { it.kind == "BUY" && it.deletedAt == null }.forEach { lot ->
                                MzChip(
                                    stringResource(
                                        R.string.investment_lot_chip,
                                        lot.quantity,
                                        asset.unit,
                                        lot.date,
                                        amountLabel(lot.totalMinor, asset.quoteCurrency, AmountStyle.NEUTRAL, hideAmounts),
                                    ),
                                    selectedInvestmentLotId == lot.id,
                                    { selectedInvestmentLotId = lot.id },
                                )
                            }
                            Text(
                                stringResource(R.string.investment_link_selected, selectedInvestmentRecordIds.size),
                                style = MzTypography.labelCaps,
                                color = tokens.textDim,
                            )
                            investmentLinkMessage?.let { Text(it, style = MzTypography.bodySmall, color = tokens.warning) }
                            MzButton(
                                if (linkingInvestmentRecords) {
                                    stringResource(R.string.investment_link_busy)
                                } else if (selectedInvestmentLotId == null) {
                                    stringResource(R.string.investment_link_choose)
                                } else {
                                    stringResource(R.string.investment_link_action)
                                },
                                onClick = {
                                    val lotId = selectedInvestmentLotId ?: return@MzButton
                                    if (selectedInvestmentRecordIds.isEmpty()) {
                                        investmentLinkMessage = noneSelectedMessage
                                        return@MzButton
                                    }
                                    linkingInvestmentRecords = true
                                    investmentLinkMessage = null
                                    scope.launch {
                                        runCatching {
                                            repository.linkInvestmentRecordsToLot(lotId, selectedInvestmentRecordIds)
                                        }.onSuccess {
                                            investmentLinkMessage =
                                                linkDoneMessage
                                            selectedInvestmentRecordIds = emptySet()
                                            selectedInvestmentLotId = null
                                        }.onFailure {
                                            investmentLinkMessage = linkFailedMessage
                                        }
                                        linkingInvestmentRecords = false
                                    }
                                },
                                Modifier.fillMaxWidth(),
                                MzButtonStyle.SECONDARY,
                                enabled =
                                    !linkingInvestmentRecords &&
                                        selectedInvestmentRecordIds.isNotEmpty() &&
                                        selectedInvestmentLotId != null,
                            )
                        }
                    }
                }
            }
            items(unlinkedInvestmentRecords, key = { "unlinked-${it.id}" }) { record ->
                val selected = record.id in selectedInvestmentRecordIds
                MzCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MzChip(
                                stringResource(if (selected) R.string.investment_record_selected else R.string.investment_record_select),
                                selected,
                                {
                                    selectedInvestmentRecordIds =
                                        if (selected) selectedInvestmentRecordIds - record.id else selectedInvestmentRecordIds + record.id
                                    investmentLinkMessage = null
                                },
                            )
                            AmountText(record.amountMinor, record.currency, AmountStyle.INVESTMENT, hideAmounts)
                        }
                        Text(
                            listOf(record.payeeName?.takeIf(String::isNotBlank), record.note.takeIf(String::isNotBlank))
                                .filterNotNull()
                                .distinct()
                                .joinToString(" · ")
                                .ifBlank { stringResource(R.string.investment_record_fallback) },
                            style = MzTypography.body,
                        )
                        Text(
                            "${record.bookedDate} · ${record.accountName}",
                            style = MzTypography.bodySmall,
                            color = tokens.textDim,
                        )
                    }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.asset_lots), style = MzTypography.title)
                    Text("${assetTrades.size} lots", style = MzTypography.bodySmall, color = tokens.textDim)
                }
                MzButton(
                    stringResource(R.string.asset_add_owned_holding),
                    { addOwnedLot = true },
                    Modifier.fillMaxWidth(),
                    MzButtonStyle.SECONDARY,
                )
            }
            if (assetTrades.isEmpty()) {
                item {
                    MzCard(
                        Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.asset_no_trades_recorded_yet), Modifier.padding(16.dp), color = tokens.textDim) }
                }
            } else {
                items(assetTrades, key = { it.id }) { trade ->
                    AssetLotRow(
                        trade,
                        asset.unit,
                        asset.quoteCurrency,
                        hideAmounts,
                        editable = trade.kind == "BUY",
                    ) {
                        editingOwnedLotId = trade.id
                        lotQuantity = trade.quantity
                        lotAmountPaid =
                            BigDecimal
                                .valueOf(trade.totalMinor)
                                .movePointLeft(decimals)
                                .stripTrailingZeros()
                                .toPlainString()
                        lotUnitCost = trade.unitPrice
                        lotCurrentPrice =
                            position.pricePerUnit
                                ?.stripTrailingZeros()
                                ?.toPlainString()
                                .orEmpty()
                        lotDate = trade.date
                        lotError = null
                        addOwnedLot = false
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MzButton(
                stringResource(R.string.asset_sell),
                { onTrade(assetId, true) },
                Modifier.weight(1f),
                MzButtonStyle.SECONDARY,
                enabled =
                    position.quantity > BigDecimal.ZERO,
            )
            MzButton(stringResource(R.string.asset_buy), { onTrade(assetId, false) }, Modifier.weight(1f))
        }
        MzButton(stringResource(R.string.asset_archive_asset), {
            confirmArchive = true
        }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), MzButtonStyle.SECONDARY)
    }
    if (addOwnedLot || editingOwnedLotId != null) {
        val currencyDecimals = currencies.firstOrNull { it.code == asset.quoteCurrency }?.decimals ?: 2
        val editingOwnedLot = editingOwnedLotId != null
        val editingCashLinkedBuy = assetTrades.firstOrNull { it.id == editingOwnedLotId }?.txnId != null
        ModalBottomSheet(
            onDismissRequest = {
                addOwnedLot = false
                editingOwnedLotId = null
            },
            containerColor = LocalMzTokens.current.surface,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = MzSpacing.sideMargin).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    when {
                        !editingOwnedLot -> stringResource(R.string.asset_add_an_already_owned_lot)
                        editingCashLinkedBuy -> stringResource(R.string.asset_edit_purchase)
                        else -> stringResource(R.string.asset_edit_owned_lot)
                    },
                    style = MzTypography.title,
                )
                Text(
                    if (editingOwnedLot) {
                        if (editingCashLinkedBuy) {
                            stringResource(R.string.asset_correct_the_quantity_purchase_cost_and)
                        } else {
                            stringResource(R.string.asset_correct_the_quantity_purchase_cost_and_2)
                        }
                    } else {
                        stringResource(R.string.asset_this_adds_the_holding_and_cost)
                    },
                    style = MzTypography.bodySmall,
                )
                MzInput(lotQuantity, { lotQuantity = it }, stringResource(R.string.holding_quantity, asset.unit))
                MzInput(lotAmountPaid, { lotAmountPaid = it }, stringResource(R.string.holding_total_amount_paid, asset.quoteCurrency))
                MzInput(
                    lotUnitCost,
                    { lotUnitCost = it },
                    stringResource(R.string.asset_purchase_price_per, asset.unit, asset.quoteCurrency),
                )
                MzInput(lotDate, { lotDate = it }, stringResource(R.string.holding_purchase_date_yyyy_mm_dd))
                MzInput(
                    lotCurrentPrice.ifBlank {
                        position.pricePerUnit
                            ?.stripTrailingZeros()
                            ?.toPlainString()
                            .orEmpty()
                    },
                    { lotCurrentPrice = it },
                    stringResource(R.string.asset_current_market_price_per, asset.unit, asset.quoteCurrency),
                )
                lotError?.let { Text(it, color = tokens.expense, style = MzTypography.bodySmall) }
                MzButton(
                    if (editingOwnedLot) stringResource(R.string.asset_save_lot_changes) else stringResource(R.string.asset_save_owned_lot),
                    {
                        val quantity = runCatching { BigDecimal(lotQuantity) }.getOrNull()
                        val amount = runCatching { BigDecimal(lotAmountPaid) }.getOrNull()
                        val unitCost = runCatching { BigDecimal(lotUnitCost) }.getOrNull()
                        val currentPrice =
                            runCatching {
                                BigDecimal(lotCurrentPrice.ifBlank { position.pricePerUnit?.toPlainString().orEmpty() })
                            }.getOrNull()
                        val date = runCatching { LocalDate.parse(lotDate) }.getOrNull()
                        if (quantity == null || quantity <= BigDecimal.ZERO || amount == null || amount < BigDecimal.ZERO ||
                            unitCost == null || unitCost <= BigDecimal.ZERO || currentPrice == null || currentPrice <= BigDecimal.ZERO ||
                            date == null
                        ) {
                            lotError = uiResources.getString(R.string.asset_enter_a_positive_quantity_and_prices)
                        } else {
                            lotError = null
                            val totalPaidMinor =
                                runCatching {
                                    amount.movePointRight(currencyDecimals).setScale(0, RoundingMode.HALF_UP).longValueExact()
                                }.getOrNull()
                            if (totalPaidMinor == null) {
                                lotError = uiResources.getString(R.string.asset_the_amount_paid_is_too_large)
                            } else {
                                scope.launch {
                                    runCatching {
                                        val editingId = editingOwnedLotId
                                        if (editingId != null) {
                                            repository.updateAssetBuy(
                                                editingId,
                                                date,
                                                quantity,
                                                unitCost,
                                                currentPrice,
                                                totalPaidMinor,
                                            )
                                        } else {
                                            repository.recordOwnedAssetHolding(
                                                assetId,
                                                date,
                                                quantity,
                                                unitCost,
                                                currentPrice,
                                                totalPaidMinor,
                                            )
                                        }
                                        addOwnedLot = false
                                        editingOwnedLotId = null
                                        lotQuantity = ""
                                        lotAmountPaid = ""
                                        lotUnitCost = ""
                                        lotCurrentPrice = ""
                                    }.onFailure { failure ->
                                        lotError =
                                            uiResources.getString(
                                                if (failure is AssetLotRefusedException) {
                                                    R.string.asset_lot_refused
                                                } else {
                                                    R.string.asset_could_not_save_the_owned_lot
                                                },
                                            )
                                    }
                                }
                            }
                        }
                    },
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (editAsset) {
        val selectedEditType = runCatching { AssetType.valueOf(editType) }.getOrDefault(AssetType.OTHER)
        val quoteOptions = currencies.filter { it.enabled || it.code == editQuoteCurrency }
        ModalBottomSheet(
            onDismissRequest = { editAsset = false },
            containerColor = LocalMzTokens.current.surface,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = MzSpacing.sideMargin)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.asset_edit_holding), style = MzTypography.title)
                Text(
                    stringResource(R.string.asset_type_currency_and_unit_changes_also),
                    style = MzTypography.bodySmall,
                    color = tokens.warning,
                )
                Text(stringResource(R.string.account_type), style = MzTypography.bodySmall)
                AssetType.entries.chunked(2).forEach { row ->
                    MzChipRow {
                        row.forEach { option ->
                            MzChip(
                                option.name.lowercase().replaceFirstChar(Char::uppercase),
                                selectedEditType == option,
                                {
                                    editType = option.name
                                    if (option == AssetType.GOLD) {
                                        if (editIdentifier !in listOf("24K", "21K", "18K")) editIdentifier = "21K"
                                        if (editGoldForm !in listOf("GRAM", "BAR", "COIN")) editGoldForm = "GRAM"
                                        editPriceMode = if (editIdentifier == "21K") "AUTO" else "DERIVED"
                                    } else {
                                        if (selectedEditType == AssetType.GOLD) editIdentifier = ""
                                        editPriceMode = "MANUAL"
                                    }
                                },
                            )
                        }
                    }
                }
                MzInput(editName, { editName = it }, stringResource(R.string.p13_name))
                if (selectedEditType == AssetType.GOLD) {
                    Text(stringResource(R.string.holding_gold_form), style = MzTypography.bodySmall)
                    MzChipRow {
                        listOf("GRAM", "BAR", "COIN").forEach { form ->
                            MzChip(form.lowercase().replaceFirstChar(Char::uppercase), editGoldForm == form, {
                                editGoldForm = form
                                if (form == "COIN") {
                                    editIdentifier = "21K"
                                    editPriceMode = "AUTO"
                                }
                            })
                        }
                    }
                    Text(stringResource(R.string.holding_karat), style = MzTypography.bodySmall)
                    MzChipRow {
                        listOf("24K", "21K", "18K").forEach { karat ->
                            MzChip(karat, editIdentifier == karat, {
                                editIdentifier = karat
                                if (editGoldForm == "COIN" && karat != "21K") editGoldForm = "GRAM"
                                editPriceMode = if (karat == "21K") "AUTO" else "DERIVED"
                            })
                        }
                    }
                } else {
                    MzInput(
                        editIdentifier,
                        { editIdentifier = it.uppercase() },
                        if (selectedEditType ==
                            AssetType.STOCK
                        ) {
                            stringResource(R.string.holding_egx_ticker)
                        } else {
                            stringResource(R.string.holding_symbol_or_identifier)
                        },
                    )
                }
                Text(stringResource(R.string.asset_price_mode), style = MzTypography.bodySmall)
                MzChipRow {
                    if (selectedEditType == AssetType.GOLD) {
                        MzChip(stringResource(R.string.price_source_auto), editPriceMode == "AUTO", { editPriceMode = "AUTO" })
                        MzChip(stringResource(R.string.holding_manual), editPriceMode == "MANUAL", { editPriceMode = "MANUAL" })
                        if (editIdentifier != "21K" && editGoldForm != "COIN") {
                            MzChip(stringResource(R.string.price_source_derived), editPriceMode == "DERIVED", { editPriceMode = "DERIVED" })
                        }
                    } else {
                        MzChip(stringResource(R.string.holding_manual), true, { editPriceMode = "MANUAL" })
                    }
                }
                var currencyMenuExpanded by remember(editAsset) { mutableStateOf(false) }
                androidx.compose.foundation.layout.Box {
                    MzButton(
                        stringResource(R.string.holding_quote_currency, editQuoteCurrency),
                        { currencyMenuExpanded = true },
                        Modifier.fillMaxWidth(),
                        MzButtonStyle.SECONDARY,
                    )
                    DropdownMenu(currencyMenuExpanded, { currencyMenuExpanded = false }) {
                        quoteOptions.forEach { currency ->
                            DropdownMenuItem(
                                text = { Text("${currency.code} · ${currency.name}") },
                                onClick = {
                                    editQuoteCurrency = currency.code
                                    currencyMenuExpanded = false
                                },
                            )
                        }
                    }
                }
                MzInput(editResaleDeduction, { editResaleDeduction = it }, stringResource(R.string.asset_resale_deduction))
                editError?.let { Text(it, color = tokens.expense, style = MzTypography.bodySmall) }
                MzButton(
                    stringResource(R.string.asset_save_changes),
                    {
                        val deduction = runCatching { BigDecimal(editResaleDeduction) }.getOrNull()
                        val enabledCurrency = currencies.any { it.enabled && it.code == editQuoteCurrency }
                        if (editName.isBlank() || editIdentifier.isBlank() || !enabledCurrency || deduction == null ||
                            deduction < BigDecimal.ZERO || deduction > BigDecimal(100)
                        ) {
                            editError = uiResources.getString(R.string.asset_enter_a_name_and_identifier_choose)
                        } else {
                            scope.launch {
                                runCatching {
                                    repository.saveAsset(
                                        Asset(
                                            id = asset.id,
                                            name = editName.trim(),
                                            type = selectedEditType,
                                            symbolOrKarats = editIdentifier.trim(),
                                            quoteCurrency = editQuoteCurrency,
                                            unit =
                                                when (selectedEditType) {
                                                    AssetType.GOLD -> if (editGoldForm == "COIN") "coin" else "g"
                                                    AssetType.STOCK -> "share"
                                                    else -> "unit"
                                                },
                                            resaleDeductionPct = deduction,
                                            archived = asset.archived,
                                            goldForm = editGoldForm.takeIf { selectedEditType == AssetType.GOLD },
                                            priceMode = editPriceMode,
                                        ),
                                    )
                                    editAsset = false
                                }.onFailure { editError = uiResources.getString(R.string.asset_could_not_update_this_holding) }
                            }
                        }
                    },
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (confirmArchive) {
        AlertDialog(
            onDismissRequest = { confirmArchive = false },
            title = { Text(stringResource(R.string.asset_archive, asset.name)) },
            text = { Text(stringResource(R.string.asset_this_removes_the_asset_from_wealth)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmArchive = false
                    onArchive(assetId)
                }) { Text(stringResource(R.string.p13_archive)) }
            },
            dismissButton = { TextButton(onClick = { confirmArchive = false }) { Text(stringResource(R.string.p13_cancel)) } },
        )
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun AssetMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    positive: Boolean? = null,
    hideAmounts: Boolean,
) {
    MzCard(modifier) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(label, style = MzTypography.bodySmall, color = LocalMzTokens.current.textDim)
            Text(
                if (hideAmounts) "••••••" else value,
                style = MzTypography.amountSmall,
                color =
                    when (positive) {
                        true -> LocalMzTokens.current.income
                        false -> LocalMzTokens.current.expense
                        null -> LocalMzTokens.current.text
                    },
            )
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun AssetLotRow(
    trade: AssetTransactionEntity,
    unit: String,
    currency: String,
    hideAmounts: Boolean,
    editable: Boolean,
    onEdit: () -> Unit,
) {
    MzCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MzIcon(if (trade.kind == "BUY") "add" else "remove", trade.kind, tint = LocalMzTokens.current.investment)
            Column(Modifier.weight(1f)) {
                Text(
                    "${trade.kind.lowercase().replaceFirstChar {
                        it.uppercase()
                    }} ${if (hideAmounts) "••••••" else trade.quantity} $unit @ ${if (hideAmounts) "••••••" else trade.unitPrice}",
                    style = MzTypography.body.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    "${trade.date}${if (trade.note.isBlank()) "" else " · ${trade.note}"}",
                    style = MzTypography.bodySmall,
                    color = LocalMzTokens.current.textDim,
                )
            }
            if (editable) MzButton(stringResource(R.string.p13_edit), onEdit, style = MzButtonStyle.GHOST)
            AmountText(trade.totalMinor, currency, hideAmounts = hideAmounts, textStyle = MzTypography.amountSmall)
        }
    }
}

@Composable
private fun priceAgeLabel(hours: Long): String =
    if (hours <
        24
    ) {
        stringResource(R.string.asset_h_ago, hours)
    } else {
        stringResource(R.string.asset_h_old, hours)
    }

private fun formatMinor(minor: Long): String =
    "${if (minor < 0) "−" else "+"}${BigDecimal.valueOf(kotlin.math.abs(minor)).movePointLeft(2).setScale(2, RoundingMode.HALF_UP)} EGP"

@Composable
@Suppress("ktlint:standard:function-naming")
private fun AssetProfitAmount(
    value: Long,
    hideAmounts: Boolean,
) {
    AmountText(
        kotlin.math.abs(value),
        "EGP",
        style = if (value >= 0) AmountStyle.INCOME else AmountStyle.EXPENSE,
        hideAmounts = hideAmounts,
        textStyle = MzTypography.bodySmall,
    )
}
