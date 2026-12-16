// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import app.mizan.data.prices.priceKey
import app.mizan.data.repository.safePosition
import app.mizan.domain.assets.AssetTransaction
import app.mizan.domain.assets.AssetType
import app.mizan.domain.assets.AverageCostPosition
import app.mizan.domain.assets.WealthCalculator
import app.mizan.domain.assets.WealthCashBucket
import app.mizan.domain.assets.WealthHoldingInput
import app.mizan.domain.assets.WealthHoldingValue
import app.mizan.domain.assets.WealthSummary
import app.mizan.domain.inflation.InvestmentCashFlow
import app.mizan.domain.inflation.MonthlyInflationChange
import app.mizan.domain.inflation.RealInvestmentReturn
import app.mizan.domain.inflation.RealInvestmentReturnCalculator
import app.mizan.domain.money.MoneyMath
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class V2WealthPosition(
    val asset: AssetEntity,
    val quantity: BigDecimal,
    val pricePerUnit: BigDecimal?,
    val priceCurrency: String,
    val source: PriceSource,
    val ageHours: Long?,
    val valueEgpMinor: Long,
    val costEgpMinor: Long,
    val unrealizedEgpMinor: Long,
    val realizedEgpMinor: Long,
    val weightBasisPoints: Long,
    /** False when the holding's price currency has never had a rate: it is left out of every EGP total, never counted 1:1. */
    val hasRate: Boolean = true,
) {
    val stale: Boolean get() = ageHours != null && ageHours >= 24L

    /** A holding that is owned but cannot be valued in EGP for want of a rate. */
    val noRate: Boolean get() = !hasRate && quantity > BigDecimal.ZERO
}

data class V2WealthSnapshot(
    val summary: WealthSummary,
    val positions: List<V2WealthPosition>,
    val accountTypeTotals: List<Pair<String, Long>>,
    val egpCashMinor: Long = 0L,
    val otherCurrenciesEgpMinor: Long = 0L,
    val otherCurrencies: List<V2OtherCurrencyPosition> = emptyList(),
    /** Currencies held in an included account that have never had a rate: left out of every EGP total. */
    val noRateCurrencies: Set<String> = emptySet(),
    /** Holdings whose trades are impossible (a sale larger than the holding on its date): left out until fixed. */
    val inconsistentAssets: List<String> = emptyList(),
)

data class V2OtherCurrencyPosition(
    val accountId: String,
    val accountName: String,
    val currency: String,
    val currencyName: String,
    val amountMinor: Long,
    val decimals: Int,
    val currentRate: BigDecimal,
    val currentValueEgpMinor: Long,
    val averageRate: BigDecimal,
    val highRate: BigDecimal,
    val lowRate: BigDecimal,
    val changePercent: BigDecimal?,
    val history: List<Pair<LocalDate, BigDecimal>>,
    val rateDate: LocalDate?,
    val rateSource: String?,
    val rateAgeHours: Long?,
) {
    /** SPEC 8.1: cached rates carry a stale badge after 48 hours. */
    val stale: Boolean get() = rateAgeHours != null && rateAgeHours >= FX_RATE_STALE_HOURS
}

/** Hours after which a cached exchange rate is marked stale (SPEC 8.1). */
const val FX_RATE_STALE_HOURS = 48L

data class V2WealthInflationSnapshot(
    val realInvestmentReturn: RealInvestmentReturn?,
    val realReturnTrend: List<Long>,
    val realReturnTrendDates: List<LocalDate>,
    val unvaluedInvestmentEntriesMinor: Long = 0L,
)

object V2WealthModels {
    private val cairo = ZoneId.of("Africa/Cairo")

    fun build(
        accounts: List<AccountEntity>,
        balances: List<AccountBalanceRow>,
        currencies: List<CurrencyEntity>,
        assets: List<AssetEntity>,
        transactions: List<AssetTransactionEntity>,
        prices: List<PriceSnapshotEntity>,
        fxHistory: List<FxRateEntity>,
        statsEntries: List<StatsEntryRow>,
        now: Instant,
        debts: List<DebtEntity> = emptyList(),
        debtRepayments: List<DebtRepaymentRow> = emptyList(),
        ensureActive: () -> Unit = {},
    ): V2WealthSnapshot {
        val index = WealthIndex(accounts, transactions, prices, fxHistory, emptyList(), statsEntries)
        val activeAccounts = accounts.filter { it.includeInTotals }.associateBy { it.id }
        val allIncludedBalances = balances.filter { it.accountId in activeAccounts }
        // A bucket whose currency has never had a rate has no EGP value and stays out of every total.
        val noRateBalanceCurrencies = allIncludedBalances.filter { !it.hasRate }.map { it.currency }
        val includedBalances = allIncludedBalances.filter { it.hasRate }
        val today = now.atZone(cairo).toLocalDate()
        val monthAgo = today.minusDays(30)
        val cash =
            includedBalances.mapNotNull { row ->
                row.egpPerUnit?.let { WealthCashBucket(row.balanceMinor, row.decimals, BigDecimal(it)) }
            }
        val currentInputs =
            assets.mapNotNull { asset ->
                ensureActive()
                holdingInput(index, asset, currencies, today, now)
            }
        val currentCashEgp =
            cash.fold(0L) { total, bucket ->
                Math.addExact(total, MoneyMath.baseMinor(bucket.amountMinor, bucket.currencyDecimals, bucket.egpPerUnit))
            }
        val recentCashDelta = activeAccounts.keys.fold(0L) { total, id -> Math.addExact(total, index.statsAfter(id, monthAgo)) }
        val previousCashEgp = Math.subtractExact(currentCashEgp, recentCashDelta)
        val previousCash = listOf(WealthCashBucket(previousCashEgp, 2, BigDecimal.ONE))
        val previousInputs =
            assets.mapNotNull { asset ->
                ensureActive()
                holdingInput(index, asset, currencies, monthAgo, now, beforeOrOn = monthAgo)
            }
        val previousDebts = valuedDebtBalances(debts, debtRepayments, currencies, fxHistory, monthAgo)
        val currentDebts = valuedDebtBalances(debts, debtRepayments, currencies, fxHistory, today)
        val previousNetWorth =
            WealthCalculator
                .calculate(
                    previousCash,
                    previousInputs,
                    receivablesEgpMinor = previousDebts.filter { it.direction == "LENT" }.sumOf { it.principalMinor },
                    payablesEgpMinor = previousDebts.filter { it.direction == "BORROWED" }.sumOf { it.principalMinor },
                ).netWorthEgpMinor
        val summary =
            WealthCalculator.calculate(
                cash,
                currentInputs,
                previousNetWorth,
                receivablesEgpMinor = currentDebts.filter { it.direction == "LENT" }.sumOf { it.principalMinor },
                payablesEgpMinor = currentDebts.filter { it.direction == "BORROWED" }.sumOf { it.principalMinor },
            )
        val valuesById = summary.holdings.associateBy { it.assetId }
        val inconsistent = mutableListOf<String>()
        val positions =
            assets.map { asset ->
                ensureActive()
                val trades = index.trades(asset.id)
                val price = resolvedPrice(index, asset, trades, now)
                val currency = price?.currency ?: asset.quoteCurrency
                val rate = index.rate(currency, today)
                val decimals = currencyDecimals(currency, currencies)
                val position = safePosition(trades) ?: AverageCostPosition().also { inconsistent += asset.name }
                val value: WealthHoldingValue? = valuesById[asset.id]
                V2WealthPosition(
                    asset = asset,
                    quantity = position.quantity,
                    pricePerUnit = price?.price,
                    priceCurrency = currency,
                    source = price?.source ?: PriceSource.NONE,
                    ageHours = price?.asOf?.let { ageHours(now, it) },
                    valueEgpMinor = value?.valueEgpMinor ?: 0L,
                    costEgpMinor = value?.costEgpMinor ?: rate?.let { convert(position.costMinor, decimals, it) } ?: 0L,
                    unrealizedEgpMinor = value?.unrealizedProfitEgpMinor ?: rate?.let { -convert(position.costMinor, decimals, it) } ?: 0L,
                    realizedEgpMinor =
                        value?.realizedProfitEgpMinor ?: rate?.let { convert(position.realizedProfitMinor, decimals, it) } ?: 0L,
                    weightBasisPoints = value?.weightBasisPoints ?: 0L,
                    hasRate = rate != null,
                )
            }
        val accountTotals =
            includedBalances
                .groupBy { activeAccounts.getValue(it.accountId).type }
                .map { (type, rows) ->
                    type to rows.fold(0L) { total, row -> Math.addExact(total, row.currentEgpMinor ?: 0L) }
                }.sortedBy { it.first }
        val otherCurrencies =
            includedBalances.filter { it.currency != "EGP" && it.openingMinor + it.entryMinor != 0L }.map { row ->
                val history =
                    fxHistory.filter { it.currency == row.currency }.sortedBy { it.date }.map {
                        LocalDate.parse(it.date) to BigDecimal(it.egpPerUnit)
                    }
                val latestRate = fxHistory.filter { it.currency == row.currency }.maxByOrNull { it.date }
                // The rate the balance itself is valued at (a pinned or just-fetched rate), so the card agrees with its value.
                val currentRate = BigDecimal(requireNotNull(row.egpPerUnit))
                val rates = history.map { it.second }.ifEmpty { listOf(currentRate) }
                val average =
                    rates
                        .fold(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(rates.size.toLong()), 8, java.math.RoundingMode.HALF_UP)
                val first = history.firstOrNull()?.second
                val change =
                    first?.takeIf { it.signum() != 0 }?.let {
                        currentRate.subtract(it).multiply(BigDecimal(100)).divide(it, 4, java.math.RoundingMode.HALF_UP)
                    }
                V2OtherCurrencyPosition(
                    row.accountId,
                    row.accountName,
                    row.currency,
                    currencies.firstOrNull { it.code == row.currency }?.name ?: row.currency,
                    row.openingMinor + row.entryMinor,
                    row.decimals,
                    currentRate,
                    MoneyMath.baseMinor(row.openingMinor + row.entryMinor, row.decimals, currentRate),
                    average,
                    rates.maxOrNull() ?: currentRate,
                    rates.minOrNull() ?: currentRate,
                    change,
                    history,
                    latestRate?.let { LocalDate.parse(it.date) },
                    latestRate?.source,
                    latestRate?.let { ageHours(now, Instant.ofEpochMilli(it.fetchedAt)) },
                )
            }
        val egpCashMinor =
            includedBalances.filter { it.currency == "EGP" }.fold(0L) { total, row ->
                Math.addExact(total, row.openingMinor + row.entryMinor)
            }
        val otherCurrencyValue = otherCurrencies.fold(0L) { total, position -> Math.addExact(total, position.currentValueEgpMinor) }
        return V2WealthSnapshot(
            summary,
            positions,
            accountTotals,
            egpCashMinor,
            otherCurrencyValue,
            otherCurrencies,
            (noRateBalanceCurrencies + positions.filter { it.noRate }.map { it.priceCurrency }).toSortedSet(),
            inconsistent,
        )
    }

    fun buildNetWorthTrend(
        accounts: List<AccountEntity>,
        balances: List<AccountBalanceRow>,
        currencies: List<CurrencyEntity>,
        assets: List<AssetEntity>,
        transactions: List<AssetTransactionEntity>,
        prices: List<PriceSnapshotEntity>,
        fxHistory: List<FxRateEntity>,
        statsEntries: List<StatsEntryRow>,
        debts: List<DebtEntity>,
        debtRepayments: List<DebtRepaymentRow>,
        now: Instant,
        wealthEntries: List<WealthEntryRow> = emptyList(),
        ensureActive: () -> Unit = {},
    ): Pair<List<LocalDate>, List<Long>> {
        val index = WealthIndex(accounts, transactions, prices, fxHistory, wealthEntries, statsEntries)
        val activeAccounts = accounts.filter { it.includeInTotals }.associateBy { it.id }
        val includedBalances = balances.filter { it.accountId in activeAccounts }
        val today = now.atZone(cairo).toLocalDate()
        val monthAgo = today.minusDays(30)
        val dates = (0L..30L).map(monthAgo::plusDays)
        val values =
            dates.map { date ->
                ensureActive()
                val historicalCash = cashValueAtDate(index, includedBalances, date)
                val historicalHoldings =
                    assets.mapNotNull { asset -> holdingInput(index, asset, currencies, date, now, beforeOrOn = date) }
                val historicalDebts = valuedDebtBalances(debts, debtRepayments, currencies, fxHistory, date)
                WealthCalculator
                    .calculate(
                        listOf(WealthCashBucket(historicalCash, 2, BigDecimal.ONE)),
                        historicalHoldings,
                        receivablesEgpMinor = historicalDebts.filter { it.direction == "LENT" }.sumOf { it.principalMinor },
                        payablesEgpMinor = historicalDebts.filter { it.direction == "BORROWED" }.sumOf { it.principalMinor },
                    ).netWorthEgpMinor
            }
        return dates to values
    }

    fun buildInflationSnapshot(
        accounts: List<AccountEntity>,
        balances: List<AccountBalanceRow>,
        currencies: List<CurrencyEntity>,
        assets: List<AssetEntity>,
        transactions: List<AssetTransactionEntity>,
        prices: List<PriceSnapshotEntity>,
        fxHistory: List<FxRateEntity>,
        statsEntries: List<StatsEntryRow>,
        holdings: List<WealthHoldingValue>,
        now: Instant,
        monthlyChanges: List<MonthlyInflationChange>,
        debts: List<DebtEntity> = emptyList(),
        debtRepayments: List<DebtRepaymentRow> = emptyList(),
        wealthEntries: List<WealthEntryRow> = emptyList(),
        ensureActive: () -> Unit = {},
    ): V2WealthInflationSnapshot {
        val today = now.atZone(cairo).toLocalDate()
        val investmentIds = accounts.filter { it.type == "INVESTMENT" && it.includeInTotals && !it.archived }.map { it.id }.toSet()
        val unvaluedInvestmentEntries =
            statsEntries
                .asSequence()
                .filter { it.accountId in investmentIds && it.kind == "INVESTMENT" && it.assetTxnId == null }
                .fold(0L) { total, row ->
                    val amount = if (row.baseMinor < 0L) Math.negateExact(row.baseMinor) else row.baseMinor
                    Math.addExact(total, amount)
                }
        if (unvaluedInvestmentEntries > 0L) return V2WealthInflationSnapshot(null, emptyList(), emptyList(), unvaluedInvestmentEntries)
        val index = WealthIndex(accounts, transactions, prices, fxHistory, wealthEntries, statsEntries)
        val realReturn =
            realInvestmentReturn(
                index,
                accounts,
                balances,
                currencies,
                assets,
                transactions,
                statsEntries,
                holdings,
                today,
                monthlyChanges,
                ensureActive,
            )
        val trend =
            realReturnTrend(
                index,
                accounts,
                balances,
                currencies,
                assets,
                transactions,
                statsEntries,
                holdings,
                now,
                today,
                monthlyChanges,
                ensureActive,
            )
        return V2WealthInflationSnapshot(realReturn, trend.second, trend.first)
    }

    private fun realInvestmentReturn(
        index: WealthIndex,
        accounts: List<AccountEntity>,
        balances: List<AccountBalanceRow>,
        currencies: List<CurrencyEntity>,
        assets: List<AssetEntity>,
        transactions: List<AssetTransactionEntity>,
        statsEntries: List<StatsEntryRow>,
        holdings: List<WealthHoldingValue>,
        today: LocalDate,
        monthlyChanges: List<MonthlyInflationChange>,
        ensureActive: () -> Unit,
    ): RealInvestmentReturn? {
        if (monthlyChanges.isEmpty()) return null
        val includedIds =
            accounts
                .filter { it.type == "INVESTMENT" && it.includeInTotals && !it.archived }
                .map { it.id }
                .toSet()
        val includedBalances = balances.filter { it.accountId in includedIds }
        val liveAssets = assets.associateBy { it.id }
        val assetTrades = transactions.filter { it.deletedAt == null }
        val assetQuantities = liveAssets.keys.associateWith { assetId -> safePosition(index.trades(assetId))?.quantity ?: return null }
        if (assetTrades.any { it.kind == "ADJUST" } || assetTrades.any { it.txnId == null && it.kind != "BUY" }) return null
        if (assetQuantities.any { (id, quantity) -> quantity > BigDecimal.ZERO && holdings.none { it.assetId == id } }) return null
        val flows =
            buildInflationCashFlows(index, accounts, includedBalances, currencies, liveAssets, assetTrades, statsEntries, today)
                ?: return null
        val currentCash = includedBalances.fold(0L) { total, balance -> Math.addExact(total, balance.currentEgpMinor ?: 0L) }
        val currentHoldings = holdings.fold(0L) { total, holding -> Math.addExact(total, holding.valueEgpMinor) }
        val currentValue = Math.addExact(currentCash, currentHoldings)
        if (currentValue < 0L || flows.isEmpty()) return null
        return RealInvestmentReturnCalculator.calculate(flows, currentValue, today, monthlyChanges, ensureActive = ensureActive)
    }

    private fun realReturnTrend(
        index: WealthIndex,
        accounts: List<AccountEntity>,
        balances: List<AccountBalanceRow>,
        currencies: List<CurrencyEntity>,
        assets: List<AssetEntity>,
        transactions: List<AssetTransactionEntity>,
        statsEntries: List<StatsEntryRow>,
        currentHoldings: List<WealthHoldingValue>,
        now: Instant,
        today: LocalDate,
        monthlyChanges: List<MonthlyInflationChange>,
        ensureActive: () -> Unit,
    ): Pair<List<LocalDate>, List<Long>> {
        if (monthlyChanges.isEmpty()) return emptyList<LocalDate>() to emptyList()
        if (currentHoldings.any { it.valueEgpMinor <= 0L && it.quantity > BigDecimal.ZERO }) return emptyList<LocalDate>() to emptyList()
        val investmentAccountIds =
            accounts
                .filter { it.type == "INVESTMENT" && it.includeInTotals && !it.archived }
                .map { it.id }
                .toSet()
        val investmentBalances = balances.filter { it.accountId in investmentAccountIds }
        val contributionFlows =
            buildInflationCashFlows(
                index,
                accounts,
                investmentBalances,
                currencies,
                assets.associateBy { it.id },
                transactions.filter { it.deletedAt == null },
                statsEntries,
                today,
            ) ?: return emptyList<LocalDate>() to emptyList()
        if (contributionFlows.none { it.kind == InvestmentCashFlow.Kind.CONTRIBUTION }) return emptyList<LocalDate>() to emptyList()
        val earliest = contributionFlows.minOf { it.date }
        val startMonth = maxOf(YearMonth.from(today).minusMonths(12), YearMonth.from(earliest))
        val dates = ((0L..12L).map { offset -> startMonth.plusMonths(offset).atEndOfMonth().coerceAtMost(today) } + today).distinct()
        val outputDates = mutableListOf<LocalDate>()
        val values = mutableListOf<Long>()
        dates.forEach { date ->
            ensureActive()
            val cash = cashValueAtDate(index, investmentBalances, date)
            val historicalInputs = assets.mapNotNull { asset -> holdingInput(index, asset, currencies, date, now, beforeOrOn = date) }
            val holdingsValue =
                WealthCalculator
                    .calculate(emptyList<WealthCashBucket>(), historicalInputs)
                    .holdings
                    .fold(0L) { total, item -> Math.addExact(total, item.valueEgpMinor) }
            val atDate = Math.addExact(cash, holdingsValue)
            if (atDate < 0) return@forEach
            val flowsUntilDate = contributionFlows.filter { !it.date.isAfter(date) }
            val point =
                RealInvestmentReturnCalculator.calculate(
                    flowsUntilDate,
                    atDate,
                    date,
                    monthlyChanges,
                    includeAnnualizedXirr = false,
                ) ?: return@forEach
            outputDates += date
            values += point.realGainMinor
        }
        return outputDates to values
    }

    private fun buildInflationCashFlows(
        index: WealthIndex,
        accounts: List<AccountEntity>,
        balances: List<AccountBalanceRow>,
        currencies: List<CurrencyEntity>,
        assets: Map<String, AssetEntity>,
        transactions: List<AssetTransactionEntity>,
        statsEntries: List<StatsEntryRow>,
        throughDate: LocalDate,
    ): List<InvestmentCashFlow>? {
        val ids = accounts.filter { it.type == "INVESTMENT" && it.includeInTotals && !it.archived }.map { it.id }.toSet()
        val flows = mutableListOf<InvestmentCashFlow>()
        balances.filter { it.accountId in ids }.forEach { balance ->
            val date = index.openingDate(balance.accountId) ?: return@forEach
            if (balance.openingMinor > 0 && !date.isAfter(throughDate)) {
                flows +=
                    InvestmentCashFlow(
                        date,
                        balance.openingEgpMinorOrNull(balance.openingMinor) ?: return@forEach,
                        InvestmentCashFlow.Kind.CONTRIBUTION,
                    )
            }
        }
        val internalTransfers =
            statsEntries
                .filter { it.kind == "TRANSFER" }
                .groupBy { it.txnId }
                .values
                .filter { rows ->
                    rows.isNotEmpty() &&
                        rows.all { it.accountId in ids }
                }.flatten()
                .map { it.txnId }
                .toSet()
        statsEntries.filter { !LocalDate.parse(it.bookedDate).isAfter(throughDate) }.forEach { row ->
            val internal = row.accountId in ids
            if (row.kind == "TRANSFER" && row.txnId in internalTransfers) return@forEach
            val kind =
                when {
                    internal && row.kind == "INCOME" && row.baseMinor > 0 -> InvestmentCashFlow.Kind.CONTRIBUTION
                    internal && row.kind == "TRANSFER" && row.baseMinor > 0 -> InvestmentCashFlow.Kind.CONTRIBUTION
                    internal && row.kind == "TRANSFER" && row.baseMinor < 0 -> InvestmentCashFlow.Kind.DISTRIBUTION
                    internal && row.kind == "EXPENSE" && row.baseMinor < 0 -> InvestmentCashFlow.Kind.DISTRIBUTION
                    !internal && row.kind == "ASSET_INCOME" && row.baseMinor > 0 -> InvestmentCashFlow.Kind.DISTRIBUTION
                    !internal && row.kind == "ASSET_BUY" && row.baseMinor < 0 -> InvestmentCashFlow.Kind.CONTRIBUTION
                    !internal && row.kind == "ASSET_SELL" && row.baseMinor > 0 -> InvestmentCashFlow.Kind.DISTRIBUTION
                    else -> null
                } ?: return@forEach
            flows += InvestmentCashFlow(LocalDate.parse(row.bookedDate), kotlin.math.abs(row.baseMinor), kind)
        }
        val tradesWithCashEntry = statsEntries.mapNotNull { it.assetTxnId }.toSet()
        transactions
            .filter {
                it.deletedAt == null &&
                    it.txnId == null &&
                    it.kind == "BUY" &&
                    it.id !in tradesWithCashEntry &&
                    !LocalDate.parse(it.date).isAfter(throughDate)
            }.forEach { trade ->
                val asset = assets[trade.assetId] ?: return@forEach
                val rate = index.rate(asset.quoteCurrency, LocalDate.parse(trade.date)) ?: return null
                val amount = MoneyMath.baseMinor(trade.totalMinor, currencyDecimals(asset.quoteCurrency, currencies), rate)
                if (amount > 0) flows += InvestmentCashFlow(LocalDate.parse(trade.date), amount, InvestmentCashFlow.Kind.CONTRIBUTION)
            }
        return flows
    }

    private fun holdingInput(
        index: WealthIndex,
        asset: AssetEntity,
        currencies: List<CurrencyEntity>,
        rateDate: LocalDate,
        now: Instant,
        beforeOrOn: LocalDate? = null,
    ): WealthHoldingInput? {
        val trades = index.trades(asset.id).filter { beforeOrOn == null || it.date <= beforeOrOn }
        val position = safePosition(trades) ?: return null
        if (position.quantity <= BigDecimal.ZERO) return null
        val price = resolvedPrice(index, asset, trades, now, beforeOrOn) ?: return null
        val rate = index.rate(price.currency, rateDate) ?: return null
        val decimals = currencyDecimals(price.currency, currencies)
        return WealthHoldingInput(
            assetId = asset.id,
            type = assetType(asset.type),
            name = asset.name,
            quantity = position.quantity,
            pricePerUnit = price.price,
            currency = price.currency,
            currencyDecimals = decimals,
            egpPerUnit = rate,
            resaleDeductionPct = BigDecimal(asset.resaleDeductionPct),
            costMinor = position.costMinor,
            realizedProfitMinor = position.realizedProfitMinor,
            source = price.source.name,
            staleHours = ageHours(now, price.asOf),
        )
    }

    private data class ResolvedAssetPrice(
        val price: BigDecimal,
        val currency: String,
        val asOf: Instant,
        val source: PriceSource,
    )

    private fun resolvedPrice(
        index: WealthIndex,
        asset: AssetEntity,
        trades: List<AssetTransaction>,
        now: Instant,
        beforeOrOn: LocalDate? = null,
    ): ResolvedAssetPrice? {
        val limit =
            beforeOrOn
                ?.atTime(23, 59, 59)
                ?.atZone(cairo)
                ?.toInstant()
                ?.toEpochMilli() ?: now.toEpochMilli()
        val snapshot = index.quote(asset.priceKey(), limit)
        if (snapshot != null) {
            val source =
                when {
                    asset.type == "GOLD" && asset.symbolOrKarats.uppercase() != "21K" &&
                        snapshot.source.contains("21K", ignoreCase = true)
                    -> PriceSource.DERIVED

                    snapshot.isManual -> PriceSource.MANUAL

                    else -> PriceSource.AUTO
                }
            return ResolvedAssetPrice(snapshot.price.toBigDecimal(), snapshot.currency, Instant.ofEpochMilli(snapshot.asOf), source)
        }
        val lastTrade = trades.filter { beforeOrOn == null || it.date <= beforeOrOn }.maxByOrNull { it.date }
        return lastTrade?.let {
            val asOf = it.date.atStartOfDay(cairo).toInstant()
            ResolvedAssetPrice(it.unitPrice, asset.quoteCurrency, asOf, PriceSource.LAST_TRADE)
        }
    }

    private fun assetType(value: String): AssetType = runCatching { AssetType.valueOf(value) }.getOrDefault(AssetType.OTHER)

    private fun cashValueAtDate(
        index: WealthIndex,
        balances: List<AccountBalanceRow>,
        date: LocalDate,
    ): Long {
        if (index.usesLegacyEntries) {
            val includedIds = balances.map { it.accountId }.toSet()
            val openingValue =
                balances.fold(0L) { total, balance ->
                    val opened = index.openingDate(balance.accountId) ?: return@fold total
                    if (date.isBefore(opened)) return@fold total
                    val rate =
                        index.rate(balance.currency, date) ?: balance.openingEgpPerUnit?.let(::BigDecimal)
                            ?: return@fold total
                    Math.addExact(total, MoneyMath.baseMinor(balance.openingMinor, balance.decimals, rate))
                }
            val posted = includedIds.fold(0L) { total, id -> Math.addExact(total, index.statsThrough(id, date)) }
            return Math.addExact(openingValue, posted)
        }
        return balances.fold(0L) { total, balance ->
            val opened = index.openingDate(balance.accountId) ?: return@fold total
            if (date.isBefore(opened)) return@fold total
            val amount = Math.addExact(balance.openingMinor, index.entriesThrough(balance.accountId, balance.currency, date))
            val rate =
                index.rate(balance.currency, date)
                    ?: balance.openingEgpPerUnit?.let(::BigDecimal) ?: return@fold total
            Math.addExact(total, MoneyMath.baseMinor(amount, balance.decimals, rate))
        }
    }

    private fun currencyDecimals(
        currency: String,
        currencies: List<CurrencyEntity>,
    ): Int = currencies.firstOrNull { it.code == currency }?.decimals ?: 2

    private fun convert(
        amountMinor: Long,
        decimals: Int,
        rate: BigDecimal,
    ): Long = MoneyMath.baseMinor(amountMinor, decimals, rate)

    private fun ageHours(
        now: Instant,
        then: Instant,
    ): Long = (now.toEpochMilli() - then.toEpochMilli()).coerceAtLeast(0L) / 3_600_000L
}
