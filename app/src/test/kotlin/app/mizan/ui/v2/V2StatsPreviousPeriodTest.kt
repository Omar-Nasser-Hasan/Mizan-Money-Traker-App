// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import app.mizan.data.db.StatsRecordRow
import app.mizan.domain.stats.Period
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class V2StatsPreviousPeriodTest {
    @Test
    fun previousPeriodIsAlignedByDayAndHoldsItsLastValueWhereItIsShorter() {
        val rows =
            listOf(
                record("current-income", "2026-03-03", "INCOME", 20L),
                record("prior-income", "2026-02-05", "INCOME", 100L),
                record("prior-expense", "2026-02-20", "EXPENSE", -30L),
            )
        val snapshot =
            StatsSnapshot.create(
                rows = rows,
                entries = emptyList(),
                balances = emptyList(),
                rates = emptyList(),
                accounts = emptyList(),
                categoriesRef = emptyList(),
                labelsRef = emptyList(),
                payeesRef = emptyList(),
                assets = emptyList(),
                trades = emptyList(),
                prices = emptyList(),
                currencies = emptyList(),
                debts = emptyList(),
                period = Period(LocalDate.parse("2026-03-01"), LocalDate.parse("2026-03-10")),
                previous = Period(LocalDate.parse("2026-02-01"), LocalDate.parse("2026-02-10")),
                lastYear = Period(LocalDate.parse("2025-03-01"), LocalDate.parse("2025-03-10")),
                accountFilter = null,
                fullPrevious = Period(LocalDate.parse("2026-02-01"), LocalDate.parse("2026-02-28")),
                fullLastYear = Period(LocalDate.parse("2025-03-01"), LocalDate.parse("2025-03-31")),
                chartDays = 31,
            )

        val current = snapshot.series("Cash flow")[0]
        val previous = snapshot.series("Cash flow")[1]
        assertEquals(10, current.size)
        assertEquals(20L, current.last())
        assertEquals(31, previous.size)
        assertEquals(0L, previous.first())
        assertEquals(100L, previous[4])
        assertEquals(100L, previous[18])
        assertEquals(70L, previous[19])
        assertEquals(70L, previous[27])
        assertEquals(70L, previous.last())
    }

    private fun record(
        id: String,
        date: String,
        kind: String,
        baseMinor: Long,
    ) = StatsRecordRow(id, date, kind, baseMinor, "account", null, null, "", null, null)
}
