// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

enum class MizanThemeMode { System, Dark, Light, TrueBlack }

@Composable
fun MizanTheme(mode: MizanThemeMode = MizanThemeMode.System, content: @Composable () -> Unit) {
    val c = when (mode) {
        MizanThemeMode.Dark -> MizanDark
        MizanThemeMode.Light -> MizanLight
        MizanThemeMode.TrueBlack -> MizanBlack
        MizanThemeMode.System -> if (isSystemInDarkTheme()) MizanDark else MizanLight
    }
    val dark = c !== MizanLight
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = c.primary, onPrimary = c.onPrimary, background = c.bg, onBackground = c.text,
        surface = c.card, onSurface = c.text, surfaceVariant = c.raised, onSurfaceVariant = c.dim,
        outline = c.line2, outlineVariant = c.line, error = c.expense, scrim = c.scrim,
    )
    CompositionLocalProvider(LocalMizanColors provides c) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

object Mizan {
    val colors: MizanColors @Composable @ReadOnlyComposable get() = LocalMizanColors.current
}
