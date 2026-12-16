// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class V2PricesStaleTest {
    private fun hoursAgo(hours: Long) = Instant.now().minus(Duration.ofHours(hours)).toEpochMilli()

    @Test fun `a price a few hours old is not stale`() {
        assertFalse(isStale(hoursAgo(3)))
        assertFalse(isStale(hoursAgo(23)))
    }

    @Test fun `a price a day old is stale`() {
        assertTrue(isStale(hoursAgo(25)))
    }
}
