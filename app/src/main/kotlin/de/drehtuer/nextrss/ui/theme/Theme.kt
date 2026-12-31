package de.drehtuer.nextrss.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.drehtuer.nextrss.domain.settings.SettingsStore
import de.drehtuer.nextrss.domain.settings.UiTextSize
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/*
 * The Cloudsync design system (https://claude.ai/artifact/X3aFsDXLL1qTFopup2nsA4), shared with NextAlarm and
 * NextGallery, as the design handoff maps it to Material 3
 * (openspec/changes/archive/2026-12-22-add-mvp-reader/handoff/README.md).
 * The colours are fixed; the wallpaper's colours are not used.
 */

val LightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF00639B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCFE5FF),
    onPrimaryContainer = Color(0xFF001D33),
    secondary = Color(0xFF8A5100),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDCBE),
    onSecondaryContainer = Color(0xFF2C1600),
    background = Color(0xFFF8F8F8),
    onBackground = Color(0xFF1B1B1B),
    surface = Color(0xFFF8F8F8),
    onSurface = Color(0xFF1B1B1B),
    surfaceVariant = Color(0xFFE2E2E2),
    onSurfaceVariant = Color(0xFF474747),
    surfaceContainerLowest = Color(0xFFF8F8F8),
    surfaceContainerLow = Color(0xFFEDEDED),
    surfaceContainer = Color(0xFFEDEDED),
    surfaceContainerHigh = Color(0xFFE4E4E4),
    surfaceContainerHighest = Color(0xFFE4E4E4),
    outline = Color(0xFF767676),
    outlineVariant = Color(0xFFC6C6C6),
    inverseSurface = Color(0xFF303030),
    inverseOnSurface = Color(0xFFF1F1F1),
    inversePrimary = Color(0xFF99CBFF),
    error = Color(0xFFA3161A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    scrim = Color(0xFF000000),
)

val DarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFF99CBFF),
    onPrimary = Color(0xFF003354),
    primaryContainer = Color(0xFF004A76),
    onPrimaryContainer = Color(0xFFCFE5FF),
    secondary = Color(0xFFFFB870),
    onSecondary = Color(0xFF4A2800),
    secondaryContainer = Color(0xFF693C00),
    onSecondaryContainer = Color(0xFFFFDCBE),
    background = Color(0xFF121212),
    onBackground = Color(0xFFE6E6E6),
    surface = Color(0xFF121212),
    onSurface = Color(0xFFE6E6E6),
    surfaceVariant = Color(0xFF303030),
    onSurfaceVariant = Color(0xFFC6C6C6),
    surfaceContainerLowest = Color(0xFF121212),
    surfaceContainerLow = Color(0xFF1E1E1E),
    surfaceContainer = Color(0xFF1E1E1E),
    surfaceContainerHigh = Color(0xFF2A2A2A),
    surfaceContainerHighest = Color(0xFF2A2A2A),
    outline = Color(0xFF929292),
    outlineVariant = Color(0xFF474747),
    inverseSurface = Color(0xFFE6E6E6),
    inverseOnSurface = Color(0xFF303030),
    inversePrimary = Color(0xFF00639B),
    error = Color(0xFFFF8E84),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    scrim = Color(0xFF000000),
)

/**
 * Cloudsync's `sync-*` tokens, which Material 3 has no roles for. [errorIcon] is the icon on [errorContainer]:
 * `sync-error` in light, `on-sync-error-container` in dark, where `sync-error` on its container is only 4.2:1.
 */
@Immutable
data class SyncColors(
    val ok: Color,
    val okContainer: Color,
    val active: Color,
    val offline: Color,
    val offlineContainer: Color,
    val error: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val errorIcon: Color,
) {
    companion object {
        /** The sync colours of the current [NextRssTheme]. */
        val current: SyncColors
            @Composable @ReadOnlyComposable
            get() = LocalSyncColors.current
    }
}

val LightSyncColors = SyncColors(
    ok = Color(0xFF1E6E3C),
    okContainer = Color(0xFFC8EFD2),
    active = LightColors.primary,
    offline = Color(0xFF5E5E5E),
    offlineContainer = Color(0xFFE4E4E4),
    error = LightColors.error,
    errorContainer = LightColors.errorContainer,
    onErrorContainer = LightColors.onErrorContainer,
    errorIcon = LightColors.error,
)

val DarkSyncColors = SyncColors(
    ok = Color(0xFF7FD99A),
    okContainer = Color(0xFF0B3D1E),
    active = DarkColors.primary,
    offline = Color(0xFFABABAB),
    offlineContainer = Color(0xFF303030),
    error = DarkColors.error,
    errorContainer = DarkColors.errorContainer,
    onErrorContainer = DarkColors.onErrorContainer,
    errorIcon = DarkColors.onErrorContainer,
)

val LocalSyncColors = staticCompositionLocalOf { LightSyncColors }

private fun TextStyle.sized(size: TextUnit, lineHeight: TextUnit, weight: FontWeight) =
    copy(fontFamily = FontFamily.Default, fontSize = size, lineHeight = lineHeight, fontWeight = weight)

/** Roboto through [FontFamily.Default]; the slots not listed keep Material 3's baseline. */
val NextRssTypography: Typography = Typography().run {
    copy(
        displaySmall = displaySmall.sized(36.sp, 44.sp, FontWeight.Normal),
        headlineSmall = headlineSmall.sized(24.sp, 32.sp, FontWeight.Normal),
        titleLarge = titleLarge.sized(18.sp, 24.sp, FontWeight.Medium),
        titleMedium = titleMedium.sized(16.sp, 24.sp, FontWeight.Medium),
        bodyLarge = bodyLarge.sized(16.sp, 24.sp, FontWeight.Normal),
        bodyMedium = bodyMedium.sized(14.sp, 20.sp, FontWeight.Normal),
        labelLarge = labelLarge.sized(14.sp, 20.sp, FontWeight.Medium),
        labelMedium = labelMedium.sized(12.sp, 16.sp, FontWeight.Medium),
    )
}

/**
 * All styles, the ones with Material 3's baseline included, with [factor] times their font size, line height and
 * letter spacing (app-settings "App text size").
 */
fun Typography.scaled(factor: Float): Typography {
    if (factor == 1f) return this
    fun TextStyle.scaled() =
        copy(fontSize = fontSize * factor, lineHeight = lineHeight * factor, letterSpacing = letterSpacing * factor)
    return copy(
        displayLarge = displayLarge.scaled(),
        displayMedium = displayMedium.scaled(),
        displaySmall = displaySmall.scaled(),
        headlineLarge = headlineLarge.scaled(),
        headlineMedium = headlineMedium.scaled(),
        headlineSmall = headlineSmall.scaled(),
        titleLarge = titleLarge.scaled(),
        titleMedium = titleMedium.scaled(),
        titleSmall = titleSmall.scaled(),
        bodyLarge = bodyLarge.scaled(),
        bodyMedium = bodyMedium.scaled(),
        bodySmall = bodySmall.scaled(),
        labelLarge = labelLarge.scaled(),
        labelMedium = labelMedium.scaled(),
        labelSmall = labelSmall.scaled(),
        displayLargeEmphasized = displayLargeEmphasized.scaled(),
        displayMediumEmphasized = displayMediumEmphasized.scaled(),
        displaySmallEmphasized = displaySmallEmphasized.scaled(),
        headlineLargeEmphasized = headlineLargeEmphasized.scaled(),
        headlineMediumEmphasized = headlineMediumEmphasized.scaled(),
        headlineSmallEmphasized = headlineSmallEmphasized.scaled(),
        titleLargeEmphasized = titleLargeEmphasized.scaled(),
        titleMediumEmphasized = titleMediumEmphasized.scaled(),
        titleSmallEmphasized = titleSmallEmphasized.scaled(),
        bodyLargeEmphasized = bodyLargeEmphasized.scaled(),
        bodyMediumEmphasized = bodyMediumEmphasized.scaled(),
        bodySmallEmphasized = bodySmallEmphasized.scaled(),
        labelLargeEmphasized = labelLargeEmphasized.scaled(),
        labelMediumEmphasized = labelMediumEmphasized.scaled(),
        labelSmallEmphasized = labelSmallEmphasized.scaled(),
    )
}

/** The reading styles of the entry body. Colours are applied where they are used. */
object ReaderTypography {
    private val base = TextStyle(fontFamily = FontFamily.Default)

    val body = base.sized(17.sp, 28.sp, FontWeight.Normal)
    val code = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 15.sp, fontWeight = FontWeight.Normal)

    private val headings = listOf(
        base.sized(28.sp, 36.sp, FontWeight.Normal),
        base.sized(24.sp, 32.sp, FontWeight.Normal),
        base.sized(20.sp, 28.sp, FontWeight.Medium),
        base.sized(18.sp, 26.sp, FontWeight.Medium),
        base.sized(16.sp, 24.sp, FontWeight.Medium),
        base.sized(14.sp, 20.sp, FontWeight.Medium).copy(letterSpacing = 0.1.sp),
    )

    /** The style of a heading of [level] 1 to 6; other levels take the nearest one. */
    fun heading(level: Int): TextStyle = headings[level.coerceIn(1, headings.size) - 1]
}

val NextRssShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Cloudsync in light or dark, following the system, with all text styles in [textSize]. */
@Composable
fun NextRssTheme(textSize: UiTextSize, darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val typography = remember(textSize) { NextRssTypography.scaled(textSize.factor) }
    CompositionLocalProvider(LocalSyncColors provides if (darkTheme) DarkSyncColors else LightSyncColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = typography,
            shapes = NextRssShapes,
            content = content,
        )
    }
}

/** Whether the rows of the entry list have less space in and between them (entry-list "Compact entry list"). */
val LocalCompactRows = staticCompositionLocalOf { false }

/**
 * [NextRssTheme] in the app's stored text size and row spacing, for the activities. Nothing is shown for the moment
 * it takes to read the [settings], so no screen appears in another size first (app-settings "Remembered text sizes").
 */
@Composable
fun NextRssTheme(settings: SettingsStore, content: @Composable () -> Unit) {
    val looks = remember(settings) {
        settings.settings.map { it.appTextSize to it.compactList }.distinctUntilChanged()
    }
    val look by looks.collectAsStateWithLifecycle(null)
    look?.let { (textSize, compactRows) ->
        CompositionLocalProvider(LocalCompactRows provides compactRows) { NextRssTheme(textSize, content = content) }
    }
}

/** The margin on both sides of lists, settings and login; it keeps content out of the back-gesture areas. */
val ScreenPadding = 16.dp

/** The wider margin of the entry view, for the reading measure. */
val ReadingPadding = 24.dp
