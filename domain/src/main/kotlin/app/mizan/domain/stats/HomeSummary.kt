// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.stats

import app.mizan.domain.plan.NetWorthMath
import java.time.LocalDate

/** Inputs are already converted to EGP minor units by the data layer. */
data class HomeAccountValue(
    val accountId: String,
    val name: String,
    val egpMinor: Long,
)

data class HomeCashEntry(
    val date: LocalDate,
    val accountId: String,
    val baseMinor: Long,
)

data class HomeDebtValue(
    val direction: String,
    val principalMinor: Long,
    val repaymentsMinor: Long,
)

data class HomeSummary(
    val netWorthMinor: Long,
    val cashMinor: Long,
    val holdingsMinor: Long,
    val receivablesMinor: Long,
    val payablesMinor: Long,
    val cashFlow: CashFlow,
    val cashFlowChange: Change,
    val investedMinor: Long,
    val uncategorizedExpenseCount: Int,
    val accountTotals: List<HomeAccountValue>,
    val cashSparkline: List<Long>,
)

object HomeSummaryCalculator {
    fun calculate(
        records: Iterable<StatRecord>,
        accounts: Iterable<HomeAccountValue>,
        cashEntries: Iterable<HomeCashEntry>,
        holdingsMinor: Long,
        debts: Iterable<HomeDebtValue>,
        investedMinor: Long,
        month: Period,
        comparison: Period,
        thirtyDays: Period,
    ): HomeSummary {
        val rows = records.filterNot { it.deleted }.toList()
        val totals = accounts.toList()
        val cash = totals.sumOf { it.egpMinor }
        val includedAccountIds = totals.map { it.accountId }.toSet()
        val cashChangesByDay =
            cashEntries
                .asSequence()
                .filter { it.accountId in includedAccountIds && it.date in thirtyDays.start..thirtyDays.end }
                .groupBy { it.date }
                .mapValues { (_, entries) -> entries.fold(0L) { total, entry -> Math.addExact(total, entry.baseMinor) } }
        val receivables = debts.filter { it.direction == "LENT" }.sumOf { (it.principalMinor - it.repaymentsMinor).coerceAtLeast(0) }
        val payables = debts.filter { it.direction == "BORROWED" }.sumOf { (it.principalMinor - it.repaymentsMinor).coerceAtLeast(0) }
        val current = StatsEngine.cashFlow(rows, month)
        val prior = StatsEngine.cashFlow(rows, comparison)
        val uncategorized = rows.count { it.kind == StatKind.EXPENSE && it.categoryId == null }
        val openingCash = Math.subtractExact(cash, cashChangesByDay.values.fold(0L, Math::addExact))
        var runningCash = openingCash
        val trend =
            generateSequence(thirtyDays.start) { it.plusDays(1).takeIf { next -> next <= thirtyDays.end } }
                .map { date ->
                    runningCash = Math.addExact(runningCash, cashChangesByDay[date] ?: 0L)
                    runningCash
                }.toList()
        return HomeSummary(
            netWorthMinor = NetWorthMath.total(cash, holdingsMinor, receivables, payables),
            cashMinor = cash,
            holdingsMinor = holdingsMinor,
            receivablesMinor = receivables,
            payablesMinor = payables,
            cashFlow = current,
            cashFlowChange = compare(current.netMinor, prior.netMinor, cashFlow = true),
            investedMinor = investedMinor.coerceAtLeast(0L),
            uncategorizedExpenseCount = uncategorized,
            accountTotals = totals.sortedByDescending { it.egpMinor },
            cashSparkline = trend,
        )
    }
}

object HomeBanners {
    fun showUncategorized(count: Int): Boolean = count > 0

    fun showStaleGold(ageHours: Long?): Boolean = ageHours != null && ageHours >= 24L
}
