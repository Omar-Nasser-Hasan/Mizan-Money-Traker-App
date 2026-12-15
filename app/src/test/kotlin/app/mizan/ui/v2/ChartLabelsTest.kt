// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ChartLabelsTest {
    @Test
    fun a_ten_thousand_day_series_formats_only_the_labels_that_are_read() {
        val start = LocalDate.of(2000, 1, 1)
        val dates = (0L until 9_800L).map { start.plusDays(it) }
        var formatted = 0
        val labels =
            LazyDateLabels(dates) {
                formatted++
                it.toString()
            }
        assertEquals(9_800, labels.size)
        assertEquals(0, formatted)
        listOf(labels.first(), labels[labels.lastIndex / 2], labels.last(), labels[1234])
        assertEquals(4, formatted)
    }

    @Test
    fun chart_date_labels_read_back_the_same_text_as_eager_formatting() {
        val dates = listOf(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 2))
        assertEquals(listOf("Mar 1", "Mar 2"), chartDateLabels(dates).toList())
        assertEquals(listOf("1 Mar 2026", "2 Mar 2026"), chartPointDateLabels(dates).toList())
    }
}
