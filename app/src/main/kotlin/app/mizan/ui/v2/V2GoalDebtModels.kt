// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import app.mizan.data.db.AccountBalanceRow
import app.mizan.data.db.AccountEntity
import app.mizan.data.db.AssetEntity
import app.mizan.data.db.AssetTransactionEntity
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.db.FxRateEntity
import app.mizan.data.db.GoalContributionEntity
import app.mizan.data.db.GoalEntity
import app.mizan.data.db.GoalLinkEntity
import app.mizan.data.db.PriceSnapshotEntity
import app.mizan.data.db.StatsEntryRow
import app.mizan.data.prices.priceKey
import app.mizan.domain.assets.AssetTransaction
import app.mizan.domain.assets.AssetTransactionKind
import app.mizan.domain.assets.AssetValuation
import app.mizan.domain.assets.AverageCost
import app.mizan.domain.money.MoneyMath
import app.mizan.domain.plan.DebtBalance
import app.mizan.domain.plan.GoalProgress
import app.mizan.domain.plan.GoalStatus
import java.math.BigDecimal
import java.time.LocalDate

internal data class GoalSourceValue(
    val key: String,
    val name: String,
    val valueMinor: Long,
    val allocationPct: Long,
)

internal data class GoalCardData(
    val goal: GoalEntity,
    val progress: GoalProgress,
    val sources: List<GoalSourceValue>,
    val monthsBehind: Long,
    val estimatedFinish: LocalDate?,
    /** A linked account or asset has no rate or price yet, so its value counts as 0 and progress may be higher. */
    val incomplete: Boolean = false,
)

internal data class DebtCardData(
    val debt: app.mizan.data.db.DebtEntity,
    val balance: DebtBalance,
    val overdue: Boolean,
)

internal object GoalDebtCalculations {
    /** The share of each account or asset already given to other goals; a deleted or reached goal no longer holds one. */
    fun allocatedByOtherGoals(
        links: List<GoalLinkEntity>,
        goals: List<GoalEntity>,
        goalId: String?,
    ): Map<String, Long> {
        val released = goals.filter { it.status == "DELETED" || it.status == "REACHED" }.mapTo(hashSetOf()) { it.id }
        return links
            .filter { it.goalId != goalId && it.goalId !in released }
            .groupBy { if (it.assetId.isNotBlank()) "asset:${it.assetId}" else "account:${it.accountId}" }
            .mapValues { (_, values) -> values.sumOf { it.allocationPct.toLong() } }
    }

    fun convertEgp(
        amountMinor: Long,
        currency: String,
        currencies: List<CurrencyEntity>,
        rates: List<FxRateEntity>,
    ): Long {
        val decimals = currencies.firstOrNull { it.code == currency }?.decimals ?: 2
        val rate = if (currency == "EGP") "1" else rates.filter { it.currency == currency }.maxByOrNull { it.date }?.egpPerUnit ?: return 0L
        return convert(amountMinor, currency, decimals, rate)
    }

    fun goals(
        goals: List<GoalEntity>,
        links: List<GoalLinkEntity>,
        contributions: List<GoalContributionEntity>,
        balances: List<AccountBalanceRow>,
        accounts: List<AccountEntity>,
        assets: List<AssetEntity>,
        trades: List<AssetTransactionEntity>,
        prices: List<PriceSnapshotEntity>,
        currencies: List<CurrencyEntity>,
        rates: List<FxRateEntity>,
        today: LocalDate,
        cashFlows: List<StatsEntryRow> = emptyList(),
    ): List<GoalCardData> {
        val incompleteSources = mutableSetOf<String>()
        val accountValues =
            accounts.associate {
                it.id to
                    balances.filter { row -> row.accountId == it.id }.sumOf { row ->
                        row.currentEgpMinor ?: 0L.also { _ -> incompleteSources += "account:${it.id}" }
                    }
            }
        val assetValues =
            assets.associate { asset ->
                val position =
                    AverageCost.position(
                        trades.filter { it.assetId == asset.id && it.deletedAt == null }.map { trade ->
                            AssetTransaction(
                                trade.id,
                                trade.assetId,
                                AssetTransactionKind.valueOf(trade.kind),
                                LocalDate.parse(trade.date),
                                BigDecimal(trade.quantity),
                                BigDecimal(trade.unitPrice),
                                trade.feeMinor,
                                trade.totalMinor,
                                trade.txnId,
                                trade.note,
                            )
                        },
                    )
                val key = asset.priceKey()
                val price = prices.firstOrNull { it.key == key }
                val priceRate =
                    price?.let {
                        if (it.currency ==
                            "EGP"
                        ) {
                            "1"
                        } else {
                            rates.filter { r -> r.currency == it.currency }.maxByOrNull { r -> r.date }?.egpPerUnit
                        }
                    }
                val value =
                    if (price == null || priceRate == null) {
                        incompleteSources += "asset:${asset.id}"
                        0L
                    } else {
                        val decimals = currencies.firstOrNull { it.code == price.currency }?.decimals ?: 2
                        val quote =
                            AssetValuation.valueMinor(
                                position.quantity.coerceAtLeast(BigDecimal.ZERO),
                                BigDecimal(price.price),
                                decimals,
                                BigDecimal(asset.resaleDeductionPct),
                            )
                        convert(quote, price.currency, decimals, priceRate)
                    }
                asset.id to value
            }
        val accountNames = accounts.associate { it.id to it.name }
        val assetNames = assets.associate { it.id to it.name }
        return goals.map { goal ->
            val sourceLinks = links.filter { it.goalId == goal.id }
            val sources =
                sourceLinks.mapNotNull { link ->
                    val (name, value) =
                        if (link.assetId.isNotBlank()) {
                            (assetNames[link.assetId] ?: return@mapNotNull null) to (assetValues[link.assetId] ?: 0L)
                        } else {
                            (accountNames[link.accountId] ?: return@mapNotNull null) to (accountValues[link.accountId] ?: 0L)
                        }
                    GoalSourceValue(
                        if (link.assetId.isNotBlank()) "asset:${link.assetId}" else "account:${link.accountId}",
                        name,
                        value,
                        link.allocationPct,
                    )
                }
            val linked = sources.sumOf { MoneyMath.percentOf(it.valueMinor, it.allocationPct) }
            val goalContributions = contributions.filter { it.goalId == goal.id }
            val manual = goalContributions.sumOf { it.amountMinor }
            val progress =
                GoalProgress(
                    goal.targetMinor,
                    linked,
                    manual,
                    goal.targetDate?.let(LocalDate::parse),
                    runCatching {
                        GoalStatus.valueOf(goal.status)
                    }.getOrDefault(GoalStatus.PAUSED),
                )
            val from = today.minusMonths(3)
            val accountGain =
                sources.filter { it.key.startsWith("account:") }.sumOf { source ->
                    val accountId = source.key.removePrefix("account:")
                    cashFlows
                        .filter {
                            it.accountId == accountId &&
                                runCatching { LocalDate.parse(it.bookedDate) in from..today }.getOrDefault(false)
                        }.sumOf { MoneyMath.percentOf(it.baseMinor, source.allocationPct) }
                }
            val assetGain =
                sources.filter { it.key.startsWith("asset:") }.sumOf { source ->
                    val assetId = source.key.removePrefix("asset:")
                    val recentQuantity =
                        trades
                            .filter {
                                it.assetId == assetId &&
                                    runCatching {
                                        LocalDate.parse(
                                            it.date,
                                        ) in from..today
                                    }.getOrDefault(false)
                            }.fold(BigDecimal.ZERO) { total, trade ->
                                val quantity = BigDecimal(trade.quantity)
                                total +
                                    if (trade.kind == "BUY") {
                                        quantity
                                    } else if (trade.kind == "SELL") {
                                        quantity.negate()
                                    } else {
                                        BigDecimal.ZERO
                                    }
                            }
                    val currentQuantity =
                        AverageCost
                            .position(
                                trades.filter { it.assetId == assetId && it.deletedAt == null }.map { trade ->
                                    AssetTransaction(
                                        trade.id,
                                        trade.assetId,
                                        AssetTransactionKind.valueOf(trade.kind),
                                        LocalDate.parse(trade.date),
                                        BigDecimal(trade.quantity),
                                        BigDecimal(trade.unitPrice),
                                        trade.feeMinor,
                                        trade.totalMinor,
                                        trade.txnId,
                                        trade.note,
                                    )
                                },
                            ).quantity
                    val currentValue = assetValues[assetId] ?: 0L
                    val gain =
                        if (currentQuantity.signum() ==
                            0
                        ) {
                            0L
                        } else {
                            BigDecimal
                                .valueOf(
                                    currentValue,
                                ).multiply(recentQuantity)
                                .divide(currentQuantity, 0, java.math.RoundingMode.HALF_UP)
                                .longValueExact()
                        }
                    MoneyMath.percentOf(gain, source.allocationPct)
                }
            val recentGain =
                (
                    goalContributions
                        .filter {
                            runCatching {
                                LocalDate.parse(
                                    it.date,
                                ) in from..today
                            }.getOrDefault(false)
                        }.sumOf { it.amountMinor } +
                        accountGain +
                        assetGain
                ) /
                    3
            val eta = progress.eta(today, recentGain)
            val target = progress.targetDate
            val monthsBehind =
                when {
                    target != null && eta != null && eta > target -> {
                        java.time.temporal.ChronoUnit.MONTHS
                            .between(
                                target.withDayOfMonth(1),
                                eta.withDayOfMonth(1),
                            ).coerceAtLeast(1)
                    }

                    progress.isOverdue(
                        today,
                    ) -> {
                        java.time.temporal.ChronoUnit.MONTHS
                            .between(target!!.withDayOfMonth(1), today.withDayOfMonth(1))
                            .coerceAtLeast(1)
                    }

                    else -> {
                        0L
                    }
                }
            GoalCardData(goal, progress, sources, monthsBehind, eta, sources.any { it.key in incompleteSources })
        }
    }

    fun debt(
        entity: app.mizan.data.db.DebtEntity,
        repaymentsMinor: Long,
        today: LocalDate,
    ) = DebtCardData(
        entity,
        DebtBalance(entity.principalMinor, repaymentsMinor),
        entity.dueDate?.let { LocalDate.parse(it) < today } == true,
    )

    private fun convert(
        amountMinor: Long,
        currency: String,
        decimals: Int,
        rate: String,
    ): Long = MoneyMath.baseMinor(amountMinor, decimals, BigDecimal(rate))
}
