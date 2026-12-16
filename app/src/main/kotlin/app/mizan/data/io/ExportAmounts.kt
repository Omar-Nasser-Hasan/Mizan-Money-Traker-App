// Copyright (c) 2026 Mizan contributors
package app.mizan.data.io

import java.math.BigDecimal

/** Amounts in XLSX and PDF exports use each currency's own decimals; the base currency (EGP) has two. */
internal object ExportAmounts {
    const val BASE_DECIMALS = 2
    const val DEFAULT_DECIMALS = 2

    fun decimals(
        currency: String,
        decimals: Map<String, Int>,
    ): Int = decimals[currency] ?: DEFAULT_DECIMALS

    /** A plain decimal string such as 1234.560, never scientific notation, never rounded. */
    fun major(
        minor: Long,
        decimals: Int,
    ): String = BigDecimal.valueOf(minor, decimals).toPlainString()
}
