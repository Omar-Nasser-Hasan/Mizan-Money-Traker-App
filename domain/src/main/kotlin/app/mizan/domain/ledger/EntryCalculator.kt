// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.ledger

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Strict reader for Entry amounts: one number, or a four-function calculation over numbers.
 * "," and "٬" only separate thousands, typed numbers are never rounded, and only the final
 * result is rounded, once, HALF_UP to the currency's minor units. No floating point is used.
 * [parseNumber] reads a single number with the same rules, for every source other than Entry.
 */
object EntryCalculator {
    private const val OPERATORS = "+-*/"
    private val groupedInteger = Regex("[1-9][0-9]{0,2}(,[0-9]{3})+")
    private val plainNumber = Regex("[0-9]+(\\.[0-9]+)?")

    fun parse(
        expression: String,
        decimals: Int,
    ): EntryAmount {
        require(decimals >= 0) { "Currency decimals cannot be negative" }
        return try {
            EntryAmount.Valid(minorUnits(expression, decimals))
        } catch (rejection: Rejection) {
            EntryAmount.Invalid(rejection.error)
        }
    }

    /** One number without operators; [range] decides whether zero or a leading minus is accepted. */
    fun parseNumber(
        text: String,
        decimals: Int,
        range: AmountRange = AmountRange.POSITIVE,
    ): EntryAmount {
        require(decimals >= 0) { "Currency decimals cannot be negative" }
        return try {
            EntryAmount.Valid(signedMinorUnits(text, decimals, range))
        } catch (rejection: Rejection) {
            EntryAmount.Invalid(rejection.error)
        }
    }

    /** The rounded result as text that [parse] reads back, or null when the input is invalid. */
    fun resultText(
        expression: String,
        decimals: Int,
    ): String? =
        (parse(expression, decimals) as? EntryAmount.Valid)?.let {
            BigDecimal.valueOf(it.minor, decimals).stripTrailingZeros().toPlainString()
        }

    private fun minorUnits(
        expression: String,
        decimals: Int,
    ): Long {
        val source = symbols(trimmed(expression).removeSuffix("="))
        if (source.startsWith('-')) reject(EntryAmount.Error.NOT_POSITIVE)
        val operands = source.split(*OPERATORS.toCharArray())
        if (operands.any { it.isEmpty() }) reject(EntryAmount.Error.INCOMPLETE)
        val numbers = operands.map { number(it, decimals) }
        val result = calculate(numbers, source.filter { it in OPERATORS })
        val minor = result.movePointRight(decimals).setScale(0, RoundingMode.HALF_UP)
        if (minor.signum() <= 0) reject(EntryAmount.Error.NOT_POSITIVE)
        if (minor > BigDecimal.valueOf(Long.MAX_VALUE)) reject(EntryAmount.Error.TOO_LARGE)
        return minor.longValueExact()
    }

    private fun signedMinorUnits(
        text: String,
        decimals: Int,
        range: AmountRange,
    ): Long {
        val source = symbols(trimmed(text))
        val negative = source.startsWith('-')
        val digits = if (negative) source.drop(1) else source
        if (digits.isEmpty()) reject(EntryAmount.Error.INCOMPLETE)
        if (digits.any { it in OPERATORS }) reject(EntryAmount.Error.INVALID_CHARACTER)
        val minor = number(digits, decimals).movePointRight(decimals)
        if (negative && range != AmountRange.ANY) {
            reject(if (range == AmountRange.POSITIVE) EntryAmount.Error.NOT_POSITIVE else EntryAmount.Error.NEGATIVE)
        }
        if (minor.signum() == 0 && range == AmountRange.POSITIVE) reject(EntryAmount.Error.NOT_POSITIVE)
        if (minor > BigDecimal.valueOf(Long.MAX_VALUE)) reject(EntryAmount.Error.TOO_LARGE)
        return if (negative) -minor.longValueExact() else minor.longValueExact()
    }

    private fun trimmed(text: String): String = text.trim { it.isWhitespace() || Character.isSpaceChar(it) }

    /** Maps every character of a trimmed, non-empty input to ASCII. */
    private fun symbols(trimmed: String): String {
        if (trimmed.isEmpty()) reject(EntryAmount.Error.EMPTY)
        return buildString(trimmed.length) {
            trimmed.forEach { char ->
                append(
                    when (char) {
                        in '0'..'9', '.', ',', in OPERATORS -> char
                        in '٠'..'٩' -> '0' + (char - '٠')
                        in '۰'..'۹' -> '0' + (char - '۰')
                        '٫' -> '.'
                        '٬' -> ','
                        '−' -> '-'
                        '×' -> '*'
                        '÷' -> '/'
                        else -> reject(EntryAmount.Error.INVALID_CHARACTER)
                    },
                )
            }
        }
    }

    private fun number(
        operand: String,
        decimals: Int,
    ): BigDecimal {
        val integer = operand.substringBefore('.')
        val fraction = operand.substringAfter('.', "")
        if (',' in fraction || (',' in integer && !groupedInteger.matches(integer))) {
            reject(EntryAmount.Error.BAD_GROUPING)
        }
        val ungrouped = operand.replace(",", "")
        if (!plainNumber.matches(ungrouped)) reject(EntryAmount.Error.MALFORMED_NUMBER)
        if (fraction.length > decimals) reject(EntryAmount.Error.TOO_MANY_DECIMALS)
        return BigDecimal(ungrouped)
    }

    /** Multiplication and division bind before addition and subtraction, each left to right. */
    private fun calculate(
        numbers: List<BigDecimal>,
        operators: String,
    ): BigDecimal {
        var total = BigDecimal.ZERO
        var term = numbers.first()
        var subtractTerm = false
        operators.forEachIndexed { index, operator ->
            val next = numbers[index + 1]
            when (operator) {
                '*' -> {
                    term *= next
                }

                '/' -> {
                    if (next.signum() == 0) reject(EntryAmount.Error.DIVIDE_BY_ZERO)
                    term = term.divide(next, MathContext.DECIMAL128)
                }

                else -> {
                    total = if (subtractTerm) total - term else total + term
                    term = next
                    subtractTerm = operator == '-'
                }
            }
        }
        return if (subtractTerm) total - term else total + term
    }

    private fun reject(error: EntryAmount.Error): Nothing = throw Rejection(error)

    private class Rejection(
        val error: EntryAmount.Error,
    ) : RuntimeException()
}
