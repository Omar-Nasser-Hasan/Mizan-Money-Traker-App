// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.mizan.ui.v2.theme.AccountPalette
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanSpace
import app.mizan.ui.v2.theme.MizanTheme
import app.mizan.ui.v2.theme.MizanThemeMode
import app.mizan.ui.v2.theme.MizanType
import kotlinx.coroutines.launch

/** What the gallery shows: tests set these and the debug activity binds them to its controls. */
class GalleryState(
    mode: MizanThemeMode = MizanThemeMode.DARK,
    hideAmounts: Boolean = false,
    largeFont: Boolean = false,
    page: Int = 0,
) {
    var mode by mutableStateOf(mode)
    var hideAmounts by mutableStateOf(hideAmounts)
    var largeFont by mutableStateOf(largeFont)
    var page by mutableIntStateOf(page)
}

val GalleryPages =
    listOf("Amounts", "Actions", "Fields", "Cards", "Navigation", "Overlays", "Charts", "States")

private val ThemeModes = listOf(MizanThemeMode.DARK, MizanThemeMode.LIGHT, MizanThemeMode.TRUE_BLACK)

/** The component gallery: every shared component in one place, in all three themes, with Hide amounts and 1.3x text. */
@Composable
@Suppress("ktlint:standard:function-naming")
fun designGalleryEntry(
    state: GalleryState = remember { GalleryState() },
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, if (state.largeFont) 1.3f else density.fontScale)) {
        MizanTheme(state.mode) {
            val colors = Mizan.colors
            Column(modifier.fillMaxSize().background(colors.bg).testTag("gallery")) {
                ScreenTopBar("Component gallery") {
                    IconAction(
                        if (state.hideAmounts) "visibility_off" else "visibility",
                        "Hide amounts",
                        { state.hideAmounts = !state.hideAmounts },
                    )
                }
                Column(
                    Modifier.padding(horizontal = MizanSpace.screen),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Segmented(listOf("Dark", "Light", "True black"), ThemeModes.indexOf(state.mode), { state.mode = ThemeModes[it] })
                    Toggle(state.largeFont, { state.largeFont = it }, "Text at 1.3x")
                }
                Tabs(GalleryPages, state.page, { state.page = it })
                Box(Modifier.weight(1f)) {
                    GalleryPage(state.page, state.hideAmounts)
                }
            }
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun GalleryPage(
    page: Int,
    hide: Boolean,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MizanSpace.screen, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(MizanSpace.section),
    ) {
        when (page) {
            0 -> AmountsPage(hide)
            1 -> ActionsPage()
            2 -> FieldsPage(hide)
            3 -> CardsPage(hide)
            4 -> NavigationPage()
            5 -> OverlaysPage()
            6 -> ChartsPage(hide)
            else -> StatesPage()
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun Group(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CapsLabel(title)
        content()
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun AmountsPage(hide: Boolean) {
    Group("Kinds") {
        MizanCard {
            AmountText(1_258_000, "EGP", AmountStyle.EXPENSE, hide)
            AmountText(1_258_000, "EGP", AmountStyle.INCOME, hide)
            AmountText(1_258_000, "EGP", AmountStyle.TRANSFER, hide)
            AmountText(1_258_000, "EGP", AmountStyle.INVESTMENT, hide)
            AmountText(1_258_000, "EGP", AmountStyle.NEUTRAL, hide)
            AmountText(-1_258_000, "EGP", AmountStyle.NEUTRAL, hide)
        }
    }
    Group("Currency decimals") {
        MizanCard {
            AmountText(12_345, "KWD", AmountStyle.NEUTRAL, hide)
            AmountText(12_345, "JPY", AmountStyle.NEUTRAL, hide)
            AmountText(12_345, "USD", AmountStyle.NEUTRAL, hide)
            AmountText(12_345, "EGP", AmountStyle.NEUTRAL, hide, showCurrency = false)
        }
    }
    Group("Sizes") {
        MizanCard(hero = true) {
            AmountText(24_865_000, "EGP", AmountStyle.NEUTRAL, hide, textStyle = MizanType.amountEntry)
            AmountText(24_865_000, "EGP", AmountStyle.NEUTRAL, hide, textStyle = MizanType.amountHero)
            AmountText(24_865_000, "EGP", AmountStyle.NEUTRAL, hide, textStyle = MizanType.amountLarge)
            AmountText(24_865_000, "EGP", AmountStyle.NEUTRAL, hide, textStyle = MizanType.amountMedium)
            AmountText(24_865_000, "EGP", AmountStyle.NEUTRAL, hide, textStyle = MizanType.amountRow)
            AmountText(24_865_000, "EGP", AmountStyle.NEUTRAL, hide, textStyle = MizanType.amountSmall)
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun ActionsPage() {
    var chip by remember { mutableStateOf(true) }
    var kind by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    var toggle by remember { mutableStateOf(true) }
    val colors = Mizan.colors
    Group("Buttons") {
        MizanButton("Primary", {}, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MizanButton("Secondary", {}, Modifier.weight(1f), MizanButtonKind.Secondary)
            MizanButton("Ghost", {}, Modifier.weight(1f), MizanButtonKind.Ghost)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MizanButton("Delete", {}, Modifier.weight(1f), MizanButtonKind.Danger)
            MizanButton("Text link", {}, Modifier.weight(1f), MizanButtonKind.Text)
        }
        MizanButton("Disabled", {}, Modifier.fillMaxWidth(), enabled = false)
    }
    Group("Chips") {
        ChipRow {
            FilterChip("Selected", chip, { chip = !chip })
            FilterChip("Unselected", false, {})
            FilterChip("Date", false, {}, leadingIcon = "calendar_month")
            FilterChip("Essential", false, {}, dotColor = AccountPalette[0])
            FilterChip("Fun", true, {}, dotColor = AccountPalette[6])
        }
    }
    Group("Segmented") {
        Segmented(
            listOf("Expense", "Income", "Transfer", "Invest"),
            kind,
            { kind = it },
            selectedColors = listOf(colors.expense, colors.income, colors.transfer, colors.investment),
        )
        Segmented(listOf("Budgets", "Planned", "Goals", "Debts"), 1, {})
    }
    Group("Tabs") {
        Tabs(listOf("Cash flow", "Spending", "Balance", "Cash & bank", "Outlook", "Reports"), tab, { tab = it })
    }
    Group("Toggle") {
        Toggle(toggle, { toggle = it }, "Hide amounts")
        Toggle(false, {}, "Quick entry")
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun FieldsPage(hide: Boolean) {
    var name by remember { mutableStateOf("Essential") }
    var arabic by remember { mutableStateOf("مصروفات البيت") }
    var calc by remember { mutableStateOf("120 + 45") }
    val colors = Mizan.colors
    Group("Field") {
        Field(name, { name = it }, "Account name", hint = "Shown on Home and in Records", leadingIcon = "account_balance_wallet")
        Field(arabic, { arabic = it }, "Note")
        Field("1,5", {}, "Amount", errorText = "Use a dot for decimals. A comma only separates thousands.")
    }
    Group("Amount input") {
        AmountInput(calc, { calc = it }, 16_500, "EGP", AmountStyle.EXPENSE, hide, {})
    }
    Group("Pickers") {
        PickerRow("Category", "Restaurants", "restaurant", colors.expense, {})
        PickerRow("From", "Essential · Cash", "account_balance_wallet", AccountPalette[0], {})
    }
    Group("Keypad") {
        Keypad({})
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun CardsPage(hide: Boolean) {
    val colors = Mizan.colors
    Group("Card and list") {
        MizanCard {
            Text("Card title", style = MizanType.cardTitle)
            Text("A card has 16 dp padding and 12 dp between children.", color = colors.dim, style = MizanType.sub)
        }
        ListCard {
            ListRow("restaurant", "Restaurants", "Restaurants", "Today · Cash", iconColor = colors.expense) {
                AmountText(28_000, "EGP", AmountStyle.EXPENSE, hide, textStyle = MizanType.amountRow)
            }
            ListRow("payments", "Salary", "Salary", "Yesterday · Bank", iconColor = colors.income) {
                AmountText(4_250_000, "EGP", AmountStyle.INCOME, hide, textStyle = MizanType.amountRow)
            }
            ListRow("diamond", "Gold", "Gold coin", "1 coin", iconColor = colors.investment, divider = false) {
                AmountText(560_000, "EGP", AmountStyle.INVESTMENT, hide, textStyle = MizanType.amountRow)
            }
        }
    }
    Group("Header, tiles, account cards") {
        SectionHeader("Accounts", actionLabel = "Add account", onAction = {})
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AccountCard("Essential", "Cash", "account_balance_wallet", AccountPalette[0], listOf("EGP"), {}) {
                AmountText(1_258_000, "EGP", AmountStyle.NEUTRAL, hide, textStyle = MizanType.amountSmall)
            }
            AccountCard("Savings", "Bank", "account_balance", AccountPalette[10], listOf("EGP", "USD"), {}) {
                AmountText(25_000_000, "EGP", AmountStyle.NEUTRAL, hide, textStyle = MizanType.amountSmall)
            }
        }
    }
    Group("This month") {
        MizanCard { MonthBeam(1_824_000, 4_250_000, "EGP", hide) }
    }
    Group("Notes and badges") {
        NoteBox("Records are stored on this phone only.")
        NoteBox("Gold price is 26 h old.", variant = NoteVariant.Warning)
        NoteBox("Kind, debt and currency are locked.", variant = NoteVariant.Lock)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StaleBadge("26 h old · gold price")
            StaleBadge("2 h old · market", stale = false)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            NoRatePill()
            StatusPill("Cleared", colors.income)
            Tag("EGP")
            InvestedTag()
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun NavigationPage() {
    var tab by remember { mutableStateOf("Home") }
    Group("Tab root bar") {
        ScreenTopBar("Home") {
            IconAction("visibility", "Hide amounts", {})
            IconAction("settings", "Settings", {})
        }
    }
    Group("Back and close bars") {
        BackBar("Account", {}) { IconAction("more_vert", "More", {}) }
        CloseBar("New record", {}) { TextLink("Templates", {}) }
    }
    Group("Bottom navigation and add button") {
        Box(Modifier.fillMaxWidth().height(170.dp)) {
            AddFab({}, Modifier.align(Alignment.TopEnd).padding(end = MizanSpace.screen))
            MizanBottomNav(tab, { tab = it }, Modifier.align(Alignment.BottomCenter))
        }
    }
    Group("Form action bar") {
        FormActionBar {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MizanButton("Save and add another", {}, kind = MizanButtonKind.Ghost)
                MizanButton("Save", {}, Modifier.weight(1f))
            }
        }
        FormActionBar {
            MizanButton("Duplicate record", {}, Modifier.fillMaxWidth(), MizanButtonKind.Secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MizanButton("Delete", {}, Modifier.weight(1f), MizanButtonKind.Danger)
                MizanButton("Edit", {}, Modifier.weight(1f), leadingIcon = "edit")
            }
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun OverlaysPage() {
    var sheet by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    Group("Open one") {
        MizanButton("Bottom sheet", { sheet = true }, Modifier.fillMaxWidth(), MizanButtonKind.Secondary)
        MizanButton("Confirm dialog", { dialog = true }, Modifier.fillMaxWidth(), MizanButtonKind.Secondary)
        MizanButton("Undo snackbar", {
            scope.launch { snackbar.showSnackbar("Record updated", actionLabel = "Undo") }
        }, Modifier.fillMaxWidth(), MizanButtonKind.Secondary)
        MizanButton("Date picker", { date = true }, Modifier.fillMaxWidth(), MizanButtonKind.Secondary)
    }
    UndoSnackbarHost(snackbar, Modifier.fillMaxWidth())
    if (sheet) {
        BottomSheet({ sheet = false }, title = "Period", subtitle = "Choose what Home and Records show") {
            ListCard {
                ListRow("calendar_month", "Month", "This month", "1–19 Oct") {}
                ListRow("calendar_view_week", "Week", "This week", "13–19 Oct", divider = false) {}
            }
        }
    }
    if (dialog) {
        ConfirmDialog("Discard changes?", "Your edits to this record will be lost.", { dialog = false }) {
            MizanButton("Keep editing", { dialog = false }, Modifier.fillMaxWidth())
            MizanButton("Discard", { dialog = false }, Modifier.fillMaxWidth(), MizanButtonKind.Danger)
        }
    }
    if (date) DatePickerSheet(java.time.LocalDate.of(2026, 10, 19), { date = false }, { date = false })
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun ChartsPage(hide: Boolean) {
    var selected by remember { mutableStateOf<Int?>(null) }
    val colors = Mizan.colors
    val series = listOf(1_000_000L, 1_800_000L, 1_400_000L, 2_500_000L, 2_200_000L, 3_400_000L, 3_100_000L, 3_800_000L)
    val previous = listOf(900_000L, 1_200_000L, 1_500_000L, 1_700_000L, 2_000_000L, 2_300_000L, 2_600_000L, 2_900_000L)
    Group("Area line with a comparison") {
        MizanCard {
            MzMultiLine(series, previous, null, hideAmounts = hide, xAxisLabels = listOf("1 Oct", "10 Oct", "19 Oct"))
        }
    }
    Group("Area, bars, sparkline") {
        MizanCard {
            MzAreaChart(series, hideAmounts = hide, xAxisLabels = listOf("Jan", "Apr", "Jun"))
            MzBarChart(listOf(3_000_000L, 4_800_000L, 3_600_000L, 5_200_000L), listOf(1_800_000L, 3_300_000L, 2_400_000L, 4_000_000L))
            MzSparkline(series)
        }
    }
    Group("Donut and legend") {
        MizanCard {
            MzDonut(
                listOf(
                    MzDonutSlice("Food", 4_500_000, AccountPalette[6]),
                    MzDonutSlice("Travel", 3_000_000, AccountPalette[0]),
                    MzDonutSlice("Other", 2_500_000, AccountPalette[2]),
                ),
                centerText = "EGP 100,000.00",
                hideAmounts = hide,
                changeText = "+12.5%",
                selectedIndex = selected,
                onSliceSelected = { selected = it },
            )
        }
    }
    Group("Progress") {
        MizanCard {
            ProgressBar(0.45f)
            ProgressBar(0.85f)
            ProgressBar(1.1f)
            ProgressBar(0.6f, paceMarker = 0.4f)
            ProgressBar(0.5f, color = colors.primary, height = 8.dp)
        }
    }
}

@Composable
@Suppress("ktlint:standard:function-naming")
private fun StatesPage() {
    Group("Empty") {
        MizanCard { EmptyState("No records match", "Try a different search or clear the filters.", "Clear filters", {}) }
    }
    Group("Loading skeleton") {
        MizanCard {
            Skeleton(Modifier.fillMaxWidth(0.4f), 12.dp)
            Skeleton(Modifier.fillMaxWidth(0.7f), 36.dp)
            Skeleton(Modifier.fillMaxWidth(), 8.dp)
        }
        ListCard {
            repeat(2) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Skeleton(Modifier.size(36.dp), 36.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Skeleton(Modifier.fillMaxWidth(0.6f), 14.dp)
                        Skeleton(Modifier.fillMaxWidth(0.4f), 10.dp)
                    }
                    Skeleton(Modifier.size(64.dp, 16.dp), 16.dp)
                }
            }
        }
    }
    Group("Error and offline") {
        NoteBox("Couldn’t load this information. Try again.", variant = NoteVariant.Warning, onClick = {})
        StaleBadge("Rates are 3 days old · saved on this phone")
        NoRatePill()
    }
}
