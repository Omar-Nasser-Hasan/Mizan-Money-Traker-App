// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.money

import java.math.BigDecimal
import java.math.RoundingMode

/** A monetary value is always stored in minor units. */
data class Money(
    val minor: Long,
    val currency: String,
)

object MoneyMath {
    private val egpMinorScale = BigDecimal.valueOf(100L)

    /** [percent] percent of [minor], rounded HALF_UP once (never truncated). */
    fun percentOf(
        minor: Long,
        percent: Long,
    ): Long =
        BigDecimal
            .valueOf(minor)
            .multiply(BigDecimal.valueOf(percent))
            .divide(egpMinorScale, 0, RoundingMode.HALF_UP)
            .longValueExact()

    fun baseMinor(
        amountMinor: Long,
        currencyDecimals: Int,
        egpPerUnit: BigDecimal,
    ): Long {
        require(currencyDecimals >= 0) { "Currency decimals must be non-negative" }
        require(egpPerUnit > BigDecimal.ZERO) { "Rate must be positive" }
        return BigDecimal
            .valueOf(amountMinor)
            .movePointLeft(currencyDecimals)
            .multiply(egpPerUnit)
            .multiply(egpMinorScale)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun impliedRate(
        sentMinor: Long,
        sentDecimals: Int,
        receivedMinor: Long,
        receivedDecimals: Int,
    ): BigDecimal {
        require(sentMinor > 0 && receivedMinor > 0) { "Transfer amounts must be positive" }
        return BigDecimal
            .valueOf(receivedMinor)
            .movePointLeft(receivedDecimals)
            .divide(
                BigDecimal.valueOf(sentMinor).movePointLeft(sentDecimals),
                12,
                RoundingMode.HALF_UP,
            )
    }

    /** Converts through EGP booking values and rounds only at the destination minor-unit scale. */
    fun convertMinor(
        amountMinor: Long,
        sourceDecimals: Int,
        sourceEgpPerUnit: BigDecimal,
        destinationDecimals: Int,
        destinationEgpPerUnit: BigDecimal,
    ): Long {
        require(amountMinor > 0) { "Amount must be positive" }
        require(sourceDecimals >= 0 && destinationDecimals >= 0) { "Currency decimals must be non-negative" }
        require(sourceEgpPerUnit > BigDecimal.ZERO && destinationEgpPerUnit > BigDecimal.ZERO) { "Rates must be positive" }
        return BigDecimal
            .valueOf(amountMinor)
            .movePointLeft(sourceDecimals)
            .multiply(sourceEgpPerUnit)
            .divide(destinationEgpPerUnit, destinationDecimals, RoundingMode.HALF_UP)
            .movePointRight(destinationDecimals)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /** Number of destination major units represented by one source major unit. */
    fun destinationUnitsPerSourceUnit(
        sourceEgpPerUnit: BigDecimal,
        destinationEgpPerUnit: BigDecimal,
    ): BigDecimal {
        require(sourceEgpPerUnit > BigDecimal.ZERO && destinationEgpPerUnit > BigDecimal.ZERO) { "Rates must be positive" }
        return sourceEgpPerUnit.divide(destinationEgpPerUnit, 12, RoundingMode.HALF_UP)
    }
}
