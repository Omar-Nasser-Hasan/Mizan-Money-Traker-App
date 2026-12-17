// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.stats

import app.mizan.domain.money.MoneyMath
import java.math.BigDecimal

/** Today's EGP per unit of a currency and the currency's minor-unit decimals. */
data class CurrencyRate(
    val egpPerUnit: BigDecimal,
    val decimals: Int,
)

data class PaymentSourceReconciliation(
    /** EGP value of all Cash at today's rates; currencies without a rate are left out. */
    val cashEgpMinor: Long,
    val bankEgpMinor: Long,
    val creditOwedMinor: Long,
    /** Included ledger money the tracker does not account for, in EGP at today's rates. */
    val unallocatedMinor: Long,
    /** Currencies that hold money but have no rate; their money is left out of every EGP figure. */
    val noRateCurrencies: Set<String>,
)

object PaymentSourceBalancesCalculator {
    /**
     * Compares the signed balances of the included accounts, per currency, with the tracker's Cash + Bank per currency
     * less Card owed (EGP). Credit-card balances are not in [includedLedgerMinor]: they arrive as [cardsStoredEgpMinor], the EGP
     * value stored on the card's own records, so a rate change alone never moves Unallocated for a foreign-currency card. Each currency's gap is converted once at today's rate, HALF_UP. [rates] must include EGP at 1.
     */
    fun reconcile(
        includedLedgerMinor: Map<String, Long>,
        tracker: TrackerAmounts,
        rates: Map<String, CurrencyRate>,
        cardsStoredEgpMinor: Long = 0L,
    ): PaymentSourceReconciliation {
        require(tracker.creditOwedMinor >= 0) { "Credit card amount owed cannot be negative" }
        var cash = 0L
        var bank = 0L
        var unallocated = Math.addExact(tracker.creditOwedMinor, cardsStoredEgpMinor)
        val missing = sortedSetOf<String>()
        (includedLedgerMinor.keys + tracker.currencies.keys).sorted().forEach { currency ->
            val ledger = includedLedgerMinor[currency] ?: 0L
            val gap = Math.subtractExact(Math.subtractExact(ledger, tracker.cash(currency)), tracker.bank(currency))
            if (ledger == 0L && tracker.cash(currency) == 0L && tracker.bank(currency) == 0L) return@forEach
            val rate = rates[currency]
            if (rate == null) {
                missing += currency
                return@forEach
            }

            fun egp(minor: Long) = MoneyMath.baseMinor(minor, rate.decimals, rate.egpPerUnit)
            cash = Math.addExact(cash, egp(tracker.cash(currency)))
            bank = Math.addExact(bank, egp(tracker.bank(currency)))
            unallocated = Math.addExact(unallocated, egp(gap))
        }
        return PaymentSourceReconciliation(cash, bank, tracker.creditOwedMinor, unallocated, missing)
    }
}
