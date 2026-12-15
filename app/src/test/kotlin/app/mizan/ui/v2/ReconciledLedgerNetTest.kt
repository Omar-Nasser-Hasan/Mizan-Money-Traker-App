// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import app.mizan.data.db.AccountBalanceRow
import app.mizan.data.db.AccountEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class ReconciledLedgerNetTest {
    @Test
    fun only_reconciled_accounts_count_and_card_debt_is_negative() {
        val accounts =
            listOf(
                account("cash", "CASH", reconciled = true, includeInTotals = false),
                account("card", "CREDIT_CARD", reconciled = true),
                account("fund", "INVESTMENT", reconciled = false),
                account("old", "BANK", reconciled = true, archived = true),
            )
        val balances = listOf(row("cash", 10_000), row("card", -3_000), row("fund", 90_000), row("old", 7_000))

        assertEquals(7_000L, reconciledLedgerNet(balances, accounts))
    }

    private fun account(
        id: String,
        type: String,
        reconciled: Boolean,
        includeInTotals: Boolean = true,
        archived: Boolean = false,
    ) = AccountEntity(
        id = id,
        name = id,
        type = type,
        color = "#3A924F",
        icon = "wallet",
        defaultCurrency = "EGP",
        openingDate = "2026-01-01",
        includeInTotals = includeInTotals,
        archived = archived,
        sortOrder = 0,
        includeInSourceReconciliation = reconciled,
    )

    private fun row(
        accountId: String,
        openingMinor: Long,
    ) = AccountBalanceRow(accountId, accountId, "EGP", 2, openingMinor, 0, "1", "1")
}
