// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mizan.R
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanShape
import app.mizan.ui.v2.theme.MizanSpace
import app.mizan.ui.v2.theme.MizanType

private val ChipHeight = 36.dp

/**
 * A pill chip, 36 dp tall inside a 48 dp touch target. Selected is `primary` with `onPrimary` text. [leadingIcon] or
 * [dotColor] (an 8 dp colour dot, for accounts and currencies) lead the label.
 */
@Composable
@Suppress("ktlint:standard:function-naming")
fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: String? = null,
    dotColor: Color? = null,
) {
    val colors = Mizan.colors
    val content = if (selected) colors.onPrimary else colors.text
    Box(
        modifier =
            modifier
                .heightIn(min = MizanSpace.touch)
                .clip(MizanShape.pill)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.heightIn(min = ChipHeight),
            shape = MizanShape.pill,
            color = if (selected) colors.primary else Color.Transparent,
            contentColor = content,
            border = BorderStroke(1.dp, if (selected) colors.primary else colors.line2),
        ) {
            Row(
                modifier = Modifier.heightIn(min = ChipHeight).padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leadingIcon != null) MzIcon(leadingIcon, "", tint = content, size = 18.sp)
                if (dotColor != null) Box(Modifier.size(8.dp).background(dotColor, CircleShape))
                Text(label, style = MizanType.chip, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** One row of chips that scrolls sideways, so every option stays reachable at any width or font size. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun ChipRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * A pill track with one selected segment. [selectedColors] colours the selected label per segment, as the Entry kind
 * control does; the others are `dim`.
 */
@Composable
@Suppress("ktlint:standard:function-naming")
fun Segmented(
    options: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    selectedColors: List<Color>? = null,
) {
    val colors = Mizan.colors
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MizanShape.pill)
                .background(colors.card)
                .border(1.dp, colors.line, MizanShape.pill)
                .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = index == selectedIndex
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = MizanSpace.touch)
                        .clip(MizanShape.pill)
                        .clickable(role = Role.Tab) { onSelected(index) }
                        .semantics { this.selected = isSelected },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 40.dp)
                            .clip(MizanShape.pill)
                            .background(if (isSelected) colors.hi else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        option,
                        color = if (isSelected) selectedColors?.getOrNull(index) ?: colors.text else colors.dim,
                        style = MizanType.chip.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Text tabs that scroll sideways, with a 2 dp `primary` underline on the active one. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun Tabs(
    titles: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Mizan.colors
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = MizanSpace.screen),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            titles.forEachIndexed { index, title ->
                val isSelected = index == selectedIndex
                Box(
                    modifier =
                        Modifier
                            .heightIn(min = MizanSpace.touch)
                            .clickable(role = Role.Tab) { onSelected(index) }
                            .semantics { this.selected = isSelected }
                            .drawBehind {
                                if (isSelected) {
                                    drawLine(
                                        colors.primary,
                                        Offset(0f, size.height - 1.dp.toPx()),
                                        Offset(size.width, size.height - 1.dp.toPx()),
                                        strokeWidth = 2.dp.toPx(),
                                    )
                                }
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        title,
                        color = if (isSelected) colors.text else colors.dim,
                        style = MizanType.chip.copy(fontSize = 14.sp),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        HorizontalDivider(color = colors.line, thickness = 1.dp)
    }
}

/**
 * A labelled text field: the label above, then a 52 dp box. [errorText] turns the border `expense` and adds an error
 * line, and [hint] sits below. User text takes its direction from its content, so Arabic reads right to left.
 */
@Composable
@Suppress("ktlint:standard:function-naming")
fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    errorText: String? = null,
    masked: Boolean = false,
    hint: String? = null,
    leadingIcon: String? = null,
) {
    val colors = Mizan.colors
    var focused by remember { mutableStateOf(false) }
    val borderColor =
        when {
            errorText != null -> colors.expense
            focused -> colors.primary
            else -> colors.line2
        }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(label, color = colors.dim, style = MizanType.sub.copy(fontWeight = FontWeight.SemiBold))
        Spacer(Modifier.height(6.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (singleLine) FieldMinHeight else 88.dp)
                    .clip(MizanShape.field)
                    .background(colors.card)
                    .border(1.dp, borderColor, MizanShape.field)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) MzIcon(leadingIcon, "", tint = colors.dim, size = 20.sp)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier =
                    Modifier
                        .weight(1f)
                        .onFocusChanged { focused = it.isFocused }
                        .semantics {
                            contentDescription = label
                            if (errorText != null) error(errorText)
                        },
                enabled = enabled,
                textStyle = MizanType.body.copy(color = if (enabled) colors.text else colors.dim, textDirection = TextDirection.Content),
                cursorBrush = SolidColor(colors.primary),
                singleLine = singleLine,
                visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None,
            )
        }
        if (errorText != null) {
            Row(
                modifier = Modifier.padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MzIcon("error", "", tint = colors.expense, size = 16.sp)
                Text(errorText, color = colors.expense, style = MizanType.sub)
            }
        } else if (hint != null) {
            Text(hint, color = colors.dim, style = MizanType.sub, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

private val FieldMinHeight = 52.dp

/**
 * The Entry amount: the big [AmountText] in the kind's colour above an "Amount or calculation" field with the currency
 * button inside it. The field accepts typing, pasting and `=`; it is masked while amounts are hidden.
 */
@Composable
@Suppress("ktlint:standard:function-naming")
fun AmountInput(
    expression: String,
    onExpressionChange: (String) -> Unit,
    previewMinor: Long,
    currency: String,
    style: AmountStyle,
    hideAmounts: Boolean,
    onCurrencyClick: () -> Unit,
    modifier: Modifier = Modifier,
    errorText: String? = null,
) {
    val colors = Mizan.colors
    val label = stringResource(R.string.entry_amount_label)
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AmountText(previewMinor, currency, style, hideAmounts, textStyle = MizanType.amountEntry)
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = MizanSpace.touch)
                    .clip(MizanShape.field)
                    .background(colors.card)
                    .border(1.dp, if (errorText != null) colors.expense else colors.line2, MizanShape.field)
                    .padding(start = 14.dp, end = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = colors.dim, style = MizanType.sub.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold))
            BasicTextField(
                value = expression,
                onValueChange = onExpressionChange,
                modifier =
                    Modifier
                        .weight(1f)
                        .semantics {
                            contentDescription = label
                            if (errorText != null) error(errorText)
                        },
                textStyle =
                    MizanType.amountRow.copy(color = colors.text, textAlign = TextAlign.End, textDirection = TextDirection.Ltr),
                cursorBrush = SolidColor(colors.primary),
                singleLine = true,
                visualTransformation = if (hideAmounts) PasswordVisualTransformation() else VisualTransformation.None,
            )
            Box(
                modifier =
                    Modifier
                        .defaultMinSize(minWidth = 44.dp, minHeight = MizanSpace.touch)
                        .clip(MizanShape.tile)
                        .background(colors.raised)
                        .clickable(role = Role.Button, onClick = onCurrencyClick),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    currency,
                    color = colors.text,
                    style = MizanType.button.copy(fontSize = 16.sp),
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
        if (errorText != null) {
            Row(
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MzIcon("error", "", tint = colors.expense, size = 16.sp)
                Text(errorText, color = colors.expense, style = MizanType.sub)
            }
        }
    }
}

/** The Entry keypad: a 4-column grid with 8 dp gaps, digits on `raised` and operators on `hi` in the accent colour. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun Keypad(
    onKey: (String) -> Unit,
    modifier: Modifier = Modifier,
    keys: List<String> = listOf("7", "8", "9", "÷", "4", "5", "6", "×", "1", "2", "3", "−", ".", "0", "⌫", "+", "="),
) {
    val colors = Mizan.colors
    val backspace = stringResource(R.string.keypad_backspace)
    // DESIGN-QUESTION: the handoff keypad is 4×4 without "="; Entry still needs "=" to finish a calculation, so it stays as a full-width last row.
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        keys.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    val operator = key !in "0123456789"
                    Box(
                        modifier =
                            Modifier
                                .weight(if (row.size == 1) 4f else 1f)
                                .heightIn(min = KeyMinHeight)
                                .clip(MizanShape.field)
                                .background(if (operator) colors.hi else colors.raised)
                                .clickable(role = Role.Button) { onKey(key) }
                                .semantics { if (key == "⌫") contentDescription = backspace },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (key == "⌫") {
                            MzIcon("backspace", backspace, tint = colors.accentText, size = 24.sp)
                        } else {
                            Text(key, color = if (operator) colors.accentText else colors.text, style = MizanType.keypad)
                        }
                    }
                }
            }
        }
    }
}

private val KeyMinHeight = 50.dp

/** A picker that opens a sheet: a 32 dp tile, a small label and the chosen value, with a dropdown chevron. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun PickerRow(
    label: String,
    value: String,
    iconName: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Mizan.colors
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = FieldMinHeight)
                .clip(MizanShape.field)
                .background(colors.card)
                .border(1.dp, colors.line, MizanShape.field)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(MizanSpace.inCard),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(iconName, "", tint, size = 32.dp)
        Column(Modifier.weight(1f)) {
            Text(label, color = colors.dim, style = MizanType.sub.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold))
            Text(
                value,
                style = MizanType.body.copy(fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Content),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        MzIcon("keyboard_arrow_down", "", tint = colors.dim)
    }
}

private val SwitchWidth = 46.dp
private val SwitchHeight = 28.dp
private val ThumbSize = 20.dp

/** A labelled switch row: a 46×28 track (`primary` on, `hi` off) with a 20 dp thumb. The whole row toggles. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun Toggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = Mizan.colors
    val thumbOffset by animateDpAsState(if (checked) SwitchWidth - ThumbSize - 8.dp else 0.dp, label = "toggle")
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = MizanSpace.touch)
                .semantics(mergeDescendants = true) {
                    contentDescription = label
                    role = Role.Switch
                    toggleableState = ToggleableState(checked)
                }.clickable(enabled = enabled) { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.spacedBy(MizanSpace.inCard),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), color = colors.text, style = MizanType.body)
        Box(
            modifier =
                Modifier
                    .size(SwitchWidth, SwitchHeight)
                    .alpha(if (enabled) 1f else 0.5f)
                    .clip(MizanShape.pill)
                    .background(if (checked) colors.primary else colors.hi)
                    .padding(4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.offset(x = thumbOffset).size(ThumbSize).background(if (checked) colors.onPrimary else colors.dim, CircleShape))
        }
    }
}
