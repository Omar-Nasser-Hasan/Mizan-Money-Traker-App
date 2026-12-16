// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
// Put design/fonts/manrope_*.ttf in app/src/main/res/font/
import app.mizan.R

val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
)

/** Names match the HTML: font-size in px == sp. Manrope only. */
object MizanType {
    val screenTitle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-0.01).em) // tab roots
    val onboardingTitle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 32.sp)
    val barTitle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp)  // back/close bars
    val sheetTitle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp)
    val section = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp)   // "Accounts", "Upcoming"
    val cardTitle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp)
    val rowTitle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 22.sp)
    val body = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp)
    val bodySmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp)
    val sub = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 17.sp)       // row subtitles
    val labelCaps = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.08.em) // uppercase
    val chip = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, lineHeight = 18.sp)
    val button = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp)
    val nav = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.04.em)
    val keypad = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 24.sp, lineHeight = 28.sp)
    // Amounts: always tabular, LTR, via AmountText (see docs/COMPONENTS.md)
    val amountHero = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 36.sp, lineHeight = 40.sp, fontFeatureSettings = "tnum", textDirection = TextDirection.Ltr)
    val amountEntry = amountHero.copy(fontSize = 40.sp, lineHeight = 44.sp)
    val amountLarge = amountHero.copy(fontSize = 28.sp, lineHeight = 32.sp)
    val amountMedium = amountHero.copy(fontSize = 17.sp, lineHeight = 20.sp)
    val amountRow = amountHero.copy(fontSize = 15.sp, lineHeight = 18.sp)
    val amountSmall = amountHero.copy(fontSize = 13.sp, lineHeight = 16.sp)
}
