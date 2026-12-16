// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import app.mizan.data.db.AccountBalanceRow
import app.mizan.data.db.AccountEntity
import app.mizan.data.db.AssetEntity
import app.mizan.data.db.AssetTransactionEntity
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.db.FxRateEntity
import app.mizan.data.db.PriceSnapshotEntity
import app.mizan.data.db.WealthEntryRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant

class V2WealthModelsAssetTest {
    private val now = Instant.parse("2026-10-05T12:00:00Z")
    private val egp = CurrencyEntity("EGP", "Egyptian pound", "E£", 2, true)
    private val usd = CurrencyEntity("USD", "US dollar", "$", 2, true)
    private val cash =
        AccountEntity("cash", "Cash", "CASH", "#000000", "payments", "EGP", "2025-01-01", true, false, 0)

    private fun stock(
        id: String,
        currency: String,
    ) = AssetEntity(id, "Stock $id", "STOCK", id, currency, "SHARE", "0", false, 0L, 0L)

    private fun trade(
        id: String,
        assetId: String,
        kind: String,
        date: String,
        quantity: String,
        total: Long,
    ) = AssetTransactionEntity(id, assetId, kind, date, quantity, "100", 0, total)

    private fun quote(
        assetId: String,
        currency: String,
        price: String,
    ) = PriceSnapshotEntity("MANUAL:$assetId", assetId, price, currency, now.toEpochMilli() - 3_600_000, "Manual", true)

    private fun balance(
        currency: String = "EGP",
        opening: Long = 0,
        entries: Long = 0,
        rate: String? = "1",
    ) = AccountBalanceRow("cash", "Cash", currency, 2, opening, entries, rate, rate)

    private fun build(
        assets: List<AssetEntity>,
        trades: List<AssetTransactionEntity>,
        prices: List<PriceSnapshotEntity>,
        fx: List<FxRateEntity> = emptyList(),
        balances: List<AccountBalanceRow> = listOf(balance(opening = 100_000)),
    ) = V2WealthModels.build(listOf(cash), balances, listOf(egp, usd), assets, trades, prices, fx, emptyList(), now)

    @Test fun `a holding priced in a currency with no rate is not counted one to one`() {
        val asset = stock("us", "USD")
        val snapshot =
            build(
                listOf(asset),
                listOf(trade("b", "us", "BUY", "2026-09-01", "10", 100_000)),
                listOf(quote("us", "USD", "120")),
            )
        val position = snapshot.positions.single()
        assertFalse(position.hasRate)
        assertTrue(position.noRate)
        assertEquals(0L, position.valueEgpMinor)
        assertEquals(0L, position.costEgpMinor)
        assertEquals(0L, position.unrealizedEgpMinor)
        assertEquals(setOf("USD"), snapshot.noRateCurrencies)
        assertEquals(100_000L, snapshot.summary.netWorthEgpMinor)
    }

    @Test fun `a holding with a rate is valued and flagged no more`() {
        val asset = stock("us", "USD")
        val snapshot =
            build(
                listOf(asset),
                listOf(trade("b", "us", "BUY", "2026-09-01", "10", 100_000)),
                listOf(quote("us", "USD", "120")),
                fx = listOf(FxRateEntity("2026-10-01", "USD", "50", "test", 1L)),
            )
        assertTrue(snapshot.positions.single().hasRate)
        assertTrue(snapshot.noRateCurrencies.isEmpty())
        assertEquals(6_000_000L + 100_000L, snapshot.summary.netWorthEgpMinor)
    }

    @Test fun `a sale backdated before its purchase leaves that holding out instead of crashing`() {
        val asset = stock("eg", "EGP")
        val snapshot =
            build(
                listOf(asset),
                listOf(
                    trade("b", "eg", "BUY", "2026-09-10", "10", 100_000),
                    trade("s", "eg", "SELL", "2026-09-01", "5", 60_000),
                ),
                listOf(quote("eg", "EGP", "12")),
            )
        assertEquals(listOf("Stock eg"), snapshot.inconsistentAssets)
        assertEquals(0L, snapshot.summary.holdingsEgpMinor)
    }

    @Test fun `the trend and the inflation views also survive a bad history`() {
        val asset = stock("eg", "EGP")
        val trades =
            listOf(
                trade("b", "eg", "BUY", "2026-09-10", "10", 100_000),
                trade("s", "eg", "SELL", "2026-09-01", "5", 60_000),
            )
        val trend =
            V2WealthModels.buildNetWorthTrend(
                listOf(cash),
                listOf(balance(opening = 100_000)),
                listOf(egp),
                listOf(asset),
                trades,
                listOf(quote("eg", "EGP", "12")),
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
                now,
            )
        assertEquals(31, trend.second.size)
    }

    @Test fun `the card of a foreign balance shows the rate its value uses, such as a pinned one`() {
        val wallet = cash.copy(type = "CASH")
        val snapshot =
            V2WealthModels.build(
                listOf(wallet),
                listOf(balance(currency = "USD", opening = 100_00, rate = "55")),
                listOf(egp, usd),
                emptyList(),
                emptyList(),
                emptyList(),
                listOf(FxRateEntity("2026-10-05", "USD", "50", "test", 1L)),
                emptyList(),
                now,
            )
        val position = snapshot.otherCurrencies.single()
        assertEquals(BigDecimal("55"), position.currentRate)
        assertEquals(550_000L, position.currentValueEgpMinor)
    }

    @Test fun `the trend replays entries by date from the index`() {
        val entries =
            listOf(
                WealthEntryRow("2026-09-20", "cash", "EGP", 50_000),
                WealthEntryRow("2026-10-01", "cash", "EGP", -20_000),
            )
        val trend =
            V2WealthModels.buildNetWorthTrend(
                listOf(cash),
                listOf(balance(opening = 100_000, entries = 30_000)),
                listOf(egp),
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
                now,
                entries,
            )
        val byDate = trend.first.zip(trend.second).toMap()
        assertEquals(100_000L, byDate.getValue(java.time.LocalDate.parse("2026-09-19")))
        assertEquals(150_000L, byDate.getValue(java.time.LocalDate.parse("2026-09-20")))
        assertEquals(150_000L, byDate.getValue(java.time.LocalDate.parse("2026-09-30")))
        assertEquals(130_000L, byDate.getValue(java.time.LocalDate.parse("2026-10-01")))
        assertEquals(130_000L, trend.second.last())
    }
}
