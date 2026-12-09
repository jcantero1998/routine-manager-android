package com.forge.workout

import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseCatalogTemplate
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.templates.BuilderGoal
import com.forge.workout.domain.templates.GeneratorAnswers
import com.forge.workout.domain.templates.RoutineGeneratorEngine
import com.forge.workout.domain.templates.RoutineTemplates
import com.forge.workout.domain.util.ExerciseCatalogSearch
import com.forge.workout.domain.util.ExerciseNameLocalizer
import com.forge.workout.domain.util.StarterCatalog
import com.forge.workout.domain.util.UnitConverter
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExerciseCatalogTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun loadCatalog(): List<ExerciseCatalogTemplate> {
        val candidates = listOf(
            File("src/main/assets/exercise_catalog.json"),
            File("app/src/main/assets/exercise_catalog.json"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate exercise_catalog.json from ${File(".").absolutePath}")
        return json.decodeFromString(file.readText())
    }

    @Test
    fun `bundled catalog parses cleanly and has complete required fields`() {
        val templates = loadCatalog()
        assertTrue("Expected at least 140 catalog exercises, got ${templates.size}", templates.size >= 140)

        val uniqueIds = templates.map { it.id }.toSet()
        assertEquals("Catalog IDs must be unique", templates.size, uniqueIds.size)

        for (tpl in templates) {
            assertTrue("Blank nameEn on ${tpl.id}", tpl.nameEn.isNotBlank())
            assertTrue("Blank nameEs on ${tpl.id}", tpl.nameEs.isNotBlank())
            assertTrue("Empty muscleGroups on ${tpl.id}", tpl.muscleGroups.isNotEmpty())
            assertTrue("Empty equipment on ${tpl.id}", tpl.equipment.isNotEmpty())
        }
    }

    @Test
    fun `search finds lateral raises in Spanish, English, with or without accents, and by alias`() {
        val templates = loadCatalog()

        val esResults = ExerciseCatalogSearch.search(templates, "elevaciones laterales", isSpanish = true)
        assertTrue(esResults.any { it.id == "cat_lateral_raise_db" })

        val accentResults = ExerciseCatalogSearch.search(templates, "elevación lateral", isSpanish = true)
        assertTrue(accentResults.any { it.id == "cat_lateral_raise_db" })

        val aliasResults = ExerciseCatalogSearch.search(templates, "vuelos laterales", isSpanish = true)
        assertTrue(aliasResults.any { it.id == "cat_lateral_raise_db" })

        val enResults = ExerciseCatalogSearch.search(templates, "lateral raise", isSpanish = false)
        assertTrue(enResults.any { it.id == "cat_lateral_raise_db" })

        val benchResults = ExerciseCatalogSearch.search(templates, "press banca", isSpanish = true)
        assertTrue(benchResults.any { it.id == "cat_bench_press_bb" })

        val pullUpResults = ExerciseCatalogSearch.search(templates, "dominadas", isSpanish = true)
        assertTrue(pullUpResults.any { it.id == "cat_pull_up" })

        val multiToken = ExerciseCatalogSearch.search(templates, "press inclinado mancuerna", isSpanish = true)
        assertTrue(multiToken.any { it.id == "cat_incline_press_db" })
    }

    @Test
    fun `search excludes owned exercises regardless of language or accents`() {
        val templates = loadCatalog()
        val excluded = setOf(
            UnitConverter.normalizeSearch("Elevaciónes laterales con mancuernas")
                .replace("elevaciones", "elevaciones"),
            UnitConverter.normalizeSearch("Elevaciones laterales con mancuernas"),
            UnitConverter.normalizeSearch("Barbell Bench Press"),
        )
        val filtered = ExerciseCatalogSearch.search(
            templates = templates,
            query = "",
            isSpanish = true,
            excludeNormalizedNames = excluded,
        )
        assertFalse(filtered.any { it.id == "cat_lateral_raise_db" })
        assertFalse(filtered.any { it.id == "cat_bench_press_bb" })
        assertTrue(filtered.any { it.id == "cat_lateral_raise_cable" })
    }

    @Test
    fun `search filters by broad and granular muscle groups`() {
        val templates = loadCatalog()
        val sideDeltsOnly = ExerciseCatalogSearch.search(
            templates = templates,
            query = "",
            isSpanish = true,
            muscleFilter = MuscleGroup.SIDE_DELTS,
        )
        assertTrue(sideDeltsOnly.isNotEmpty())
        assertTrue(sideDeltsOnly.all { MuscleGroup.SIDE_DELTS in it.muscleGroups })

        val allShoulders = ExerciseCatalogSearch.search(
            templates = templates,
            query = "",
            isSpanish = true,
            muscleFilter = MuscleGroup.SHOULDERS,
        )
        assertTrue(allShoulders.size > sideDeltsOnly.size)
        assertTrue(allShoulders.any { MuscleGroup.SIDE_DELTS in it.muscleGroups })
        assertTrue(allShoulders.any { MuscleGroup.REAR_DELTS in it.muscleGroups })
    }

    @Test
    fun `toExercise maps localized name, notes, equipment, weight mode, and defaults`() {
        val templates = loadCatalog()
        val latRaise = templates.firstOrNull { it.id == "cat_lateral_raise_db" }
        assertNotNull(latRaise)
        latRaise!!

        val esEx = latRaise.toExercise(isSpanish = true, id = "ex-1", now = 1234L)
        assertEquals("ex-1", esEx.id)
        assertEquals("Elevaciones laterales con mancuernas", esEx.name)
        assertEquals(ExerciseKind.WEIGHT_REPS, esEx.kind)
        assertEquals(listOf(MuscleGroup.SIDE_DELTS), esEx.muscleGroups)
        assertEquals(listOf(Equipment.DUMBBELL), esEx.equipment)
        assertEquals(WeightCountMode.PER_SIDE, esEx.weightCountMode)
        assertEquals(3, esEx.defaultSets)
        assertEquals(12, esEx.defaultReps)
        assertEquals(15, esEx.defaultRepsMax)
        assertEquals(60, esEx.defaultRestSeconds)
        assertEquals(1, esEx.defaultRir)
        assertTrue(esEx.notes.isNotBlank())
        assertEquals(1234L, esEx.createdAt)

        val enEx = latRaise.toExercise(isSpanish = false, id = "ex-2", now = 5678L)
        assertEquals("Dumbbell Lateral Raise", enEx.name)
        assertTrue(enEx.notes.isNotBlank())

        val bulgarian = templates.first { it.id == "cat_bulgarian_split_squat" }
        val bulgarianEx = bulgarian.toExercise(isSpanish = true)
        assertTrue(bulgarianEx.unilateral)
    }

    @Test
    fun `ExerciseNameLocalizer translates built-in names and notes while preserving custom ones`() {
        val templates = loadCatalog()

        assertEquals(
            "Elevaciones laterales con mancuernas",
            ExerciseNameLocalizer.localizeName("Dumbbell Lateral Raise", isSpanish = true, catalog = templates),
        )
        assertEquals(
            "Dumbbell Lateral Raise",
            ExerciseNameLocalizer.localizeName("Elevaciones laterales con mancuernas", isSpanish = false, catalog = templates),
        )

        assertEquals(
            "Jalón al pecho",
            ExerciseNameLocalizer.localizeName("Lat Pulldown", isSpanish = true, catalog = templates),
        )
        assertEquals(
            "Remo con barra",
            ExerciseNameLocalizer.localizeName("Barbell Row", isSpanish = true, catalog = templates),
        )
        assertEquals(
            "Bent-Over Barbell Row",
            ExerciseNameLocalizer.localizeName("Remo con barra", isSpanish = false, catalog = templates),
        )

        // Custom user exercise names remain untouched
        assertEquals(
            "Mi prensa rara",
            ExerciseNameLocalizer.localizeName("Mi prensa rara", isSpanish = true, catalog = templates),
        )
        assertEquals(
            "Mi prensa rara",
            ExerciseNameLocalizer.localizeName("Mi prensa rara", isSpanish = false, catalog = templates),
        )

        val latRaise = templates.first { it.id == "cat_lateral_raise_db" }
        assertEquals(
            latRaise.notesEs,
            ExerciseNameLocalizer.localizeNotes(latRaise.notesEn, latRaise.nameEn, isSpanish = true, catalog = templates),
        )
        assertEquals(
            "Mis propias notas personalizadas",
            ExerciseNameLocalizer.localizeNotes(
                "Mis propias notas personalizadas",
                latRaise.nameEn,
                isSpanish = true,
                catalog = templates,
            ),
        )
    }

    @Test
    fun `StarterCatalog, RoutineGeneratorEngine, and RoutineTemplates support Spanish and cross-language reuse`() {
        val templates = loadCatalog()

        val esBundle = StarterCatalog.createStarterBundle(isSpanish = true)
        assertTrue(esBundle.exercises.any { it.name == "Elevaciones laterales con mancuernas" })
        assertTrue(esBundle.routines.any { it.name == "Fuerza Tren Superior" })

        val enBundle = StarterCatalog.createStarterBundle(isSpanish = false)
        assertTrue(enBundle.exercises.any { it.name == "Dumbbell Lateral Raise" })
        assertTrue(enBundle.routines.any { it.name == "Upper Body Strength" })

        val generatedEs = RoutineGeneratorEngine.generate(
            answers = GeneratorAnswers(daysPerWeek = 4, goal = BuilderGoal.HYPERTROPHY),
            isSpanish = true,
            catalog = templates,
        )
        assertEquals("Tren Superior", generatedEs.routines.first().name)
        assertTrue(generatedEs.routines.flatMap { it.exercises }.any { it.name == "Press banca con barra" })

        val existingEnglishBench = Exercise(
            id = "ex-bench",
            name = "Barbell Bench Press",
            kind = ExerciseKind.WEIGHT_REPS,
        )
        val preview = RoutineTemplates.previewProgram(
            program = RoutineTemplates.ALL_PROGRAMS.first(),
            existingExercises = listOf(existingEnglishBench),
            isSpanish = true,
            catalog = templates,
        )
        assertTrue("Press banca con barra" in preview.reusedExercises)
        assertFalse("Press banca con barra" in preview.newExercises)
    }
}
