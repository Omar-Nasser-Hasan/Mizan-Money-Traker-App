// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import app.mizan.data.db.AccountBalanceRow
import app.mizan.data.db.AccountEntity
import app.mizan.data.db.AssetEntity
import app.mizan.data.db.AssetTransactionEntity
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.db.FxRateEntity
import app.mizan.data.db.PriceSnapshotEntity
import app.mizan.data.db.StatsEntryRow
import app.mizan.data.db.WealthEntryRow
import app.mizan.domain.inflation.MonthlyInflationChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class V2WealthInflationTest {
    private val now = Instant.parse("2026-10-05T12:00:00Z")
    private val throughDate = LocalDate.parse("2026-10-05")
    private val monthlyChanges =
        (0L..20L).map { offset ->
            MonthlyInflationChange(YearMonth.of(2025, 1).plusMonths(offset), BigDecimal.ZERO)
        }
    private val egp = CurrencyEntity("EGP", "Egyptian pound", "E£", 2, true)

    @Test
    fun investmentIncomeAndInternalAssetIncomeProduceRealGainWithoutDoubleCounting() {
        val account = account("investment")
        val snapshot =
            V2WealthModels.build(
                accounts = listOf(account),
                balances = listOf(balance(account.id, opening = 1_000_000, entries = 700_000)),
                currencies = listOf(egp),
                assets = emptyList(),
                transactions = emptyList(),
                prices = emptyList(),
                fxHistory = emptyList(),
                statsEntries =
                    listOf(
                        StatsEntryRow("2026-01-15", account.id, 500_000, "income", "INCOME"),
                        StatsEntryRow("2026-03-15", account.id, 200_000, "dividend", "ASSET_INCOME"),
                    ),
                now = now,
            )
        val inflation =
            V2WealthModels.buildInflationSnapshot(
                accounts = listOf(account),
                balances = listOf(balance(account.id, opening = 1_000_000, entries = 700_000)),
                currencies = listOf(egp),
                assets = emptyList(),
                transactions = emptyList(),
                prices = emptyList(),
                fxHistory = emptyList(),
                statsEntries =
                    listOf(
                        StatsEntryRow("2026-01-15", account.id, 500_000, "income", "INCOME"),
                        StatsEntryRow("2026-03-15", account.id, 200_000, "dividend", "ASSET_INCOME"),
                    ),
                holdings = snapshot.summary.holdings,
                now = now,
                monthlyChanges = monthlyChanges,
            )

        assertEquals(1_700_000L, snapshot.summary.cashEgpMinor)
        assertEquals(1_700_000L, snapshot.summary.netWorthEgpMinor)
        assertEquals(200_000L, inflation.realInvestmentReturn?.realGainMinor)
        assertEquals(1_500_000L, inflation.realInvestmentReturn?.inflationAdjustedContributionsMinor)
        assertEquals(BigDecimal("13.33333333"), inflation.realInvestmentReturn?.cumulativeRealReturnPct)
        assertTrue(inflation.realReturnTrend.size > 1)
        assertEquals(throughDate, inflation.realReturnTrendDates.last())
        assertEquals(200_000L, inflation.realReturnTrend.last())
        assertSame(
            inflation,
            V2WealthModels.cachedInflationSnapshot(
                accounts = listOf(account),
                balances = listOf(balance(account.id, opening = 1_000_000, entries = 700_000)),
                currencies = listOf(egp),
                assets = emptyList(),
                transactions = emptyList(),
                prices = emptyList(),
                fxHistory = emptyList(),
                statsEntries =
                    listOf(
                        StatsEntryRow("2026-01-15", account.id, 500_000, "income", "INCOME"),
                        StatsEntryRow("2026-03-15", account.id, 200_000, "dividend", "ASSET_INCOME"),
                    ),
                holdings = snapshot.summary.holdings,
                valuationDate = throughDate,
                monthlyChanges = monthlyChanges,
            ),
        )
        assertNull(
            V2WealthModels.cachedInflationSnapshot(
                accounts = listOf(account),
                balances = listOf(balance(account.id, opening = 1_000_000, entries = 700_000)),
                currencies = listOf(egp),
                assets = emptyList(),
                transactions = emptyList(),
                prices = emptyList(),
                fxHistory = emptyList(),
                statsEntries =
                    listOf(
                        StatsEntryRow("2026-01-15", account.id, 500_000, "income", "INCOME"),
                        StatsEntryRow("2026-03-15", account.id, 200_000, "dividend", "ASSET_INCOME"),
                    ),
                holdings = snapshot.summary.holdings,
                valuationDate = throughDate,
                monthlyChanges = monthlyChanges.dropLast(1) + MonthlyInflationChange(YearMonth.of(2026, 9), BigDecimal("0.1")),
            ),
        )
    }

    @Test
    fun foreignCurrencyBalancesShowAccountLevelFxHistoryAndLatestEgpValue() {
        val wallet = account("wallet").copy(type = "CASH")
        val usd = CurrencyEntity("USD", "US dollar", "$", 2, true)
        val snapshot =
            V2WealthModels.build(
                accounts = listOf(wallet),
                balances = listOf(balance(wallet.id, 0, 100_00).copy(currency = "USD", egpPerUnit = "50", openingEgpPerUnit = "45")),
                currencies = listOf(egp, usd),
                assets = emptyList(),
                transactions = emptyList(),
                prices = emptyList(),
                fxHistory =
                    listOf(
                        FxRateEntity("2026-01-01", "USD", "45", "test", 1L),
                        FxRateEntity("2026-10-05", "USD", "50", "test", 2L),
                    ),
                statsEntries = emptyList(),
                now = now,
            )

        val position = snapshot.otherCurrencies.single()
        assertEquals("USD", position.currency)
        assertEquals("wallet", position.accountName)
        assertEquals(500_000L, position.currentValueEgpMinor)
        assertEquals(BigDecimal("47.50000000"), position.averageRate)
        assertEquals(BigDecimal("50"), position.highRate)
        assertEquals(BigDecimal("45"), position.lowRate)
        assertEquals(BigDecimal("11.1111"), position.changePercent)
        assertEquals(500_000L, snapshot.otherCurrenciesEgpMinor)
    }

    @Test
    fun inflationAdjustedReturnExcludesDailyWalletBalancesAndFlows() {
        val wallet = account("daily-wallet").copy(type = "CASH")
        val bucket = balance(wallet.id, opening = 100_000, entries = 50_000)
        val flows = listOf(StatsEntryRow("2026-01-15", wallet.id, 50_000, "salary", "INCOME"))
        val wealth =
            V2WealthModels.build(
                accounts = listOf(wallet),
                balances = listOf(bucket),
                currencies = listOf(egp),
                assets = emptyList(),
                transactions = emptyList(),
                prices = emptyList(),
                fxHistory = emptyList(),
                statsEntries = flows,
                now = now,
            )
        val result =
            V2WealthModels.buildInflationSnapshot(
                accounts = listOf(wallet),
                balances = listOf(bucket),
                currencies = listOf(egp),
                assets = emptyList(),
                transactions = emptyList(),
                prices = emptyList(),
                fxHistory = emptyList(),
                statsEntries = flows,
                holdings = wealth.summary.holdings,
                now = now,
                monthlyChanges = monthlyChanges,
            )

        assertNull(result.realInvestmentReturn)
    }

    @Test
    fun dailyWalletIncomeAndExpensesAreNotInvestmentContributionsOrWithdrawals() {
        val investment = account("investment")
        val wallet = account("daily-wallet").copy(type = "CASH")
        val balances =
            listOf(
                balance(investment.id, opening = 100_000, entries = 0),
                balance(wallet.id, opening = 0, entries = 30_000),
            )
        val entries =
            listOf(
                StatsEntryRow("2026-01-15", wallet.id, 50_000, "salary", "INCOME"),
                StatsEntryRow("2026-02-15", wallet.id, -20_000, "groceries", "EXPENSE"),
            )
        val result =
            V2WealthModels.buildInflationSnapshot(
                accounts = listOf(investment, wallet),
                balances = balances,
                currencies = listOf(egp),
                assets = emptyList(),
                transactions = emptyList(),
                prices = emptyList(),
                fxHistory = emptyList(),
                statsEntries = entries,
                holdings = emptyList(),
                now = now,
                monthlyChanges = monthlyChanges,
            )

        assertEquals(100_000L, result.realInvestmentReturn?.inflationAdjustedContributionsMinor)
        assertEquals(0L, result.realInvestmentReturn?.inflationAdjustedDistributionsMinor)
        assertEquals(0L, result.realInvestmentReturn?.realGainMinor)
    }

    @Test
    fun historicalCashTrendValuesForeignBucketsAtTheRateForEachDate() {
        val wallet = account("fx-wallet").copy(type = "CASH")
        val usd = CurrencyEntity("USD", "US dollar", "$", 2, true)
        val rates =
            listOf(
                FxRateEntity("2026-09-05", "USD", "40", "test", 1L),
                FxRateEntity("2026-10-05", "USD", "50", "test", 2L),
            )
        val trend =
            V2WealthModels.buildNetWorthTrend(
                accounts = listOf(wallet),
                balances = listOf(balance(wallet.id, 100_00, 0).copy(currency = "USD", egpPerUnit = "50", openingEgpPerUnit = "40")),
                currencies = listOf(egp, usd),
                assets = emptyList(),
                transactions = emptyList(),
                prices = emptyList(),
                fxHistory = rates,
                statsEntries = emptyList(),
                debts = emptyList(),
                debtRepayments = emptyList(),
                now = now,
                wealthEntries = emptyList(),
            )

        assertEquals(400_000L, trend.second.first())
        assertEquals(500_000L, trend.second.last())
    }

    @Test
    fun transferBetweenInvestmentAccountsIsNotAContribution() {
        val first = account("investment-1")
        val second = account("investment-2")
        val snapshot =
            V2WealthModels.build(
                accounts = listOf(first, second),
                balances =
                    listOf(
                        balance(first.id, opening = 0, entries = -100_000),
                        balance(second.id, opening = 0, entries = 100_000),
                    ),
                currencies = listOf(egp),
                assets = emptyList(),
                transactions = emptyList(),
                prices = emptyList(),
                fxHistory = emptyList(),
                statsEntries =
                    listOf(
                        StatsEntryRow("2026-02-01", first.id, -100_000, "transfer", "TRANSFER"),
                        StatsEntryRow("2026-02-01", second.id, 100_000, "transfer", "TRANSFER"),
                    ),
                now = now,
            )
        val inflation =
            V2WealthModels.buildInflationSnapshot(
                accounts = listOf(first, second),
                balances =
                    listOf(
                        balance(first.id, opening = 0, entries = -100_000),
                        balance(second.id, opening = 0, entries = 100_000),
                    ),
                currencies = listOf(egp),
                assets = emptyList(),
                transactions = emptyList(),
                prices = emptyList(),
                fxHistory = emptyList(),
                statsEntries =
                    listOf(
                        StatsEntryRow("2026-02-01", first.id, -100_000, "transfer", "TRANSFER"),
                        StatsEntryRow("2026-02-01", second.id, 100_000, "transfer", "TRANSFER"),
                    ),
                holdings = snapshot.summary.holdings,
                now = now,
                monthlyChanges = monthlyChanges,
            )

        assertNull(inflation.realInvestmentReturn)
        assertTrue(inflation.realReturnTrend.isEmpty())
    }

    @Test
    fun manuallyClassifiedInvestmentWithoutAValuedHoldingDoesNotReportAFabricatedLoss() {
        val investment = account("investment")
        val result =
            V2WealthModels.buildInflationSnapshot(
                accounts = listOf(investment),
                balances = listOf(balance(investment.id, opening = 200_000, entries = -173_000)),
                currencies = listOf(egp),
                assets = emptyList(),
                transactions = emptyList(),
                prices = emptyList(),
                fxHistory = emptyList(),
                statsEntries = listOf(StatsEntryRow("2026-09-01", investment.id, -173_000, "legacy investment", "INVESTMENT")),
                holdings = emptyList(),
                now = now,
                monthlyChanges = monthlyChanges,
            )

        assertNull(result.realInvestmentReturn)
        assertEquals(173_000L, result.unvaluedInvestmentEntriesMinor)
        assertTrue(result.realReturnTrend.isEmpty())
    }

    @Test
    fun linkedInvestmentRecordIsNotCountedAsUnvalued() {
        val investment = account("investment")
        val result =
            V2WealthModels.buildInflationSnapshot(
                accounts = listOf(investment),
                balances = listOf(balance(investment.id, opening = 200_000, entries = -173_000)),
                currencies = listOf(egp),
                assets = emptyList(),
                transactions = emptyList(),
                prices = emptyList(),
                fxHistory = emptyList(),
                statsEntries =
                    listOf(
                        StatsEntryRow(
                            "2026-09-01",
                            investment.id,
                            -173_000,
                            "legacy investment",
                            "INVESTMENT",
                            assetTxnId = "selected-lot",
                        ),
                    ),
                holdings = emptyList(),
                now = now,
                monthlyChanges = monthlyChanges,
            )

        assertEquals(0L, result.unvaluedInvestmentEntriesMinor)
    }

    @Test
    fun linkedOwnedLotDoesNotCountPurchaseBasisAgainAsExternalContribution() {
        val investment = account("investment")
        val lot =
            AssetTransactionEntity(
                id = "selected-lot",
                assetId = "gold-coin",
                kind = "BUY",
                date = "2026-09-01",
                quantity = "1",
                unitPrice = "1730",
                feeMinor = 0,
                totalMinor = 173_000,
                txnId = null,
            )
        val asset =
            AssetEntity(
                id = "gold-coin",
                name = "Gold coin",
                type = "GOLD",
                symbolOrKarats = "COIN",
                quoteCurrency = "EGP",
                unit = "UNIT",
                resaleDeductionPct = "0",
                createdAt = 1L,
                updatedAt = 1L,
                goldForm = "COIN",
            )
        val balances = listOf(balance(investment.id, opening = 200_000, entries = -173_000))
        val entries =
            listOf(
                StatsEntryRow(
                    "2026-09-01",
                    investment.id,
                    -173_000,
                    "linked-purchase",
                    "INVESTMENT",
                    assetTxnId = lot.id,
                ),
            )
        val prices =
            listOf(
                PriceSnapshotEntity(
                    key = "GOLD_POUND",
                    price = "2000",
                    currency = "EGP",
                    asOf = now.toEpochMilli(),
                    source = "Manual opening price",
                    isManual = true,
                ),
            )
        val wealth =
            V2WealthModels.build(
                accounts = listOf(investment),
                balances = balances,
                currencies = listOf(egp),
                assets = listOf(asset),
                transactions = listOf(lot),
                prices = prices,
                fxHistory = emptyList(),
                statsEntries = entries,
                now = now,
            )
        val result =
            V2WealthModels.buildInflationSnapshot(
                accounts = listOf(investment),
                balances = balances,
                currencies = listOf(egp),
                assets = listOf(asset),
                transactions = listOf(lot),
                prices = prices,
                fxHistory = emptyList(),
                statsEntries = entries,
                holdings = wealth.summary.holdings,
                now = now,
                monthlyChanges = monthlyChanges,
            )

        assertEquals(227_000L, wealth.summary.cashEgpMinor + wealth.summary.holdingsEgpMinor)
        assertEquals(200_000L, result.realInvestmentReturn?.inflationAdjustedContributionsMinor)
        assertEquals(27_000L, result.realInvestmentReturn?.realGainMinor)
        assertEquals(BigDecimal("13.50000000"), result.realInvestmentReturn?.cumulativeRealReturnPct)
    }

    @Test
    fun nonZeroInflationRestatesContributionsAndReducesRealGain() {
        val investment = account("investment")
        val balances = listOf(balance(investment.id, opening = 1_000_000, entries = 0))
        val changes =
            monthlyChanges.map {
                if (it.month == YearMonth.of(2026, 1)) it.copy(changePct = BigDecimal("10.0")) else it
            }

        val result =
            V2WealthModels.buildInflationSnapshot(
                accounts = listOf(investment),
                balances = balances,
                currencies = listOf(egp),
                assets = emptyList(),
                transactions = emptyList(),
                prices = emptyList(),
                fxHistory = emptyList(),
                statsEntries = emptyList(),
                holdings = emptyList(),
                now = now,
                monthlyChanges = changes,
            )

        assertEquals(1_100_000L, result.realInvestmentReturn?.inflationAdjustedContributionsMinor)
        assertEquals(-100_000L, result.realInvestmentReturn?.realGainMinor)
        assertEquals(BigDecimal("-9.09090909"), result.realInvestmentReturn?.cumulativeRealReturnPct)
        assertEquals(0L, result.realReturnTrend[result.realReturnTrendDates.indexOf(LocalDate.parse("2025-12-31"))])
        assertEquals(-100_000L, result.realReturnTrend.last())
    }

    private fun account(id: String) =
        AccountEntity(
            id = id,
            name = id,
            type = "INVESTMENT",
            color = "#000000",
            icon = "savings",
            defaultCurrency = "EGP",
            openingDate = "2025-01-01",
            includeInTotals = true,
            archived = false,
            sortOrder = 0,
        )

    private fun balance(
        id: String,
        opening: Long,
        entries: Long,
    ) = AccountBalanceRow(
        accountId = id,
        accountName = id,
        currency = "EGP",
        decimals = 2,
        openingMinor = opening,
        entryMinor = entries,
        egpPerUnit = "1",
        openingEgpPerUnit = "1",
    )
}
