package com.forge.workout

import androidx.compose.ui.graphics.Color
import com.forge.workout.data.backup.SetCounterBackupImporter
import com.forge.workout.data.preferences.resolveStoredThemeColor
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.ThemeColor
import com.forge.workout.domain.workout.IdleSessionPolicy
import com.forge.workout.ui.theme.forgeColorsFor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PolishParityTest {

    @Test
    fun `idle session policy triggers only after threshold with active session`() {
        val t0 = 1_000_000L
        assertFalse(IdleSessionPolicy.shouldPrompt(false, t0, t0 + 90 * 60_000L))
        assertFalse(IdleSessionPolicy.shouldPrompt(true, t0, t0 + 59 * 60_000L))
        assertTrue(IdleSessionPolicy.shouldPrompt(true, t0, t0 + 60 * 60_000L))
    }

    @Test
    fun `theme palettes map distinct accent tokens in both light and dark modes`() {
        val accentsLight = ThemeColor.entries.map { forgeColorsFor(darkTheme = false, themeColor = it).accent }.toSet()
        val accentsDark = ThemeColor.entries.map { forgeColorsFor(darkTheme = true, themeColor = it).accent }.toSet()
        assertEquals(ThemeColor.entries.size, accentsLight.size)
        assertEquals(ThemeColor.entries.size, accentsDark.size)
        assertNotEquals(
            forgeColorsFor(false, ThemeColor.COBALT).accent,
            forgeColorsFor(false, ThemeColor.VIBRANT).accent,
        )
    }

    @Test
    fun `setcounter importer parses extended themeColor, oledDim, autoOpenSetDialog, backup and gc settings`() {
        val inner = """
            {
              "schemaVersion": 25,
              "data": {
                "theme": "dark",
                "themeColor": "magenta-violet",
                "weightUnit": "kg",
                "lang": "es",
                "oledDimEnabled": true,
                "oledDimAfterSeconds": 90,
                "autoOpenSetDialog": true,
                "backup": { "enabled": true, "intervalDays": 14, "keepCopies": 3 },
                "gcAuto": false,
                "gcIntervalDays": 45
              }
            }
        """.trimIndent().replace("\"", "\\\"").replace("\n", "")
        val raw = """{"setCounter:settings":"$inner"}"""
        val parsed = SetCounterBackupImporter.parseSetCounterSnapshot(raw).getOrThrow()
        val s = parsed.payload.settings
        assertEquals(ThemeColor.VIOLET, s.themeColor)
        assertTrue(s.oledDimEnabled)
        assertEquals(90, s.oledDimAfterSeconds)
        assertTrue(s.autoOpenSetDialog)
        assertTrue(s.autoBackupEnabled)
        assertEquals(14, s.autoBackupIntervalDays)
        assertEquals(3, s.autoBackupKeepCopies)
        assertFalse(s.gcAutoEnabled)
        assertEquals(45, s.gcIntervalDays)
    }

    @Test
    fun `warmup screen is enabled by default in AppSettings`() {
        assertTrue(AppSettings().warmupScreenEnabled)
    }

    @Test
    fun `vibrant theme is first and default across settings and importer`() {
        assertEquals(ThemeColor.VIBRANT, ThemeColor.entries.first())
        assertEquals(ThemeColor.VIBRANT, AppSettings().themeColor)

        val missingColorInner = """{"schemaVersion":25,"data":{"theme":"dark"}}"""
            .replace("\"", "\\\"")
        val missingParsed = SetCounterBackupImporter
            .parseSetCounterSnapshot("""{"setCounter:settings":"$missingColorInner"}""")
            .getOrThrow()
        assertEquals(ThemeColor.VIBRANT, missingParsed.payload.settings.themeColor)

        val cobaltInner = """{"schemaVersion":25,"data":{"themeColor":"azure-blue"}}"""
            .replace("\"", "\\\"")
        val cobaltParsed = SetCounterBackupImporter
            .parseSetCounterSnapshot("""{"setCounter:settings":"$cobaltInner"}""")
            .getOrThrow()
        assertEquals(ThemeColor.COBALT, cobaltParsed.payload.settings.themeColor)
    }

    @Test
    fun `vibrant palette meets WCAG AA contrast across light and dark modes`() {
        fun linearChannel(c: Float): Double =
            if (c <= 0.04045f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

        fun relativeLuminance(color: Color): Double =
            0.2126 * linearChannel(color.red) +
                0.7152 * linearChannel(color.green) +
                0.0722 * linearChannel(color.blue)

        fun contrastRatio(a: Color, b: Color): Double {
            val la = relativeLuminance(a)
            val lb = relativeLuminance(b)
            return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
        }

        fun assertMinContrast(label: String, fg: Color, bg: Color, minRatio: Double = 4.5) {
            val ratio = contrastRatio(fg, bg)
            assertTrue("$label contrast $ratio < $minRatio", ratio >= minRatio)
        }

        for (dark in listOf(false, true)) {
            val mode = if (dark) "dark" else "light"
            val c = forgeColorsFor(darkTheme = dark, themeColor = ThemeColor.VIBRANT)
            assertMinContrast("$mode accent/canvas", c.accent, c.canvas)
            assertMinContrast("$mode accent/surfaceSubtle", c.accent, c.surfaceSubtle)
            assertMinContrast("$mode accent/surfaceSheet", c.accent, c.surfaceSheet)
            assertMinContrast("$mode onAccent/accent", c.onAccent, c.accent)
            assertMinContrast("$mode onAccentTint/accentTint", c.onAccentTint, c.accentTint)
            assertMinContrast("$mode inkPrimary/heatLevel1", c.inkPrimary, c.heatLevel1)
            assertMinContrast("$mode inkPrimary/heatLevel2", c.inkPrimary, c.heatLevel2)
            assertMinContrast("$mode inkPrimary/heatLevel3", c.inkPrimary, c.heatLevel3)
            assertMinContrast("$mode onAccent/heatLevel4", c.onAccent, c.heatLevel4)
            assertMinContrast("$mode white/heroStart", Color.White, c.heroStart)
            assertMinContrast("$mode white/heroEnd", Color.White, c.heroEnd)
            assertMinContrast("$mode success/canvas", c.success, c.canvas)
            assertMinContrast("$mode success/surfaceSubtle", c.success, c.surfaceSubtle)
            assertMinContrast("$mode success/successTint", c.success, c.successTint)
        }
    }

    @Test
    fun `resolveStoredThemeColor migrates legacy implicit cobalt default to vibrant`() {
        assertEquals(ThemeColor.VIBRANT, resolveStoredThemeColor(storedName = null, userSelected = false))
        assertEquals(ThemeColor.VIBRANT, resolveStoredThemeColor(storedName = "COBALT", userSelected = false))
        assertEquals(ThemeColor.COBALT, resolveStoredThemeColor(storedName = "COBALT", userSelected = true))
        assertEquals(ThemeColor.CYAN, resolveStoredThemeColor(storedName = "CYAN", userSelected = false))
        assertEquals(ThemeColor.VIOLET, resolveStoredThemeColor(storedName = "UNKNOWN_COLOR", userSelected = false, defaultColor = ThemeColor.VIOLET))
    }
}
