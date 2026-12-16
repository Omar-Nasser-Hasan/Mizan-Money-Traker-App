// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mizan.R
import app.mizan.data.repository.MizanRepository
import app.mizan.domain.money.Money
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanType
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** What every amount shows instead of its digits while Hide amounts is on: "EGP ••••". */
internal const val HIDDEN_AMOUNT = "••••"

internal const val CODE_SIZE = 0.62f
internal const val CODE_ALPHA = 0.75f
internal const val DECIMALS_ALPHA = 0.62f

/**
 * The one way to show an amount. The currency code comes first in smaller type, then the sign and the number with its
 * decimals dimmed. Tabular figures, always left-to-right. Expense is coral with "−", income teal with "+", transfer
 * blue-gray with no sign, investment violet with an Invested tag, so the kind never relies on colour alone.
 */
@Composable
@Suppress("ktlint:standard:function-naming")
fun AmountText(
    minor: Long,
    currency: String,
    style: AmountStyle = AmountStyle.NEUTRAL,
    hideAmounts: Boolean,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MizanType.amountMedium,
    showCurrency: Boolean = true,
    color: Color? = null,
) {
    val colors = Mizan.colors
    val currencyDecimals = LocalCurrencyDecimals.current[currency]
    val formatted = formatMizanAmount(minor, currency, style, hideAmounts, showCurrency, currencyDecimals)
    val base =
        when {
            hideAmounts -> {
                colors.dim
            }

            color != null -> {
                color
            }

            else -> {
                when (style) {
                    AmountStyle.EXPENSE -> colors.expense
                    AmountStyle.INCOME -> colors.income
                    AmountStyle.TRANSFER -> colors.transfer
                    AmountStyle.INVESTMENT -> colors.investment
                    AmountStyle.NEUTRAL -> colors.text
                }
            }
        }
    val resolvedStyle = textStyle.copy(fontFeatureSettings = "tnum")
    val parts = amountParts(minor, currency, currencyDecimals, style)
    val textMeasurer = rememberTextMeasurer()
    val measuredWidth =
        remember(formatted, resolvedStyle, hideAmounts) {
            textMeasurer
                .measure(amountString(parts, currency, showCurrency, hideAmounts, base, resolvedStyle.fontSize), resolvedStyle)
                .size
                .width
        }
    val tagged = style == AmountStyle.INVESTMENT
    val description = if (tagged) "$formatted, ${stringResource(R.string.amount_invested_tag)}" else formatted
    BoxWithConstraints(modifier = modifier.semantics { contentDescription = description }) {
        val availableWidth = constraints.maxWidth.toFloat()
        val fit = if (availableWidth > 0f && measuredWidth > availableWidth) availableWidth / measuredWidth else 1f
        val fitted = if (fit < 1f) resolvedStyle.copy(fontSize = resolvedStyle.fontSize * fit) else resolvedStyle
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = amountString(parts, currency, showCurrency, hideAmounts, base, fitted.fontSize),
                color = base,
                maxLines = 1,
                softWrap = false,
                style = fitted,
            )
            if (tagged) InvestedTag()
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun AmountText(
    money: Money,
    style: AmountStyle = AmountStyle.NEUTRAL,
    hideAmounts: Boolean,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MizanType.amountMedium,
    showCurrency: Boolean = true,
) = AmountText(money.minor, money.currency, style, hideAmounts, modifier, textStyle, showCurrency)

/** The text drawn by [AmountText]: [formatMizanAmount] with the code and the decimals styled. */
internal fun amountString(
    parts: Pair<String, String>,
    currency: String,
    showCurrency: Boolean,
    hideAmounts: Boolean,
    color: Color,
    fontSize: TextUnit,
): AnnotatedString =
    buildAnnotatedString {
        if (hideAmounts) {
            append(if (showCurrency) "$currency $HIDDEN_AMOUNT" else HIDDEN_AMOUNT)
            return@buildAnnotatedString
        }
        if (showCurrency) {
            withStyle(
                SpanStyle(fontSize = fontSize * CODE_SIZE, fontWeight = FontWeight.SemiBold, color = color.copy(alpha = CODE_ALPHA)),
            ) { append("$currency ") }
        }
        append(parts.first)
        if (parts.second.isNotEmpty()) {
            withStyle(SpanStyle(color = color.copy(alpha = DECIMALS_ALPHA))) { append(parts.second) }
        }
    }

internal fun formatMizanAmount(
    money: Money,
    style: AmountStyle = AmountStyle.NEUTRAL,
    hideAmounts: Boolean = false,
): String = formatMizanAmount(money.minor, money.currency, style, hideAmounts)

/** Decimals of every currency in the currencies table; a currency missing from it falls back to [defaultCurrencyDecimals]. */
internal val LocalCurrencyDecimals = compositionLocalOf<Map<String, Int>> { emptyMap() }

/** Keeps [LocalCurrencyDecimals] in step with the currencies table so every amount uses its currency's real decimals. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun ProvideCurrencyDecimals(
    repository: MizanRepository,
    content: @Composable () -> Unit,
) {
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    val decimals = remember(currencies) { currencies.associate { it.code to it.decimals } }
    CompositionLocalProvider(LocalCurrencyDecimals provides decimals, content = content)
}

internal fun defaultCurrencyDecimals(currency: String): Int =
    when (currency) {
        "KWD" -> 3
        "JPY" -> 0
        else -> 2
    }

/** [formatMizanAmount] with the decimals of [currency] from the currencies table. */
@Composable
internal fun amountLabel(
    minor: Long,
    currency: String,
    style: AmountStyle = AmountStyle.NEUTRAL,
    hideAmounts: Boolean,
    showCurrency: Boolean = true,
): String = formatMizanAmount(minor, currency, style, hideAmounts, showCurrency, LocalCurrencyDecimals.current[currency])

/** The plain text of an amount, exactly what [AmountText] shows: "EGP − 280.00", or "EGP ••••" while hidden. */
internal fun formatMizanAmount(
    minor: Long,
    currency: String,
    style: AmountStyle,
    hideAmounts: Boolean,
    showCurrency: Boolean = true,
    currencyDecimals: Int? = null,
): String {
    if (hideAmounts) return if (showCurrency) "$currency $HIDDEN_AMOUNT" else HIDDEN_AMOUNT
    val (whole, fraction) = amountParts(minor, currency, currencyDecimals, style)
    return (if (showCurrency) "$currency " else "") + whole + fraction
}

/** The sign with the whole part, and the decimals with their point; the decimals are empty for a currency without any. */
internal fun amountParts(
    minor: Long,
    currency: String,
    currencyDecimals: Int? = null,
    style: AmountStyle = AmountStyle.NEUTRAL,
): Pair<String, String> {
    val decimals = currencyDecimals ?: defaultCurrencyDecimals(currency)
    val absolute = BigDecimal.valueOf(minor).abs().movePointLeft(decimals)
    val pattern = if (decimals == 0) "#,##0" else "#,##0.${"0".repeat(decimals)}"
    val value = DecimalFormat(pattern, DecimalFormatSymbols(Locale.US)).format(absolute)
    val sign =
        when (style) {
            AmountStyle.EXPENSE -> "− "
            AmountStyle.INCOME -> "+ "
            AmountStyle.TRANSFER, AmountStyle.INVESTMENT -> ""
            AmountStyle.NEUTRAL -> if (minor < 0) "− " else ""
        }
    val pieces = value.split('.')
    return (sign + pieces[0]) to if (pieces.size > 1) ".${pieces[1]}" else ""
}
