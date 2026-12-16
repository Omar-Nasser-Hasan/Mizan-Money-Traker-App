// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mizan.ui.v2.theme.MizanTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** A chart inside a scrolling page: vertical swipes scroll the page, horizontal drags and long presses inspect. */
@RunWith(AndroidJUnit4::class)
class ChartGestureInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    private val start = LocalDate.of(2026, 3, 1)
    private val dates = (0L until 30L).map { start.plusDays(it) }
    private val values = (0L until 30L).map { it * 1_000 }

    private fun setPage(scroll: androidx.compose.foundation.ScrollState) {
        compose.setContent {
            MizanTheme {
                Column(Modifier.verticalScroll(scroll)) {
                    Spacer(Modifier.height(40.dp))
                    MzLineChart(
                        values,
                        Modifier.fillMaxWidth().testTag("chart"),
                        chartHeight = 400.dp,
                        hideAmounts = false,
                        pointLabels = chartPointDateLabels(dates),
                        xAxisLabels = chartDateLabels(dates),
                    )
                    Spacer(Modifier.height(1_600.dp))
                }
            }
        }
    }

    @Test
    fun a_vertical_swipe_on_the_chart_scrolls_the_page_and_selects_nothing() {
        val scroll = androidx.compose.foundation.ScrollState(0)
        setPage(scroll)
        compose.onNodeWithTag("chart").performTouchInput { swipeUp() }
        compose.waitForIdle()
        assertTrue("page should have scrolled, was ${scroll.value}", scroll.value > 0)
        compose.onNodeWithText("2026", substring = true).assertDoesNotExist()
    }

    @Test
    fun a_horizontal_drag_on_the_chart_inspects_a_point_and_does_not_scroll() {
        val scroll = androidx.compose.foundation.ScrollState(0)
        setPage(scroll)
        compose.onNodeWithTag("chart").performTouchInput {
            down(center)
            repeat(6) { moveBy(Offset(30f, 0f)) }
        }
        compose.onNodeWithText("Mar 2026", substring = true).assertExists()
        assertEquals(0, scroll.value)
    }

    @Test
    fun a_long_press_on_the_chart_inspects_a_point() {
        val scroll = androidx.compose.foundation.ScrollState(0)
        setPage(scroll)
        compose.onNodeWithTag("chart").performTouchInput {
            down(center)
            advanceEventTime(800)
            moveBy(Offset(20f, 0f))
        }
        compose.onNodeWithText("Mar 2026", substring = true).assertExists()
    }
}
