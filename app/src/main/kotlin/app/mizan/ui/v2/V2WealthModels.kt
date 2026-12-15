// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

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
import app.mizan.domain.assets.AssetTransaction
import app.mizan.domain.assets.AssetTransactionKind
import app.mizan.domain.assets.AssetType
import app.mizan.domain.assets.AverageCost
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
    val sourceLabel: String,
    val ageHours: Long?,
    val valueEgpMinor: Long,
    val costEgpMinor: Long,
    val unrealizedEgpMinor: Long,
    val realizedEgpMinor: Long,
    val weightBasisPoints: Long,
) {
    val stale: Boolean get() = ageHours != null && ageHours >= 24L
}

data class V2WealthSnapshot(
    val summary: WealthSummary,
    val positions: List<V2WealthPosition>,
    val accountTypeTotals: List<Pair<String, Long>>,
    val netWorthTrend: List<Long>,
    val trendDates: List<LocalDate>,
    val egpCashMinor: Long = 0L,
    val otherCurrenciesEgpMinor: Long = 0L,
    val otherCurrencies: List<V2OtherCurrencyPosition> = emptyList(),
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

private data class WealthInflationCacheKey(
    val accounts: List<AccountEntity>,
    val balances: List<AccountBalanceRow>,
    val currencies: List<CurrencyEntity>,
    val assets: List<AssetEntity>,
    val transactions: List<AssetTransactionEntity>,
    val prices: List<PriceSnapshotEntity>,
    val fxHistory: List<FxRateEntity>,
    val statsEntries: List<StatsEntryRow>,
    val holdings: List<WealthHoldingValue>,
    val valuationDate: LocalDate,
    val monthlyChanges: List<MonthlyInflationChange>,
    val debts: List<DebtEntity>,
    val debtRepayments: List<DebtRepaymentRow>,
    val wealthEntries: List<WealthEntryRow>,
)

object V2WealthModels {
    private val cairo = ZoneId.of("Africa/Cairo")

    @Volatile
    private var cachedInflationSnapshot: Pair<WealthInflationCacheKey, V2WealthInflationSnapshot>? = null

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
    ): V2WealthSnapshot {
        val activeAccounts = accounts.filter { it.includeInTotals }.associateBy { it.id }
        val includedBalances = balances.filter { it.accountId in activeAccounts }
        val today = now.atZone(cairo).toLocalDate()
        val monthAgo = today.minusDays(30)
        val cash =
            includedBalances.map { row ->
                WealthCashBucket(row.openingMinor + row.entryMinor, row.decimals, BigDecimal(row.egpPerUnit))
            }
        val currentInputs =
            assets.mapNotNull { asset ->
                holdingInput(asset, transactions, prices, fxHistory, currencies, today, now)
            }
        val currentCashEgp =
            cash.fold(
                0L,
            ) { total, bucket ->
                Math.addExact(
                    total,
                    app.mizan.domain.money.MoneyMath
                        .baseMinor(bucket.amountMinor, bucket.currencyDecimals, bucket.egpPerUnit),
                )
            }
        val recentCashDelta =
            statsEntries
                .asSequence()
                .filter { it.accountId in activeAccounts && LocalDate.parse(it.bookedDate) > monthAgo }
                .fold(0L) { total, row -> Math.addExact(total, row.baseMinor) }
        val previousCashEgp = Math.subtractExact(currentCashEgp, recentCashDelta)
        val previousCash = listOf(WealthCashBucket(previousCashEgp, 2, BigDecimal.ONE))
        val previousInputs =
            assets.mapNotNull { asset ->
                holdingInput(asset, transactions, prices, fxHistory, currencies, monthAgo, now, beforeOrOn = monthAgo)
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
        val positions =
            assets.map { asset ->
                val trades = transactionsFor(asset.id, transactions)
                val price = resolvedPrice(asset, trades, prices, now)
                val rate = price?.let { rateOnOrBefore(it.currency, today, fxHistory) } ?: BigDecimal.ONE
                val currency = price?.currency ?: asset.quoteCurrency
                val decimals = currencyDecimals(currency, currencies)
                val position = AverageCost.position(trades)
                val value: WealthHoldingValue? = valuesById[asset.id]
                V2WealthPosition(
                    asset = asset,
                    quantity = position.quantity,
                    pricePerUnit = price?.price,
                    priceCurrency = currency,
                    sourceLabel = price?.sourceLabel ?: "No saved price",
                    ageHours = price?.asOf?.let { ageHours(now, it) },
                    valueEgpMinor = value?.valueEgpMinor ?: 0L,
                    costEgpMinor = value?.costEgpMinor ?: convert(position.costMinor, decimals, rate),
                    unrealizedEgpMinor = value?.unrealizedProfitEgpMinor ?: -convert(position.costMinor, decimals, rate),
                    realizedEgpMinor = value?.realizedProfitEgpMinor ?: convert(position.realizedProfitMinor, decimals, rate),
                    weightBasisPoints = value?.weightBasisPoints ?: 0L,
                )
            }
        val accountTotals =
            includedBalances
                .groupBy { activeAccounts.getValue(it.accountId).type }
                .map { (type, rows) ->
                    type to
                        rows.fold(0L) { total, row ->
                            Math.addExact(
                                total,
                                app.mizan.domain.money.MoneyMath.baseMinor(
                                    row.openingMinor + row.entryMinor,
                                    row.decimals,
                                    BigDecimal(row.egpPerUnit),
                                ),
                            )
                        }
                }.sortedBy { it.first }
        val otherCurrencies =
            includedBalances.filter { it.currency != "EGP" && it.openingMinor + it.entryMinor != 0L }.map { row ->
                val history =
                    fxHistory.filter { it.currency == row.currency }.sortedBy { it.date }.map {
                        LocalDate.parse(it.date) to BigDecimal(it.egpPerUnit)
                    }
                val latestRate = fxHistory.filter { it.currency == row.currency }.maxByOrNull { it.date }
                val currentRate = history.lastOrNull()?.second ?: BigDecimal(row.egpPerUnit)
                val rates = history.map { it.second }.ifEmpty { listOf(currentRate) }
                val average =
                    rates
                        .fold(
                            BigDecimal.ZERO,
                            BigDecimal::add,
                        ).divide(BigDecimal.valueOf(rates.size.toLong()), 8, java.math.RoundingMode.HALF_UP)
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
                Math.addExact(
                    total,
                    row.openingMinor + row.entryMinor,
                )
            }
        val otherCurrencyValue = otherCurrencies.fold(0L) { total, position -> Math.addExact(total, position.currentValueEgpMinor) }
        return V2WealthSnapshot(
            summary,
            positions,
            accountTotals,
            emptyList(),
            emptyList(),
            egpCashMinor,
            otherCurrencyValue,
            otherCurrencies,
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
    ): Pair<List<LocalDate>, List<Long>> {
        val activeAccounts = accounts.filter { it.includeInTotals }.associateBy { it.id }
        val includedBalances = balances.filter { it.accountId in activeAccounts }
        val today = now.atZone(cairo).toLocalDate()
        val monthAgo = today.minusDays(30)
        val dates = (0L..30L).map(monthAgo::plusDays)
        val values =
            dates.map { date ->
                val historicalCash = cashValueAtDate(includedBalances, accounts, wealthEntries, fxHistory, date, statsEntries)
                val historicalHoldings =
                    assets.mapNotNull { asset ->
                        holdingInput(asset, transactions, prices, fxHistory, currencies, date, now, beforeOrOn = date)
                    }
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
    ): V2WealthInflationSnapshot {
        val today = now.atZone(cairo).toLocalDate()
        val key =
            WealthInflationCacheKey(
                accounts,
                balances,
                currencies,
                assets,
                transactions,
                prices,
                fxHistory,
                statsEntries,
                holdings,
                today,
                monthlyChanges,
                debts,
                debtRepayments,
                wealthEntries,
            )
        cachedInflationSnapshot?.takeIf { it.first == key }?.let { return it.second }

        // The cache lookup can run on the UI thread. Never hold a monitor while doing the
        // expensive CPI and historical wealth calculations: a UI cache read must not wait for it.
        val investmentIds = accounts.filter { it.type == "INVESTMENT" && it.includeInTotals && !it.archived }.map { it.id }.toSet()
        val unvaluedInvestmentEntries =
            statsEntries
                .asSequence()
                .filter { it.accountId in investmentIds && it.kind == "INVESTMENT" && it.assetTxnId == null }
                .fold(0L) { total, row ->
                    val amount = if (row.baseMinor < 0L) Math.negateExact(row.baseMinor) else row.baseMinor
                    Math.addExact(total, amount)
                }
        val result =
            if (unvaluedInvestmentEntries > 0L) {
                V2WealthInflationSnapshot(null, emptyList(), emptyList(), unvaluedInvestmentEntries)
            } else {
                val realReturn =
                    realInvestmentReturn(
                        accounts,
                        balances,
                        currencies,
                        assets,
                        transactions,
                        fxHistory,
                        statsEntries,
                        holdings,
                        today,
                        monthlyChanges,
                    )
                val trend =
                    realReturnTrend(
                        accounts,
                        balances,
                        currencies,
                        assets,
                        transactions,
                        prices,
                        fxHistory,
                        statsEntries,
                        holdings,
                        now,
                        today,
                        monthlyChanges,
                        wealthEntries,
                    )
                V2WealthInflationSnapshot(realReturn, trend.second, trend.first)
            }
        cachedInflationSnapshot = key to result
        return result
    }

    fun cachedInflationSnapshot(
        accounts: List<AccountEntity>,
        balances: List<AccountBalanceRow>,
        currencies: List<CurrencyEntity>,
        assets: List<AssetEntity>,
        transactions: List<AssetTransactionEntity>,
        prices: List<PriceSnapshotEntity>,
        fxHistory: List<FxRateEntity>,
        statsEntries: List<StatsEntryRow>,
        holdings: List<WealthHoldingValue>,
        valuationDate: LocalDate,
        monthlyChanges: List<MonthlyInflationChange>,
        debts: List<DebtEntity> = emptyList(),
        debtRepayments: List<DebtRepaymentRow> = emptyList(),
        wealthEntries: List<WealthEntryRow> = emptyList(),
    ): V2WealthInflationSnapshot? {
        val key =
            WealthInflationCacheKey(
                accounts,
                balances,
                currencies,
                assets,
                transactions,
                prices,
                fxHistory,
                statsEntries,
                holdings,
                valuationDate,
                monthlyChanges,
                debts,
                debtRepayments,
                wealthEntries,
            )
        return cachedInflationSnapshot?.takeIf { it.first == key }?.second
    }

    private fun realInvestmentReturn(
        accounts: List<AccountEntity>,
        balances: List<AccountBalanceRow>,
        currencies: List<CurrencyEntity>,
        assets: List<AssetEntity>,
        transactions: List<AssetTransactionEntity>,
        fxHistory: List<FxRateEntity>,
        statsEntries: List<StatsEntryRow>,
        holdings: List<WealthHoldingValue>,
        today: LocalDate,
        monthlyChanges: List<MonthlyInflationChange>,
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
        val assetQuantities =
            liveAssets.keys.associateWith { assetId ->
                AverageCost.position(transactionsFor(assetId, assetTrades)).quantity
            }
        if (assetTrades.any { it.kind == "ADJUST" } || assetTrades.any { it.txnId == null && it.kind != "BUY" }) return null
        if (assetQuantities.any { (id, quantity) -> quantity > BigDecimal.ZERO && holdings.none { it.assetId == id } }) return null
        val flows =
            buildInflationCashFlows(accounts, includedBalances, currencies, liveAssets, assetTrades, fxHistory, statsEntries, today)
                ?: return null
        val currentCash =
            includedBalances.fold(0L) { total, balance ->
                Math.addExact(
                    total,
                    MoneyMath.baseMinor(balance.openingMinor + balance.entryMinor, balance.decimals, BigDecimal(balance.egpPerUnit)),
                )
            }
        val currentHoldings = holdings.fold(0L) { total, holding -> Math.addExact(total, holding.valueEgpMinor) }
        val currentValue = Math.addExact(currentCash, currentHoldings)
        if (currentValue < 0L || flows.isEmpty()) return null
        return RealInvestmentReturnCalculator.calculate(flows, currentValue, today, monthlyChanges)
    }

    private fun realReturnTrend(
        accounts: List<AccountEntity>,
        balances: List<AccountBalanceRow>,
        currencies: List<CurrencyEntity>,
        assets: List<AssetEntity>,
        transactions: List<AssetTransactionEntity>,
        prices: List<PriceSnapshotEntity>,
        fxHistory: List<FxRateEntity>,
        statsEntries: List<StatsEntryRow>,
        currentHoldings: List<WealthHoldingValue>,
        now: Instant,
        today: LocalDate,
        monthlyChanges: List<MonthlyInflationChange>,
        wealthEntries: List<WealthEntryRow>,
    ): Pair<List<LocalDate>, List<Long>> {
        if (monthlyChanges.isEmpty()) return emptyList<LocalDate>() to emptyList()
        if (currentHoldings.any { it.valueEgpMinor <= 0L && it.quantity > BigDecimal.ZERO }) return emptyList<LocalDate>() to emptyList()
        val investmentAccountIds =
            accounts
                .filter { it.type == "INVESTMENT" && it.includeInTotals && !it.archived }
                .map { it.id }
                .toSet()
        val contributionFlows =
            buildInflationCashFlows(
                accounts,
                balances.filter { it.accountId in investmentAccountIds },
                currencies,
                assets.associateBy { it.id },
                transactions.filter { it.deletedAt == null },
                fxHistory,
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
            val cash =
                cashValueAtDate(
                    balances.filter { it.accountId in investmentAccountIds },
                    accounts,
                    wealthEntries,
                    fxHistory,
                    date,
                    statsEntries,
                )
            val historicalInputs =
                assets.mapNotNull { asset ->
                    holdingInput(asset, transactions, prices, fxHistory, currencies, date, now, beforeOrOn = date)
                }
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
        accounts: List<AccountEntity>,
        balances: List<AccountBalanceRow>,
        currencies: List<CurrencyEntity>,
        assets: Map<String, AssetEntity>,
        transactions: List<AssetTransactionEntity>,
        fxHistory: List<FxRateEntity>,
        statsEntries: List<StatsEntryRow>,
        throughDate: LocalDate,
    ): List<InvestmentCashFlow>? {
        val ids = accounts.filter { it.type == "INVESTMENT" && it.includeInTotals && !it.archived }.map { it.id }.toSet()
        val flows = mutableListOf<InvestmentCashFlow>()
        balances.filter { it.accountId in ids }.forEach { balance ->
            val account = accounts.first { it.id == balance.accountId }
            val date = LocalDate.parse(account.openingDate)
            if (balance.openingMinor > 0 && !date.isAfter(throughDate)) {
                flows +=
                    InvestmentCashFlow(
                        date,
                        MoneyMath.baseMinor(balance.openingMinor, balance.decimals, BigDecimal(balance.openingEgpPerUnit)),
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
        transactions
            .filter {
                it.deletedAt == null &&
                    it.txnId == null &&
                    it.kind == "BUY" &&
                    statsEntries.none { entry -> entry.assetTxnId == it.id } &&
                    !LocalDate.parse(it.date).isAfter(throughDate)
            }.forEach { trade ->
                val asset = assets[trade.assetId] ?: return@forEach
                val rate = rateOnOrBefore(asset.quoteCurrency, LocalDate.parse(trade.date), fxHistory) ?: return null
                val amount = MoneyMath.baseMinor(trade.totalMinor, currencyDecimals(asset.quoteCurrency, currencies), rate)
                if (amount > 0) flows += InvestmentCashFlow(LocalDate.parse(trade.date), amount, InvestmentCashFlow.Kind.CONTRIBUTION)
            }
        return flows
    }

    private fun holdingInput(
        asset: AssetEntity,
        transactions: List<AssetTransactionEntity>,
        prices: List<PriceSnapshotEntity>,
        fxHistory: List<FxRateEntity>,
        currencies: List<CurrencyEntity>,
        rateDate: LocalDate,
        now: Instant,
        beforeOrOn: LocalDate? = null,
    ): WealthHoldingInput? {
        val trades = transactionsFor(asset.id, transactions).filter { beforeOrOn == null || it.date <= beforeOrOn }
        val position = AverageCost.position(trades)
        if (position.quantity <= BigDecimal.ZERO) return null
        val price = resolvedPrice(asset, trades, prices, now, beforeOrOn) ?: return null
        val rate = rateOnOrBefore(price.currency, rateDate, fxHistory) ?: return null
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
            source = price.sourceLabel,
            staleHours = ageHours(now, price.asOf),
        )
    }

    private data class ResolvedAssetPrice(
        val price: BigDecimal,
        val currency: String,
        val asOf: Instant,
        val sourceLabel: String,
    )

    private fun resolvedPrice(
        asset: AssetEntity,
        trades: List<AssetTransaction>,
        prices: List<PriceSnapshotEntity>,
        now: Instant,
        beforeOrOn: LocalDate? = null,
    ): ResolvedAssetPrice? {
        val key = priceKey(asset)
        val limit =
            beforeOrOn
                ?.atTime(23, 59, 59)
                ?.atZone(cairo)
                ?.toInstant()
                ?.toEpochMilli() ?: now.toEpochMilli()
        val snapshot = prices.filter { it.key == key && it.asOf <= limit }.maxByOrNull { it.asOf }
        if (snapshot != null) {
            val source =
                when {
                    asset.type == "GOLD" && asset.symbolOrKarats.uppercase() != "21K" &&
                        snapshot.source.contains(
                            "21K",
                            ignoreCase = true,
                        )
                    -> "Derived"

                    snapshot.isManual -> "Manual"

                    else -> "Auto"
                }
            return ResolvedAssetPrice(snapshot.price.toBigDecimal(), snapshot.currency, Instant.ofEpochMilli(snapshot.asOf), source)
        }
        val lastTrade = trades.filter { beforeOrOn == null || it.date <= beforeOrOn }.maxByOrNull { it.date }
        return lastTrade?.let {
            val asOf = it.date.atStartOfDay(cairo).toInstant()
            ResolvedAssetPrice(it.unitPrice, asset.quoteCurrency, asOf, "Last trade")
        }
    }

    private fun transactionsFor(
        id: String,
        values: List<AssetTransactionEntity>,
    ): List<AssetTransaction> =
        values
            .asSequence()
            .filter { it.assetId == id && it.deletedAt == null }
            .map {
                AssetTransaction(
                    id = it.id,
                    assetId = it.assetId,
                    kind = AssetTransactionKind.valueOf(it.kind),
                    date = LocalDate.parse(it.date),
                    quantity = BigDecimal(it.quantity),
                    unitPrice = BigDecimal(it.unitPrice),
                    feeMinor = it.feeMinor,
                    totalMinor = it.totalMinor,
                    txnId = it.txnId,
                    note = it.note,
                )
            }.toList()

    private fun priceKey(asset: AssetEntity): String =
        when {
            asset.type != "GOLD" -> "MANUAL:${asset.id}"
            asset.goldForm == "COIN" -> "GOLD_POUND"
            else -> "GOLD_${asset.symbolOrKarats.uppercase()}"
        }

    private fun assetType(value: String): AssetType = runCatching { AssetType.valueOf(value) }.getOrDefault(AssetType.OTHER)

    private fun rateOnOrBefore(
        currency: String,
        date: LocalDate,
        history: List<FxRateEntity>,
    ): BigDecimal? =
        if (currency == "EGP") {
            BigDecimal.ONE
        } else {
            history
                .filter { it.currency == currency && LocalDate.parse(it.date) <= date }
                .maxByOrNull { it.date }
                ?.let { BigDecimal(it.egpPerUnit) }
        }

    private fun cashValueAtDate(
        balances: List<AccountBalanceRow>,
        accounts: List<AccountEntity>,
        entries: List<WealthEntryRow>,
        fxHistory: List<FxRateEntity>,
        date: LocalDate,
        legacyStatsEntries: List<StatsEntryRow> = emptyList(),
    ): Long {
        if (entries.isEmpty() && legacyStatsEntries.isNotEmpty()) {
            val includedIds = balances.map { it.accountId }.toSet()
            val openingValue =
                balances.fold(0L) { total, balance ->
                    val account = accounts.firstOrNull { it.id == balance.accountId } ?: return@fold total
                    if (date.isBefore(LocalDate.parse(account.openingDate))) return@fold total
                    val rate = rateOnOrBefore(balance.currency, date, fxHistory) ?: BigDecimal(balance.openingEgpPerUnit)
                    Math.addExact(total, MoneyMath.baseMinor(balance.openingMinor, balance.decimals, rate))
                }
            val posted =
                legacyStatsEntries
                    .filter {
                        it.accountId in includedIds && !LocalDate.parse(it.bookedDate).isAfter(date)
                    }.sumOf { it.baseMinor }
            return Math.addExact(openingValue, posted)
        }
        return balances.fold(0L) { total, balance ->
            val account = accounts.firstOrNull { it.id == balance.accountId } ?: return@fold total
            if (date.isBefore(LocalDate.parse(account.openingDate))) return@fold total
            val amount =
                Math.addExact(
                    balance.openingMinor,
                    entries
                        .asSequence()
                        .filter {
                            it.accountId == balance.accountId && it.currency == balance.currency &&
                                !LocalDate.parse(it.bookedDate).isAfter(date)
                        }.fold(0L) { sum, row -> Math.addExact(sum, row.amountMinor) },
                )
            val rate =
                rateOnOrBefore(balance.currency, date, fxHistory)
                    ?: if (balance.currency == "EGP") BigDecimal.ONE else BigDecimal(balance.openingEgpPerUnit)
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
    ): Long =
        app.mizan.domain.money.MoneyMath
            .baseMinor(amountMinor, decimals, rate)

    private fun ageHours(
        now: Instant,
        then: Instant,
    ): Long = (now.toEpochMilli() - then.toEpochMilli()).coerceAtLeast(0L) / 3_600_000L
}
