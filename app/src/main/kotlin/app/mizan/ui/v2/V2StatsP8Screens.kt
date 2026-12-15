// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.mizan.R
import app.mizan.domain.plan.Forecast
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val DEBT_TO_INCOME_CEILING_BPS = 3_500L

@Composable
@Suppress("ktlint:standard:function-naming")
internal fun V2StatsOutlookPage(
    data: OutlookStats,
    hideAmounts: Boolean,
    includeTypicalIncome: Boolean,
    onIncludeTypicalIncomeChanged: (Boolean) -> Unit,
    share: (String, androidx.compose.ui.geometry.Rect) -> Unit,
) {
    val tokens = LocalMzTokens.current
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding =
            androidx.compose.foundation.layout
                .PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ShareableCard(stringResource(R.string.stats_planned_payments), share) {
                Text(stringResource(R.string.stats_what_do_i_have_to_pay), color = tokens.textDim, style = MzTypography.bodySmall)
                val out = data.timeline.sumOf { it.outMinor }
                val incoming = data.timeline.sumOf { it.inMinor }
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        stringResource(R.string.stats_out, displayAmount(out, hideAmounts)),
                        color = tokens.expense,
                        style = MzTypography.amountSmall,
                    )
                    Text(
                        stringResource(R.string.stats_in, displayAmount(incoming, hideAmounts)),
                        color = tokens.income,
                        style = MzTypography.amountSmall,
                    )
                }
                if (data.timeline.isEmpty()) {
                    Text(
                        stringResource(R.string.stats_no_upcoming_planned_payments_in_this),
                        color = tokens.textDim,
                        style = MzTypography.body,
                    )
                }
                data.timeline.forEach { day ->
                    Text(
                        day.date.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)).uppercase(),
                        color = tokens.textDim,
                        style = MzTypography.labelCaps,
                    )
                    day.items.forEach { item ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(32.dp).clip(CircleShape).background(tokens.raisedSurface),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        when (item.kind) {
                                            "INCOME" -> "↑"
                                            "TRANSFER" -> "↔"
                                            else -> "↓"
                                        },
                                        color =
                                            when (item.kind) {
                                                "INCOME" -> tokens.income
                                                "TRANSFER" -> tokens.transfer
                                                else -> tokens.expense
                                            },
                                    )
                                }
                                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                    Text(
                                        if (item.kind.startsWith("DEBT_")) stringResource(R.string.stats_debt, item.name) else item.name,
                                        style = MzTypography.body,
                                    )
                                    Text(
                                        stringResource(R.string.stats_balance_after, displayAmount(item.balanceAfterMinor, hideAmounts)),
                                        color = tokens.textDim,
                                        style = MzTypography.bodySmall,
                                    )
                                }
                                Text(
                                    (if (item.signedMinor >= 0L) "+" else "−") +
                                        displayAmount(kotlin.math.abs(item.signedMinor), hideAmounts),
                                    color = if (item.signedMinor >= 0L) tokens.income else tokens.expense,
                                    style = MzTypography.amountSmall,
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            ShareableCard(stringResource(R.string.stats_balance_forecast), share) {
                Text(stringResource(R.string.stats_will_i_have_enough_for_the), color = tokens.textDim, style = MzTypography.bodySmall)
                Text(
                    "PROJECTED PERIOD-END · ${data.projectedThrough}",
                    color = tokens.textDim,
                    style = MzTypography.labelCaps.copy(color = tokens.textDim),
                    modifier = Modifier.padding(top = 16.dp),
                )
                Text(
                    stringResource(R.string.stats_ends_around, displayAmount(data.forecast.endMinor, hideAmounts)),
                    style = MzTypography.amountLarge,
                )
                ForecastWaterfall(data.forecast, hideAmounts)
                MzToggle(
                    includeTypicalIncome,
                    onIncludeTypicalIncomeChanged,
                    stringResource(R.string.stats_include_typical_income_assumption),
                )
                Text(
                    if (includeTypicalIncome) {
                        stringResource(R.string.stats_the_forecast_only_counts_income_you)
                    } else {
                        stringResource(R.string.stats_the_forecast_only_counts_income_you_2)
                    },
                    color = tokens.textDim,
                    style = MzTypography.bodySmall,
                )
            }
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun ForecastWaterfall(
    forecast: Forecast,
    hideAmounts: Boolean,
) {
    val uiResources = LocalContext.current.resources
    val tokens = LocalMzTokens.current
    val steps =
        listOf(
            stringResource(R.string.stats_waterfall_start) to forecast.startMinor,
            stringResource(R.string.stats_waterfall_planned) to forecast.plannedMinor,
            stringResource(R.string.stats_waterfall_unplanned) to -forecast.unplannedMinor,
            stringResource(R.string.stats_waterfall_expected_income) to forecast.expectedIncomeMinor,
            stringResource(R.string.stats_waterfall_end) to forecast.endMinor,
        )
    val running = mutableListOf<Long>()
    var total = forecast.startMinor
    steps.forEachIndexed { index, (_, value) ->
        if (index == 0) {
            total = value
        } else if (index < steps.lastIndex) {
            total += value
        }
        running += total
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(140.dp).semantics {
                contentDescription =
                    uiResources.getString(R.string.stats_forecast_waterfall_chart)
            },
        ) {
            val values = listOf(0L, forecast.startMinor, running[1], running[2], running[3], forecast.endMinor)
            val minValue = values.minOrNull() ?: 0L
            val maxValue = values.maxOrNull() ?: 0L
            val range = (maxValue - minValue).coerceAtLeast(1L).toFloat()
            val count = steps.size
            val slot = size.width / count
            val barWidth = slot * 0.48f
            val yFor = { value: Long -> size.height - ((value - minValue).toFloat() / range * size.height) }
            drawLine(tokens.outline, Offset(0f, yFor(0L)), Offset(size.width, yFor(0L)), 1.dp.toPx())
            steps.forEachIndexed { index, (_, change) ->
                val (from, to) =
                    when (index) {
                        0 -> 0L to forecast.startMinor
                        steps.lastIndex -> 0L to forecast.endMinor
                        else -> running[index] - change to running[index]
                    }
                val top = minOf(yFor(from), yFor(to))
                val bottom = maxOf(yFor(from), yFor(to))
                val color =
                    if (index == 0 ||
                        index == steps.lastIndex
                    ) {
                        tokens.champagne
                    } else if (change < 0L) {
                        tokens.expense
                    } else {
                        tokens.income
                    }
                drawRoundRect(
                    color,
                    Offset(slot * index + (slot - barWidth) / 2f, top),
                    Size(barWidth, (bottom - top).coerceAtLeast(3.dp.toPx())),
                    androidx.compose.ui.geometry
                        .CornerRadius(4.dp.toPx()),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            steps.forEachIndexed { index, (label, value) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (hideAmounts) {
                            "••••"
                        } else {
                            compactAmount(
                                if (index == 0 ||
                                    index == steps.lastIndex
                                ) {
                                    value
                                } else {
                                    value
                                },
                            )
                        },
                        style = MzTypography.labelCaps,
                        color =
                            if (value <
                                0
                            ) {
                                tokens.expense
                            } else {
                                tokens.text
                            },
                    )
                    Text(label, style = MzTypography.labelCaps, color = tokens.textDim)
                }
            }
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
internal fun V2StatsReportsPage(
    data: ReportsStats,
    period: app.mizan.domain.stats.Period,
    investmentRateTargetBps: Long,
    hideAmounts: Boolean,
    goDeeper: (String) -> Unit,
    share: (String, androidx.compose.ui.geometry.Rect) -> Unit,
) {
    val tokens = LocalMzTokens.current
    var expanded by remember { mutableStateOf(emptySet<String>()) }
    val report = data.report
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            ShareableCard(stringResource(R.string.stats_cash_flow_table), share) {
                Text(
                    stringResource(R.string.stats_counts_and_averages_use_elapsed_days),
                    color = tokens.textDim,
                    style = MzTypography.bodySmall,
                )
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.stats_metric), Modifier.weight(1f), style = MzTypography.labelCaps)
                    Text(stringResource(R.string.home_income), Modifier.weight(1f), style = MzTypography.labelCaps)
                    Text(stringResource(R.string.home_expenses), Modifier.weight(1f), style = MzTypography.labelCaps)
                }
                ReportRow(stringResource(R.string.stats_count), report.incomeCount.toString(), report.expenseCount.toString())
                ReportRow(
                    stringResource(R.string.stats_avg_day),
                    displayAmount(report.averageIncomePerDay, hideAmounts),
                    displayAmount(report.averageExpensePerDay, hideAmounts),
                )
                ReportRow(
                    stringResource(R.string.stats_avg_record),
                    displayAmount(report.averageIncomePerRecord, hideAmounts),
                    displayAmount(report.averageExpensePerRecord, hideAmounts),
                )
                ReportRow(
                    stringResource(R.string.stats_total),
                    displayAmount(report.cashFlow.incomeMinor, hideAmounts),
                    displaySigned(-report.cashFlow.expenseMinor, hideAmounts),
                )
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.stats_net_cash_flow), style = MzTypography.body)
                    Text(
                        displaySigned(report.cashFlow.netMinor, hideAmounts),
                        color =
                            if (report.cashFlow.netMinor >=
                                0L
                            ) {
                                tokens.income
                            } else {
                                tokens.expense
                            },
                        style = MzTypography.amountSmall,
                    )
                }
            }
        }
        Column {
            ShareableCard(stringResource(R.string.stats_income_expenses_book), share) {
                Text(stringResource(R.string.stats_where_did_it_come_from_and), color = tokens.textDim, style = MzTypography.bodySmall)
                ReportCategoryTree(
                    stringResource(R.string.home_income),
                    true,
                    data.incomeCategories,
                    expanded,
                    { expanded = toggle(expanded, it) },
                    goDeeper,
                    hideAmounts,
                )
                ReportCategoryTree(
                    stringResource(R.string.home_expenses),
                    false,
                    data.expenseCategories,
                    expanded,
                    { expanded = toggle(expanded, it) },
                    goDeeper,
                    hideAmounts,
                )
            }
        }
        Column {
            ShareableCard(stringResource(R.string.stats_savings_investing), share) {
                Text(stringResource(R.string.reports_savings_prompt), color = tokens.textDim, style = MzTypography.bodySmall)
                Text(
                    stringResource(R.string.reports_selected_period, period.start, period.end),
                    color = tokens.textDim,
                    style = MzTypography.bodySmall,
                )
                Text(
                    stringResource(R.string.reports_rates_period_explanation),
                    color = tokens.textDim,
                    style = MzTypography.bodySmall,
                )
                Column(Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RateTile(
                        stringResource(R.string.stats_savings_rate),
                        data.savingsRate,
                        data.savingsSeries,
                        data.rateSeriesDates,
                        null,
                        stringResource(
                            R.string.reports_saved_from_income,
                            displaySigned(data.savingsMinor, hideAmounts),
                            displayAmount(data.incomeMinor, hideAmounts),
                        ),
                        hideAmounts,
                        Modifier.fillMaxWidth(),
                    )
                    RateTile(
                        stringResource(R.string.stats_invest_rate),
                        data.investRate,
                        data.investSeries,
                        data.rateSeriesDates,
                        investmentRateTargetBps,
                        stringResource(
                            R.string.reports_invested_from_income,
                            displayAmount(data.investedMinor, hideAmounts),
                            displayAmount(data.incomeMinor, hideAmounts),
                        ),
                        hideAmounts,
                        Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    stringResource(R.string.reports_invest_rate_explanation),
                    color = tokens.textDim,
                    style = MzTypography.bodySmall,
                )
            }
        }
        Column {
            ShareableCard(stringResource(R.string.stats_debt_to_income), share) {
                Text(stringResource(R.string.stats_is_my_debt_load_sustainable), color = tokens.textDim, style = MzTypography.bodySmall)
                RatioBenchmark(data.debtToIncome, DEBT_TO_INCOME_CEILING_BPS, hideAmounts)
                Text(
                    stringResource(R.string.stats_debt_service_expenses, displayAmount(data.debtServiceMinor, hideAmounts)),
                    color = tokens.textDim,
                    style = MzTypography.bodySmall,
                )
            }
        }
        if (data.hasCreditCards) {
            Column {
                ShareableCard(stringResource(R.string.stats_credit_utilization), share) {
                    Text(
                        stringResource(R.string.stats_current_owed_versus_total_card_limits),
                        color = tokens.textDim,
                        style = MzTypography.bodySmall,
                    )
                    Text(if (hideAmounts) "•••" else data.creditUtilization?.let { percent(it) } ?: "—", style = MzTypography.amountLarge)
                }
            }
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun ReportRow(
    label: String,
    income: String,
    expense: String,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f), style = MzTypography.bodySmall)
        Text(income, Modifier.weight(1f), color = LocalMzTokens.current.income, style = MzTypography.amountSmall)
        Text(expense, Modifier.weight(1f), color = LocalMzTokens.current.expense, style = MzTypography.amountSmall)
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun ReportCategoryTree(
    title: String,
    isIncome: Boolean,
    categories: List<ReportCategory>,
    expanded: Set<String>,
    onExpand: (String) -> Unit,
    goDeeper: (String) -> Unit,
    hideAmounts: Boolean,
) {
    val tokens = LocalMzTokens.current
    val total = categories.sumOf { it.amountMinor }
    Text(
        "$title (${categories.size})",
        color =
            if (isIncome) {
                tokens.income
            } else {
                tokens.expense
            },
        style = MzTypography.title,
        modifier = Modifier.padding(top = 12.dp),
    )
    Text(
        displaySigned(
            if (isIncome) {
                total
            } else {
                -total
            },
            hideAmounts,
        ),
        color =
            if (isIncome) {
                tokens.income
            } else {
                tokens.expense
            },
        style = MzTypography.amountSmall,
    )
    ReportCategoryRows(categories, expanded, onExpand, goDeeper, hideAmounts, isIncome)
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun ReportCategoryRows(
    categories: List<ReportCategory>,
    expanded: Set<String>,
    onExpand: (String) -> Unit,
    goDeeper: (String) -> Unit,
    hideAmounts: Boolean,
    isIncome: Boolean,
    level: Int = 0,
) {
    val tokens = LocalMzTokens.current
    val sign = if (isIncome) 1 else -1
    val color = if (isIncome) tokens.income else tokens.expense
    categories.forEach { category ->
        Row(
            Modifier.fillMaxWidth().height(54.dp).padding(start = (level * 16).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).clickable { goDeeper(category.id) }.padding(vertical = 4.dp)) {
                Text(category.name, style = MzTypography.body)
                Text(changeText(category.change, hideAmounts), color = tokens.textDim, style = MzTypography.labelCaps)
            }
            Text(displaySigned(sign * category.amountMinor, hideAmounts), color = color, style = MzTypography.amountSmall)
            if (category.children.isNotEmpty()) {
                IconButton(onClick = { onExpand(category.id) }) {
                    MzIcon(
                        if (category.id in expanded) "expand_less" else "expand_more",
                        if (category.id in
                            expanded
                        ) {
                            stringResource(R.string.stats_collapse, category.name)
                        } else {
                            stringResource(R.string.stats_expand, category.name)
                        },
                    )
                }
            }
        }
        if (category.id in expanded) {
            ReportCategoryRows(category.children, expanded, onExpand, goDeeper, hideAmounts, isIncome, level + 1)
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun RateTile(
    label: String,
    rate: Long?,
    history: List<Long>,
    dates: List<java.time.LocalDate>,
    target: Long?,
    detail: String,
    hideAmounts: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalMzTokens.current
    Column(modifier.background(tokens.raisedSurface, MzShapes.inner).padding(12.dp)) {
        Text(label.uppercase(), color = tokens.textDim, style = MzTypography.labelCaps)
        Text(if (hideAmounts) "•••" else rate?.let(::percent) ?: "—", style = MzTypography.amountLarge)
        if (target !=
            null
        ) {
            Text(stringResource(R.string.stats_target, percent(target)), color = tokens.accentText, style = MzTypography.bodySmall)
        }
        Text(detail, color = tokens.textDim, style = MzTypography.bodySmall)
        MzLineChart(
            history,
            Modifier.fillMaxWidth(),
            hideAmounts = hideAmounts,
            chartHeight = 82.dp,
            xAxisLabels = chartDateLabels(dates),
            pointLabels = chartPointDateLabels(dates),
            formatValue = ::percent,
        )
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun RatioBenchmark(
    value: Long?,
    ceiling: Long,
    hideAmounts: Boolean,
) {
    val tokens = LocalMzTokens.current
    val ratio = (value ?: 0L).coerceAtLeast(0L)
    val max = maxOf(ceiling * 2, ratio, 1L)
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(if (hideAmounts) "••••" else value?.let(::percent) ?: "—", style = MzTypography.amountLarge)
        Box(Modifier.fillMaxWidth().height(18.dp), contentAlignment = Alignment.CenterStart) {
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(tokens.raisedSurface),
            )
            Spacer(
                Modifier
                    .fillMaxWidth((ratio.toFloat() / max).coerceIn(0f, 1f))
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(tokens.income),
            )
            Box(
                Modifier.fillMaxWidth((ceiling.toFloat() / max).coerceIn(0f, 1f)).height(18.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Spacer(Modifier.size(2.dp, 16.dp).background(tokens.warning))
            }
        }
        Text(stringResource(R.string.stats_safe_ceiling, percent(ceiling)), color = tokens.textDim, style = MzTypography.labelCaps)
    }
}

private fun toggle(
    expanded: Set<String>,
    key: String,
): Set<String> = if (key in expanded) expanded - key else expanded + key

private fun displaySigned(
    amount: Long,
    hidden: Boolean,
): String = if (hidden) "••••" else (if (amount >= 0L) "+" else "−") + amount(kotlin.math.abs(amount))

private fun displayAmount(
    amount: Long,
    hidden: Boolean,
): String = if (hidden) "••••" else amount(amount)

private fun compactAmount(amount: Long): String =
    "${BigDecimal.valueOf(amount).movePointLeft(5).setScale(1, java.math.RoundingMode.HALF_UP)}k"

private fun percent(basisPoints: Long): String {
    val absolute = kotlin.math.abs(basisPoints)
    val sign = if (basisPoints < 0L) "−" else ""
    return "$sign${absolute / 100}.${(absolute % 100).toString().padStart(2, '0')}%"
}
