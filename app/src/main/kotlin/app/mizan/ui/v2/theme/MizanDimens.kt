// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

object MizanSpace {
    val screen = 20.dp // side gutter
    val section = 20.dp // gap between blocks on a screen
    val inCard = 12.dp // gap inside cards
    val cardPad = 16.dp // card padding
    val heroPad = 20.dp // hero card padding
    val rowMinHeight = 56.dp // list rows
    val touch = 48.dp // minimum touch target
    val navHeight = 76.dp // bottom navigation
    val snackbarBottom = 96.dp // undo snackbar above the bottom of the screen
    val bottomBarClearance = 170.dp // content bottom padding on tab screens (nav + FAB)
    val formBarClearance = 120.dp // content bottom padding above the fixed action bar
}

object MizanShape {
    val card = RoundedCornerShape(20.dp)
    val panel = RoundedCornerShape(16.dp) // inner panels, keypad keys use 14
    val field = RoundedCornerShape(14.dp)
    val tile = RoundedCornerShape(10.dp) // 36dp icon tiles
    val pill = RoundedCornerShape(999.dp) // chips, buttons, segmented, search
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val dialog = RoundedCornerShape(28.dp)
    val fab = RoundedCornerShape(20.dp) // 60dp
}
