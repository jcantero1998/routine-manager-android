package com.forge.workout

import com.forge.workout.data.backup.ForgeBackupPayload
import com.forge.workout.data.backup.SetCounterBackupImporter
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.util.SpeechScripts
import com.forge.workout.ui.i18n.ForgeLocale
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizationTest {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    @Test
    fun `SetCounterBackupImporter parses lang es en and defaults unknown or missing to SYSTEM`() {
        fun snapshotWithLang(langField: String?): String {
            val langJson = if (langField != null) """\"lang\":\"$langField\",""" else ""
            return """
                {
                  "setCounter:exercises": "{\"schemaVersion\":10,\"data\":[]}",
                  "setCounter:settings": "{\"schemaVersion\":21,\"data\":{${langJson}\"theme\":\"dark\"}}"
                }
            """.trimIndent()
        }

        val esPreview = SetCounterBackupImporter.parseSetCounterSnapshot(snapshotWithLang("es")).getOrThrow()
        assertEquals(AppLanguage.ES, esPreview.payload.settings.language)

        val enPreview = SetCounterBackupImporter.parseSetCounterSnapshot(snapshotWithLang("en")).getOrThrow()
        assertEquals(AppLanguage.EN, enPreview.payload.settings.language)

        val missingPreview = SetCounterBackupImporter.parseSetCounterSnapshot(snapshotWithLang(null)).getOrThrow()
        assertEquals(AppLanguage.SYSTEM, missingPreview.payload.settings.language)

        val unknownPreview = SetCounterBackupImporter.parseSetCounterSnapshot(snapshotWithLang("fr")).getOrThrow()
        assertEquals(AppLanguage.SYSTEM, unknownPreview.payload.settings.language)
    }

    @Test
    fun `ForgeBackupPayload serializes language and defaults legacy payloads to SYSTEM`() {
        val original = ForgeBackupPayload(
            settings = AppSettings(language = AppLanguage.ES),
        )
        val encoded = json.encodeToString(original)
        assertTrue(encoded.contains("\"language\":\"ES\""))

        val roundTripped = json.decodeFromString<ForgeBackupPayload>(encoded)
        assertEquals(AppLanguage.ES, roundTripped.settings.language)

        // Legacy Forge backup payload without "language" field in settings
        val legacyJson = """
            {
              "schemaVersion": 2,
              "exportedAt": 1700000000000,
              "settings": {
                "weightUnit": "KG",
                "defaultRestSeconds": 90
              }
            }
        """.trimIndent()
        val decodedLegacy = json.decodeFromString<ForgeBackupPayload>(legacyJson)
        assertEquals(AppLanguage.SYSTEM, decodedLegacy.settings.language)
    }

    @Test
    fun `ForgeLocale resolves explicit EN ES and SYSTEM with regional Spanish locales`() {
        val esSpain = Locale.forLanguageTag("es-ES")
        val esMexico = Locale.forLanguageTag("es-MX")
        val enUs = Locale.US

        assertEquals(esSpain, ForgeLocale.resolveLocale(AppLanguage.SYSTEM, system = esSpain))
        assertEquals(enUs, ForgeLocale.resolveLocale(AppLanguage.SYSTEM, system = enUs))
        assertEquals(Locale.ENGLISH, ForgeLocale.resolveLocale(AppLanguage.EN, system = esSpain))
        assertEquals("es", ForgeLocale.resolveLocale(AppLanguage.ES, system = enUs).language)

        assertTrue(ForgeLocale.isSpanish(AppLanguage.SYSTEM, system = esSpain))
        assertTrue(ForgeLocale.isSpanish(AppLanguage.SYSTEM, system = esMexico))
        assertFalse(ForgeLocale.isSpanish(AppLanguage.SYSTEM, system = enUs))
        assertFalse(ForgeLocale.isSpanish(AppLanguage.EN, system = esSpain))
        assertTrue(ForgeLocale.isSpanish(AppLanguage.ES, system = enUs))
    }

    @Test
    fun `SpeechScripts produces Spanish and English cues for AutoWorkoutRunner and Tabata`() {
        val esLocale = Locale.forLanguageTag("es-ES")
        assertTrue(SpeechScripts.isSpanish(AppLanguage.ES, systemLocale = Locale.US))
        assertTrue(SpeechScripts.isSpanish(AppLanguage.SYSTEM, systemLocale = esLocale))
        assertFalse(SpeechScripts.isSpanish(AppLanguage.EN, systemLocale = esLocale))
        assertEquals("es", SpeechScripts.targetLocale(AppLanguage.ES, systemLocale = Locale.US).language)
        assertEquals("en", SpeechScripts.targetLocale(AppLanguage.EN, systemLocale = esLocale).language)

        // Spanish cues
        assertEquals("Entrenamiento completado", SpeechScripts.workoutComplete(es = true))
        assertEquals(
            "Siguiente: Sentadilla. Serie 2. 8 reps",
            SpeechScripts.nextExerciseSet(es = true, exerciseName = "Sentadilla", setNumber = 2, targetSpeech = "8 reps"),
        )
        assertEquals("Sentadilla. Serie 1", SpeechScripts.exerciseSet(es = true, exerciseName = "Sentadilla", setNumber = 1))
        assertEquals("Empieza", SpeechScripts.go(es = true))
        assertEquals(
            "Descanso 90 segundos. Siguiente: Press banca · Serie 3",
            SpeechScripts.restSecondsNext(es = true, seconds = 90, nextLabel = SpeechScripts.nextSetLabel(true, "Press banca", 3)),
        )
        assertEquals(" · 1.er lado", SpeechScripts.sideSuffix(es = true, secondSide = false))
        assertEquals(" · 2.º lado", SpeechScripts.sideSuffix(es = true, secondSide = true))
        assertEquals("Fin del entreno", SpeechScripts.workoutFinish(es = true))
        assertEquals("Entrenamiento", SpeechScripts.defaultWorkoutTitle(es = true))
        assertEquals("Descanso", SpeechScripts.restLabel(es = true))
        assertEquals("Serie de trabajo", SpeechScripts.workingSetLabel(es = true))
        assertEquals("45 segundos", SpeechScripts.secondsSpeech(es = true, seconds = 45))
        assertEquals("Prepárate. Tabata 8 rondas", SpeechScripts.tabataPrep(es = true, rounds = 8))
        assertEquals("Ronda 3 de 8. Trabajo", SpeechScripts.tabataRoundWork(es = true, round = 3, totalRounds = 8))
        assertEquals("Descanso", SpeechScripts.tabataRest(es = true))
        assertEquals("Tabata completado", SpeechScripts.tabataComplete(es = true))

        // English cues
        assertEquals("Workout complete", SpeechScripts.workoutComplete(es = false))
        assertEquals(
            "Next: Squat. Set 2. 8 reps",
            SpeechScripts.nextExerciseSet(es = false, exerciseName = "Squat", setNumber = 2, targetSpeech = "8 reps"),
        )
        assertEquals("Squat. Set 1", SpeechScripts.exerciseSet(es = false, exerciseName = "Squat", setNumber = 1))
        assertEquals("Go", SpeechScripts.go(es = false))
        assertEquals(
            "Rest 90 seconds. Next: Bench Press · Set 3",
            SpeechScripts.restSecondsNext(es = false, seconds = 90, nextLabel = SpeechScripts.nextSetLabel(false, "Bench Press", 3)),
        )
        assertEquals(" · 1st Side", SpeechScripts.sideSuffix(es = false, secondSide = false))
        assertEquals(" · 2nd Side", SpeechScripts.sideSuffix(es = false, secondSide = true))
        assertEquals("Workout finish", SpeechScripts.workoutFinish(es = false))
        assertEquals("Workout", SpeechScripts.defaultWorkoutTitle(es = false))
        assertEquals("Rest", SpeechScripts.restLabel(es = false))
        assertEquals("Working set", SpeechScripts.workingSetLabel(es = false))
        assertEquals("45 seconds", SpeechScripts.secondsSpeech(es = false, seconds = 45))
        assertEquals("Get ready. Tabata 8 rounds", SpeechScripts.tabataPrep(es = false, rounds = 8))
        assertEquals("Round 3 of 8. Work", SpeechScripts.tabataRoundWork(es = false, round = 3, totalRounds = 8))
        assertEquals("Rest", SpeechScripts.tabataRest(es = false))
        assertEquals("Tabata complete", SpeechScripts.tabataComplete(es = false))
    }

    @Test
    fun `EN and ES strings xml files have matching translatable keys across app and wear`() {
        val repoRoot = when {
            File("app/src/main/res/values/strings.xml").exists() -> File(".")
            File("src/main/res/values/strings.xml").exists() -> File("..")
            else -> error("Unable to locate repository root from user.dir=${System.getProperty("user.dir")}")
        }

        for (module in listOf("app", "wear")) {
            val enFile = File(repoRoot, "$module/src/main/res/values/strings.xml")
            val esFile = File(repoRoot, "$module/src/main/res/values-es/strings.xml")
            val enKeys = parseTranslatableStringKeys(enFile)
            val esKeys = parseTranslatableStringKeys(esFile)

            val missingInEs = (enKeys - esKeys).sorted()
            val extraInEs = (esKeys - enKeys).sorted()
            assertTrue(
                "[$module] Strings missing in values-es/strings.xml: $missingInEs",
                missingInEs.isEmpty(),
            )
            assertTrue(
                "[$module] Orphan strings in values-es/strings.xml not present in values/strings.xml: $extraInEs",
                extraInEs.isEmpty(),
            )
        }
    }

    private fun parseTranslatableStringKeys(file: File): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val keys = linkedSetOf<String>()
        for (i in 0 until nodes.length) {
            val attrs = nodes.item(i).attributes ?: continue
            val translatable = attrs.getNamedItem("translatable")?.nodeValue
            if (translatable == "false") continue
            val name = attrs.getNamedItem("name")?.nodeValue ?: continue
            keys.add(name)
        }
        return keys
    }
}
