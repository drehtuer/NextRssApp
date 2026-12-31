package de.drehtuer.nextrss.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.drehtuer.nextrss.domain.settings.UiTextSize
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Cloudsync theme of the design handoff (handoff/README.md "Theme"). */
@RunWith(RobolectricTestRunner::class)
class ThemeTest {
    @get:Rule
    val compose = createComposeRule()

    private fun hex(value: Long) = Color(0xFF000000 or value)

    private class Role(val name: String, val of: (ColorScheme) -> Color, val light: Long, val dark: Long)

    /** Compose role, light, dark: the handoff's colour table. */
    private val roles = listOf(
        Role("primary", { it.primary }, 0x00639B, 0x99CBFF),
        Role("onPrimary", { it.onPrimary }, 0xFFFFFF, 0x003354),
        Role("primaryContainer", { it.primaryContainer }, 0xCFE5FF, 0x004A76),
        Role("onPrimaryContainer", { it.onPrimaryContainer }, 0x001D33, 0xCFE5FF),
        Role("secondary", { it.secondary }, 0x8A5100, 0xFFB870),
        Role("onSecondary", { it.onSecondary }, 0xFFFFFF, 0x4A2800),
        Role("secondaryContainer", { it.secondaryContainer }, 0xFFDCBE, 0x693C00),
        Role("onSecondaryContainer", { it.onSecondaryContainer }, 0x2C1600, 0xFFDCBE),
        Role("background", { it.background }, 0xF8F8F8, 0x121212),
        Role("surface", { it.surface }, 0xF8F8F8, 0x121212),
        Role("surfaceContainer", { it.surfaceContainer }, 0xEDEDED, 0x1E1E1E),
        Role("surfaceContainerHigh", { it.surfaceContainerHigh }, 0xE4E4E4, 0x2A2A2A),
        Role("surfaceVariant", { it.surfaceVariant }, 0xE2E2E2, 0x303030),
        Role("onBackground", { it.onBackground }, 0x1B1B1B, 0xE6E6E6),
        Role("onSurface", { it.onSurface }, 0x1B1B1B, 0xE6E6E6),
        Role("onSurfaceVariant", { it.onSurfaceVariant }, 0x474747, 0xC6C6C6),
        Role("outline", { it.outline }, 0x767676, 0x929292),
        Role("outlineVariant", { it.outlineVariant }, 0xC6C6C6, 0x474747),
        Role("inverseSurface", { it.inverseSurface }, 0x303030, 0xE6E6E6),
        Role("inverseOnSurface", { it.inverseOnSurface }, 0xF1F1F1, 0x303030),
        Role("inversePrimary", { it.inversePrimary }, 0x99CBFF, 0x00639B),
        Role("error", { it.error }, 0xA3161A, 0xFF8E84),
        Role("onError", { it.onError }, 0xFFFFFF, 0x690005),
        Role("errorContainer", { it.errorContainer }, 0xFFDAD6, 0x93000A),
        Role("onErrorContainer", { it.onErrorContainer }, 0x410002, 0xFFDAD6),
        Role("scrim", { it.scrim }, 0x000000, 0x000000),
    )

    @Test
    fun `the light scheme has Cloudsync's colours`() {
        roles.forEach { assertEquals(hex(it.light), it.of(LightColors), it.name) }
    }

    @Test
    fun `the dark scheme has Cloudsync's colours`() {
        roles.forEach { assertEquals(hex(it.dark), it.of(DarkColors), it.name) }
    }

    @Test
    fun `the remaining surface containers repeat the listed ones, so no tinted default shows`() {
        listOf(LightColors, DarkColors).forEach {
            assertEquals(it.surface, it.surfaceContainerLowest)
            assertEquals(it.surfaceContainer, it.surfaceContainerLow)
            assertEquals(it.surfaceContainerHigh, it.surfaceContainerHighest)
        }
    }

    @Test
    fun `the sync colours have Cloudsync's sync tokens`() {
        assertEquals(
            SyncColors(
                ok = hex(0x1E6E3C), okContainer = hex(0xC8EFD2), active = hex(0x00639B), offline = hex(0x5E5E5E),
                offlineContainer = hex(0xE4E4E4), error = hex(0xA3161A), errorContainer = hex(0xFFDAD6),
                onErrorContainer = hex(0x410002), errorIcon = hex(0xA3161A),
            ),
            LightSyncColors,
        )
        assertEquals(
            SyncColors(
                ok = hex(0x7FD99A), okContainer = hex(0x0B3D1E), active = hex(0x99CBFF), offline = hex(0xABABAB),
                offlineContainer = hex(0x303030), error = hex(0xFF8E84), errorContainer = hex(0x93000A),
                // In dark, sync-error on its container is only 4.2:1, so the icon takes the text colour.
                onErrorContainer = hex(0xFFDAD6), errorIcon = hex(0xFFDAD6),
            ),
            DarkSyncColors,
        )
    }

    private fun assertStyle(size: TextUnit, lineHeight: TextUnit, weight: FontWeight, style: TextStyle, name: String) {
        assertEquals(size, style.fontSize, name)
        assertEquals(lineHeight, style.lineHeight, name)
        assertEquals(weight, style.fontWeight, name)
    }

    @Test
    fun `the typography has Cloudsync's sizes`() {
        with(NextRssTypography) {
            assertStyle(36.sp, 44.sp, FontWeight.Normal, displaySmall, "displaySmall")
            assertStyle(24.sp, 32.sp, FontWeight.Normal, headlineSmall, "headlineSmall")
            assertStyle(18.sp, 24.sp, FontWeight.Medium, titleLarge, "titleLarge")
            assertStyle(16.sp, 24.sp, FontWeight.Medium, titleMedium, "titleMedium")
            assertStyle(16.sp, 24.sp, FontWeight.Normal, bodyLarge, "bodyLarge")
            assertStyle(14.sp, 20.sp, FontWeight.Normal, bodyMedium, "bodyMedium")
            assertStyle(14.sp, 20.sp, FontWeight.Medium, labelLarge, "labelLarge")
            assertStyle(12.sp, 16.sp, FontWeight.Medium, labelMedium, "labelMedium")
        }
    }

    /** All styles of a typography by name, from Material's own list of slots. */
    private fun Typography.slots(): Map<String, TextStyle> = Typography::class.java.methods
        .filter { it.returnType == TextStyle::class.java && it.parameterCount == 0 }
        .associate { it.name to it.invoke(this) as TextStyle }

    @Test
    fun `scaling multiplies size, line height and letter spacing of every slot (Larger app text)`() {
        val designed = NextRssTypography.slots()
        val scaled = NextRssTypography.scaled(1.5f).slots()
        assertTrue(designed.size >= 15, "${designed.keys}")
        assertEquals(
            designed.mapValues { (_, style) ->
                style.copy(
                    fontSize = style.fontSize * 1.5f,
                    lineHeight = style.lineHeight * 1.5f,
                    letterSpacing = style.letterSpacing * 1.5f,
                )
            },
            scaled,
        )
    }

    @Test
    fun `at 100 percent the typography is the designed one`() {
        assertSame(NextRssTypography, NextRssTypography.scaled(1f))
    }

    @Test
    fun `the theme shows the typography in the chosen size`() {
        lateinit var seen: Typography
        compose.setContent { NextRssTheme(UiTextSize.P115) { seen = MaterialTheme.typography } }
        compose.waitForIdle()
        assertEquals(NextRssTypography.scaled(1.15f), seen)
    }

    @Test
    fun `the entry body has its own reading styles`() {
        with(ReaderTypography) {
            assertStyle(17.sp, 28.sp, FontWeight.Normal, body, "body")
            assertStyle(28.sp, 36.sp, FontWeight.Normal, heading(1), "h1")
            assertStyle(24.sp, 32.sp, FontWeight.Normal, heading(2), "h2")
            assertStyle(20.sp, 28.sp, FontWeight.Medium, heading(3), "h3")
            assertStyle(18.sp, 26.sp, FontWeight.Medium, heading(4), "h4")
            assertStyle(16.sp, 24.sp, FontWeight.Medium, heading(5), "h5")
            assertStyle(14.sp, 20.sp, FontWeight.Medium, heading(6), "h6")
            assertEquals(0.1.sp, heading(6).letterSpacing)
            assertEquals(15.sp, code.fontSize)
            assertEquals(FontFamily.Monospace, code.fontFamily)
        }
    }

    @Test
    fun `heading levels outside 1 to 6 take the nearest style`() {
        assertEquals(ReaderTypography.heading(1), ReaderTypography.heading(0))
        assertEquals(ReaderTypography.heading(6), ReaderTypography.heading(7))
    }

    @Test
    fun `the shapes have Cloudsync's radii`() {
        assertEquals(RoundedCornerShape(4.dp), NextRssShapes.extraSmall)
        assertEquals(RoundedCornerShape(8.dp), NextRssShapes.small)
        assertEquals(RoundedCornerShape(12.dp), NextRssShapes.medium)
        assertEquals(RoundedCornerShape(28.dp), NextRssShapes.large)
        assertEquals(RoundedCornerShape(28.dp), NextRssShapes.extraLarge)
    }

    @Test
    fun `lists, settings and login keep 16 dp to the edges, the entry view 24 dp`() {
        assertEquals(16.dp, ScreenPadding)
        assertEquals(24.dp, ReadingPadding)
    }

    private fun themed(dark: Boolean): Pair<ColorScheme, SyncColors> {
        lateinit var seen: Pair<ColorScheme, SyncColors>
        compose.setContent {
            NextRssTheme(UiTextSize.P100, darkTheme = dark) {
                seen =
                    MaterialTheme.colorScheme to SyncColors.current
            }
        }
        compose.waitForIdle()
        return seen
    }

    @Test
    fun `the light theme uses the fixed light colours, not the wallpaper's`() {
        assertEquals(LightColors to LightSyncColors, themed(dark = false))
    }

    @Test
    fun `the dark theme uses the fixed dark colours`() {
        assertEquals(DarkColors to DarkSyncColors, themed(dark = true))
    }
}
