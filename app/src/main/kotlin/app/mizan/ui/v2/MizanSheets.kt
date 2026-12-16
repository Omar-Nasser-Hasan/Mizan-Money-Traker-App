// Copyright (c) 2026 Mizan contributors
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.mizan.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.mizan.R
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanShape
import app.mizan.ui.v2.theme.MizanSpace
import app.mizan.ui.v2.theme.MizanType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * A modal bottom sheet on `card` with a 36×4 handle, rounded top corners and 20 dp of content padding. With a [title] it
 * adds the header (title, optional [subtitle] and a close button); [expanded] opens it fully, as the Category picker does.
 */
@Composable
@Suppress("ktlint:standard:function-naming")
fun BottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    title: String? = null,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = Mizan.colors
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = expanded),
        shape = MizanShape.sheet,
        containerColor = colors.card,
        contentColor = colors.text,
        scrimColor = colors.scrim,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(MizanShape.pill)
                    .background(colors.line2),
            )
        },
    ) {
        Column(modifier = Modifier.padding(horizontal = MizanSpace.screen, vertical = 20.dp)) {
            if (title != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MizanType.sheetTitle)
                        if (subtitle != null) Text(subtitle, color = colors.dim, style = MizanType.sub)
                    }
                    IconAction("close", stringResource(R.string.ui_close), onDismissRequest, tint = colors.dim)
                }
            }
            content()
        }
    }
}

/**
 * A confirmation dialog on `raised`: a 20 sp title, a `dim` body and the actions stacked full width. Put the safe choice
 * first as a primary button, and a destructive one as a [MizanButtonKind.Danger] button.
 */
@Composable
@Suppress("ktlint:standard:function-naming")
fun ConfirmDialog(
    title: String,
    body: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable ColumnScope.() -> Unit,
) {
    val colors = Mizan.colors
    Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier =
                modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .clip(MizanShape.dialog)
                    .background(colors.raised)
                    .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(title, color = colors.text, style = MizanType.sheetTitle)
            Text(body, color = colors.dim, style = MizanType.body.copy(fontSize = 14.5.sp))
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = actions)
        }
    }
}

/** An inverted snackbar (`text` background, `bg` text, radius 14) with an underlined action such as Undo. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun UndoSnackbar(
    data: SnackbarData,
    modifier: Modifier = Modifier,
) {
    val colors = Mizan.colors
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MizanShape.field)
                .background(colors.text)
                .padding(start = 16.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            data.visuals.message,
            modifier = Modifier.weight(1f).padding(vertical = 12.dp),
            color = colors.bg,
            style = MizanType.body.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
        )
        data.visuals.actionLabel?.let { action ->
            Box(
                modifier =
                    Modifier
                        .defaultMinSize(minWidth = MizanSpace.touch, minHeight = MizanSpace.touch)
                        .clip(MizanShape.field)
                        .clickable(role = Role.Button) { data.performAction() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    action,
                    modifier = Modifier.padding(horizontal = 12.dp),
                    color = colors.bg,
                    style = MizanType.body.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline),
                )
            }
        }
    }
}

/** The host for [UndoSnackbar]; [bottomClearance] is the space it keeps above whatever sits at the bottom of the screen. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun UndoSnackbarHost(
    state: SnackbarHostState,
    modifier: Modifier = Modifier,
    bottomClearance: Dp = MizanSpace.snackbarBottom,
) {
    SnackbarHost(state, modifier.padding(start = 16.dp, end = 16.dp, bottom = bottomClearance)) { UndoSnackbar(it) }
}

@Composable
@Suppress("ktlint:standard:function-naming")
fun DatePickerSheet(
    date: LocalDate,
    onDismissRequest: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
) {
    val initial = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = initial)
    DatePickerDialogContent(state, onDismissRequest, onDateSelected)
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun DatePickerDialogContent(
    state: DatePickerState,
    onDismissRequest: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
) {
    val colors = Mizan.colors
    DatePickerDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { selected ->
                        onDateSelected(Instant.ofEpochMilli(selected).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                },
            ) { Text(stringResource(R.string.ui_apply), color = colors.accentText) }
        },
        dismissButton = { TextButton(onClick = onDismissRequest) { Text(stringResource(R.string.p13_cancel), color = colors.dim) } },
    ) { DatePicker(state = state) }
}
