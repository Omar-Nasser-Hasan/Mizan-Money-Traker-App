// Copyright (c) 2026 Mizan contributors
package app.mizan.data.inflation

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.mizan.domain.inflation.InvestmentCashFlow
import app.mizan.domain.inflation.MonthlyInflationChange
import app.mizan.domain.inflation.RealInvestmentReturn
import app.mizan.domain.inflation.RealInvestmentReturnCalculator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.math.BigDecimal
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

data class InflationHistory(
    val monthlyChanges: List<MonthlyInflationChange>,
    val fetchedAtMillis: Long,
) {
    val throughMonth: YearMonth get() = monthlyChanges.last().month
}

private val Context.inflationDataStore by preferencesDataStore("mizan_inflation")

/** CAPMAS series cache and entry point for backend real-return calculations. */
@Singleton
class InflationRepository
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val provider: CapmasUrbanCpiProvider,
        private val clock: Clock,
    ) {
        private val store = context.inflationDataStore
        private val refreshMutex = Mutex()

        fun observeHistory(): Flow<InflationHistory?> =
            store.data.map { preferences -> preferences[HISTORY_KEY]?.let(::decodeHistory) }.distinctUntilChanged { old, new ->
                when {
                    old == null || new == null -> old == new
                    else -> sameCpiValues(old.monthlyChanges, new.monthlyChanges)
                }
            }

        suspend fun history(): InflationHistory? = store.data.first()[HISTORY_KEY]?.let(::decodeHistory)

        suspend fun refreshIfStale(): Result<Unit> =
            refreshMutex.withLock {
                val cached = history()
                val now = clock.millis()
                val saved = store.data.first()
                val lastChecked = saved[LAST_CHECKED_KEY] ?: cached?.fetchedAtMillis ?: 0L
                if (!InflationRefreshPolicy.due(now, lastChecked, saved[LAST_FAILED_KEY], cached != null)) {
                    return@withLock Result.success(Unit)
                }
                refreshLocked()
            }

        suspend fun refresh(): Result<Unit> = refreshMutex.withLock { refreshLocked() }

        /** Amounts must be EGP minor units, with contributions as paid-in and external distributions as received. */
        suspend fun calculateRealReturn(
            cashFlows: List<InvestmentCashFlow>,
            currentValueEgpMinor: Long,
            valuationDate: LocalDate,
        ): RealInvestmentReturn? =
            withContext(Dispatchers.Default) {
                val cached = history() ?: return@withContext null
                RealInvestmentReturnCalculator.calculate(
                    cashFlows = cashFlows,
                    currentValueMinor = currentValueEgpMinor,
                    valuationDate = valuationDate,
                    monthlyChanges = cached.monthlyChanges,
                )
            }

        private suspend fun refreshLocked(): Result<Unit> =
            withContext(Dispatchers.IO) {
                val outcome =
                    runCatching {
                        val changes = provider.fetch()
                        validateFreshness(changes)
                        val fetchedAt = clock.millis()
                        val cached = history()
                        store.edit { preferences ->
                            preferences[LAST_CHECKED_KEY] = fetchedAt
                            preferences.remove(LAST_FAILED_KEY)
                            if (cached == null || !sameCpiValues(cached.monthlyChanges, changes)) {
                                preferences[HISTORY_KEY] = encodeHistory(InflationHistory(changes, fetchedAt))
                            }
                        }
                        Unit
                    }
                val failure = outcome.exceptionOrNull()
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                // A failed attempt is remembered, so opening Wealth does not retry the fetch again and again.
                if (failure != null) store.edit { it[LAST_FAILED_KEY] = clock.millis() }
                outcome
            }

        private fun validateFreshness(changes: List<MonthlyInflationChange>) {
            val currentMonth = YearMonth.now(clock.withZone(CAIRO))
            val latestMonth = changes.lastOrNull()?.month ?: error("CAPMAS CPI history is empty.")
            check(!latestMonth.isAfter(currentMonth)) { "CAPMAS CPI series contains a future month." }
            check(!latestMonth.isBefore(currentMonth.minusMonths(MAX_RELEASE_LAG_MONTHS))) {
                "CAPMAS urban CPI data is more than two reference months behind."
            }
        }

        private companion object {
            val HISTORY_KEY = stringPreferencesKey("capmas_urban_cpi_history_v1")
            val LAST_CHECKED_KEY =
                androidx.datastore.preferences.core
                    .longPreferencesKey("capmas_urban_cpi_last_checked_v1")
            val LAST_FAILED_KEY =
                androidx.datastore.preferences.core
                    .longPreferencesKey("capmas_urban_cpi_last_failed_v1")
            const val MAX_RELEASE_LAG_MONTHS = 2L
            val CAIRO: ZoneId = ZoneId.of("Africa/Cairo")

            fun encodeHistory(history: InflationHistory): String =
                buildJsonObject {
                    put("fetchedAtMillis", history.fetchedAtMillis)
                    put(
                        "monthlyChanges",
                        buildJsonArray {
                            history.monthlyChanges.forEach { change ->
                                add(
                                    buildJsonObject {
                                        put("month", change.month.toString())
                                        put("changePct", change.changePct.toPlainString())
                                    },
                                )
                            }
                        },
                    )
                }.toString()

            fun decodeHistory(encoded: String): InflationHistory? =
                runCatching {
                    val root =
                        kotlinx.serialization.json.Json
                            .parseToJsonElement(encoded)
                            .jsonObject
                    val changes =
                        root.getValue("monthlyChanges").jsonArray.map { item ->
                            val row = item.jsonObject
                            MonthlyInflationChange(
                                month = YearMonth.parse(row.getValue("month").jsonPrimitive.content),
                                changePct = BigDecimal(row.getValue("changePct").jsonPrimitive.content),
                            )
                        }
                    require(changes.isNotEmpty())
                    require(changes.zipWithNext().all { (first, second) -> first.month.plusMonths(1) == second.month })
                    InflationHistory(
                        changes,
                        root
                            .getValue("fetchedAtMillis")
                            .jsonPrimitive.content
                            .toLong(),
                    )
                }.getOrNull()
        }
    }

/** Decides whether the CPI series is fetched now: when it is older than 30 days, but not within a day of a failed attempt. */
internal object InflationRefreshPolicy {
    val CACHE_MAX_AGE: Duration = Duration.ofDays(30)
    val FAILURE_BACKOFF: Duration = Duration.ofHours(24)

    fun due(
        now: Long,
        lastCheckedMillis: Long,
        lastFailedMillis: Long?,
        hasCache: Boolean,
    ): Boolean {
        if (lastFailedMillis != null && now >= lastFailedMillis && now - lastFailedMillis < FAILURE_BACKOFF.toMillis()) return false
        return !(hasCache && now >= lastCheckedMillis && now - lastCheckedMillis < CACHE_MAX_AGE.toMillis())
    }
}

internal fun sameCpiValues(
    first: List<MonthlyInflationChange>,
    second: List<MonthlyInflationChange>,
): Boolean =
    first.size == second.size &&
        first.zip(second).all { (left, right) -> left.month == right.month && left.changePct.compareTo(right.changePct) == 0 }
