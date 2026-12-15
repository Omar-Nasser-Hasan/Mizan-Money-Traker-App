// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DayAlignmentTest {
    @Test
    fun a_shorter_previous_month_holds_its_last_value_instead_of_stretching() {
        val february = (1L..28L).map { it * 100 }
        val aligned = DayAlignment.cumulativeOverDays(february, 31)
        assertEquals(31, aligned.size)
        assertEquals(100L, aligned[0])
        assertEquals(1_500L, aligned[14])
        assertEquals(2_800L, aligned[27])
        assertEquals(listOf(2_800L, 2_800L, 2_800L), aligned.takeLast(3))
    }

    @Test
    fun a_longer_previous_month_is_cut_at_the_current_length() {
        val march = (1L..31L).map { it * 10 }
        val aligned = DayAlignment.cumulativeOverDays(march, 28)
        assertEquals(28, aligned.size)
        assertEquals(280L, aligned.last())
    }

    @Test
    fun the_same_length_is_unchanged() {
        val values = listOf(5L, 7L, 9L)
        assertEquals(values, DayAlignment.cumulativeOverDays(values, 3))
    }

    @Test
    fun day_k_of_the_result_is_day_k_of_the_source() {
        val values = (0L..29L).toList()
        val aligned = DayAlignment.cumulativeOverDays(values, 31)
        (0..29).forEach { assertEquals(values[it], aligned[it]) }
    }

    @Test
    fun nothing_to_align_gives_nothing() {
        assertTrue(DayAlignment.cumulativeOverDays(emptyList(), 30).isEmpty())
        assertTrue(DayAlignment.cumulativeOverDays(listOf(1L), 0).isEmpty())
    }
}
