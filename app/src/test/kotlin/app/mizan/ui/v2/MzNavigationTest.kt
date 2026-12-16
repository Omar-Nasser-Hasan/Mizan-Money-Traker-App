// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import app.mizan.R
import org.junit.Assert.assertEquals
import org.junit.Test

class MzNavigationTest {
    @Test
    fun `bottom navigation matches the approved mizan home labels and icon ligatures`() {
        assertEquals(
            listOf(
                MizanNavItem("Home", "account_balance_wallet", R.string.ui_home),
                MizanNavItem("Records", "receipt_long", R.string.ui_records),
                MizanNavItem("Stats", "monitoring", R.string.ui_stats),
                MizanNavItem("Plan", "pie_chart", R.string.ui_plan),
                MizanNavItem("Wealth", "savings", R.string.ui_wealth),
            ),
            MizanNavItems,
        )
    }
}
