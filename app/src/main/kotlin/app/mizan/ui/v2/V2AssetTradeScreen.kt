// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mizan.R
import app.mizan.data.prices.priceKey
import app.mizan.data.repository.AssetLotRefusedException
import app.mizan.data.repository.MizanRepository
import app.mizan.data.repository.safePosition
import app.mizan.data.repository.toDomainTrade
import app.mizan.domain.assets.AssetTransaction
import app.mizan.domain.assets.AssetTransactionKind
import app.mizan.domain.assets.AverageCostPosition
import app.mizan.domain.ledger.PaymentType
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@Composable
@Suppress("ktlint:standard:function-naming")
fun V2AssetTradeScreen(
    repository: MizanRepository,
    initialAssetId: String?,
    initialSelling: Boolean,
    hideAmounts: Boolean,
    onSaved: (String) -> Unit,
) {
    val uiResources = LocalContext.current.resources
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val assets by remember(repository) { repository.observeAssets() }.collectAsStateWithLifecycle(emptyList())
    val trades by remember(repository) { repository.observeAllAssetTransactions() }.collectAsStateWithLifecycle(emptyList())
    val prices by remember(repository) { repository.observePriceHistory() }.collectAsStateWithLifecycle(emptyList())
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var selectedAssetId by rememberSaveable(initialAssetId) { mutableStateOf(initialAssetId) }
    var selectedAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var selling by rememberSaveable(initialSelling) { mutableStateOf(initialSelling) }
    var quantity by rememberSaveable { mutableStateOf("") }
    var unitPrice by rememberSaveable { mutableStateOf("") }
    var fee by rememberSaveable { mutableStateOf("0") }
    var bookedDate by rememberSaveable { mutableStateOf(LocalDate.now(ZoneId.of("Africa/Cairo")).toString()) }
    var assetMenu by remember { mutableStateOf(false) }
    var accountMenu by remember { mutableStateOf(false) }
    // Null until the user chooses, so the payment method follows the account.
    var paidWithChoice by rememberSaveable { mutableStateOf<PaymentType?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val asset = assets.firstOrNull { it.id == selectedAssetId } ?: assets.firstOrNull()
    LaunchedEffect(assets, selectedAssetId) {
        if (selectedAssetId == null || assets.none { it.id == selectedAssetId }) {
            selectedAssetId = assets.firstOrNull()?.id
        }
    }
    val eligibleAccounts =
        accounts.filter {
            it.type in
                if (!selling) {
                    setOf("CASH", "BANK", "EWALLET", "SAVINGS", "INVESTMENT", "CREDIT_CARD")
                } else {
                    setOf("CASH", "BANK", "EWALLET", "SAVINGS", "INVESTMENT")
                } &&
                (asset == null || it.defaultCurrency == asset.quoteCurrency)
        }
    LaunchedEffect(eligibleAccounts, selectedAccountId) {
        if (selectedAccountId == null || eligibleAccounts.none { it.id == selectedAccountId }) {
            selectedAccountId = eligibleAccounts.firstOrNull()?.id
        }
    }
    LaunchedEffect(asset?.id) {
        quantity = ""
        unitPrice =
            asset
                ?.let { current ->
                    prices
                        .filter { it.key == current.priceKey() }
                        .maxByOrNull { it.asOf }
                        ?.price
                        .orEmpty()
                }.orEmpty()
        fee = "0"
    }
    val selectedAccount = eligibleAccounts.firstOrNull { it.id == selectedAccountId }
    val paidWith =
        paidWithChoice?.takeUnless { selling && it == PaymentType.CREDIT }
            ?: when (selectedAccount?.type) {
                "CASH" -> PaymentType.CASH
                "CREDIT_CARD" -> PaymentType.CREDIT
                else -> PaymentType.BANK_TRANSFER
            }
    if (asset == null) {
        MzEmptyState(
            stringResource(
                R.string.asset_no_holdings,
            ),
            stringResource(R.string.asset_add_a_holding_before_recording_a),
            stringResource(R.string.setup_back),
            {
            },
        )
        return
    }
    val currency = asset.quoteCurrency
    val decimals = currencies.firstOrNull { it.code == currency }?.decimals ?: 2
    val selectedTrades = trades.filter { it.assetId == asset.id && it.deletedAt == null }.map { it.toDomainTrade() }
    val position = remember(selectedTrades) { safePosition(selectedTrades) ?: AverageCostPosition() }
    val tradeDate = remember(bookedDate) { runCatching { LocalDate.parse(bookedDate) }.getOrNull() }
    // A sale cannot exceed what was held on its own date, which matters for a backdated one.
    val sellLimit =
        remember(selectedTrades, tradeDate, position) {
            tradeDate?.let { date -> safePosition(selectedTrades.filter { it.date <= date })?.quantity } ?: position.quantity
        }
    val savedPrice = prices.filter { it.key == asset.priceKey() }.maxByOrNull { it.asOf }
    val todayPrice = savedPrice?.price?.let { runCatching { BigDecimal(it) }.getOrNull() }
    val parsedQuantity = quantity.trim().toBigDecimalOrNull()
    val parsedUnitPrice = unitPrice.trim().toBigDecimalOrNull()
    val feeMinor = parseMinor(fee, decimals)
    val preview =
        remember(parsedQuantity, parsedUnitPrice, feeMinor, decimals, selling, todayPrice, asset.resaleDeductionPct) {
            if (parsedQuantity == null || parsedUnitPrice == null || feeMinor == null) {
                null
            } else {
                runCatching {
                    V2AssetTradeModels.preview(
                        parsedQuantity,
                        parsedUnitPrice,
                        feeMinor,
                        decimals,
                        selling,
                        todayPrice,
                        BigDecimal(asset.resaleDeductionPct),
                    )
                }.getOrNull()
            }
        }
    val quoteAgeHours = savedPrice?.let { priceAgeHours(Instant.now(), Instant.ofEpochMilli(it.asOf)) }
    val quoteDescription =
        if (quoteAgeHours == null) {
            stringResource(R.string.asset_no_saved_market_quote_use_your)
        } else {
            "${savedPrice?.source ?: "Last known price"} · ${priceAgeLabel(quoteAgeHours)}${if (quoteAgeHours >= 24L) " · stale" else ""}"
        }
    val tradeKindNote =
        if (selling) {
            stringResource(R.string.asset_selling_records_an_asset_sale_it)
        } else {
            stringResource(R.string.asset_buying_moves_cash_into_a_holding)
        }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = MzSpacing.sideMargin, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MzSegmented(listOf(stringResource(R.string.asset_buy), stringResource(R.string.asset_sell)), if (selling) 1 else 0, {
                    selling =
                        it == 1
                })
            }
            item {
                Column {
                    MzCard(Modifier.fillMaxWidth().clickable { assetMenu = true }) {
                        Row(
                            Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                MzIcon(
                                    if (asset.type == "GOLD") "token" else "show_chart",
                                    asset.name,
                                    tint = LocalMzTokens.current.investment,
                                )
                                Column {
                                    Text(asset.name, style = MzTypography.body.copy(fontWeight = FontWeight.SemiBold))
                                    Text(
                                        "${asset.symbolOrKarats} · $currency/${asset.unit}",
                                        style = MzTypography.bodySmall,
                                        color = LocalMzTokens.current.textDim,
                                    )
                                }
                            }
                            MzIcon("expand_more", stringResource(R.string.asset_choose_asset), tint = LocalMzTokens.current.textDim)
                        }
                    }
                    DropdownMenu(expanded = assetMenu, onDismissRequest = { assetMenu = false }) {
                        assets.forEach { choice ->
                            DropdownMenuItem(
                                text = { Text("${choice.name} · ${choice.symbolOrKarats}") },
                                onClick = {
                                    selectedAssetId = choice.id
                                    assetMenu = false
                                },
                            )
                        }
                    }
                }
            }
            item {
                MzCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                if (selling) "TOTAL RECEIVED" else "TOTAL PAID",
                                style = MzTypography.labelCaps,
                                color = LocalMzTokens.current.textDim,
                            )
                            Text(currency, style = MzTypography.bodySmall, color = LocalMzTokens.current.textDim)
                        }
                        AmountText(preview?.cashMinor ?: 0L, currency, hideAmounts = hideAmounts, textStyle = MzTypography.hero)
                        Text(
                            quoteDescription,
                            style = MzTypography.bodySmall,
                            color =
                                if (quoteAgeHours?.let { it >= 24L } == true) {
                                    LocalMzTokens.current.warning
                                } else {
                                    LocalMzTokens.current.textDim
                                },
                        )
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MzInput(quantity, { quantity = it }, "QUANTITY · ${asset.unit}", Modifier.weight(1f))
                    MzInput(unitPrice, { unitPrice = it }, "UNIT PRICE · $currency", Modifier.weight(1f))
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    MzInput(fee, { fee = it }, "FEE · $currency", Modifier.weight(1f))
                    MzInput(bookedDate, { bookedDate = it }, "DATE · YYYY-MM-DD", Modifier.weight(1f))
                }
            }
            item {
                Column {
                    MzCard(Modifier.fillMaxWidth().clickable { accountMenu = true }) {
                        Row(
                            Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    if (selling) {
                                        stringResource(
                                            R.string.asset_to_account,
                                        )
                                    } else {
                                        stringResource(R.string.asset_from_account_or_credit_card)
                                    },
                                    style = MzTypography.bodySmall,
                                    color = LocalMzTokens.current.textDim,
                                )
                                Text(
                                    selectedAccount?.name ?: stringResource(R.string.asset_choose_an_account),
                                    style = MzTypography.body.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                            MzIcon("expand_more", stringResource(R.string.asset_choose_account), tint = LocalMzTokens.current.textDim)
                        }
                    }
                    DropdownMenu(expanded = accountMenu, onDismissRequest = { accountMenu = false }) {
                        eligibleAccounts.forEach { account ->
                            DropdownMenuItem(text = { Text("${account.name} · ${account.defaultCurrency}") }, onClick = {
                                selectedAccountId = account.id
                                paidWithChoice = null
                                accountMenu = false
                            })
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(if (selling) R.string.trade_received_into else R.string.trade_paid_with),
                        style = MzTypography.labelCaps,
                    )
                    MzChipRow {
                        MzChip(stringResource(R.string.trade_method_cash), paidWith == PaymentType.CASH, {
                            paidWithChoice = PaymentType.CASH
                        })
                        MzChip(
                            stringResource(R.string.trade_method_bank),
                            paidWith != PaymentType.CASH && paidWith != PaymentType.CREDIT,
                            { paidWithChoice = PaymentType.BANK_TRANSFER },
                        )
                        if (!selling) {
                            MzChip(stringResource(R.string.trade_method_card), paidWith == PaymentType.CREDIT, {
                                paidWithChoice = PaymentType.CREDIT
                            })
                        }
                    }
                }
            }
            item {
                MzCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            if (selling) stringResource(R.string.asset_sale_proceeds) else stringResource(R.string.asset_price_impact),
                            style = MzTypography.body.copy(fontWeight = FontWeight.SemiBold),
                        )
                        val dealerValue = preview?.currentDealerValueMinor
                        if (dealerValue != null && preview?.marketImpactMinor != null) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    stringResource(R.string.asset_today_s_dealer_buy_value),
                                    style = MzTypography.bodySmall,
                                    color = LocalMzTokens.current.textDim,
                                )
                                AmountText(dealerValue, currency, hideAmounts = hideAmounts, textStyle = MzTypography.bodySmall)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    stringResource(
                                        if (selling) R.string.asset_compared_with_proceeds else R.string.asset_compared_with_price_paid,
                                    ),
                                    style = MzTypography.bodySmall,
                                    color = LocalMzTokens.current.textDim,
                                )
                                AmountText(
                                    kotlin.math.abs(preview.marketImpactMinor),
                                    currency,
                                    style = if (preview.marketImpactMinor >= 0) AmountStyle.INCOME else AmountStyle.EXPENSE,
                                    hideAmounts = hideAmounts,
                                    textStyle = MzTypography.bodySmall,
                                )
                            }
                        } else {
                            Text(
                                stringResource(R.string.asset_save_a_market_price_to_compare),
                                style = MzTypography.bodySmall,
                                color = LocalMzTokens.current.textDim,
                            )
                        }
                        Text(tradeKindNote, style = MzTypography.bodySmall, color = LocalMzTokens.current.textDim)
                        if (!selling && selectedAccount?.type == "CREDIT_CARD") {
                            Text(
                                stringResource(R.string.asset_this_adds_the_purchase_to_the),
                                style = MzTypography.bodySmall,
                                color = LocalMzTokens.current.warning,
                            )
                        }
                    }
                }
            }
            if (selling && parsedQuantity != null && parsedQuantity > sellLimit) {
                item {
                    Text(
                        stringResource(
                            R.string.asset_you_cannot_sell_more_than,
                            sellLimit.stripTrailingZeros().toPlainString(),
                            asset.unit,
                        ),
                        color = LocalMzTokens.current.expense,
                        style = MzTypography.bodySmall,
                    )
                }
            }
            error?.let { message -> item { Text(message, color = LocalMzTokens.current.expense, style = MzTypography.bodySmall) } }
            if (eligibleAccounts.isEmpty()) {
                item {
                    MzEmptyState(
                        stringResource(
                            R.string.asset_no_matching_cash_account,
                        ),
                        stringResource(R.string.asset_add_an_account_in_to_record, currency),
                        stringResource(R.string.setup_add_account),
                        {
                        },
                    )
                }
            }
        }
        MzActionBar {
            MzButton(
                if (selling) stringResource(R.string.asset_post_sale) else stringResource(R.string.asset_save_acquisition),
                onClick = {
                    val q = parsedQuantity
                    val price = parsedUnitPrice
                    val date = runCatching { LocalDate.parse(bookedDate) }.getOrNull()
                    if (
                        q == null || price == null || feeMinor == null || date == null || selectedAccount == null || preview == null
                    ) {
                        error = uiResources.getString(R.string.asset_enter_a_valid_quantity_unit_price)
                    } else if (selling && q > sellLimit) {
                        error = uiResources.getString(R.string.asset_you_cannot_sell_more_than_the)
                    } else {
                        saving = true
                        error = null
                        scope.launch {
                            runCatching {
                                val rate =
                                    repository.effectiveRate(currency, date)
                                        ?: throw IllegalStateException("Set a booking FX rate first.")
                                repository.postAssetTrade(
                                    AssetTransaction(
                                        id = UUID.randomUUID().toString(),
                                        assetId = asset.id,
                                        kind = if (selling) AssetTransactionKind.SELL else AssetTransactionKind.BUY,
                                        date = date,
                                        quantity = q,
                                        unitPrice = price,
                                        feeMinor = feeMinor,
                                        totalMinor = preview.cashMinor,
                                    ),
                                    selectedAccount.id,
                                    decimals,
                                    rate,
                                    paymentType = paidWith,
                                )
                            }.onSuccess {
                                onSaved(asset.id)
                            }.onFailure { failure ->
                                error =
                                    uiResources.getString(
                                        if (failure is AssetLotRefusedException) {
                                            R.string.asset_lot_refused
                                        } else {
                                            R.string.asset_could_not_save_this_trade
                                        },
                                    )
                            }
                            saving = false
                        }
                    }
                },
                Modifier.fillMaxWidth(),
                enabled =
                    !saving && preview != null && selectedAccount != null &&
                        (!selling || parsedQuantity?.let { it <= sellLimit } == true),
            )
        }
    }
}

private fun parseMinor(
    value: String,
    decimals: Int,
): Long? =
    value
        .trim()
        .toBigDecimalOrNull()
        ?.movePointRight(decimals)
        ?.setScale(0, RoundingMode.HALF_UP)
        ?.longValueExactOrNull()

private fun priceAgeHours(
    now: Instant,
    then: Instant,
): Long = (now.toEpochMilli() - then.toEpochMilli()).coerceAtLeast(0L) / 3_600_000L

@Composable
private fun priceAgeLabel(hours: Long): String =
    if (hours <
        24L
    ) {
        stringResource(R.string.asset_h_ago, hours)
    } else {
        stringResource(R.string.asset_h_old, hours)
    }

private fun java.math.BigDecimal.longValueExactOrNull(): Long? = runCatching { longValueExact() }.getOrNull()
