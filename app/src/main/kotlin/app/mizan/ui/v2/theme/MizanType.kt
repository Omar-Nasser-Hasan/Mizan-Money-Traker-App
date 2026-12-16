// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.mizan.R

val Manrope =
    FontFamily(
        Font(R.font.manrope_regular, FontWeight.Normal),
        Font(R.font.manrope_medium, FontWeight.Medium),
        Font(R.font.manrope_semibold, FontWeight.SemiBold),
        Font(R.font.manrope_bold, FontWeight.Bold),
    )

private fun manrope(
    weight: FontWeight,
    size: Float,
    lineHeight: Float,
    letterSpacing: Float? = null,
) = TextStyle(
    fontFamily = Manrope,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = letterSpacing?.em ?: androidx.compose.ui.unit.TextUnit.Unspecified,
)

/** Names match the HTML: font-size in px == sp. Manrope only. */
object MizanType {
    val screenTitle = manrope(FontWeight.Medium, 28f, 32f, -0.01f) // tab roots
    val onboardingTitle = manrope(FontWeight.Medium, 28f, 32f)
    val barTitle = manrope(FontWeight.SemiBold, 18f, 24f) // back/close bars
    val sheetTitle = manrope(FontWeight.SemiBold, 20f, 26f)
    val section = manrope(FontWeight.SemiBold, 18f, 24f) // "Accounts", "Upcoming"
    val cardTitle = manrope(FontWeight.SemiBold, 17f, 22f)
    val rowTitle = manrope(FontWeight.Medium, 15f, 22f)
    val body = manrope(FontWeight.Normal, 15f, 22f)
    val bodySmall = manrope(FontWeight.Normal, 13f, 18f)
    val sub = manrope(FontWeight.Normal, 12.5f, 17f) // row subtitles
    val labelCaps = manrope(FontWeight.SemiBold, 11f, 14f, 0.08f) // uppercase
    val chip = manrope(FontWeight.SemiBold, 13.5f, 18f)
    val button = manrope(FontWeight.Bold, 15f, 20f)
    val nav = manrope(FontWeight.SemiBold, 11f, 14f, 0.04f)
    val keypad = manrope(FontWeight.Medium, 24f, 28f)

    // Amounts: always tabular, LTR, via AmountText (see docs/redesign/design/docs/COMPONENTS.md)
    val amountHero =
        manrope(FontWeight.SemiBold, 36f, 40f).copy(fontFeatureSettings = "tnum", textDirection = TextDirection.Ltr)
    val amountEntry = amountHero.copy(fontSize = 40.sp, lineHeight = 44.sp)
    val amountLarge = amountHero.copy(fontSize = 28.sp, lineHeight = 32.sp)
    val amountMedium = amountHero.copy(fontSize = 17.sp, lineHeight = 20.sp)
    val amountRow = amountHero.copy(fontSize = 15.sp, lineHeight = 18.sp)
    val amountSmall = amountHero.copy(fontSize = 13.sp, lineHeight = 16.sp)
}
