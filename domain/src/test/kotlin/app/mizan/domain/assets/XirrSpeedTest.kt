// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.assets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class XirrSpeedTest {
    private fun flow(
        date: String,
        amount: String,
    ) = XirrCashFlow(LocalDate.parse(date), BigDecimal(amount))

    private val datasets =
        listOf(
            listOf(flow("2026-01-01", "-1000"), flow("2027-01-01", "1100")),
            listOf(flow("2024-01-15", "-5000"), flow("2024-07-01", "-2500"), flow("2025-03-10", "900"), flow("2026-06-30", "9100")),
            listOf(flow("2025-05-01", "-100000"), flow("2025-06-15", "-100000"), flow("2025-12-01", "150000"), flow("2026-01-20", "70000")),
            listOf(flow("2026-01-01", "-1000"), flow("2026-03-01", "400")),
            listOf(flow("2020-01-01", "-100"), flow("2026-01-01", "1000")),
        )

    @Test fun `new xirr stays within one basis point of the old one`() {
        datasets.forEach { flows ->
            val old = LegacyXirr.calculate(flows)
            val new = Xirr.calculate(flows)
            assertNotNull(old)
            assertNotNull(new)
            assertTrue("old=$old new=$new", old!!.subtract(new!!).abs() <= BigDecimal("0.0001"))
        }
    }

    @Test fun `new xirr is much faster than the old one on a long history`() {
        val flows =
            (0 until 120).map { flow(LocalDate.parse("2020-01-01").plusDays(it * 15L).toString(), "-100") } +
                flow("2026-01-01", "15000")
        val oldStart = System.nanoTime()
        LegacyXirr.calculate(flows)
        val oldMillis = (System.nanoTime() - oldStart) / 1_000_000
        val newStart = System.nanoTime()
        Xirr.calculate(flows)
        val newMillis = (System.nanoTime() - newStart) / 1_000_000
        assertTrue("old=$oldMillis ms new=$newMillis ms", newMillis * 5 < oldMillis)
    }

    @Test fun `a cancelled calculation stops`() {
        var calls = 0
        try {
            Xirr.calculate(datasets.first()) {
                calls++
                if (calls > 5) throw IllegalStateException("cancelled")
            }
            fail("expected cancellation")
        } catch (expected: IllegalStateException) {
            assertEquals("cancelled", expected.message)
        }
    }
}
