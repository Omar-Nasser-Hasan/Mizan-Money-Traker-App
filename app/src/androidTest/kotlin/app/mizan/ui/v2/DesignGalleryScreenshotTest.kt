// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.platform.app.InstrumentationRegistry
import app.mizan.ui.v2.theme.MizanBlack
import app.mizan.ui.v2.theme.MizanDark
import app.mizan.ui.v2.theme.MizanLight
import app.mizan.ui.v2.theme.MizanThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * Renders the component gallery in the three themes. Each page of each theme is written as a PNG to the app's
 * external files directory, `shots/redesign-p0/<theme>-<page>.png`, and the background pixel is checked against the
 * theme token so a wrong surface colour fails here.
 */
class DesignGalleryScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capture(
        mode: MizanThemeMode,
        name: String,
        background: Int,
    ) {
        val state = GalleryState(mode = mode)
        compose.setContent { designGalleryEntry(state) }
        val dir =
            File(
                InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
                "shots/redesign-p0",
            ).apply { mkdirs() }
        GalleryPages.indices.forEach { page ->
            compose.runOnIdle { state.page = page }
            compose.waitForIdle()
            val image = compose.onNodeWithTag("gallery").captureToImage()
            val map = image.toPixelMap()
            assertEquals("$name page $page background", background, map[map.width - 1, map.height - 1].toArgb())
            File(dir, "$name-$page.png").outputStream().use { image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun darkGallery() = capture(MizanThemeMode.DARK, "dark", MizanDark.bg.toArgb())

    @Test
    fun lightGallery() = capture(MizanThemeMode.LIGHT, "light", MizanLight.bg.toArgb())

    @Test
    fun trueBlackGallery() = capture(MizanThemeMode.TRUE_BLACK, "true-black", MizanBlack.bg.toArgb())

    @Test
    fun trueBlackChangesSurfacesOnly() {
        assertEquals(0xFF000000.toInt(), MizanBlack.bg.toArgb())
        assertEquals(MizanDark.primary, MizanBlack.primary)
        assertEquals(MizanDark.income, MizanBlack.income)
        assertEquals(MizanDark.text, MizanBlack.text)
    }
}
