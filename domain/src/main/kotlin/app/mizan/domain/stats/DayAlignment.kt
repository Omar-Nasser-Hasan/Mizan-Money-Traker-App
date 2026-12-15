// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.stats

/**
 * Lines a comparison series up with the current period by day (SPEC 7.3): value k of the result belongs to day k of the
 * period, whatever the length of the period the series came from.
 */
object DayAlignment {
    /**
     * Cumulative values of a previous period, laid over [slots] days of the current one. A longer period is cut at
     * [slots]; a shorter one keeps its last cumulative value for the days it does not have, so the line stays flat
     * instead of being stretched.
     */
    fun cumulativeOverDays(
        cumulative: List<Long>,
        slots: Int,
    ): List<Long> {
        require(slots >= 0) { "slots must not be negative" }
        if (cumulative.isEmpty() || slots == 0) return emptyList()
        return List(slots) { day -> cumulative[minOf(day, cumulative.lastIndex)] }
    }
}
