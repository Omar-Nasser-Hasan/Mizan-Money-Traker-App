// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.mizan.ui.v2.theme.AccountPalette
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanBlack
import app.mizan.ui.v2.theme.MizanColors
import app.mizan.ui.v2.theme.MizanDark
import app.mizan.ui.v2.theme.MizanLight
import app.mizan.ui.v2.theme.MizanTheme
import app.mizan.ui.v2.theme.MizanThemeMode
import app.mizan.ui.v2.theme.MizanType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.math.abs

/**
 * Every shared component in all three themes, with Hide amounts on and off, at normal and 1.3x text. The same
 * assertions run in each of the twelve combinations.
 */
@RunWith(Parameterized::class)
class SharedComponentsInstrumentedTest(
    private val mode: MizanThemeMode,
    private val hide: Boolean,
    private val fontScale: Float,
) {
    @get:Rule
    val compose = createComposeRule()

    private val colors: MizanColors =
        when (mode) {
            MizanThemeMode.LIGHT -> MizanLight
            MizanThemeMode.TRUE_BLACK -> MizanBlack
            else -> MizanDark
        }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0} hide={1} font={2}")
        fun combinations(): List<Array<Any>> =
            buildList {
                for (mode in listOf(MizanThemeMode.DARK, MizanThemeMode.LIGHT, MizanThemeMode.TRUE_BLACK)) {
                    for (hide in listOf(false, true)) {
                        for (scale in listOf(1f, 1.3f)) add(arrayOf(mode, hide, scale))
                    }
                }
            }
    }

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                MizanTheme(mode) {
                    Box(Modifier.fillMaxSize().background(Mizan.colors.bg)) { content() }
                }
            }
        }
    }

    /** How many pixels of [image] are within a small distance of [target]: the text colour shows through anti-aliasing. */
    private fun pixelsNear(
        image: ImageBitmap,
        target: Color,
    ): Int {
        val map = image.toPixelMap()
        var count = 0
        for (x in 0 until map.width) {
            for (y in 0 until map.height) {
                val pixel = map[x, y]
                if (abs(pixel.red - target.red) + abs(pixel.green - target.green) + abs(pixel.blue - target.blue) < 0.08f) count++
            }
        }
        return count
    }

    private fun expected(
        minor: Long,
        currency: String,
        style: AmountStyle,
        decimals: Int? = null,
    ) = formatMizanAmount(minor, currency, style, hide, true, decimals)

    @Test
    fun amountText_usesTheCurrencyDecimalsAndSignsOrMasksEveryKind() {
        show {
            CompositionLocalProvider(LocalCurrencyDecimals provides mapOf("OMR" to 3, "CLP" to 0)) {
                Column(Modifier.padding(16.dp)) {
                    AmountText(1_258_000, "EGP", AmountStyle.EXPENSE, hide)
                    AmountText(2_258_000, "EGP", AmountStyle.INCOME, hide)
                    AmountText(3_258_000, "EGP", AmountStyle.TRANSFER, hide)
                    AmountText(4_258_000, "EGP", AmountStyle.INVESTMENT, hide)
                    AmountText(12_345, "OMR", AmountStyle.NEUTRAL, hide)
                    AmountText(12_345, "CLP", AmountStyle.NEUTRAL, hide)
                }
            }
        }
        val labels =
            listOf(
                expected(1_258_000, "EGP", AmountStyle.EXPENSE),
                expected(2_258_000, "EGP", AmountStyle.INCOME),
                expected(3_258_000, "EGP", AmountStyle.TRANSFER),
                expected(4_258_000, "EGP", AmountStyle.INVESTMENT) + ", Invested",
                expected(12_345, "OMR", AmountStyle.NEUTRAL, 3),
                expected(12_345, "CLP", AmountStyle.NEUTRAL, 0),
            )
        if (hide) {
            labels.forEach { assertFalse(it, it.removeSuffix(", Invested").any(Char::isDigit)) }
            assertTrue(labels.first() == "EGP ••••")
        } else {
            assertEquals("EGP − 12,580.00", labels[0])
            assertEquals("EGP + 22,580.00", labels[1])
            assertEquals("EGP 32,580.00", labels[2])
            assertEquals("OMR 12.345", labels[4])
            assertEquals("CLP 12,345", labels[5])
        }
        labels.forEach { compose.onAllNodesWithContentDescription(it, useUnmergedTree = true).onFirst().assertIsDisplayed() }
        compose.onAllNodesWithText("INVESTED", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun amountText_drawsTheKindColourOnlyWhileVisible() {
        show {
            Column(Modifier.padding(16.dp)) {
                AmountText(1_258_000, "EGP", AmountStyle.EXPENSE, hide, textStyle = MizanType.amountEntry)
                AmountText(2_258_000, "EGP", AmountStyle.INCOME, hide, textStyle = MizanType.amountEntry)
            }
        }
        val expense =
            compose
                .onNodeWithContentDescription(
                    expected(1_258_000, "EGP", AmountStyle.EXPENSE),
                    useUnmergedTree = true,
                ).captureToImage()
        val income =
            compose
                .onNodeWithContentDescription(
                    expected(2_258_000, "EGP", AmountStyle.INCOME),
                    useUnmergedTree = true,
                ).captureToImage()
        if (hide) {
            assertEquals(0, pixelsNear(expense, colors.expense))
            assertEquals(0, pixelsNear(income, colors.income))
            assertTrue(pixelsNear(expense, colors.dim) > 10)
        } else {
            assertTrue(pixelsNear(expense, colors.expense) > 10)
            assertEquals(0, pixelsNear(expense, colors.income))
            assertTrue(pixelsNear(income, colors.income) > 10)
        }
    }

    @Test
    fun formActionBar_keepsBothActionsVisibleOnAShortScreen() {
        var saved = 0
        show {
            Box(Modifier.requiredSize(360.dp, 420.dp)) {
                Column(Modifier.align(Alignment.BottomCenter)) {
                    FormActionBar {
                        Row(Modifier.fillMaxWidth()) {
                            MizanButton("Save and add another", {}, kind = MizanButtonKind.Ghost)
                            MizanButton("Save", { saved++ }, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Save and add another").assertIsDisplayed().assertHeightIsAtLeast(52.dp)
        compose.onNodeWithText("Save").assertIsDisplayed().performClick()
        assertEquals(1, saved)
    }

    @Test
    fun bottomNav_showsFiveTabsMarksTheSelectedOneAndReportsClicks() {
        var picked = ""
        show { MizanBottomNav("Home", { picked = it }) }
        listOf("Home", "Records", "Stats", "Plan", "Wealth").forEach {
            compose.onNodeWithContentDescription(it).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        }
        compose.onNodeWithContentDescription("Home").assertIsSelected()
        compose.onNodeWithContentDescription("Records").performClick()
        assertEquals("Records", picked)
    }

    @Test
    fun bottomSheet_showsItsHeaderAndClosesFromTheCloseButton() {
        var dismissed = false
        show {
            BottomSheet({ dismissed = true }, title = "Period", subtitle = "Choose a period") { Text("Content") }
        }
        compose.onNodeWithText("Period").assertIsDisplayed()
        compose.onNodeWithText("Choose a period").assertIsDisplayed()
        compose.onNodeWithText("Content").assertIsDisplayed()
        compose.onNodeWithContentDescription("Close").assertHeightIsAtLeast(48.dp).performClick()
        compose.waitUntil(5_000) { dismissed }
    }

    @Test
    fun buttons_coverEveryKindAndTheDisabledState() {
        var clicks = 0
        show {
            Column(Modifier.padding(16.dp)) {
                MizanButtonKind.entries.forEach { MizanButton(it.name, { clicks++ }, Modifier.fillMaxWidth(), it) }
                MizanButton("Off", { clicks += 100 }, Modifier.fillMaxWidth(), enabled = false)
            }
        }
        MizanButtonKind.entries.forEach { compose.onNodeWithText(it.name).assertIsEnabled().assertHeightIsAtLeast(48.dp) }
        compose.onNodeWithText("Primary").assertHeightIsAtLeast(52.dp)
        compose.onNodeWithText("Off").assertIsNotEnabled().performClick()
        compose.onNodeWithText("Primary").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun chipsSegmentsTabsAndTogglesSelectAndKeepA48dpTarget() {
        var chip by mutableStateOf(false)
        var segment by mutableStateOf(0)
        var tab by mutableStateOf(0)
        var toggle by mutableStateOf(false)
        show {
            Column(Modifier.padding(16.dp)) {
                ChipRow { FilterChip("Chip", chip, { chip = !chip }, dotColor = AccountPalette[0]) }
                Segmented(listOf("One", "Two"), segment, { segment = it })
                Tabs(listOf("First", "Second"), tab, { tab = it })
                Toggle(toggle, { toggle = it }, "Switch")
            }
        }
        compose.onNodeWithText("Chip").assertHeightIsAtLeast(36.dp)
        compose.onNodeWithText("Chip").performClick()
        compose.onNodeWithText("Chip").assertIsSelected()
        compose.onNodeWithText("Two").performClick()
        assertEquals(1, segment)
        compose.onNodeWithText("Second").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, tab)
        compose.onNodeWithText("Switch").performClick()
        assertTrue(toggle)
    }

    @Test
    fun field_showsItsErrorAndHintAndAmountInputMasksWhileHidden() {
        show {
            Column(Modifier.padding(16.dp)) {
                Field("1,5", {}, "Amount", errorText = "Use a dot for decimals.")
                Field("", {}, "Name", hint = "Shown on Home")
                AmountInput("120 + 45", {}, 16_500, "EGP", AmountStyle.EXPENSE, hide, {})
            }
        }
        compose.onNodeWithText("Use a dot for decimals.").assertIsDisplayed()
        compose.onNodeWithText("Shown on Home").assertIsDisplayed()
        compose.onNodeWithText("Amount or calculation").assertIsDisplayed()
        compose.onNodeWithText("EGP").assertIsDisplayed()
        val typed =
            compose
                .onNodeWithContentDescription("Amount or calculation")
                .fetchSemanticsNode()
                .config[SemanticsProperties.EditableText]
                .text
        if (hide) assertFalse(typed, typed.any(Char::isDigit)) else assertEquals("120 + 45", typed)
    }

    @Test
    fun keypadPickerAndProgressReportTheirState() {
        val keys = mutableListOf<String>()
        var picked = false
        show {
            Column(Modifier.padding(16.dp)) {
                Keypad({ keys += it })
                PickerRow("Category", "Restaurants", "restaurant", colors.expense, { picked = true })
                ProgressBar(1.1f, Modifier.height(8.dp))
            }
        }
        compose.onNodeWithText("7").performClick()
        compose.onNodeWithContentDescription("Backspace").performClick()
        assertEquals(listOf("7", "⌫"), keys)
        compose.onNodeWithText("Restaurants").performClick()
        assertTrue(picked)
    }

    @Test
    fun confirmDialogUndoSnackbarAndEmptyStateRunTheirActions() {
        var kept = false
        var emptyAction = false
        var result: SnackbarResult? = null
        val snackbar = SnackbarHostState()
        show {
            Column {
                ConfirmDialog("Discard changes?", "Your edits will be lost.", {}) {
                    MizanButton("Keep editing", { kept = true }, Modifier.fillMaxWidth())
                    MizanButton("Discard", {}, Modifier.fillMaxWidth(), MizanButtonKind.Danger)
                }
                EmptyState("No records", "Add one.", "Add record", { emptyAction = true })
                UndoSnackbarHost(snackbar)
                LaunchedEffect(Unit) { result = snackbar.showSnackbar("Record updated", actionLabel = "Undo") }
            }
        }
        compose.onNodeWithText("Discard changes?").assertIsDisplayed()
        compose.onNodeWithText("Keep editing").performClick()
        assertTrue(kept)
        compose.onNodeWithText("Record updated").assertIsDisplayed()
        compose.onNodeWithText("Undo").assertHeightIsAtLeast(48.dp).performClick()
        compose.waitUntil(5_000) { result == SnackbarResult.ActionPerformed }
        compose.onNodeWithText("Add record").performClick()
        assertTrue(emptyAction)
    }

    @Test
    fun cardsBadgesAndNotesShowTheirText() {
        show {
            Column(Modifier.padding(16.dp)) {
                ListCard {
                    ListRow("restaurant", "Restaurants", "Restaurants", "Today · Cash", iconColor = colors.expense) {
                        AmountText(28_000, "EGP", AmountStyle.EXPENSE, hide)
                    }
                }
                MonthBeam(1_824_000, 4_250_000, "EGP", hide)
                StaleBadge("26 h old · gold price")
                NoRatePill()
                NoteBox("Locked", variant = NoteVariant.Lock)
                AccountCard("Essential", "Cash", "account_balance_wallet", AccountPalette[0], listOf("EGP"), {}) {
                    AmountText(1_258_000, "EGP", AmountStyle.NEUTRAL, hide)
                }
            }
        }
        compose.onNodeWithText("Restaurants").assertIsDisplayed()
        compose.onNodeWithText("26 h old · gold price").assertIsDisplayed()
        compose.onNodeWithText("No rate").assertIsDisplayed()
        compose.onNodeWithText("Locked").assertIsDisplayed()
        compose.onNodeWithText("Essential").assertIsDisplayed()
        compose
            .onAllNodesWithContentDescription(formatMizanAmount(1_258_000, "EGP", AmountStyle.NEUTRAL, hide), useUnmergedTree = true)
            .onFirst()
            .assertIsDisplayed()
    }

    @Test
    fun charts_maskTheirReadoutsWhileAmountsAreHidden() {
        show {
            Column(Modifier.padding(16.dp)) {
                MzDonut(
                    listOf(MzDonutSlice("Food", 4_500_000, AccountPalette[6]), MzDonutSlice("Other", 2_500_000, AccountPalette[2])),
                    centerText = "EGP 70,000.00",
                    hideAmounts = hide,
                )
            }
        }
        compose.onNodeWithText("Food").assertIsDisplayed()
        if (hide) {
            compose.onAllNodesWithText("EGP 70,000.00").assertCountEquals(0)
            compose.onAllNodesWithText(HIDDEN_AMOUNT).onFirst().assertIsDisplayed()
        } else {
            compose.onNodeWithText("EGP 70,000.00").assertIsDisplayed()
        }
    }
}
