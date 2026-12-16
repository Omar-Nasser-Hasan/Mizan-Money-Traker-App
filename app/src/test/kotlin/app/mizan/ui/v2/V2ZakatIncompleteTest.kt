// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import app.mizan.data.db.AccountBalanceRow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V2ZakatIncompleteTest {
    private fun balance(
        currency: String,
        rate: String?,
        minor: Long,
    ) = AccountBalanceRow("a", "Account", currency, 2, minor, 0, rate, rate)

    @Test fun `a balance with a rate is complete`() {
        assertFalse(hasUnvaluedHoldings(listOf(balance("USD", "50", 1_000)), emptyList()))
    }

    @Test fun `a non-zero balance with no rate makes the total incomplete`() {
        assertTrue(hasUnvaluedHoldings(listOf(balance("USD", null, 1_000)), emptyList()))
    }

    @Test fun `an empty bucket with no rate does not matter`() {
        assertFalse(hasUnvaluedHoldings(listOf(balance("USD", null, 0)), emptyList()))
    }
}
