// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.system.measureTimeMillis

class StatsTest {
    private val april = Period(LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30))
    private val rows =
        listOf(
            StatRecord("i", LocalDate.of(2026, 4, 2), StatKind.INCOME, 10_000, "cash"),
            StatRecord("e", LocalDate.of(2026, 4, 3), StatKind.EXPENSE, -2_500, "cash", "food", "shop", setOf("home")),
            StatRecord("x", LocalDate.of(2026, 4, 4), StatKind.TRANSFER, -500, "cash"),
        )

    @Test fun income_expense_and_cashflow_use_kind_only() {
        val result = StatsEngine.cashFlow(rows, april)
        assertEquals(10_000, result.incomeMinor)
        assertEquals(2_500, result.expenseMinor)
        assertEquals(7_500, result.netMinor)
    }

    @Test fun adjustment_kind_is_other_and_never_enters_cashflow_stats() {
        val adjustment = StatRecord("fix", LocalDate.of(2026, 4, 4), StatKind.fromLedgerKind("ADJUSTMENT"), 900_000, "cash")
        assertEquals(StatKind.OTHER, adjustment.kind)
        assertEquals(
            app.mizan.domain.stats
                .CashFlow(0L, 0L),
            StatsEngine.cashFlow(listOf(adjustment), april),
        )
    }

    @Test fun compare_caps_and_cashflow_sign_flip_uses_absolute_change() {
        assertEquals(99_900L, compare(2_000, 1).percentBasisPoints)
        assertNull(compare(-1_000, 1_000, cashFlow = true).percentBasisPoints)
    }

    @Test fun labels_overlap_and_previous_period_is_same_elapsed_length() {
        assertEquals(2_500L, StatsEngine.byLabel(rows, april)["home"])
        assertEquals(Period(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 30)), StatPeriods.previous(april, PeriodShape.MONTH))
    }

    @Test fun month_to_date_previous_starts_at_previous_month_start() {
        val octoberToDate = Period(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 16))

        assertEquals(Period(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 16)), StatPeriods.previous(octoberToDate, PeriodShape.MONTH))
    }

    @Test fun report_uses_elapsed_days_and_record_counts() {
        val result = StatsEngine.report(rows, Period(LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 5)))

        assertEquals(1, result.incomeCount)
        assertEquals(1, result.expenseCount)
        assertEquals(2_000L, result.averageIncomePerDay)
        assertEquals(500L, result.averageExpensePerDay)
    }

    @Test fun compare_rounds_half_up_not_down() {
        // (1_000_150 - 1_000_000) / 1_000_000 = 1.5 basis points: truncation gives 1, HALF_UP gives 2.
        assertEquals(2L, compare(1_000_150, 1_000_000).percentBasisPoints)
        assertEquals(-2L, compare(999_850, 1_000_000).percentBasisPoints)
    }

    @Test fun averages_round_half_up_not_down() {
        val report =
            CashFlowReport(CashFlow(incomeMinor = 5, expenseMinor = 7), incomeCount = 2, expenseCount = 2, elapsedDays = 2)
        assertEquals(3L, report.averageIncomePerDay)
        assertEquals(4L, report.averageExpensePerDay)
        assertEquals(3L, report.averageIncomePerRecord)
        assertEquals(4L, report.averageExpensePerRecord)
    }

    @Test fun weekday_profile_divides_by_how_often_each_weekday_occurs() {
        val through = LocalDate.of(2026, 4, 30)
        val from = through.minusDays(89)
        // 90 days hold 13 of the weekday the window starts on and 12 of the weekday after the last day.
        val thirteen = generateSequence(from) { it.plusDays(1) }.first { it.dayOfWeek == from.dayOfWeek }
        val twelve = generateSequence(from) { it.plusDays(1) }.first { it.dayOfWeek == through.dayOfWeek.plus(1) }
        val rows =
            listOf(
                StatRecord("a", thirteen, StatKind.EXPENSE, -1_300, "cash"),
                StatRecord("b", twelve, StatKind.EXPENSE, -1_200, "cash"),
            )
        val profile = StatsEngine.weekdayProfile(rows, through)
        assertEquals(100L, profile[thirteen.dayOfWeek])
        assertEquals(100L, profile[twelve.dayOfWeek])
    }

    @Test fun compare_does_not_overflow_for_large_minor_values() {
        assertEquals(10_000L, compare(Long.MAX_VALUE, Long.MAX_VALUE / 2).percentBasisPoints)
    }

    @Test fun one_period_produces_the_same_change_everywhere() {
        val current = StatsEngine.cashFlow(rows, april).netMinor
        val previous = StatsEngine.cashFlow(rows, StatPeriods.previous(april, PeriodShape.MONTH)).netMinor

        assertEquals(compare(current, previous, cashFlow = true), compare(current, previous, cashFlow = true))
    }

    @Test fun fifty_thousand_records_aggregate_within_the_stats_budget() {
        val records =
            List(50_000) { index ->
                StatRecord(
                    "$index",
                    LocalDate.of(2026, 4, 1).plusDays((index % 30).toLong()),
                    if (index % 3 == 0) StatKind.INCOME else StatKind.EXPENSE,
                    if (index % 3 == 0) 1_000L else -100L,
                    "account-${index % 3}",
                    "category-${index % 8}",
                )
            }
        val elapsed =
            measureTimeMillis {
                StatsEngine.cashFlow(records, april)
                StatsEngine.dailyCashFlow(records, april)
                StatsEngine.byCategory(records, april)
                StatsEngine.report(records, april)
            }

        assertTrue("50k stats aggregation took ${elapsed}ms", elapsed < 500L)
    }

    @Test fun year_to_date_previous_is_the_same_days_of_last_year() {
        val ytd = Period(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 15))

        assertEquals(Period(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 15)), StatPeriods.previous(ytd, PeriodShape.YEAR))
    }

    @Test fun a_day_or_week_starting_on_the_first_is_not_treated_as_a_month() {
        val day = Period(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 1))
        val week = Period(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 7))

        assertEquals(Period(LocalDate.of(2026, 7, 31), LocalDate.of(2026, 7, 31)), StatPeriods.previous(day, PeriodShape.DAY))
        assertEquals(Period(LocalDate.of(2026, 7, 25), LocalDate.of(2026, 7, 31)), StatPeriods.previous(week, PeriodShape.WEEK))
    }

    @Test fun a_custom_range_starting_on_the_first_is_the_same_length_just_before() {
        val custom = Period(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 31))

        assertEquals(Period(LocalDate.of(2025, 10, 3), LocalDate.of(2025, 12, 31)), StatPeriods.previous(custom, PeriodShape.CUSTOM))
    }

    @Test fun a_long_month_to_date_is_clamped_to_the_shorter_previous_month() {
        val march = Period(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31))

        assertEquals(Period(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28)), StatPeriods.previous(march, PeriodShape.MONTH))
    }
}
