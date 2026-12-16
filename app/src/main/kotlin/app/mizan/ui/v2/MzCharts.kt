// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mizan.R
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanColors
import app.mizan.ui.v2.theme.MizanType
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class MzDonutSlice(
    val label: String,
    val value: Long,
    val color: Color,
)

/** Labels for a list of dates, formatted only when asked for: a chart reads three axis ticks and the selected point. */
internal class LazyDateLabels(
    private val dates: List<java.time.LocalDate>,
    private val format: (java.time.LocalDate) -> String,
) : AbstractList<String>() {
    override val size: Int get() = dates.size

    override fun get(index: Int): String = format(dates[index])
}

fun chartDateLabels(dates: List<java.time.LocalDate>): List<String> {
    if (dates.isEmpty()) return emptyList()
    val longRange =
        java.time.temporal.ChronoUnit.DAYS
            .between(dates.first(), dates.last()) >= 90L
    val formatter =
        java.time.format.DateTimeFormatter
            .ofPattern(if (longRange) "MMM yyyy" else "MMM d", java.util.Locale.ENGLISH)
    return LazyDateLabels(dates) { it.format(formatter) }
}

fun chartPointDateLabels(dates: List<java.time.LocalDate>): List<String> {
    val formatter =
        java.time.format.DateTimeFormatter
            .ofPattern("d MMM yyyy", java.util.Locale.ENGLISH)
    return LazyDateLabels(dates) { it.format(formatter) }
}

private fun selectionLabel(
    index: Int,
    pointLabels: List<String>,
    xAxisLabels: List<String>,
): String = pointLabels.getOrNull(index) ?: xAxisLabels.getOrNull(index).orEmpty()

/**
 * Point inspection shared by every chart: a tap, a long press followed by a drag, or a drag that starts out horizontal
 * selects the point under the finger. A drag that starts out vertical is left alone, so the page scrolls.
 */
private fun Modifier.chartInspection(
    vararg keys: Any?,
    indexAt: (x: Float, width: Float) -> Int?,
    onSelect: (Int?) -> Unit,
): Modifier =
    this
        .pointerInput(*keys) {
            detectTapGestures { onSelect(indexAt(it.x, size.width.toFloat())) }
        }.pointerInput(*keys) {
            detectHorizontalDragGestures(
                onDragStart = { onSelect(indexAt(it.x, size.width.toFloat())) },
                onDragEnd = { onSelect(null) },
                onDragCancel = { onSelect(null) },
                onHorizontalDrag = { change, _ -> onSelect(indexAt(change.position.x, size.width.toFloat())) },
            )
        }.pointerInput(*keys) {
            detectDragGesturesAfterLongPress(
                onDragStart = { onSelect(indexAt(it.x, size.width.toFloat())) },
                onDragEnd = { onSelect(null) },
                onDragCancel = { onSelect(null) },
                onDrag = { change, _ -> onSelect(indexAt(change.position.x, size.width.toFloat())) },
            )
        }

private fun chartIndexAt(
    x: Float,
    width: Float,
    slotCount: Int,
): Int {
    if (slotCount <= 1 || width <= 0f) return 0
    return (x / width * (slotCount - 1)).roundToInt().coerceIn(0, slotCount - 1)
}

private fun chartExactMoney(minor: Long): String =
    java.math.BigDecimal
        .valueOf(minor, 2)
        .setScale(2, java.math.RoundingMode.HALF_UP)
        .toPlainString()

private fun DrawScope.dimAfter(
    x: Float,
    tokens: MizanColors,
) {
    if (x >= size.width) return
    drawRect(
        color = tokens.bg.copy(alpha = 0.20f),
        topLeft = Offset(x, 0f),
        size = Size(size.width - x, size.height),
    )
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun MzChartCard(
    title: String,
    axisLabels: List<String> = emptyList(),
    modifier: Modifier = Modifier,
    chartHeight: androidx.compose.ui.unit.Dp = 180.dp,
    squareChart: Boolean = false,
    showGrid: Boolean = false,
    showAxisLabels: Boolean = false,
    content: @Composable (Modifier) -> Unit,
) {
    val tokens = Mizan.colors
    val selectedAxisLabels =
        when {
            axisLabels.size <= 3 -> axisLabels
            else -> listOf(axisLabels.first(), axisLabels[axisLabels.lastIndex / 2], axisLabels.last())
        }
    ListCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MizanType.section)
            HorizontalDivider(Modifier.padding(top = 10.dp), color = tokens.line, thickness = 1.dp)
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val chartBoxModifier =
                    if (squareChart) {
                        Modifier.size(minOf(maxWidth - 24.dp, 200.dp)).align(Alignment.Center)
                    } else {
                        Modifier.fillMaxWidth().height(chartHeight)
                    }
                Box(
                    modifier =
                        if (showGrid) {
                            chartBoxModifier.drawBehind {
                                repeat(3) { index ->
                                    val y = size.height * (index + 1) / 4f
                                    drawLine(
                                        color = tokens.line,
                                        start = Offset.Zero.copy(y = y),
                                        end = Offset(size.width, y),
                                        strokeWidth = 1.dp.toPx(),
                                    )
                                }
                            }
                        } else {
                            chartBoxModifier
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    content(Modifier.fillMaxSize())
                }
            }
            if (showAxisLabels) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    selectedAxisLabels.forEach { label ->
                        Text(label, color = tokens.dim, style = MizanType.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun MzSparkline(
    values: List<Long>,
    modifier: Modifier = Modifier,
    color: Color = Mizan.colors.primary,
) {
    Canvas(modifier = modifier.height(36.dp)) {
        val chartPoints = points(values)
        if (chartPoints.size < 2) return@Canvas
        val path = pathFor(chartPoints)
        val fill =
            Path().apply {
                addPath(path)
                lineTo(chartPoints.last().x, size.height)
                lineTo(chartPoints.first().x, size.height)
                close()
            }
        drawPath(fill, color.copy(alpha = 0.10f))
        drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun MzAreaChart(
    values: List<Long>,
    modifier: Modifier = Modifier,
    onPointSelected: (Int?) -> Unit = {},
    hideAmounts: Boolean,
    chartHeight: androidx.compose.ui.unit.Dp = 160.dp,
    xAxisLabels: List<String> = emptyList(),
    pointLabels: List<String> = emptyList(),
    includeZeroBaseline: Boolean = true,
    chartSlotCount: Int = values.size,
) {
    val tokens = Mizan.colors
    val selectedIndex = remember(values) { mutableStateOf<Int?>(null) }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(chartHeight), verticalAlignment = Alignment.CenterVertically) {
            val scale = scaleFor(values, includeZeroBaseline)
            ChartYAxisLabels(values, hideAmounts, Modifier.width(86.dp).fillMaxHeight(), scale = scale)
            Canvas(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .chartInspection(
                            values,
                            chartSlotCount,
                            indexAt = { x, width ->
                                if (values.isEmpty()) null else chartIndexAt(x, width, chartSlotCount).coerceAtMost(values.lastIndex)
                            },
                            onSelect = {
                                selectedIndex.value = it
                                onPointSelected(it)
                            },
                        ),
            ) {
                drawHorizontalGrid(tokens)
                val points = points(values, scale, chartSlotCount)
                if (points.isEmpty()) return@Canvas
                val path = pathFor(points)
                val fill =
                    Path().apply {
                        addPath(path)
                        lineTo(points.last().x, size.height)
                        lineTo(points.first().x, size.height)
                        close()
                    }
                drawPath(fill, tokens.primary.copy(alpha = 0.10f))
                drawPath(path, tokens.primary, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                selectedIndex.value?.let { index ->
                    val point = points[index]
                    dimAfter(point.x, tokens)
                    drawLine(tokens.dim, Offset(point.x, 0f), Offset(point.x, size.height), 1.dp.toPx())
                    drawCircle(tokens.primary, 5.dp.toPx(), point)
                }
            }
        }
        selectedIndex.value?.let { index ->
            Text(
                "${selectionLabel(
                    index,
                    pointLabels,
                    xAxisLabels,
                ).takeIf { it.isNotBlank() }?.plus(" · ").orEmpty()}${if (hideAmounts) "••••" else compactMoney(values[index])} EGP",
                color = tokens.text,
                style = MizanType.bodySmall,
                modifier = Modifier.padding(start = 86.dp, top = 4.dp),
                maxLines = 1,
                softWrap = false,
            )
        }
        ChartXAxisLabels(xAxisLabels)
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun MzLineChart(
    values: List<Long>,
    modifier: Modifier = Modifier,
    hideAmounts: Boolean,
    chartHeight: androidx.compose.ui.unit.Dp = 160.dp,
    xAxisLabels: List<String> = emptyList(),
    pointLabels: List<String> = emptyList(),
    formatValue: ((Long) -> String)? = null,
    chartSlotCount: Int = values.size,
) {
    val tokens = Mizan.colors
    val selectedIndex = remember(values) { mutableStateOf<Int?>(null) }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(chartHeight), verticalAlignment = Alignment.CenterVertically) {
            ChartYAxisLabels(values, hideAmounts, Modifier.width(86.dp).fillMaxHeight(), formatValue)
            Canvas(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .chartInspection(
                        values,
                        chartSlotCount,
                        indexAt = { x, width ->
                            if (values.isEmpty()) null else chartIndexAt(x, width, chartSlotCount).coerceAtMost(values.lastIndex)
                        },
                        onSelect = { selectedIndex.value = it },
                    ),
            ) {
                drawHorizontalGrid(tokens)
                val chartPoints = points(values, slotCount = chartSlotCount)
                if (chartPoints.size < 2) return@Canvas
                drawPath(pathFor(chartPoints), tokens.primary, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                selectedIndex.value?.let { index ->
                    val point = chartPoints[index]
                    dimAfter(point.x, tokens)
                    drawLine(tokens.dim, Offset(point.x, 0f), Offset(point.x, size.height), 1.dp.toPx())
                    drawCircle(tokens.primary, 5.dp.toPx(), point)
                }
            }
        }
        selectedIndex.value?.let { index ->
            Text(
                "${selectionLabel(index, pointLabels, xAxisLabels).takeIf { it.isNotBlank() }?.plus(" · ").orEmpty()}${if (hideAmounts) {
                    "••••"
                } else {
                    formatValue?.invoke(
                        values[index],
                    ) ?: compactMoney(values[index]) + " EGP"
                }}",
                color = tokens.text,
                style = MizanType.bodySmall,
                modifier = Modifier.padding(start = 86.dp, top = 4.dp),
                maxLines = 1,
                softWrap = false,
            )
        }
        ChartXAxisLabels(xAxisLabels)
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun MzBarChart(
    income: List<Long>,
    expense: List<Long>,
    modifier: Modifier = Modifier,
) {
    val tokens = Mizan.colors
    val selectedIndex = remember(income, expense) { mutableStateOf<Int?>(null) }
    Column(modifier.fillMaxWidth()) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .chartInspection(
                        income,
                        expense,
                        indexAt = { x, width ->
                            val count = max(income.size, expense.size)
                            if (count == 0 || width <= 0f) null else ((x / width) * count).toInt().coerceIn(0, count - 1)
                        },
                        onSelect = { selectedIndex.value = it },
                    ),
        ) {
            val count = max(income.size, expense.size)
            if (count == 0) return@Canvas
            val absolute = (income + expense).maxOfOrNull { kotlin.math.abs(it) }?.coerceAtLeast(1L) ?: 1L
            val midpoint = size.height / 2f
            val slot = size.width / count
            val bar = min(slot * 0.28f, 18.dp.toPx())
            drawLine(tokens.line, Offset.Zero.copy(y = midpoint), Offset(size.width, midpoint), 1.dp.toPx())
            repeat(count) { index ->
                val x = index * slot + slot / 2f
                val incomeHeight = (income.getOrElse(index) { 0L }.toFloat() / absolute) * (midpoint - 8.dp.toPx())
                val expenseHeight = (expense.getOrElse(index) { 0L }.toFloat() / absolute) * (midpoint - 8.dp.toPx())
                drawRect(tokens.income, Offset(x - bar - 2.dp.toPx(), midpoint - incomeHeight), Size(bar, incomeHeight))
                drawRect(tokens.expense, Offset(x + 2.dp.toPx(), midpoint), Size(bar, expenseHeight))
            }
            selectedIndex.value?.let { index ->
                val x = (index + 0.5f) * slot
                dimAfter(x, tokens)
                drawLine(tokens.dim, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            }
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun MzMultiLine(
    current: List<Long>,
    previous: List<Long>,
    lastYear: List<Long>?,
    modifier: Modifier = Modifier,
    hideAmounts: Boolean,
    chartHeight: androidx.compose.ui.unit.Dp = 160.dp,
    xAxisLabels: List<String> = emptyList(),
    pointLabels: List<String> = emptyList(),
    chartSlotCount: Int = current.size,
) {
    val tokens = Mizan.colors
    val all = current + previous + (lastYear ?: emptyList())
    val selectedIndex = remember(current, previous, lastYear) { mutableStateOf<Int?>(null) }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(chartHeight), verticalAlignment = Alignment.CenterVertically) {
            ChartYAxisLabels(all, hideAmounts, Modifier.width(86.dp).fillMaxHeight())
            Canvas(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .chartInspection(
                        current,
                        previous,
                        lastYear,
                        chartSlotCount,
                        indexAt = { x, width -> chartIndexAt(x, width, chartSlotCount) },
                        onSelect = { selectedIndex.value = it },
                    ),
            ) {
                val scale = scaleFor(all)
                drawHorizontalGrid(tokens)
                drawLineSeries(current, tokens.primary, 2.dp.toPx(), scale, chartSlotCount)
                drawLineSeries(previous, tokens.dim, 2.dp.toPx(), scale, chartSlotCount, dashed = true)
                lastYear?.let { drawLineSeries(it, tokens.transfer, 2.dp.toPx(), scale, chartSlotCount, dashed = true) }
                selectedIndex.value?.let { index ->
                    val currentPoints = points(current, scale, chartSlotCount)
                    val previousPoints = points(previous, scale, chartSlotCount)
                    val lastYearPoints = lastYear?.let { points(it, scale, chartSlotCount) }
                    val x = if (chartSlotCount <= 1) size.width / 2f else size.width * index / (chartSlotCount - 1)
                    dimAfter(x, tokens)
                    drawLine(tokens.dim, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                    currentPoints.getOrNull(index)?.let { drawCircle(tokens.primary, 4.dp.toPx(), it) }
                    previousPoints.getOrNull(index)?.let {
                        drawCircle(tokens.dim, 4.dp.toPx(), it)
                    }
                    lastYearPoints?.getOrNull(index)?.let {
                        drawCircle(tokens.transfer, 4.dp.toPx(), it)
                    }
                }
            }
        }
        selectedIndex.value?.let { index ->
            val currentValue = current.getOrNull(index)
            val previousValue = previous.getOrNull(index)
            val lastYearValue = lastYear?.getOrNull(index)
            Column(Modifier.padding(start = 86.dp, top = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val label = selectionLabel(index, pointLabels, xAxisLabels)
                if (label.isNotBlank()) Text(label, color = tokens.dim, style = MizanType.labelCaps)
                Text(
                    if (currentValue ==
                        null
                    ) {
                        stringResource(R.string.ui_current_period_not_reached_yet)
                    } else {
                        stringResource(
                            R.string.chart_current_period_value,
                            if (hideAmounts) "••••" else "EGP ${chartExactMoney(currentValue)}",
                        )
                    },
                    color = tokens.primary,
                    style = MizanType.bodySmall.copy(fontFeatureSettings = "tnum"),
                )
                previousValue?.let {
                    Text(
                        stringResource(R.string.chart_previous_period_value, if (hideAmounts) "••••" else "EGP ${chartExactMoney(it)}"),
                        color = tokens.dim,
                        style = MizanType.bodySmall.copy(fontFeatureSettings = "tnum"),
                    )
                }
                lastYearValue?.let {
                    Text(
                        stringResource(
                            R.string.chart_same_period_last_year_value,
                            if (hideAmounts) "••••" else "EGP ${chartExactMoney(it)}",
                        ),
                        color = tokens.transfer,
                        style = MizanType.bodySmall.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
        ChartXAxisLabels(xAxisLabels)
        Column(Modifier.fillMaxWidth().padding(start = 86.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                ChartLegendItem(stringResource(R.string.ui_current_period), tokens.primary)
                ChartLegendItem(stringResource(R.string.ui_previous_period), tokens.dim)
            }
            if (lastYear != null) {
                ChartLegendItem(stringResource(R.string.ui_same_period_last_year), tokens.transfer)
            }
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun ChartYAxisLabels(
    values: List<Long>,
    hideAmounts: Boolean,
    modifier: Modifier = Modifier,
    formatValue: ((Long) -> String)? = null,
    scale: SeriesScale = scaleFor(values),
) {
    val tokens = Mizan.colors
    val ticks = chartTicks(scale)
    Column(modifier, verticalArrangement = Arrangement.SpaceBetween) {
        ticks.forEach { value ->
            Text(
                if (hideAmounts) "•••" else formatValue?.invoke(value) ?: stringResource(R.string.chart_axis_egp, compactMoney(value)),
                color = tokens.dim,
                style = MizanType.labelCaps.copy(fontSize = 9.sp, fontFeatureSettings = "tnum"),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun ChartXAxisLabels(labels: List<String>) {
    if (labels.isEmpty()) return
    val tokens = Mizan.colors
    val visible = if (labels.size <= 3) labels else listOf(labels.first(), labels[labels.lastIndex / 2], labels.last())
    Row(Modifier.fillMaxWidth().padding(start = 86.dp, top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        visible.forEach { label ->
            Text(label, color = tokens.dim, style = MizanType.bodySmall, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun ChartLegendItem(
    label: String,
    color: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        androidx.compose.foundation.layout
            .Box(Modifier.size(9.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color))
        Text(label, color = Mizan.colors.dim, style = MizanType.bodySmall, maxLines = 1, softWrap = false)
    }
}

private fun chartTicks(scale: SeriesScale): List<Long> {
    val start = java.math.BigDecimal.valueOf(scale.min)
    val span =
        java.math.BigDecimal
            .valueOf(scale.max)
            .subtract(start)
    return (4 downTo 0).map { step ->
        start
            .add(
                span
                    .multiply(
                        java.math.BigDecimal.valueOf(step.toLong()),
                    ).divide(java.math.BigDecimal.valueOf(4L), 0, java.math.RoundingMode.HALF_UP),
            ).longValueExact()
    }
}

private fun DrawScope.drawHorizontalGrid(tokens: MizanColors) {
    val effect =
        androidx.compose.ui.graphics.PathEffect
            .dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
    repeat(5) { index ->
        val y = size.height * index / 4f
        drawLine(
            tokens.line,
            Offset(0f, y),
            Offset(size.width, y),
            strokeWidth = 1.dp.toPx(),
            pathEffect = effect,
        )
    }
}

private fun compactMoney(valueMinor: Long): String {
    val value = java.math.BigDecimal.valueOf(valueMinor, 2)
    val absolute = value.abs()
    val divisor =
        when {
            absolute >= java.math.BigDecimal("1000000") -> java.math.BigDecimal("1000000")
            absolute >= java.math.BigDecimal("1000") -> java.math.BigDecimal("1000")
            else -> java.math.BigDecimal.ONE
        }
    val suffix =
        when (divisor.toInt()) {
            1_000_000 -> "M"
            1_000 -> "k"
            else -> ""
        }
    val digits = if (suffix.isBlank()) 2 else 1
    val number = value.divide(divisor, digits, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    return number + suffix
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun MzDonut(
    slices: List<MzDonutSlice>,
    modifier: Modifier = Modifier,
    centerText: String,
    hideAmounts: Boolean,
    changeText: String? = null,
    selectedIndex: Int? = null,
    onSliceSelected: (Int) -> Unit = {},
) {
    val tokens = Mizan.colors
    val total = slices.sumOf { it.value.coerceAtLeast(0L) }.coerceAtLeast(1L)
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val diameter = minOf((maxWidth - 24.dp).coerceAtLeast(0.dp), 200.dp)
            Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
                Canvas(
                    modifier =
                        Modifier.fillMaxSize().pointerInput(slices) {
                            detectTapGestures { offset ->
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val angle =
                                    (
                                        (
                                            Math.toDegrees(
                                                kotlin.math.atan2((offset.y - center.y).toDouble(), (offset.x - center.x).toDouble()),
                                            ) +
                                                450
                                        ) %
                                            360
                                    ).toFloat()
                                var running = 0f
                                slices.forEachIndexed { index, slice ->
                                    val segmentStart = running
                                    running += slice.value.coerceAtLeast(0L).toFloat() / total * 360f
                                    if (angle >= segmentStart && (angle < running || index == slices.lastIndex)) {
                                        return@forEachIndexed onSliceSelected(index)
                                    }
                                }
                            }
                        },
                ) {
                    val diameter = size.minDimension
                    val stroke = 20.dp.toPx()
                    val arcDiameter = diameter - stroke
                    val inset = (diameter - arcDiameter) / 2f
                    val arcTopLeft = Offset(inset, inset)
                    val arcSize = Size(arcDiameter, arcDiameter)
                    val gapDegrees = 3.dp.toPx() / (arcDiameter / 2f) * (180f / Math.PI.toFloat())
                    var start = -90f
                    slices.forEachIndexed { index, slice ->
                        val sweep = slice.value.coerceAtLeast(0L).toFloat() / total * 360f
                        val hasGaps = slices.size > 1
                        drawArc(
                            color = if (selectedIndex != null && selectedIndex != index) slice.color.copy(alpha = 0.28f) else slice.color,
                            startAngle = start + if (hasGaps) gapDegrees / 2f else 0f,
                            sweepAngle = (sweep - if (hasGaps) gapDegrees else 0f).coerceAtLeast(0f),
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(stroke, cap = StrokeCap.Butt),
                        )
                        start += sweep
                    }
                }
                Column(
                    modifier = Modifier.fillMaxSize(0.7f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    chartCenterText(if (hideAmounts) HIDDEN_AMOUNT else centerText, MizanType.amountSmall)
                    changeText?.let {
                        chartCenterText(if (hideAmounts) HIDDEN_AMOUNT else it, MizanType.bodySmall, Mizan.colors.income)
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            slices.forEach { slice ->
                LegendRow(
                    slice.label,
                    slice.color,
                    percent = if (hideAmounts) "•••" else "${slice.value.coerceAtLeast(0L) * 100 / total}%",
                ) {
                    AmountText(slice.value, "EGP", hideAmounts = hideAmounts, textStyle = MizanType.amountSmall, showCurrency = false)
                }
            }
        }
    }
}

@Composable
private fun chartCenterText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    color: Color = Mizan.colors.text,
) {
    val textMeasurer =
        androidx.compose.ui.text
            .rememberTextMeasurer()
    val measuredWidth = remember(text, style) { textMeasurer.measure(AnnotatedString(text), style).size.width }
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val availableWidth = constraints.maxWidth.toFloat()
        val fit = if (availableWidth > 0f && measuredWidth > availableWidth) availableWidth / measuredWidth else 1f
        Text(
            text,
            color = color,
            style = if (fit < 1f) style.copy(fontSize = style.fontSize * fit) else style,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun MzWaterfall(
    values: List<Long>,
    modifier: Modifier = Modifier,
) {
    val tokens = Mizan.colors
    Canvas(modifier = modifier.fillMaxWidth().height(180.dp)) {
        if (values.isEmpty()) return@Canvas
        val maxValue =
            values
                .fold(0L) { total, value -> max(kotlin.math.abs(total), kotlin.math.abs(total + value)) }
                .coerceAtLeast(1L)
        var cumulative = 0L
        val width = size.width / values.size
        values.forEachIndexed { index, value ->
            val before = cumulative.toFloat() / maxValue
            cumulative += value
            val after = cumulative.toFloat() / maxValue
            val top = size.height / 2f - max(before, after) * size.height * 0.42f
            val height = kotlin.math.abs(after - before) * size.height * 0.42f
            drawRect(
                if (value >=
                    0
                ) {
                    tokens.income
                } else {
                    tokens.expense
                },
                Offset(index * width + width * 0.18f, top),
                Size(width * 0.64f, height.coerceAtLeast(2.dp.toPx())),
            )
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun MzCompositionBar(
    slices: List<MzDonutSlice>,
    modifier: Modifier = Modifier,
    hideAmounts: Boolean,
) {
    val total = slices.sumOf { it.value.coerceAtLeast(0L) }.coerceAtLeast(1L)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(modifier = Modifier.fillMaxWidth().height(12.dp)) {
            val gap = 2.dp.toPx()
            val available = (size.width - gap * (slices.size - 1).coerceAtLeast(0)).coerceAtLeast(0f)
            var start = 0f
            slices.forEach { slice ->
                val width = available * slice.value.coerceAtLeast(0L).toFloat() / total
                drawRoundRect(
                    slice.color,
                    Offset(start, 0f),
                    Size(width, size.height),
                    androidx.compose.ui.geometry
                        .CornerRadius(size.height / 2),
                )
                start += width + gap
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            slices.forEach { slice ->
                LegendRow(slice.label, slice.color) {
                    AmountText(slice.value, "EGP", hideAmounts = hideAmounts, textStyle = MizanType.amountSmall, showCurrency = false)
                }
            }
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun MzProgressRing(
    progress: Float,
    label: String,
    modifier: Modifier = Modifier,
) {
    val tokens = Mizan.colors
    Box(modifier = modifier.size(88.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val stroke = 8.dp.toPx()
            drawArc(tokens.raised, -90f, 360f, false, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(
                tokens.primary,
                -90f,
                360f * progress.coerceIn(0f, 1f),
                false,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                label,
                color = tokens.text,
                style = MizanType.section.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.ui_of_budget),
                color = tokens.dim,
                style = MizanType.bodySmall.copy(fontSize = 10.sp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

data class SeriesScale(
    val min: Long,
    val max: Long,
)

private fun scaleFor(
    values: List<Long>,
    includeZero: Boolean = true,
): SeriesScale {
    if (values.isEmpty()) return SeriesScale(0L, 1L)
    val rawMinimum = values.minOrNull() ?: 0L
    val rawMaximum = values.maxOrNull() ?: 1L
    if (includeZero) {
        val minimum = minOf(0L, rawMinimum)
        val ceiling = niceCeiling(rawMaximum.coerceAtLeast(1L))
        return SeriesScale(minimum, ceiling.coerceAtLeast(1L))
    }
    val span = (rawMaximum - rawMinimum).coerceAtLeast(1L)
    val padding = (span / 10L).coerceAtLeast(1L)
    return SeriesScale(rawMinimum - padding, rawMaximum + padding)
}

private fun niceCeiling(value: Long): Long {
    val major = java.math.BigDecimal.valueOf(value, 2)
    val exponent = major.precision() - major.scale() - 1
    val magnitude =
        java.math.BigDecimal.ONE
            .scaleByPowerOfTen(exponent)
    val step = if (major >= java.math.BigDecimal("100000")) magnitude else magnitude.multiply(java.math.BigDecimal("0.5"))
    val units = major.divide(step, 0, java.math.RoundingMode.CEILING)
    return units
        .multiply(step)
        .movePointRight(2)
        .setScale(0, java.math.RoundingMode.CEILING)
        .longValueExact()
}

private fun DrawScope.points(
    values: List<Long>,
    scale: SeriesScale = scaleFor(values),
    slotCount: Int = values.size,
): List<Offset> {
    if (values.isEmpty()) return emptyList()
    val span = (scale.max - scale.min).toFloat().coerceAtLeast(1f)
    return values.mapIndexed { index, value ->
        val x = if (slotCount <= 1) size.width / 2f else size.width * index / (slotCount - 1)
        val y = size.height - ((value - scale.min) / span) * size.height
        Offset(x, y)
    }
}

private fun pathFor(points: List<Offset>): Path =
    Path().apply {
        if (points.isEmpty()) return@apply
        moveTo(points.first().x, points.first().y)
        for (index in 0 until points.lastIndex) {
            val start = points[index]
            val end = points[index + 1]
            val previous = points[(index - 1).coerceAtLeast(0)]
            val next = points[(index + 2).coerceAtMost(points.lastIndex)]
            val deltaX = end.x - start.x
            val firstControl = Offset(start.x + deltaX / 3f, start.y + (end.y - previous.y) / 6f)
            val secondControl = Offset(end.x - deltaX / 3f, end.y - (next.y - start.y) / 6f)
            val lowY = min(start.y, end.y)
            val highY = max(start.y, end.y)
            cubicTo(
                firstControl.x,
                firstControl.y.coerceIn(lowY, highY),
                secondControl.x,
                secondControl.y.coerceIn(lowY, highY),
                end.x,
                end.y,
            )
        }
    }

private fun DrawScope.drawLineSeries(
    values: List<Long>,
    color: Color,
    strokeWidth: Float,
    scale: SeriesScale = scaleFor(values),
    slotCount: Int = values.size,
    dashed: Boolean = false,
) {
    val points = points(values, scale, slotCount)
    if (points.size < 2) return
    drawPath(
        pathFor(points),
        color,
        style =
            if (dashed) {
                Stroke(
                    strokeWidth,
                    pathEffect =
                        androidx.compose.ui.graphics.PathEffect
                            .dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
                )
            } else {
                Stroke(strokeWidth, cap = StrokeCap.Round)
            },
    )
}

/** One line of a chart legend: a 10 dp swatch, the name, an optional percentage in `dim` and the amount. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun LegendRow(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    percent: String? = null,
    amount: @Composable () -> Unit,
) {
    val colors = Mizan.colors
    Row(modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, color = colors.text, style = MizanType.bodySmall, modifier = Modifier.weight(1f), maxLines = 1)
        if (percent != null) {
            Text(percent, color = colors.dim, style = MizanType.bodySmall)
            Spacer(Modifier.width(12.dp))
        }
        amount()
    }
}

/**
 * A pill progress bar on a `raised` track. The fill is `income` while on track, `warning` from 80% and `expense` once
 * over; [paceMarker] draws a 2 dp tick where the spending should be by now. [color] overrides the status colour.
 */
@Composable
@Suppress("ktlint:standard:function-naming")
fun ProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    paceMarker: Float? = null,
    height: androidx.compose.ui.unit.Dp = 6.dp,
    color: Color? = null,
) {
    val colors = Mizan.colors
    val fill =
        color
            ?: if (progress >= 1f) {
                colors.expense
            } else if (progress >= 0.8f) {
                colors.warning
            } else {
                colors.income
            }
    val shown = progress.coerceIn(0f, 1f)
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(height)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(colors.raised)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f) },
    ) {
        Box(Modifier.fillMaxWidth(shown).height(height).background(fill))
        if (paceMarker != null) {
            Box(
                Modifier
                    .fillMaxWidth(paceMarker.coerceIn(0f, 1f))
                    .height(height),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(Modifier.width(2.dp).height(height).background(colors.text.copy(alpha = 0.7f)))
            }
        }
    }
}
