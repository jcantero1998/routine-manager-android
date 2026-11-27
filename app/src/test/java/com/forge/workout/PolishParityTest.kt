package com.forge.workout

import com.forge.workout.data.backup.SetCounterBackupImporter
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.ThemeColor
import com.forge.workout.domain.workout.IdleSessionPolicy
import com.forge.workout.ui.theme.forgeColorsFor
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
}
