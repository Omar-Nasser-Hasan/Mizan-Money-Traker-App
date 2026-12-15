# P15 shipped UI audit

Result: PASS; 0 forbidden mock/flag or monetary-type findings.

The numeric literals below were reviewed. Remaining literals are layout/drawing coordinates, formatter patterns, currency decimal counts, percent/basis-point scaling, specification constants (gold ratios, 80/100 alerts, 7-day windows, 85 g nisab), and empty-form defaults. No fixed mock balances, merchants, rates, dates, or counts are used as financial data.

Money stays Long minor units; rates and quantities stay BigDecimal. Float/Double references below are chart geometry, gesture positions, waveform animation, and progress fractions, after monetary values have already been calculated. They never feed ledger, valuation, or displayed-money calculations.

## Floating-point presentation references

- `app/src/main/kotlin/app/mizan/ui/v2/AmountText.kt:71`: `val availableWidth = constraints.maxWidth.toFloat()`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:96`: `indexAt: (x: Float, width: Float) -> Int?,`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:101`: `detectTapGestures { onSelect(indexAt(it.x, size.width.toFloat())) }`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:104`: `onDragStart = { onSelect(indexAt(it.x, size.width.toFloat())) },`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:107`: `onHorizontalDrag = { change, _ -> onSelect(indexAt(change.position.x, size.width.toFloat())) },`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:111`: `onDragStart = { onSelect(indexAt(it.x, size.width.toFloat())) },`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:114`: `onDrag = { change, _ -> onSelect(indexAt(change.position.x, size.width.toFloat())) },`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:119`: `x: Float,`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:120`: `width: Float,`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:134`: `x: Float,`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:401`: `val incomeHeight = (income.getOrElse(index) { 0L }.toFloat() / absolute) * (midpoint - 8.dp.toPx())`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:402`: `val expenseHeight = (expense.getOrElse(index) { 0L }.toFloat() / absolute) * (midpoint - 8.dp.toPx())`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:655`: `kotlin.math.atan2((offset.y - center.y).toDouble(), (offset.x - center.x).toDouble()),`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:660`: `).toFloat()`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:664`: `running += slice.value.coerceAtLeast(0L).toFloat() / total * 360f`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:680`: `val gapDegrees = 2.dp.toPx() / (diameter * 0.39f) * (180f / Math.PI.toFloat())`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:683`: `val sweep = slice.value.coerceAtLeast(0L).toFloat() / total * 360f`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:745`: `val availableWidth = constraints.maxWidth.toFloat()`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:774`: `val before = cumulative.toFloat() / maxValue`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:776`: `val after = cumulative.toFloat() / maxValue`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:808`: `val width = available * slice.value.coerceAtLeast(0L).toFloat() / total`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:840`: `progress: Float,`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:917`: `val span = (scale.max - scale.min).toFloat().coerceAtLeast(1f)`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:953`: `strokeWidth: Float,`
- `app/src/main/kotlin/app/mizan/ui/v2/MzControls.kt:430`: `progress: Float,`
- `app/src/main/kotlin/app/mizan/ui/v2/V2DebtScreens.kt:541`: `MzBudgetBar(if (row.debt.principalMinor > 0L) row.balance.repaymentsMinor.toFloat() / row.debt.principalMinor else 1f)`
- `app/src/main/kotlin/app/mizan/ui/v2/V2GoalScreens.kt:255`: `MzBudgetBar(if (card.goal.targetMinor > 0) card.progress.progressMinor.toFloat() / card.goal.targetMinor else 0f)`
- `app/src/main/kotlin/app/mizan/ui/v2/V2RecordsScreen.kt:568`: `.toFloat()`
- `app/src/main/kotlin/app/mizan/ui/v2/V2StatsP8Screens.kt:212`: `val range = (maxValue - minValue).coerceAtLeast(1L).toFloat()`
- `app/src/main/kotlin/app/mizan/ui/v2/V2StatsP8Screens.kt:216`: `val yFor = { value: Long -> size.height - ((value - minValue).toFloat() / range * size.height) }`
- `app/src/main/kotlin/app/mizan/ui/v2/V2StatsP8Screens.kt:600`: `.fillMaxWidth((ratio.toFloat() / max).coerceIn(0f, 1f))`
- `app/src/main/kotlin/app/mizan/ui/v2/V2StatsP8Screens.kt:606`: `Modifier.fillMaxWidth((ceiling.toFloat() / max).coerceIn(0f, 1f)).height(18.dp),`
- `app/src/main/kotlin/app/mizan/ui/v2/V2StatsScreen.kt:1098`: `Spacer(Modifier.fillMaxWidth((value.toFloat() / maxOf(value, other, 1L)).coerceIn(0.02f, 1f)).height(6.dp).background(color))`
- `app/src/main/kotlin/app/mizan/ui/v2/V2VoiceReviewScreen.kt:354`: `val height = size.height * (.12f + wave.toFloat() * .8f)`

## Numeric text and defaults reviewed

- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:610`: `absolute >= java.math.BigDecimal("1000000") -> java.math.BigDecimal("1000000")`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:611`: `absolute >= java.math.BigDecimal("1000") -> java.math.BigDecimal("1000")`
- `app/src/main/kotlin/app/mizan/ui/v2/MzCharts.kt:902`: `val step = if (major >= java.math.BigDecimal("100000")) magnitude else magnitude.multiply(java.math.BigDecimal("0.5"))`
- `app/src/main/kotlin/app/mizan/ui/v2/V2AddHoldingScreen.kt:58`: `var identifier by rememberSaveable { mutableStateOf("21K") }`
- `app/src/main/kotlin/app/mizan/ui/v2/V2AddHoldingScreen.kt:61`: `var karat by rememberSaveable { mutableStateOf("21K") }`
- `app/src/main/kotlin/app/mizan/ui/v2/V2AssetDetailScreen.kt:76`: `var range by rememberSaveable { mutableStateOf("6M") }`
- `app/src/main/kotlin/app/mizan/ui/v2/V2AssetDetailScreen.kt:361`: `detailMetrics.xirr?.let { "${it.multiply(BigDecimal(100)).setScale(1, RoundingMode.HALF_UP)}% p.a." } ?: "—",`
- `app/src/main/kotlin/app/mizan/ui/v2/V2AssetTradeScreen.kt:70`: `var fee by rememberSaveable { mutableStateOf("0") }`
- `app/src/main/kotlin/app/mizan/ui/v2/V2CurrenciesSettings.kt:60`: `require(percentage >= BigDecimal.ZERO && percentage <= BigDecimal("100"))`
- `app/src/main/kotlin/app/mizan/ui/v2/V2CurrenciesSettings.kt:81`: `var spread by remember { mutableStateOf("0") }`
- `app/src/main/kotlin/app/mizan/ui/v2/V2PlanScreens.kt:665`: `var interval by rememberSaveable(paymentId) { mutableStateOf("1") }`
- `app/src/main/kotlin/app/mizan/ui/v2/V2PlanScreens.kt:668`: `var lead by rememberSaveable(paymentId) { mutableStateOf("0") }`
- `app/src/main/kotlin/app/mizan/ui/v2/V2SettingsHub.kt:81`: `mutableStateOf(state?.get(SettingText.INVEST_RATE_TARGET) ?: "15")`
- `app/src/main/kotlin/app/mizan/ui/v2/V2SettingsHub.kt:149`: `BigDecimal(investmentTarget).let { it >= BigDecimal.ZERO && it <= BigDecimal("100") }`
- `app/src/main/kotlin/app/mizan/ui/v2/V2ZakatSettings.kt:184`: `var grams by remember { mutableStateOf("85") }`
- `app/src/main/kotlin/app/mizan/ui/v2/V2ZakatSettings.kt:185`: `var month by remember { mutableStateOf("9") }`
- `app/src/main/kotlin/app/mizan/ui/v2/V2ZakatSettings.kt:186`: `var day by remember { mutableStateOf("1") }`

## Findings

None.
