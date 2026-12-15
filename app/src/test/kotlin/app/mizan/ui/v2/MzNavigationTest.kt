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
                MzNavItem("Home", "account_balance_wallet", R.string.ui_home),
                MzNavItem("Records", "receipt_long", R.string.ui_records),
                MzNavItem("Stats", "monitoring", R.string.ui_stats),
                MzNavItem("Plan", "pie_chart", R.string.ui_plan),
                MzNavItem("Wealth", "savings", R.string.ui_wealth),
            ),
            MzRootNavItems,
        )
    }
}
