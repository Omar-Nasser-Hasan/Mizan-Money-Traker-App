// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2.theme

import android.content.res.Configuration
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration

/**
 * The names are the values stored by the Appearance setting (`SettingText.APPEARANCE`), so they must not change.
 * Dark is the default; True black only moves the surfaces.
 */
enum class MizanThemeMode { FOLLOW_SYSTEM, LIGHT, DARK, TRUE_BLACK }

private val MaterialTypography =
    Typography(
        displayLarge = MizanType.screenTitle,
        displayMedium = MizanType.screenTitle,
        displaySmall = MizanType.screenTitle,
        headlineLarge = MizanType.screenTitle,
        headlineMedium = MizanType.screenTitle,
        headlineSmall = MizanType.section,
        titleLarge = MizanType.section,
        titleMedium = MizanType.cardTitle,
        titleSmall = MizanType.rowTitle,
        bodyLarge = MizanType.body,
        bodyMedium = MizanType.body,
        bodySmall = MizanType.bodySmall,
        labelLarge = MizanType.button,
        labelMedium = MizanType.chip,
        labelSmall = MizanType.labelCaps,
    )

@Composable
@Suppress("ktlint:standard:function-naming")
fun MizanTheme(
    mode: MizanThemeMode = MizanThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val systemDark =
        LocalConfiguration.current.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val c =
        when (mode) {
            MizanThemeMode.DARK -> MizanDark
            MizanThemeMode.LIGHT -> MizanLight
            MizanThemeMode.TRUE_BLACK -> MizanBlack
            MizanThemeMode.FOLLOW_SYSTEM -> if (systemDark) MizanDark else MizanLight
        }
    val base = if (c === MizanLight) lightColorScheme() else darkColorScheme()
    val scheme =
        base.copy(
            primary = c.primary,
            onPrimary = c.onPrimary,
            background = c.bg,
            onBackground = c.text,
            surface = c.card,
            onSurface = c.text,
            surfaceVariant = c.raised,
            onSurfaceVariant = c.dim,
            surfaceContainerLowest = c.bg,
            surfaceContainerLow = c.card,
            surfaceContainer = c.card,
            surfaceContainerHigh = c.raised,
            surfaceContainerHighest = c.hi,
            secondaryContainer = c.hi,
            onSecondaryContainer = c.text,
            outline = c.line2,
            outlineVariant = c.line,
            error = c.expense,
            scrim = c.scrim,
        )
    CompositionLocalProvider(LocalMizanColors provides c, LocalContentColor provides c.text) {
        MaterialTheme(colorScheme = scheme, typography = MaterialTypography, content = content)
    }
}

object Mizan {
    val colors: MizanColors
        @Composable
        @ReadOnlyComposable
        get() = LocalMizanColors.current
}
