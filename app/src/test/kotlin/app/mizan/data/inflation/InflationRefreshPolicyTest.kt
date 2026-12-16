// Copyright (c) 2026 Mizan contributors
package app.mizan.data.inflation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

class InflationRefreshPolicyTest {
    private val hour = Duration.ofHours(1).toMillis()
    private val now = Duration.ofDays(100).toMillis()

    @Test fun `a stale cache is fetched`() {
        assertTrue(InflationRefreshPolicy.due(now, now - 31 * 24 * hour, null, hasCache = true))
    }

    @Test fun `a fresh cache is not fetched`() {
        assertFalse(InflationRefreshPolicy.due(now, now - 5 * 24 * hour, null, hasCache = true))
    }

    @Test fun `no cache is fetched`() {
        assertTrue(InflationRefreshPolicy.due(now, 0L, null, hasCache = false))
    }

    @Test fun `a failure backs off for a day and then retries`() {
        assertFalse(InflationRefreshPolicy.due(now, 0L, now - hour, hasCache = false))
        assertFalse(InflationRefreshPolicy.due(now, 0L, now - 23 * hour, hasCache = false))
        assertTrue(InflationRefreshPolicy.due(now, 0L, now - 25 * hour, hasCache = false))
    }
}
