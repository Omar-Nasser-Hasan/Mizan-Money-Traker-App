// Copyright (c) 2026 Mizan contributors
package app.mizan.data.inflation

import app.mizan.domain.inflation.MonthlyInflationChange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.math.BigDecimal
import java.time.YearMonth
import javax.inject.Inject

/** Reads CAPMAS's public monthly Urban Egypt headline CPI-change series. */
class CapmasUrbanCpiProvider
    constructor(
        private val client: OkHttpClient,
        private val feedUrl: String,
    ) {
        @Inject
        constructor(client: OkHttpClient) : this(client, DATA_URL)

        suspend fun fetch(): List<MonthlyInflationChange> =
            withContext(Dispatchers.IO) {
                client
                    .newCall(
                        Request
                            .Builder()
                            .url(feedUrl)
                            .get()
                            .build(),
                    ).execute()
                    .use { response ->
                        check(response.isSuccessful) { "CAPMAS CPI request failed with HTTP ${response.code}." }
                        parse(response.body.string())
                    }
            }

        internal fun parse(body: String): List<MonthlyInflationChange> {
            val root =
                kotlinx.serialization.json.Json
                    .parseToJsonElement(body)
                    .jsonObject
            check(
                root["state"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() != false,
            ) { "CAPMAS returned an unsuccessful CPI response." }
            val filters = root["data"]?.jsonArray ?: error("CAPMAS CPI response is missing its data list.")
            val urbanFilter =
                filters.singleOrNull { filter ->
                    filter.jsonObject["filterTranslations"]?.jsonArray?.any { translation ->
                        translation.jsonObject["locale"]
                            ?.jsonPrimitive
                            ?.content
                            .equals("en", ignoreCase = true) &&
                            translation.jsonObject["name"]
                                ?.jsonPrimitive
                                ?.content
                                .equals("Urban Egypt", ignoreCase = true)
                    } == true
                } ?: error("CAPMAS CPI response does not contain exactly one Urban Egypt series.")
            val observations = urbanFilter.jsonObject["data"]?.jsonArray ?: error("CAPMAS Urban Egypt series is missing observations.")
            val changes =
                observations
                    .map { observation ->
                        val values = observation.jsonObject
                        val month =
                            YearMonth.of(
                                values
                                    .getValue("year")
                                    .jsonPrimitive.content
                                    .toInt(),
                                values
                                    .getValue("month")
                                    .jsonPrimitive.content
                                    .toInt(),
                            )
                        MonthlyInflationChange(
                            month = month,
                            changePct =
                                normalizeKnownSourceErratum(
                                    month,
                                    BigDecimal(values.getValue("value").jsonPrimitive.content),
                                ),
                        )
                    }.sortedBy { it.month }

            require(changes.isNotEmpty()) { "CAPMAS returned an empty Urban Egypt CPI series." }
            require(changes.map { it.month }.distinct().size == changes.size) { "CAPMAS returned duplicate Urban Egypt CPI months." }
            require(changes.all { it.changePct > BigDecimal("-100") }) { "CAPMAS returned an invalid Urban Egypt CPI rate." }
            require(changes.zipWithNext().all { (first, second) -> first.month.plusMonths(1) == second.month }) {
                "CAPMAS Urban Egypt CPI history has a missing month."
            }
            return changes
        }

        /**
         * CAPMAS's monthly-change endpoint currently returns the annual 5.6% figure for June 2020.
         * The published Urban CPI month-on-month rate for that month is 0.1%; keeping 5.6 here would
         * incorrectly compound a year-over-year rate as a single month's inflation.
         */
        private fun normalizeKnownSourceErratum(
            month: YearMonth,
            value: BigDecimal,
        ): BigDecimal =
            if (month == YearMonth.of(2020, 6) && value.compareTo(BigDecimal("5.6")) == 0) {
                BigDecimal("0.1")
            } else {
                value
            }

        private companion object {
            const val DATA_URL =
                "https://www.capmas.gov.eg:8080/api/Indicator/IndicatorFilter?IndicatorId=2268&SubSubjectId=13"
        }
    }
