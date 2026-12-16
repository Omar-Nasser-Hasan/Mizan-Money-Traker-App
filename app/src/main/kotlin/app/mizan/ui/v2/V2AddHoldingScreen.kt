// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:function-naming")

package app.mizan.ui.v2

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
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
import app.mizan.data.repository.MizanRepository
import app.mizan.domain.assets.Asset
import app.mizan.domain.assets.AssetTransaction
import app.mizan.domain.assets.AssetTransactionKind
import app.mizan.domain.assets.AssetType
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanSpace
import app.mizan.ui.v2.theme.MizanType
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.UUID

@Composable
fun V2AddHoldingScreen(
    repository: MizanRepository,
    onSaved: () -> Unit,
) {
    val uiResources = LocalContext.current.resources
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val balances by remember(repository) { repository.observeAccountBalances() }.collectAsStateWithLifecycle(emptyList())
    val enabledCurrencies = currencies.filter { it.enabled }
    val scope = rememberCoroutineScope()
    var type by rememberSaveable { mutableStateOf(AssetType.GOLD.name) }
    var name by rememberSaveable { mutableStateOf("") }
    var identifier by rememberSaveable { mutableStateOf("21K") }
    var quoteCurrency by rememberSaveable { mutableStateOf("EGP") }
    var goldForm by rememberSaveable { mutableStateOf("GRAM") }
    var karat by rememberSaveable { mutableStateOf("21K") }
    var priceMode by rememberSaveable { mutableStateOf("AUTO") }
    var alreadyOwned by rememberSaveable { mutableStateOf(false) }
    var purchaseAlreadyRecorded by rememberSaveable { mutableStateOf(true) }
    var quantity by rememberSaveable { mutableStateOf("") }
    var purchaseUnitPrice by rememberSaveable { mutableStateOf("") }
    var purchaseTotalPaid by rememberSaveable { mutableStateOf("") }
    var currentUnitPrice by rememberSaveable { mutableStateOf("") }
    var purchaseDate by rememberSaveable { mutableStateOf(LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).toString()) }
    var accountId by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val selectedType = AssetType.valueOf(type)
    val decimals = currencies.firstOrNull { it.code == quoteCurrency }?.decimals ?: 2
    val cashAccounts =
        accounts.filter { account ->
            !account.archived && balances.any { it.accountId == account.id && it.currency == quoteCurrency }
        }
    LaunchedEffect(cashAccounts) { if (cashAccounts.none { it.id == accountId }) accountId = cashAccounts.firstOrNull()?.id.orEmpty() }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = MizanSpace.screen, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ListCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.holding_add_holding), style = MizanType.section)
                        Text(stringResource(R.string.holding_track_gold_shares_funds_or_another), style = MizanType.bodySmall)
                    }
                }
            }
            item { Text(stringResource(R.string.account_type), style = MizanType.bodySmall) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssetType.entries.chunked(2).forEach { row ->
                        ChipRow {
                            row.forEach { option ->
                                FilterChip(option.name.lowercase().replaceFirstChar(Char::uppercase), type == option.name, {
                                    type = option.name
                                    identifier = if (option == AssetType.GOLD) karat else ""
                                    priceMode = if (option == AssetType.GOLD && karat != "21K") "DERIVED" else "MANUAL"
                                })
                            }
                        }
                    }
                }
            }
            item {
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text(stringResource(R.string.p13_name)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (selectedType == AssetType.GOLD) {
                item { Text(stringResource(R.string.holding_gold_form), style = MizanType.bodySmall) }
                item {
                    ChipRow {
                        listOf("GRAM", "BAR", "COIN").forEach { form ->
                            FilterChip(form.lowercase().replaceFirstChar(Char::uppercase), goldForm == form, {
                                goldForm = form
                                if (form == "COIN") {
                                    karat = "21K"
                                    identifier = "21K"
                                    priceMode = "AUTO"
                                }
                            })
                        }
                    }
                }
                item { Text(stringResource(R.string.holding_karat), style = MizanType.bodySmall) }
                item {
                    ChipRow {
                        listOf("24K", "21K", "18K").forEach { value ->
                            FilterChip(value, karat == value, {
                                karat = value
                                identifier = value
                                if (value != "21K" && goldForm == "COIN") goldForm = "GRAM"
                                priceMode = if (value == "21K") "AUTO" else "DERIVED"
                            })
                        }
                    }
                }
            } else {
                item {
                    OutlinedTextField(
                        identifier,
                        { identifier = it.uppercase() },
                        label = {
                            Text(
                                if (selectedType ==
                                    AssetType.STOCK
                                ) {
                                    stringResource(R.string.holding_egx_ticker)
                                } else {
                                    stringResource(R.string.holding_symbol_or_identifier)
                                },
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item {
                Text(
                    stringResource(
                        if (priceMode == "AUTO") R.string.holding_price_mode_daleelak else R.string.holding_price_mode,
                        priceMode.lowercase().replaceFirstChar(Char::uppercase),
                    ),
                    style = MizanType.bodySmall,
                )
            }
            item {
                ChipRow {
                    if (selectedType == AssetType.GOLD) {
                        FilterChip(stringResource(R.string.price_source_auto), priceMode == "AUTO", { priceMode = "AUTO" })
                        FilterChip(stringResource(R.string.holding_manual), priceMode == "MANUAL", { priceMode = "MANUAL" })
                        if (karat != "21K") FilterChip(stringResource(R.string.price_source_derived), true, { priceMode = "DERIVED" })
                    } else {
                        FilterChip(stringResource(R.string.holding_manual), true, { priceMode = "MANUAL" })
                        Text(
                            stringResource(R.string.holding_automatic_egx_and_fund_prices_are),
                            style = MizanType.bodySmall,
                        )
                    }
                }
            }
            item {
                var expanded by remember { mutableStateOf(false) }
                androidx.compose.foundation.layout.Box {
                    MizanButton(stringResource(R.string.holding_quote_currency, quoteCurrency), {
                        expanded = true
                    }, Modifier.fillMaxWidth(), MizanButtonKind.Secondary)
                    DropdownMenu(expanded, { expanded = false }) {
                        enabledCurrencies.forEach { currency ->
                            DropdownMenuItem(
                                text = { Text("${currency.code} · ${currency.name}") },
                                onClick = {
                                    quoteCurrency = currency.code
                                    expanded = false
                                },
                            )
                        }
                    }
                }
            }
            item {
                Toggle(alreadyOwned, { alreadyOwned = it }, stringResource(R.string.holding_i_already_own_this_holding))
            }
            if (alreadyOwned) {
                item { Text(stringResource(R.string.holding_acquisition_details), style = MizanType.labelCaps) }
                item {
                    val unit =
                        when {
                            selectedType == AssetType.GOLD && goldForm == "COIN" -> "coin"
                            selectedType == AssetType.GOLD -> "g"
                            selectedType == AssetType.STOCK -> "shares"
                            else -> "units"
                        }
                    Field(quantity, { quantity = it }, stringResource(R.string.holding_quantity, unit))
                }
                item {
                    Field(
                        purchaseUnitPrice,
                        { purchaseUnitPrice = it },
                        stringResource(R.string.holding_purchase_price_per_unit, quoteCurrency),
                    )
                }
                item {
                    Field(
                        purchaseTotalPaid,
                        { purchaseTotalPaid = it },
                        stringResource(R.string.holding_total_amount_paid, quoteCurrency),
                    )
                }
                item { Field(purchaseDate, { purchaseDate = it }, stringResource(R.string.holding_purchase_date_yyyy_mm_dd)) }
                item {
                    Field(
                        currentUnitPrice,
                        { currentUnitPrice = it },
                        stringResource(R.string.holding_current_market_price_per_unit, quoteCurrency),
                    )
                }
                item {
                    Toggle(
                        purchaseAlreadyRecorded,
                        { purchaseAlreadyRecorded = it },
                        stringResource(R.string.holding_the_purchase_cash_is_already_in),
                    )
                }
                if (!purchaseAlreadyRecorded) {
                    item { Text(stringResource(R.string.holding_purchase_account), style = MizanType.labelCaps) }
                    item {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            cashAccounts.forEach { account ->
                                FilterChip(account.name, account.id == accountId, { accountId = account.id })
                            }
                        }
                    }
                }
            }
            error?.let { message -> item { Text(message, color = Mizan.colors.expense) } }
        }
        FormActionBar {
            MizanButton(
                stringResource(R.string.holding_save_holding),
                {
                    val title = name.trim()
                    val symbol = if (selectedType == AssetType.GOLD) karat else identifier.trim()
                    val quantityValue = runCatching { BigDecimal(quantity) }.getOrNull()
                    val purchasePriceValue = runCatching { BigDecimal(purchaseUnitPrice) }.getOrNull()
                    val totalPaidValue = runCatching { BigDecimal(purchaseTotalPaid) }.getOrNull()
                    val currentPriceValue = runCatching { BigDecimal(currentUnitPrice) }.getOrNull()
                    val parsedDate = runCatching { LocalDate.parse(purchaseDate) }.getOrNull()
                    if (title.isEmpty() || symbol.isEmpty() || quoteCurrency !in enabledCurrencies.map { it.code }) {
                        error = uiResources.getString(R.string.holding_enter_a_name_and_identifier_and)
                    } else if (
                        alreadyOwned &&
                        (
                            quantityValue == null ||
                                quantityValue <= BigDecimal.ZERO ||
                                purchasePriceValue == null ||
                                purchasePriceValue <= BigDecimal.ZERO ||
                                totalPaidValue == null ||
                                totalPaidValue < BigDecimal.ZERO ||
                                currentPriceValue == null ||
                                currentPriceValue <= BigDecimal.ZERO ||
                                parsedDate == null
                        )
                    ) {
                        error = uiResources.getString(R.string.holding_enter_a_positive_quantity_and_prices)
                    } else if (
                        alreadyOwned && !purchaseAlreadyRecorded && cashAccounts.none { it.id == accountId }
                    ) {
                        error = uiResources.getString(R.string.entry_debt_account_currency, quoteCurrency)
                    } else {
                        error = null
                        scope.launch {
                            runCatching {
                                val id = UUID.randomUUID().toString()
                                repository.saveAsset(
                                    Asset(
                                        id = id,
                                        name = title,
                                        type = selectedType,
                                        symbolOrKarats = symbol,
                                        quoteCurrency = quoteCurrency,
                                        unit =
                                            when (selectedType) {
                                                AssetType.GOLD -> if (goldForm == "COIN") "coin" else "g"
                                                AssetType.STOCK -> "share"
                                                else -> "unit"
                                            },
                                        resaleDeductionPct = BigDecimal.ZERO,
                                        goldForm = goldForm.takeIf { selectedType == AssetType.GOLD },
                                        priceMode = priceMode,
                                    ),
                                )
                                if (alreadyOwned) {
                                    val quantityValue = requireNotNull(quantityValue)
                                    val purchasePriceValue = requireNotNull(purchasePriceValue)
                                    val totalPaidValue = requireNotNull(totalPaidValue)
                                    val currentPriceValue = requireNotNull(currentPriceValue)
                                    val dateValue = requireNotNull(parsedDate)
                                    val totalMinor =
                                        totalPaidValue
                                            .movePointRight(decimals)
                                            .setScale(0, RoundingMode.HALF_UP)
                                            .longValueExact()
                                    if (purchaseAlreadyRecorded) {
                                        repository.recordOwnedAssetHolding(
                                            id,
                                            dateValue,
                                            quantityValue,
                                            purchasePriceValue,
                                            currentPriceValue,
                                            totalMinor,
                                        )
                                    } else {
                                        val calculatedCostMinor =
                                            quantityValue
                                                .multiply(purchasePriceValue)
                                                .movePointRight(decimals)
                                                .setScale(0, RoundingMode.HALF_UP)
                                                .longValueExact()
                                        val rate =
                                            requireNotNull(repository.effectiveRate(quoteCurrency, dateValue)) {
                                                uiResources.getString(R.string.holding_no_booking_rate_for_on, quoteCurrency, dateValue)
                                            }
                                        repository.postAssetTrade(
                                            AssetTransaction(
                                                UUID.randomUUID().toString(),
                                                id,
                                                AssetTransactionKind.BUY,
                                                dateValue,
                                                quantityValue,
                                                purchasePriceValue,
                                                (totalMinor - calculatedCostMinor).coerceAtLeast(0L),
                                                totalMinor,
                                                note = "Existing holding purchase",
                                            ),
                                            accountId,
                                            decimals,
                                            rate,
                                            currentPriceValue,
                                        )
                                    }
                                }
                                onSaved()
                            }.onFailure { failure -> error = uiResources.getString(R.string.holding_could_not_save_the_holding) }
                        }
                    }
                },
                Modifier.fillMaxWidth(),
            )
        }
    }
}
