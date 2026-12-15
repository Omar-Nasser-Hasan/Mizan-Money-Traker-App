// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.stats

data class PaymentSourceReconciliation(
    val cashMinor: Long,
    val bankMinor: Long,
    val creditOwedMinor: Long,
    val unallocatedMinor: Long,
)

object PaymentSourceBalancesCalculator {
    /** Compares signed ledger balances with the tracker's Cash + Bank − Card owed. */
    fun reconcile(
        includedLedgerNetMinor: Long,
        cashMinor: Long,
        bankMinor: Long,
        creditOwedMinor: Long,
    ): PaymentSourceReconciliation {
        require(creditOwedMinor >= 0) { "Credit card amount owed cannot be negative" }
        val classified = Math.subtractExact(Math.addExact(cashMinor, bankMinor), creditOwedMinor)
        return PaymentSourceReconciliation(
            cashMinor = cashMinor,
            bankMinor = bankMinor,
            creditOwedMinor = creditOwedMinor,
            unallocatedMinor = Math.subtractExact(includedLedgerNetMinor, classified),
        )
    }
}
