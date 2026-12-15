// Copyright (c) 2026 Mizan contributors
package app.mizan.data.db

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountBalanceRowTest {
    @Test
    fun a_balance_with_a_rate_is_valued_in_egp() {
        val row = AccountBalanceRow("a", "Wallet", "USD", 2, 10_000, 2_500, "50", "48")

        assertTrue(row.hasRate)
        assertEquals(12_500L, row.balanceMinor)
        assertEquals(625_000L, row.currentEgpMinor)
        assertEquals(480_000L, row.openingEgpMinorOrNull(10_000))
    }

    @Test
    fun a_balance_with_no_rate_has_no_egp_value_instead_of_counting_one_to_one() {
        val row = AccountBalanceRow("a", "Wallet", "USD", 2, 10_000, 0, null, null)

        assertFalse(row.hasRate)
        assertNull(row.currentEgpMinor)
        assertNull(row.openingEgpMinorOrNull(10_000))
        assertEquals(10_000L, row.balanceMinor)
    }
}
