// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import app.mizan.data.db.AccountEntity
import app.mizan.data.db.AssetTransactionEntity
import app.mizan.data.db.FxRateEntity
import app.mizan.data.db.PriceSnapshotEntity
import app.mizan.data.db.StatsEntryRow
import app.mizan.data.db.WealthEntryRow
import app.mizan.data.repository.toDomainTrade
import app.mizan.domain.assets.AssetTransaction
import java.math.BigDecimal
import java.time.LocalDate

/**
 * What Wealth looks up by date, parsed and sorted once. The 30-day and 12-month trends ask for dozens of dates; with the
 * rows parsed here, each question is a binary search instead of another pass over every ledger entry.
 */
internal class WealthIndex(
    accounts: List<AccountEntity>,
    transactions: List<AssetTransactionEntity>,
    prices: List<PriceSnapshotEntity>,
    fxHistory: List<FxRateEntity>,
    wealthEntries: List<WealthEntryRow>,
    statsEntries: List<StatsEntryRow>,
) {
    /** Running totals by day, so the total up to any date is one lookup. */
    private class Cumulative(
        private val days: LongArray,
        private val sums: LongArray,
    ) {
        val total: Long get() = if (sums.isEmpty()) 0L else sums.last()

        fun through(day: LocalDate): Long {
            val count = upperBound(days, day.toEpochDay())
            return if (count == 0) 0L else sums[count - 1]
        }
    }

    private class Rates(
        val days: LongArray,
        val values: Array<BigDecimal>,
    )

    private class Quotes(
        val times: LongArray,
        val rows: List<PriceSnapshotEntity>,
    )

    private val openingDates: Map<String, LocalDate> = accounts.associate { it.id to LocalDate.parse(it.openingDate) }
    private val tradesByAsset: Map<String, List<AssetTransaction>> =
        transactions
            .filter { it.deletedAt == null }
            .mapNotNull { runCatching { it.toDomainTrade() }.getOrNull() }
            .groupBy { it.assetId }
            .mapValues { (_, trades) -> trades.sortedBy { it.date } }
    private val quotesByKey: Map<String, Quotes> =
        prices.groupBy { it.key }.mapValues { (_, rows) ->
            val sorted = rows.sortedBy { it.asOf }
            Quotes(LongArray(sorted.size) { sorted[it].asOf }, sorted)
        }
    private val ratesByCurrency: Map<String, Rates> =
        fxHistory.groupBy { it.currency }.mapValues { (_, rows) ->
            val sorted = rows.sortedBy { it.date }
            Rates(
                LongArray(sorted.size) { LocalDate.parse(sorted[it].date).toEpochDay() },
                Array(sorted.size) { BigDecimal(sorted[it].egpPerUnit) },
            )
        }
    private val entryTotals: Map<Pair<String, String>, Cumulative> =
        wealthEntries
            .groupBy { it.accountId to it.currency }
            .mapValues { (_, rows) -> cumulative(rows.map { LocalDate.parse(it.bookedDate).toEpochDay() to it.amountMinor }) }
    private val statsTotals: Map<String, Cumulative> =
        statsEntries
            .groupBy { it.accountId }
            .mapValues { (_, rows) -> cumulative(rows.map { LocalDate.parse(it.bookedDate).toEpochDay() to it.baseMinor }) }

    /** Entries of the new per-currency ledger exist, so balances are replayed from them. */
    val hasWealthEntries: Boolean = wealthEntries.isNotEmpty()

    /** Only the older base-currency entries exist. */
    val usesLegacyEntries: Boolean = wealthEntries.isEmpty() && statsEntries.isNotEmpty()

    fun openingDate(accountId: String): LocalDate? = openingDates[accountId]

    /** The live trades of an asset, oldest first. */
    fun trades(assetId: String): List<AssetTransaction> = tradesByAsset[assetId].orEmpty()

    /** The newest quote for [key] at or before [limitMillis]. */
    fun quote(
        key: String,
        limitMillis: Long,
    ): PriceSnapshotEntity? {
        val quotes = quotesByKey[key] ?: return null
        val count = upperBound(quotes.times, limitMillis)
        return if (count == 0) null else quotes.rows[count - 1]
    }

    /** EGP per unit on or before [date], one for EGP, null when the currency has no rate that early. */
    fun rate(
        currency: String,
        date: LocalDate,
    ): BigDecimal? {
        if (currency == "EGP") return BigDecimal.ONE
        val rates = ratesByCurrency[currency] ?: return null
        val count = upperBound(rates.days, date.toEpochDay())
        return if (count == 0) null else rates.values[count - 1]
    }

    fun entriesThrough(
        accountId: String,
        currency: String,
        date: LocalDate,
    ): Long = entryTotals[accountId to currency]?.through(date) ?: 0L

    fun statsThrough(
        accountId: String,
        date: LocalDate,
    ): Long = statsTotals[accountId]?.through(date) ?: 0L

    /** Everything in the account's older entries after [date]. */
    fun statsAfter(
        accountId: String,
        date: LocalDate,
    ): Long = Math.subtractExact(statsTotals[accountId]?.total ?: 0L, statsThrough(accountId, date))

    private companion object {
        fun cumulative(rows: List<Pair<Long, Long>>): Cumulative {
            val sorted = rows.sortedBy { it.first }
            val days = LongArray(sorted.size) { sorted[it].first }
            val sums = LongArray(sorted.size)
            var running = 0L
            sorted.forEachIndexed { index, row ->
                running = Math.addExact(running, row.second)
                sums[index] = running
            }
            return Cumulative(days, sums)
        }

        /** How many of the sorted [values] are at or before [limit]. */
        fun upperBound(
            values: LongArray,
            limit: Long,
        ): Int {
            var low = 0
            var high = values.size
            while (low < high) {
                val middle = (low + high) ushr 1
                if (values[middle] <= limit) low = middle + 1 else high = middle
            }
            return low
        }
    }
}
