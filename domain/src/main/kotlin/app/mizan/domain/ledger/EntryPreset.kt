// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.ledger

import java.math.BigDecimal

/** What applying a record template does to Entry's currency and amount text. */
data class EntryPreset(
    val currency: String,
    val expression: String?,
) {
    companion object {
        /**
         * The template's currency wins over the current one. Its amount is written out only when that
         * currency's decimals are known; a null expression leaves the typed text in place, to be
         * re-checked against the new currency.
         */
        fun fill(
            presetCurrency: String?,
            presetAmountMinor: Long?,
            currentCurrency: String,
            decimalsOf: (String) -> Int?,
        ): EntryPreset {
            val currency = presetCurrency ?: currentCurrency
            val decimals = decimalsOf(currency)
            val expression =
                if (presetAmountMinor != null && decimals != null) {
                    BigDecimal.valueOf(presetAmountMinor, decimals).toPlainString()
                } else {
                    null
                }
            return EntryPreset(currency, expression)
        }
    }
}
