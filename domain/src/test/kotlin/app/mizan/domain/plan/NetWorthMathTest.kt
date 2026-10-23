// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class NetWorthMathTest {
    @Test
    fun `period percent change reports total increase and decrease`() {
        assertEquals(BigDecimal("25.00"), NetWorthMath.percentChange(100_000, 125_000))
        assertEquals(BigDecimal("-25.00"), NetWorthMath.percentChange(100_000, 75_000))
    }

    @Test
    fun `period percent change avoids overflow for extreme valid balances`() {
        assertEquals(BigDecimal("0.00"), NetWorthMath.percentChange(Long.MAX_VALUE, Long.MAX_VALUE))
    }

    @Test
    fun `period percent change is unavailable when starting net worth is zero or negative`() {
        assertNull(NetWorthMath.percentChange(0, 100_000))
        assertNull(NetWorthMath.percentChange(-100_000, -50_000))
    }
}
