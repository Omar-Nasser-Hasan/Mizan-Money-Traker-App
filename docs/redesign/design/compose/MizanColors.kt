// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class MizanColors(
    val bg: Color, // screen background
    val card: Color, // cards, sheets, inputs
    val raised: Color, // chips, keypad keys, inner panels, notes
    val hi: Color, // selected segment, operator keys
    val line: Color, // card borders, dividers
    val line2: Color, // input / outlined button borders
    val text: Color,
    val dim: Color, // secondary text, inactive icons
    val primary: Color, // champagne: primary buttons, selected chips, FAB
    val onPrimary: Color,
    val accentText: Color, // links, active nav label, small gold text
    val income: Color, // teal, always with "+"
    val expense: Color, // coral, always with "−"
    val transfer: Color, // blue-gray, no sign
    val investment: Color, // violet, with "Invested" tag
    val warning: Color, // stale prices/rates, overdue-soon, pace warnings
    val scrim: Color,
    val skeleton: Color,
)

val MizanDark =
    MizanColors(
        bg = Color(0xFF121316),
        card = Color(0xFF1C1D20),
        raised = Color(0xFF292A2D),
        hi = Color(0xFF34363A),
        line = Color(0xFF33342F),
        line2 = Color(0xFF4B4A44),
        text = Color(0xFFE9E6DE),
        dim = Color(0xFFB3AEA4),
        primary = Color(0xFFD9C27F),
        onPrimary = Color(0xFF2D291E),
        accentText = Color(0xFFE6D29A),
        income = Color(0xFF58CFC4),
        expense = Color(0xFFF4806E),
        transfer = Color(0xFFB5C7D8),
        investment = Color(0xFFC0A5E8),
        warning = Color(0xFFF0BD76),
        scrim = Color(0xB3000000),
        skeleton = Color(0xFF26272A),
    )

val MizanLight =
    MizanColors(
        bg = Color(0xFFF5F2E9),
        card = Color(0xFFFFFCF5),
        raised = Color(0xFFEBE6DA),
        hi = Color(0xFFE2DCCD),
        line = Color(0xFFE0D9C9),
        line2 = Color(0xFFC9C0AC),
        text = Color(0xFF2E2B25),
        dim = Color(0xFF5D574C),
        primary = Color(0xFF8B6D2B),
        onPrimary = Color(0xFFFFF8E7),
        accentText = Color(0xFF77591D),
        income = Color(0xFF0C7466),
        expense = Color(0xFFB03A14),
        transfer = Color(0xFF4C6378),
        investment = Color(0xFF6F4A9E),
        warning = Color(0xFF875A15),
        scrim = Color(0x662E2B25),
        skeleton = Color(0xFFE8E2D4),
    )

/** True black: dark with only the surfaces pushed down. */
val MizanBlack =
    MizanDark.copy(
        bg = Color(0xFF000000),
        card = Color(0xFF121316),
        raised = Color(0xFF1E2022),
        hi = Color(0xFF292A2D),
        line = Color(0xFF26272A),
        skeleton = Color(0xFF1A1B1E),
    )

/** Account colours (chosen per account in the editor). */
val AccountPalette =
    listOf(
        0xFF188ABB,
        0xFF0785DB,
        0xFF717BCB,
        0xFF9A6EC2,
        0xFFC45AAC,
        0xFFCE588B,
        0xFFDA535F,
        0xFFCA642F,
        0xFFAA7818,
        0xFF7A882F,
        0xFF3A924F,
        0xFF059093,
    ).map { Color(it) }

val LocalMizanColors = staticCompositionLocalOf { MizanDark }

/** Icon tiles and pills use the colour at 16% over the surface. */
fun Color.tint16() = copy(alpha = 0.16f)
