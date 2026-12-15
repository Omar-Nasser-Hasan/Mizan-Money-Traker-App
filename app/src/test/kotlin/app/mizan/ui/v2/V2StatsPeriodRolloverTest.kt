// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import app.mizan.domain.stats.Period
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class V2StatsPeriodRolloverTest {
    private val month = PeriodState(PeriodKind.MONTH)

    @Test
    fun the_month_period_is_the_whole_calendar_month() {
        assertEquals(
            Period(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31)),
            month.toStatsPeriod(LocalDate.of(2026, 3, 10)),
        )
        assertEquals(
            Period(LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29)),
            month.toStatsPeriod(LocalDate.of(2028, 2, 1)),
        )
    }

    @Test
    fun the_month_period_moves_on_when_the_calendar_date_does() {
        val lastNight = month.toStatsPeriod(LocalDate.of(2026, 3, 31))
        val thisMorning = month.toStatsPeriod(LocalDate.of(2026, 4, 1))
        assertEquals(LocalDate.of(2026, 3, 1), lastNight.start)
        assertEquals(LocalDate.of(2026, 4, 1), thisMorning.start)
        assertEquals(LocalDate.of(2026, 4, 30), thisMorning.end)
    }
}
