// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanShape
import app.mizan.ui.v2.theme.MizanSpace
import app.mizan.ui.v2.theme.MizanType

/** Primary is the one filled action of a screen; Danger is always outlined and never filled. */
enum class MizanButtonKind { Primary, Secondary, Ghost, Danger, Text }

private val ButtonMinHeight = 52.dp
private val ButtonSidePadding = 20.dp

/** Pill button, at least 52 dp tall. A disabled button is `raised` with `dim` text whatever its kind. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun MizanButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: MizanButtonKind = MizanButtonKind.Primary,
    enabled: Boolean = true,
    leadingIcon: String? = null,
) {
    val colors = Mizan.colors
    val container =
        when (kind) {
            MizanButtonKind.Primary -> colors.primary
            MizanButtonKind.Secondary -> colors.raised
            MizanButtonKind.Ghost, MizanButtonKind.Danger, MizanButtonKind.Text -> Color.Transparent
        }
    val content =
        when (kind) {
            MizanButtonKind.Primary -> colors.onPrimary
            MizanButtonKind.Secondary, MizanButtonKind.Ghost -> colors.text
            MizanButtonKind.Danger -> colors.expense
            MizanButtonKind.Text -> colors.accentText
        }
    val outline =
        when (kind) {
            MizanButtonKind.Primary, MizanButtonKind.Text -> null
            MizanButtonKind.Secondary, MizanButtonKind.Ghost -> colors.line2
            MizanButtonKind.Danger -> colors.expense
        }
    val disabledOutline = if (outline == null) null else colors.line
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = if (kind == MizanButtonKind.Text) MizanSpace.touch else ButtonMinHeight),
        enabled = enabled,
        shape = MizanShape.pill,
        border = (if (enabled) outline else disabledOutline)?.let { BorderStroke(1.dp, it) },
        colors = buttonColors(container, content, colors.raised, colors.dim),
        contentPadding = PaddingValues(horizontal = ButtonSidePadding),
    ) {
        if (leadingIcon != null) {
            MzIcon(leadingIcon, "", tint = if (enabled) content else colors.dim, size = 20.sp)
            Spacer(Modifier.width(8.dp))
        }
        Text(label, style = MizanType.button, maxLines = 2)
    }
}

@Composable
private fun buttonColors(
    container: Color,
    content: Color,
    disabledContainer: Color,
    disabledContent: Color,
): ButtonColors =
    ButtonDefaults.buttonColors(
        containerColor = container,
        contentColor = content,
        disabledContainerColor = disabledContainer,
        disabledContentColor = disabledContent,
    )
