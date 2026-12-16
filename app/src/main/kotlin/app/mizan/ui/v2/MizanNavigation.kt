// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mizan.R
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanShape
import app.mizan.ui.v2.theme.MizanSpace
import app.mizan.ui.v2.theme.MizanType
import app.mizan.ui.v2.theme.tint16

data class MizanNavItem(
    val label: String,
    val icon: String,
    @StringRes val labelRes: Int,
)

val MizanNavItems =
    listOf(
        MizanNavItem("Home", "account_balance_wallet", R.string.ui_home),
        MizanNavItem("Records", "receipt_long", R.string.ui_records),
        MizanNavItem("Stats", "monitoring", R.string.ui_stats),
        MizanNavItem("Plan", "pie_chart", R.string.ui_plan),
        MizanNavItem("Wealth", "savings", R.string.ui_wealth),
    )

/** An icon button: the icon is drawn in 44 dp of space inside the 48 dp touch target. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun IconAction(
    iconName: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Mizan.colors.text,
) {
    Box(
        modifier =
            modifier
                .size(MizanSpace.touch)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        MzIcon(iconName, description, tint = tint)
    }
}

/** The bar of a tab root: the screen title at the left, then the icon actions (Hide amounts, Settings). */
@Composable
@Suppress("ktlint:standard:function-naming")
fun ScreenTopBar(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(Mizan.colors.bg)
                .heightIn(min = 64.dp)
                .padding(start = MizanSpace.screen, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            modifier = Modifier.weight(1f),
            color = Mizan.colors.text,
            style = MizanType.screenTitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun TitleBar(
    iconName: String,
    iconDescription: String,
    onIcon: () -> Unit,
    title: String,
    modifier: Modifier,
    actions: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(Mizan.colors.bg)
                .heightIn(min = 60.dp)
                .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(iconName, iconDescription, onIcon)
        Text(
            title,
            modifier = Modifier.weight(1f),
            color = Mizan.colors.text,
            style = MizanType.barTitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

/** The bar of a sub-screen: back, the title, and an optional trailing action. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun BackBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) = TitleBar("arrow_back", stringResource(R.string.setup_back), onBack, title, modifier, actions)

/** The bar of a form: close, the title, and an optional trailing action such as Templates. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun CloseBar(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) = TitleBar("close", stringResource(R.string.ui_close), onClose, title, modifier, actions)

/** The five tabs. The active one has a filled icon in a 56×30 pill (`primary` at 18%) and a bold accent label. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun MizanBottomNav(
    selectedLabel: String,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    items: List<MizanNavItem> = MizanNavItems,
) {
    val colors = Mizan.colors
    Column(modifier.fillMaxWidth().background(colors.bg).heightIn(min = MizanSpace.navHeight)) {
        HorizontalDivider(color = colors.line, thickness = 1.dp)
        Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            items.forEach { item ->
                val selected = item.label == selectedLabel
                val label = stringResource(item.labelRes)
                val tint = if (selected) colors.accentText else colors.dim
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .heightIn(min = 64.dp)
                            .clickable(role = Role.Tab) { onSelected(item.label) }
                            .semantics {
                                contentDescription = label
                                this.selected = selected
                            },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(width = 56.dp, height = 30.dp)
                                .clip(MizanShape.pill)
                                .background(if (selected) colors.primary.tint18() else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        MzIcon(item.icon, label, tint = tint, size = 24.sp, filled = selected)
                    }
                    Text(
                        label,
                        color = tint,
                        style = MizanType.nav.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun Color.tint18() = copy(alpha = 0.18f)

/** The add button of a tab root: 60 dp, radius 20, floating 20 dp from the right edge and 16 dp above the nav. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun AddFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = stringResource(R.string.ui_add_record),
) {
    val colors = Mizan.colors
    Box(
        modifier =
            modifier
                .shadow(8.dp, MizanShape.fab)
                .size(60.dp)
                .clip(MizanShape.fab)
                .background(colors.primary)
                .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MzIcon("add", contentDescription, tint = colors.onPrimary, size = 30.sp)
    }
}

/**
 * The fixed bottom bar of a form: a 1 px `line` above `bg`, with the actions stacked 10 dp apart. Put the secondary
 * and primary buttons in one row, with an optional extra line such as "Duplicate record" above it.
 */
@Composable
@Suppress("ktlint:standard:function-naming")
fun FormActionBar(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = Mizan.colors
    Column(modifier.fillMaxWidth().background(colors.bg)) {
        HorizontalDivider(color = colors.line, thickness = 1.dp)
        Column(
            modifier = Modifier.padding(start = MizanSpace.screen, top = 12.dp, end = MizanSpace.screen, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}
