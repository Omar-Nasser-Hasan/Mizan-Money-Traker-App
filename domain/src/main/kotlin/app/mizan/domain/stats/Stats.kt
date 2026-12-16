// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.stats

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

enum class StatKind {
    INCOME,
    ASSET_INCOME,
    EXPENSE,
    TRANSFER,
    OTHER,
    ;

    companion object {
        fun fromLedgerKind(kind: String): StatKind = entries.firstOrNull { it.name == kind } ?: OTHER
    }
}

data class StatRecord(
    val id: String,
    val date: LocalDate,
    val kind: StatKind,
    val baseMinor: Long,
    val accountId: String,
    val categoryId: String? = null,
    val payeeId: String? = null,
    val labels: Set<String> = emptySet(),
    val deleted: Boolean = false,
)

data class Period(
    val start: LocalDate,
    val end: LocalDate,
) {
    fun through(today: LocalDate): Period = copy(end = minOf(end, today))

    val days: Int get() = ChronoUnit.DAYS.between(start, end).toInt() + 1
}

data class Change(
    val currentMinor: Long,
    val previousMinor: Long,
    val percentBasisPoints: Long?,
    val absoluteChange: Boolean,
)

fun compare(
    current: Long,
    previous: Long,
    cashFlow: Boolean = false,
): Change {
    val signFlip = cashFlow && current != 0L && previous != 0L && (current < 0) != (previous < 0)
    val percent =
        if (previous == 0L || signFlip) {
            null
        } else {
            BigDecimal
                .valueOf(current)
                .subtract(BigDecimal.valueOf(previous))
                .multiply(BigDecimal.valueOf(10_000L))
                .divide(BigDecimal.valueOf(previous).abs(), 0, RoundingMode.HALF_UP)
                .toBigInteger()
                .coerceToLong()
                .coerceIn(-99_900L, 99_900L)
        }
    return Change(current, previous, percent, signFlip)
}

/** What a period is, because the previous one depends on it and not on the date it happens to start. */
enum class PeriodShape { DAY, WEEK, MONTH, YEAR, CUSTOM }

object StatPeriods {
    /** The same elapsed length, starting on the first day of the period before (SPEC 7.0). */
    fun previous(
        period: Period,
        shape: PeriodShape,
    ): Period {
        val length = period.days.toLong()
        return when (shape) {
            PeriodShape.MONTH -> {
                val start = period.start.minusMonths(1).withDayOfMonth(1)
                Period(start, minOf(start.plusDays(length - 1), start.withDayOfMonth(start.lengthOfMonth())))
            }

            PeriodShape.YEAR -> {
                val start = period.start.minusYears(1).withDayOfYear(1)
                Period(start, minOf(start.plusDays(length - 1), start.withDayOfYear(start.lengthOfYear())))
            }

            PeriodShape.WEEK -> {
                val start = period.start.minusWeeks(1)
                Period(start, start.plusDays(length - 1))
            }

            PeriodShape.DAY, PeriodShape.CUSTOM -> {
                val end = period.start.minusDays(1)
                Period(end.minusDays(length - 1), end)
            }
        }
    }

    fun lastYear(period: Period): Period = Period(period.start.minusYears(1), period.end.minusYears(1))
}

data class CashFlow(
    val incomeMinor: Long,
    val expenseMinor: Long,
) {
    val netMinor: Long get() = incomeMinor - expenseMinor
}

data class CashFlowReport(
    val cashFlow: CashFlow,
    val incomeCount: Int,
    val expenseCount: Int,
    val elapsedDays: Int,
) {
    val averageIncomePerDay: Long get() = divideHalfUp(cashFlow.incomeMinor, elapsedDays.coerceAtLeast(1).toLong())

    val averageExpensePerDay: Long get() = divideHalfUp(cashFlow.expenseMinor, elapsedDays.coerceAtLeast(1).toLong())

    val averageIncomePerRecord: Long get() = divideHalfUp(cashFlow.incomeMinor, incomeCount.coerceAtLeast(1).toLong())

    val averageExpensePerRecord: Long get() = divideHalfUp(cashFlow.expenseMinor, expenseCount.coerceAtLeast(1).toLong())
}

/** Money is rounded HALF_UP once, never truncated. */
private fun divideHalfUp(
    total: Long,
    divisor: Long,
): Long = BigDecimal.valueOf(total).divide(BigDecimal.valueOf(divisor), 0, RoundingMode.HALF_UP).longValueExact()

object StatsEngine {
    fun cashFlow(
        records: Iterable<StatRecord>,
        period: Period,
    ): CashFlow {
        var income = 0L
        var expense = 0L
        records.forEach { record ->
            if (!record.deleted && record.date in period.start..period.end) {
                when (record.kind) {
                    StatKind.INCOME, StatKind.ASSET_INCOME -> income += record.baseMinor
                    StatKind.EXPENSE -> expense += abs(record.baseMinor)
                    else -> Unit
                }
            }
        }
        return CashFlow(income, expense)
    }

    fun dailyCashFlow(
        records: Iterable<StatRecord>,
        period: Period,
    ): Map<LocalDate, CashFlow> {
        val totals = mutableMapOf<LocalDate, CashFlow>()
        records.forEach { record ->
            if (!record.deleted && record.date in period.start..period.end) {
                val previous = totals[record.date] ?: CashFlow(0L, 0L)
                totals[record.date] =
                    when (record.kind) {
                        StatKind.INCOME, StatKind.ASSET_INCOME -> previous.copy(incomeMinor = previous.incomeMinor + record.baseMinor)
                        StatKind.EXPENSE -> previous.copy(expenseMinor = previous.expenseMinor + abs(record.baseMinor))
                        else -> previous
                    }
            }
        }
        return generateSequence(period.start) { it.plusDays(1).takeIf { next -> next <= period.end } }
            .associateWith { totals[it] ?: CashFlow(0L, 0L) }
    }

    fun byCategory(
        records: Iterable<StatRecord>,
        period: Period,
    ): Map<String, Long> =
        records
            .filter { !it.deleted && it.kind == StatKind.EXPENSE && it.date in period.start..period.end }
            .groupBy {
                it.categoryId
                    ?: "uncategorized"
            }.mapValues { (_, rows) -> rows.sumOf { abs(it.baseMinor) } }

    fun byLabel(
        records: Iterable<StatRecord>,
        period: Period,
    ): Map<String, Long> =
        records
            .filter { !it.deleted && it.kind == StatKind.EXPENSE && it.date in period.start..period.end }
            .flatMap { record ->
                record.labels.map {
                    it to
                        abs(record.baseMinor)
                }
            }.groupBy({ it.first }, { it.second })
            .mapValues { it.value.sum() }

    fun topPayees(
        records: Iterable<StatRecord>,
        period: Period,
    ): List<Pair<String, Long>> =
        records
            .filter {
                !it.deleted && it.kind == StatKind.EXPENSE && it.date in period.start..period.end && it.payeeId != null
            }.groupBy { it.payeeId!! }
            .mapValues {
                it.value.sumOf { row ->
                    abs(row.baseMinor)
                }
            }.toList()
            .sortedByDescending { it.second }
            .take(10)

    fun report(
        records: Iterable<StatRecord>,
        period: Period,
    ): CashFlowReport {
        val valid = records.filter { !it.deleted && it.date in period.start..period.end }
        val income = valid.filter { it.kind == StatKind.INCOME || it.kind == StatKind.ASSET_INCOME }
        val expense = valid.filter { it.kind == StatKind.EXPENSE }
        return CashFlowReport(
            cashFlow = CashFlow(income.sumOf { it.baseMinor }, expense.sumOf { abs(it.baseMinor) }),
            incomeCount = income.size,
            expenseCount = expense.size,
            elapsedDays = period.days,
        )
    }

    fun cumulativeTrend(
        records: Iterable<StatRecord>,
        period: Period,
    ): Map<LocalDate, Long> {
        var cumulative = 0L
        return dailyCashFlow(records, period).mapValues { (_, value) ->
            cumulative += value.netMinor
            cumulative
        }
    }

    fun weekdayProfile(
        records: Iterable<StatRecord>,
        through: LocalDate,
    ): Map<java.time.DayOfWeek, Long> {
        val from = through.minusDays(89)
        // 90 days hold 12 or 13 of each weekday, depending on where the window starts.
        val occurrences =
            generateSequence(from) {
                it.plusDays(1).takeIf { next ->
                    next <= through
                }
            }.groupingBy { it.dayOfWeek }.eachCount()
        return records
            .filter { !it.deleted && it.kind == StatKind.EXPENSE && it.date in from..through }
            .groupBy { it.date.dayOfWeek }
            .mapValues { (day, values) -> divideHalfUp(values.sumOf { abs(it.baseMinor) }, occurrences.getValue(day).toLong()) }
    }

    fun largestExpenses(
        records: Iterable<StatRecord>,
        period: Period,
    ): List<StatRecord> =
        records
            .filter { !it.deleted && it.kind == StatKind.EXPENSE && it.date in period.start..period.end }
            .sortedByDescending { abs(it.baseMinor) }
            .take(10)
}

private fun BigInteger.coerceToLong(): Long =
    when {
        this > BigInteger.valueOf(Long.MAX_VALUE) -> Long.MAX_VALUE
        this < BigInteger.valueOf(Long.MIN_VALUE) -> Long.MIN_VALUE
        else -> toLong()
    }
