// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.mizan.R
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanShape
import app.mizan.ui.v2.theme.MizanSpace
import app.mizan.ui.v2.theme.MizanType
import app.mizan.ui.v2.theme.tint16

@Composable
@Suppress("ktlint:standard:function-naming")
private fun CardSurface(
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val colors = Mizan.colors
    Surface(
        modifier = modifier,
        shape = MizanShape.card,
        color = colors.card,
        contentColor = colors.text,
        border = BorderStroke(1.dp, colors.line),
        content = content,
    )
}

/** A card with 16 dp padding (20 for a hero) and 12 dp between its children. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun MizanCard(
    modifier: Modifier = Modifier,
    hero: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    CardSurface(modifier) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(if (hero) MizanSpace.heroPad else MizanSpace.cardPad),
            verticalArrangement = Arrangement.spacedBy(MizanSpace.inCard),
            content = content,
        )
    }
}

/** A card without padding, for rows that run edge to edge and for content that pads itself. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun ListCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    CardSurface(modifier) { Column(content = content) }
}

/**
 * One row of a [ListCard]: a leading [IconTile], a title and a one-line subtitle, then a trailing amount, value, switch or
 * chevron. The divider is drawn below the row; the last row of a card passes `divider = false`.
 */
@Composable
@Suppress("ktlint:standard:function-naming")
fun ListRow(
    iconName: String,
    iconDescription: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    iconColor: Color = Mizan.colors.primary,
    divider: Boolean = true,
    trailing: @Composable () -> Unit = {},
) {
    val colors = Mizan.colors
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = MizanSpace.rowMinHeight)
                    .padding(horizontal = MizanSpace.cardPad, vertical = 10.dp)
                    .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(iconName, iconDescription, iconColor)
            Spacer(Modifier.width(MizanSpace.inCard))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MizanType.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = colors.dim, style = MizanType.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(MizanSpace.inCard))
            trailing()
        }
        if (divider) HorizontalDivider(color = colors.line, thickness = 1.dp)
    }
}

/** The coloured square that leads a row: the colour at 16% behind an icon in that colour. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun IconTile(
    iconName: String,
    description: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    val shape =
        if (size >= 56.dp) {
            RoundedCornerShape(20.dp)
        } else if (size < 36.dp) {
            RoundedCornerShape(9.dp)
        } else {
            MizanShape.tile
        }
    Box(
        modifier = modifier.size(size).clip(shape).background(color.tint16()),
        contentAlignment = Alignment.Center,
    ) {
        MzIcon(iconName, description, tint = color, size = (size.value * 0.55f).sp)
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun CapsLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text.uppercase(), modifier = modifier, color = Mizan.colors.dim, style = MizanType.labelCaps)
}

/** A text link such as "See all": 13 sp in the accent colour with a 48 dp touch target. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun TextLink(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.heightIn(min = MizanSpace.touch).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Text(label, color = Mizan.colors.accentText, style = MizanType.chip.copy(fontSize = 13.sp))
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, modifier = Modifier.weight(1f), style = MizanType.section)
        if (actionLabel != null && onAction != null) TextLink(actionLabel, onAction)
    }
}

enum class NoteVariant(
    val icon: String,
) {
    Info("info"),
    Warning("warning"),
    Lock("lock"),
}

/** An inline note on a `raised` panel: an icon and 13 sp text. Pass [onClick] to make it a link to the fix. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun NoteBox(
    text: String,
    modifier: Modifier = Modifier,
    variant: NoteVariant = NoteVariant.Info,
    onClick: (() -> Unit)? = null,
) {
    val colors = Mizan.colors
    val tint = if (variant == NoteVariant.Warning) colors.warning else colors.dim
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MizanShape.field)
                .background(colors.raised)
                .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }
                .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        MzIcon(variant.icon, "", tint = tint, size = 18.sp)
        Text(text, color = colors.text, style = MizanType.bodySmall)
    }
}

/** An age and source such as "26 h old · gold price": `warning` when stale, `dim` when fresh. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun StaleBadge(
    text: String,
    modifier: Modifier = Modifier,
    stale: Boolean = true,
) {
    val tint = if (stale) Mizan.colors.warning else Mizan.colors.dim
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        MzIcon("schedule", "", tint = tint, size = 14.sp)
        Text(text, color = tint, style = MizanType.sub.copy(fontWeight = FontWeight.SemiBold))
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        modifier = modifier.clip(MizanShape.pill).background(color.tint16()).padding(horizontal = 9.dp, vertical = 3.dp),
        color = color,
        style = MizanType.sub.copy(fontWeight = FontWeight.SemiBold),
        maxLines = 1,
    )
}

/** The pill that stands in for an amount when its currency has no exchange rate. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun NoRatePill(modifier: Modifier = Modifier) {
    StatusPill(stringResource(R.string.no_rate), Mizan.colors.warning, modifier)
}

/** A small uppercase tag on a `raised` chip, such as a currency code. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun Tag(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Mizan.colors.dim,
) {
    Text(
        text.uppercase(),
        modifier =
            modifier
                .clip(RoundedCornerShape(6.dp))
                .background(Mizan.colors.raised)
                .padding(horizontal = 7.dp, vertical = 2.dp),
        color = color,
        style = MizanType.labelCaps.copy(fontSize = 10.5.sp, letterSpacing = 0.06.em),
        maxLines = 1,
    )
}

/** Marks an investment amount so its kind never depends on the violet alone. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun InvestedTag(modifier: Modifier = Modifier) {
    Tag(stringResource(R.string.amount_invested_tag), modifier, Mizan.colors.investment)
}

/** What a screen shows when there is nothing to list: a 64 dp tile, a title, one line and one action. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun EmptyState(
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    iconName: String = "account_balance_wallet",
) {
    val colors = Mizan.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconTile(iconName, stringResource(R.string.ui_empty), colors.accentText, size = 64.dp)
        Text(title, color = colors.text, style = MizanType.section, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        Text(description, color = colors.dim, style = MizanType.body.copy(fontSize = 14.sp), textAlign = TextAlign.Center)
        MizanButton(actionLabel, onAction, Modifier.padding(top = 8.dp), MizanButtonKind.Secondary)
    }
}

/** A block in the `skeleton` colour; stack them in the shape of the page that is loading. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun Skeleton(
    modifier: Modifier = Modifier,
    height: Dp = 16.dp,
) {
    Box(modifier = modifier.height(height).background(Mizan.colors.skeleton, MizanShape.tile))
}

/** A 160×136 account card for the Home row: tile and currency tags, name, type and the balance slot. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun AccountCard(
    name: String,
    type: String,
    iconName: String,
    tint: Color,
    currencies: List<String>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    balance: @Composable () -> Unit,
) {
    val colors = Mizan.colors
    Surface(
        onClick = onClick,
        modifier = modifier.size(width = 160.dp, height = 136.dp),
        shape = MizanShape.card,
        color = colors.card,
        contentColor = colors.text,
        border = BorderStroke(1.dp, colors.line),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                IconTile(iconName, "", tint)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { currencies.forEach { Tag(it) } }
            }
            Column {
                Text(
                    name,
                    style = MizanType.rowTitle.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(type, color = colors.dim, style = MizanType.sub.copy(fontSize = 12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.padding(top = 4.dp)) { balance() }
            }
        }
    }
}

/**
 * This month at a glance: expense and income amounts, an 8 dp beam (expense at the left, income at the right, each as
 * wide as its share of the two) and the net. While amounts are hidden the beam is drawn flat, because its proportions
 * would give the amounts away.
 */
@Composable
@Suppress("ktlint:standard:function-naming")
fun MonthBeam(
    expenseMinor: Long,
    incomeMinor: Long,
    currency: String,
    hideAmounts: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = Mizan.colors
    val net = incomeMinor - expenseMinor
    val total = (expenseMinor + incomeMinor).coerceAtLeast(1L).toFloat()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MizanSpace.inCard)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            AmountText(expenseMinor, currency, AmountStyle.EXPENSE, hideAmounts, textStyle = MizanType.amountRow)
            AmountText(incomeMinor, currency, AmountStyle.INCOME, hideAmounts, textStyle = MizanType.amountRow)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(colors.raised),
        ) {
            if (!hideAmounts && expenseMinor > 0) Box(Modifier.weight(expenseMinor / total).height(8.dp).background(colors.expense))
            if (!hideAmounts && incomeMinor > 0) Box(Modifier.weight(incomeMinor / total).height(8.dp).background(colors.income))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.home_net), color = colors.dim, style = MizanType.body.copy(fontSize = 14.sp))
            AmountText(
                kotlin.math.abs(net),
                currency,
                if (net >= 0) AmountStyle.INCOME else AmountStyle.EXPENSE,
                hideAmounts,
                textStyle = MizanType.amountMedium,
            )
        }
    }
}
