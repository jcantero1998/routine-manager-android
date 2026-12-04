package com.forge.workout

import com.forge.workout.data.backup.LegacyMigrationCodec
import com.forge.workout.data.backup.LegacyMigrationUriResult
import com.forge.workout.data.backup.LegacyTwaDetector
import com.forge.workout.data.backup.SetCounterBackupImporter
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyMigrationTest {

    @Test
    fun `gzipped callback payload round-trips cleanly into SetCounterBackupImporter`() {
        val snapshotJson = buildJsonObject {
            put(
                "setCounter:exercises",
                JsonPrimitive("""{"schemaVersion":10,"data":[{"id":"ex-1","name":"Bench Press","kind":"weight_reps","muscleGroups":["chest"],"equipment":["barbell"]}]}"""),
            )
            put(
                "setCounter:routines",
                JsonPrimitive("""{"schemaVersion":4,"data":[{"id":"rt-1","name":"Push Day","exerciseIds":["ex-1"],"scheduledDays":[1,4]}]}"""),
            )
            put("setCounter:sessions", JsonPrimitive("""{"schemaVersion":8,"data":[]}"""))
        }.toString()

        val uri = LegacyMigrationCodec.encodePayloadForTest(snapshotJson, gzip = true)
        val decoded = LegacyMigrationCodec.decodeCallbackUri(uri)
        assertTrue(decoded is LegacyMigrationUriResult.Data)
        val raw = (decoded as LegacyMigrationUriResult.Data).rawSnapshotJson

        val preview = SetCounterBackupImporter.parseSetCounterSnapshot(raw).getOrThrow()
        assertEquals(1, preview.exerciseCount)
        assertEquals(1, preview.routineCount)
        assertEquals(0, preview.sessionCount)
    }

    @Test
    fun `raw base64url payload and query fallback decode cleanly`() {
        val snapshotJson = """{"setCounter:exercises":"{\"schemaVersion\":10,\"data\":[]}"}"""
        val fragmentUri = LegacyMigrationCodec.encodePayloadForTest(snapshotJson, gzip = false)
        val queryUri = fragmentUri.replace("#", "?")

        val resFragment = LegacyMigrationCodec.decodeCallbackUri(fragmentUri)
        val resQuery = LegacyMigrationCodec.decodeCallbackUri(queryUri)

        assertEquals(LegacyMigrationUriResult.Data(snapshotJson), resFragment)
        assertEquals(LegacyMigrationUriResult.Data(snapshotJson), resQuery)
    }

    @Test
    fun `status empty and cloud callbacks map to typed results`() {
        assertEquals(
            LegacyMigrationUriResult.Empty,
            LegacyMigrationCodec.decodeCallbackUri("com.forge.workout://migrate#status=empty"),
        )
        assertEquals(
            LegacyMigrationUriResult.CloudAccount,
            LegacyMigrationCodec.decodeCallbackUri("com.forge.workout://migrate#status=cloud"),
        )
    }

    @Test
    fun `invalid scheme, corrupt gzip, and oversized payloads are rejected`() {
        assertTrue(
            LegacyMigrationCodec.decodeCallbackUri("https://example.com/migrate#status=empty")
                is LegacyMigrationUriResult.Invalid,
        )
        assertTrue(
            LegacyMigrationCodec.decodeCallbackUri("com.forge.workout://migrate#v=1&enc=gzip&d=not_valid_gzip")
                is LegacyMigrationUriResult.Invalid,
        )
        val hugeRaw = "a".repeat(LegacyMigrationCodec.MAX_DECOMPRESSED_BYTES + 1024)
        val hugeUri = LegacyMigrationCodec.encodePayloadForTest(hugeRaw, gzip = true)
        assertTrue(
            LegacyMigrationCodec.decodeCallbackUri(hugeUri) is LegacyMigrationUriResult.Invalid,
        )
    }

    @Test
    fun `LegacyTwaDetector prompts only on legacy TWA upgrade with empty DB and no cloud user`() {
        assertTrue(
            LegacyTwaDetector.shouldPromptLegacyMigration(
                firstInstallTime = 1_000L,
                lastUpdateTime = 2_000L,
                hasLegacyTwaPrefs = false,
                isNativeDbEmpty = true,
                alreadyHandled = false,
                isSignedIn = false,
            ),
        )
        assertTrue(
            LegacyTwaDetector.shouldPromptLegacyMigration(
                firstInstallTime = 1_000L,
                lastUpdateTime = 1_000L,
                hasLegacyTwaPrefs = true,
                isNativeDbEmpty = true,
                alreadyHandled = false,
                isSignedIn = false,
            ),
        )
        // Fresh native install: timestamps equal and no TWA prefs
        assertFalse(
            LegacyTwaDetector.shouldPromptLegacyMigration(
                firstInstallTime = 1_000L,
                lastUpdateTime = 1_000L,
                hasLegacyTwaPrefs = false,
                isNativeDbEmpty = true,
                alreadyHandled = false,
                isSignedIn = false,
            ),
        )
        // Already handled
        assertFalse(
            LegacyTwaDetector.shouldPromptLegacyMigration(
                firstInstallTime = 1_000L,
                lastUpdateTime = 2_000L,
                hasLegacyTwaPrefs = true,
                isNativeDbEmpty = true,
                alreadyHandled = true,
                isSignedIn = false,
            ),
        )
        // Native DB already populated
        assertFalse(
            LegacyTwaDetector.shouldPromptLegacyMigration(
                firstInstallTime = 1_000L,
                lastUpdateTime = 2_000L,
                hasLegacyTwaPrefs = true,
                isNativeDbEmpty = false,
                alreadyHandled = false,
                isSignedIn = false,
            ),
        )
        // Already signed in
        assertFalse(
            LegacyTwaDetector.shouldPromptLegacyMigration(
                firstInstallTime = 1_000L,
                lastUpdateTime = 2_000L,
                hasLegacyTwaPrefs = true,
                isNativeDbEmpty = true,
                alreadyHandled = false,
                isSignedIn = true,
            ),
        )
    }

    @Test
    fun `buildBridgeUrl appends ngsw-bypass query parameter cleanly`() {
        val expected = "https://gym-setcounter.netlify.app/migrate-to-native?ngsw-bypass=true"
        assertEquals(expected, LegacyMigrationCodec.buildBridgeUrl("https://gym-setcounter.netlify.app"))
        assertEquals(expected, LegacyMigrationCodec.buildBridgeUrl("https://gym-setcounter.netlify.app/"))
        assertEquals(expected, LegacyMigrationCodec.buildBridgeUrl("https://gym-setcounter.netlify.app///"))
    }

    @Test
    fun `isLegacyTwaPrefFileName matches TWA preferences files including TrustedWebActivityLauncherPrefs`() {
        assertTrue(LegacyTwaDetector.isLegacyTwaPrefFileName("TrustedWebActivityLauncherPrefs.xml"))
        assertTrue(LegacyTwaDetector.isLegacyTwaPrefFileName("com.google.androidbrowserhelper.prefs.xml"))
        assertTrue(LegacyTwaDetector.isLegacyTwaPrefFileName("twa_state.xml"))
        assertFalse(LegacyTwaDetector.isLegacyTwaPrefFileName("forge_auth_secure.xml"))
        assertFalse(LegacyTwaDetector.isLegacyTwaPrefFileName("WebViewChromiumPrefs.xml"))
    }
}
