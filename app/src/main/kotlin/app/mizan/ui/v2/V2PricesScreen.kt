// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:function-naming")

package app.mizan.ui.v2

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mizan.R
import app.mizan.data.db.AssetEntity
import app.mizan.data.db.PriceSnapshotEntity
import app.mizan.data.prices.priceKey
import app.mizan.data.repository.MizanRepository
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanSpace
import app.mizan.ui.v2.theme.MizanType
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant

@Composable
fun V2PricesScreen(
    repository: MizanRepository,
    hideAmounts: Boolean,
    onAddHolding: () -> Unit,
) {
    val uiResources = LocalContext.current.resources
    val assets by remember(repository) { repository.observeAssets() }.collectAsStateWithLifecycle(emptyList())
    val prices by remember(repository) { repository.observeLatestPrices() }.collectAsStateWithLifecycle(emptyList())
    val goldQuote = prices.firstOrNull { it.key == "GOLD_21K" }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    var goldPrice by remember(goldQuote?.asOf) { mutableStateOf(goldQuote?.price.orEmpty()) }
    var refreshMessage by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = MizanSpace.screen, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ListCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.p13_update_prices), style = MizanType.section)
                    Text(stringResource(R.string.prices_saved_prices_stay_available_when_providers), style = MizanType.bodySmall)
                    if (goldQuote == null) {
                        Text(
                            stringResource(R.string.prices_no_saved_21k_gold_price),
                            style = MizanType.bodySmall,
                            color = Mizan.colors.warning,
                        )
                    } else {
                        Text(
                            stringResource(
                                R.string.prices_gold_per_gram_source,
                                if (hideAmounts) "••••" else goldQuote.price,
                                goldQuote.source,
                            ),
                            style = MizanType.bodySmall,
                        )
                        Text(priceAgeText(goldQuote.asOf), style = MizanType.bodySmall, color = Mizan.colors.dim)
                        if (isStale(goldQuote.asOf)) {
                            Text(
                                stringResource(R.string.prices_stale_last_known_price_retained),
                                style = MizanType.bodySmall,
                                color = Mizan.colors.warning,
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.prices_indicative_dealer_aggregation_confirm_the_price),
                        style = MizanType.bodySmall,
                        color = Mizan.colors.dim,
                    )
                    Text(
                        stringResource(R.string.prices_daleelak_getdaleelak_com),
                        modifier = Modifier.clickable { uriHandler.openUri("https://getdaleelak.com") },
                        style = MizanType.bodySmall,
                        color = Mizan.colors.primary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            goldPrice,
                            { goldPrice = it },
                            label = { Text(stringResource(R.string.prices_21k_buy_price_egp_per_gram)) },
                            modifier = Modifier.weight(1f),
                            visualTransformation =
                                if (hideAmounts) {
                                    PasswordVisualTransformation()
                                } else {
                                    androidx.compose.ui.text.input.VisualTransformation.None
                                },
                        )
                        MizanButton(
                            stringResource(R.string.p13_save),
                            {
                                runCatching { BigDecimal(goldPrice) }.getOrNull()?.let { value ->
                                    scope.launch {
                                        runCatching { repository.saveManualGold21Price(value) }
                                            .onFailure { refreshMessage = uiResources.getString(R.string.prices_could_not_save_price) }
                                            .onSuccess {
                                                refreshMessage =
                                                    uiResources.getString(
                                                        R.string.prices_21k_saved_24k_18k_and_gold,
                                                    )
                                            }
                                    }
                                } ?: run { refreshMessage = uiResources.getString(R.string.prices_enter_a_valid_21k_price) }
                            },
                            kind = MizanButtonKind.Secondary,
                        )
                    }
                    MizanButton(
                        if (refreshing) stringResource(R.string.prices_updating) else stringResource(R.string.prices_update_from_daleelak),
                        {
                            refreshing = true
                            scope.launch {
                                repository
                                    .refreshGoldPrices()
                                    .onSuccess { refreshMessage = uiResources.getString(R.string.prices_prices_updated) }
                                    .onFailure {
                                        refreshMessage =
                                            uiResources.getString(R.string.prices_update_failed_saved_prices_are_retained)
                                    }
                                refreshing = false
                            }
                        },
                        Modifier.fillMaxWidth(),
                        MizanButtonKind.Primary,
                        enabled = !refreshing,
                    )
                    refreshMessage?.let { Text(it, style = MizanType.bodySmall, color = Mizan.colors.dim) }
                }
            }
        }
        item {
            ListCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.prices_gold_price_ratios), style = MizanType.section)
                    listOf("GOLD_24K", "GOLD_18K", "GOLD_POUND").forEach { key ->
                        val quote = prices.firstOrNull { it.key == key }
                        PriceLine(key.removePrefix("GOLD_"), quote, hideAmounts)
                    }
                    Text(stringResource(R.string.prices_24k_24_21_18k_18_21), style = MizanType.bodySmall)
                }
            }
        }
        item { Text(stringResource(R.string.prices_other_holdings), style = MizanType.section) }
        if (assets.isEmpty()) {
            item {
                EmptyState(
                    stringResource(R.string.asset_no_holdings),
                    stringResource(R.string.prices_add_a_holding_to_track_its),
                    stringResource(R.string.holding_add_holding),
                    onAddHolding,
                )
            }
        } else {
            items(assets, key = AssetEntity::id) { asset ->
                val key = asset.priceKey()
                val quote = prices.firstOrNull { it.key == key }
                if (asset.type == "GOLD") {
                    val mode = goldPriceMode(asset, quote)
                    ListCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(asset.name, style = MizanType.body)
                            PriceLine(mode, quote, hideAmounts)
                        }
                    }
                } else {
                    ManualAssetPriceRow(asset, quote, hideAmounts) { price ->
                        scope.launch {
                            runCatching { repository.saveManualPrice(asset.id, price, asset.quoteCurrency) }
                                .onFailure { refreshMessage = uiResources.getString(R.string.prices_could_not_save_price) }
                        }
                    }
                }
            }
        }
        item {
            Text(
                stringResource(R.string.prices_egx_and_fund_automatic_quotes_are),
                style = MizanType.bodySmall,
                color = Mizan.colors.dim,
            )
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun ManualAssetPriceRow(
    asset: AssetEntity,
    quote: PriceSnapshotEntity?,
    hideAmounts: Boolean,
    onSave: (BigDecimal) -> Unit,
) {
    var value by remember(asset.id, quote?.asOf) { mutableStateOf(quote?.price.orEmpty()) }
    ListCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(asset.name, style = MizanType.body)
                    Text(
                        "${asset.priceMode.lowercase().replaceFirstChar(Char::uppercase)} · ${asset.quoteCurrency}/${asset.unit}",
                        style = MizanType.bodySmall,
                    )
                }
                if (quote != null && isStale(quote.asOf)) {
                    Text(stringResource(R.string.prices_stale), style = MizanType.bodySmall, color = Mizan.colors.warning)
                }
            }
            if (quote != null) PriceLine(quote.source, quote, hideAmounts)
            OutlinedTextField(
                value,
                { value = it },
                label = { Text(stringResource(R.string.prices_manual_price_per, asset.quoteCurrency, asset.unit)) },
                modifier = Modifier.fillMaxWidth(),
                visualTransformation =
                    if (hideAmounts) {
                        PasswordVisualTransformation()
                    } else {
                        androidx.compose.ui.text.input.VisualTransformation.None
                    },
            )
            MizanButton(
                stringResource(R.string.prices_save_price),
                { runCatching { BigDecimal(value) }.getOrNull()?.let(onSave) },
                Modifier.fillMaxWidth(),
                MizanButtonKind.Secondary,
            )
        }
    }
}

@Composable
private fun PriceLine(
    label: String,
    quote: PriceSnapshotEntity?,
    hideAmounts: Boolean,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MizanType.bodySmall)
        Text(
            quote?.let { "${if (hideAmounts) "••••" else it.price} ${it.currency}" } ?: "—",
            style = MizanType.bodySmall,
        )
    }
    if (quote != null) {
        Text(
            "${quote.source} · ${priceAgeText(
                quote.asOf,
            )}${if (isStale(quote.asOf)) " · ${stringResource(R.string.prices_stale)}" else ""}",
            style = MizanType.bodySmall,
            color = Mizan.colors.dim,
        )
    }
}

@Composable
private fun priceAgeText(asOf: Long): String {
    val hours = Duration.between(Instant.ofEpochMilli(asOf), Instant.now()).toHours().coerceAtLeast(0)
    return if (hours < 24) stringResource(R.string.asset_h_old, hours) else stringResource(R.string.prices_d_old, hours / 24)
}

/** SPEC 8.2: a price is stale after 24 hours; the 2 hours is only how often it is refreshed. */
internal fun isStale(asOf: Long): Boolean = Duration.between(Instant.ofEpochMilli(asOf), Instant.now()).toHours() >= PRICE_STALE_HOURS

internal const val PRICE_STALE_HOURS = 24L

@Composable
private fun goldPriceMode(
    asset: AssetEntity,
    quote: PriceSnapshotEntity?,
): String =
    when {
        quote == null && asset.priceMode == "DERIVED" -> stringResource(R.string.price_source_derived)

        quote == null && asset.priceMode == "MANUAL" -> stringResource(R.string.holding_manual)

        quote?.isManual == true && quote.source.contains("21K", ignoreCase = true) &&
            (asset.goldForm == "COIN" || asset.symbolOrKarats.uppercase() != "21K") -> stringResource(R.string.price_source_derived)

        quote?.isManual == true -> stringResource(R.string.holding_manual)

        else -> stringResource(R.string.price_source_auto)
    }
