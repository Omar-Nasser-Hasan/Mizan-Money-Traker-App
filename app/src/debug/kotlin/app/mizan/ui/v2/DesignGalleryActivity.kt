// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import app.mizan.ui.v2.theme.MizanThemeMode

/**
 * Debug builds only: opens the component gallery.
 * `adb shell am start -n app.mizan/.ui.v2.DesignGalleryActivity --es theme LIGHT --ez hide true --ez large true --ei page 3`
 */
class DesignGalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val state =
            GalleryState(
                mode = MizanThemeMode.entries.firstOrNull { it.name == intent.getStringExtra("theme") } ?: MizanThemeMode.DARK,
                hideAmounts = intent.getBooleanExtra("hide", false),
                largeFont = intent.getBooleanExtra("large", false),
                page = intent.getIntExtra("page", 0),
            )
        setContent { designGalleryEntry(state, Modifier.safeDrawingPadding()) }
    }
}
