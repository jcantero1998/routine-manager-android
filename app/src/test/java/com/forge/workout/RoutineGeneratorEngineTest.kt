package com.forge.workout

import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.templates.BodyZone
import com.forge.workout.domain.templates.BuilderGoal
import com.forge.workout.domain.templates.ExerciseStyle
import com.forge.workout.domain.templates.GeneratorAnswers
import com.forge.workout.domain.templates.RoutineGeneratorEngine
import com.forge.workout.domain.templates.RoutineTemplates
import com.forge.workout.domain.templates.TemplateLevel
import com.forge.workout.domain.templates.TrainingLocation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineGeneratorEngineTest {

    @Test
    fun `maxExercisesFor scales with duration and reduces by one at age 55 plus`() {
        assertEquals(4, RoutineGeneratorEngine.maxExercisesFor(30, null))
        assertEquals(5, RoutineGeneratorEngine.maxExercisesFor(45, 40))
        assertEquals(7, RoutineGeneratorEngine.maxExercisesFor(60, 54))
        assertEquals(6, RoutineGeneratorEngine.maxExercisesFor(60, 55))
        assertEquals(7, RoutineGeneratorEngine.maxExercisesFor(75, 65))
        assertEquals(3, RoutineGeneratorEngine.maxExercisesFor(20, 70))
    }

    @Test
    fun `generates deterministic splits across 2 to 6 days with goal targets`() {
        for (days in 2..6) {
            val strength = RoutineGeneratorEngine.generate(
                GeneratorAnswers(
                    daysPerWeek = days,
                    goal = BuilderGoal.STRENGTH,
                    sessionMinutes = 60,
                ),
            )
            assertEquals(days, strength.daysPerWeek)
            assertTrue(strength.routines.isNotEmpty())
            strength.routines.forEach { day ->
                assertTrue(day.exercises.isNotEmpty())
                assertTrue(day.exercises.size <= 7)
            }
            val firstEx = strength.routines.first().exercises.first()
            assertEquals(5, firstEx.targetSets)
            assertEquals(5, firstEx.targetReps)
            assertEquals(180, firstEx.restSeconds)
        }

        val fatLoss = RoutineGeneratorEngine.generate(
            GeneratorAnswers(
                daysPerWeek = 3,
                goal = BuilderGoal.FAT_LOSS,
                sessionMinutes = 30,
            ),
        )
        assertTrue(fatLoss.routines.all { it.exercises.size <= 4 })
        val firstFatLoss = fatLoss.routines.first().exercises.first()
        assertEquals(3, firstFatLoss.targetSets)
        assertEquals(12, firstFatLoss.targetReps)
        assertEquals(60, firstFatLoss.restSeconds)
    }

    @Test
    fun `respects avoidZones equipment constraints and age impact cap`() {
        val generated = RoutineGeneratorEngine.generate(
            GeneratorAnswers(
                location = TrainingLocation.HOME,
                equipment = setOf(Equipment.DUMBBELL, Equipment.BODYWEIGHT),
                styles = setOf(ExerciseStyle.FREE_WEIGHTS, ExerciseStyle.FUNCTIONAL),
                level = TemplateLevel.BEGINNER,
                daysPerWeek = 3,
                goal = BuilderGoal.MAINTENANCE,
                sessionMinutes = 45,
                avoidZones = setOf(BodyZone.KNEE, BodyZone.SHOULDER),
                age = 62,
            ),
        )

        val names = generated.routines.flatMap { it.exercises }.map { it.name }
        assertTrue(names.isNotEmpty())
        assertFalse("Overhead Press" in names)
        assertFalse("Back Squat" in names)
        assertFalse("Jump Rope" in names)
        // Strictly dumbbell or bodyweight equipment at home
        val allExercises = generated.routines.flatMap { it.exercises }
        assertTrue(
            allExercises.all { spec ->
                spec.equipment.all { eq -> eq == Equipment.BODYWEIGHT || eq == Equipment.DUMBBELL }
            },
        )
    }

    @Test
    fun `preview and applyProgram reuse normalized exercises and persist routines`() = runTest {
        val exRepo = FakeExerciseRepository()
        val rtRepo = FakeRoutineRepository(exRepo)
        exRepo.upsert(
            Exercise(
                id = "existing-bench",
                name = "  BARBELL BENCH PRESS ",
                kind = ExerciseKind.WEIGHT_REPS,
            ),
        )

        val program = RoutineTemplates.ALL_PROGRAMS.first { it.id == "full-body-3" }
        val preview = RoutineTemplates.previewProgram(program, exRepo.getAll())
        assertEquals(program.routines.size, preview.routineCount)
        assertTrue(preview.reusedExercises.contains("Barbell Bench Press"))
        assertFalse(preview.newExercises.contains("Barbell Bench Press"))

        val createdRoutineIds = RoutineTemplates.applyProgram(
            program = program,
            exerciseRepo = exRepo,
            routineRepo = rtRepo,
            folderGroup = program.name,
            now = 5000L,
        )
        assertEquals(program.routines.size, createdRoutineIds.size)

        val savedRoutines = rtRepo.getAllWithExercises()
        assertEquals(program.routines.size, savedRoutines.size)
        val reusedRefs = savedRoutines
            .flatMap { it.items }
            .filter { it.exercise.id == "existing-bench" }
        assertTrue(reusedRefs.isNotEmpty())
        assertTrue(savedRoutines.all { it.routine.folderGroup == program.name })
    }

    @Test
    fun `prioritizes focusMuscles before cap supports kettlebells knee-safe options highImpact and Goblet Squat TOTAL`() = runTest {
        // 1. Focus muscles included even at short 30-min cap (maxPerDay = 4)
        val shortFocus = RoutineGeneratorEngine.generate(
            GeneratorAnswers(
                daysPerWeek = 3,
                sessionMinutes = 30,
                focusMuscles = listOf(MuscleGroup.BICEPS),
            ),
        )
        val fullBodyA = shortFocus.routines.first()
        assertEquals(4, fullBodyA.exercises.size)
        assertTrue(fullBodyA.exercises.any { MuscleGroup.BICEPS in it.muscleGroups })

        // 2. Kettlebell-only home plan uses kettlebell exercises & Goblet Squat stays TOTAL (perSide = false)
        val kbPlan = RoutineGeneratorEngine.generate(
            GeneratorAnswers(
                location = TrainingLocation.HOME,
                equipment = setOf(Equipment.KETTLEBELL),
                styles = setOf(ExerciseStyle.FREE_WEIGHTS, ExerciseStyle.FUNCTIONAL),
                daysPerWeek = 3,
                goal = BuilderGoal.HYPERTROPHY,
                sessionMinutes = 45,
            ),
        )
        val kbExercises = kbPlan.routines.flatMap { it.exercises }
        assertTrue(kbExercises.any { Equipment.KETTLEBELL in it.equipment })
        val goblet = kbExercises.firstOrNull { it.name.contains("Goblet Squat") }
        if (goblet != null) assertFalse(goblet.perSide)

        // 3. Knee avoidZone still includes knee-safe lower quad work rather than dropping lower completely
        val kneeAvoid = RoutineGeneratorEngine.generate(
            GeneratorAnswers(
                location = TrainingLocation.HOME,
                equipment = setOf(Equipment.BAND, Equipment.BODYWEIGHT),
                styles = setOf(ExerciseStyle.FUNCTIONAL),
                daysPerWeek = 3,
                avoidZones = setOf(BodyZone.KNEE),
                sessionMinutes = 45,
            ),
        )
        assertTrue(kneeAvoid.routines.first().exercises.any { MuscleGroup.QUADS in it.muscleGroups })

        // 4. High impact allowed for < 60 fat-loss functional vs excluded at age >= 60
        val youngImpact = RoutineGeneratorEngine.generate(
            GeneratorAnswers(
                location = TrainingLocation.HOME,
                equipment = setOf(Equipment.BODYWEIGHT),
                styles = setOf(ExerciseStyle.FUNCTIONAL),
                level = TemplateLevel.INTERMEDIATE,
                daysPerWeek = 3,
                goal = BuilderGoal.FAT_LOSS,
                sessionMinutes = 60,
                age = 28,
            ),
        ).routines.flatMap { it.exercises }.map { it.name }
        val seniorNoImpact = RoutineGeneratorEngine.generate(
            GeneratorAnswers(
                location = TrainingLocation.HOME,
                equipment = setOf(Equipment.BODYWEIGHT),
                styles = setOf(ExerciseStyle.FUNCTIONAL),
                level = TemplateLevel.INTERMEDIATE,
                daysPerWeek = 3,
                goal = BuilderGoal.FAT_LOSS,
                sessionMinutes = 60,
                age = 62,
            ),
        ).routines.flatMap { it.exercises }.map { it.name }
        assertTrue("Jump Squat" in youngImpact || "Plyometric Push-Ups" in youngImpact)
        assertFalse("Jump Squat" in seniorNoImpact)
        assertFalse("Plyometric Push-Ups" in seniorNoImpact)

        // 5. Applying Goblet Squat sets WeightCountMode.TOTAL & deduplicates duplicate routine names
        val exRepo = FakeExerciseRepository()
        val rtRepo = FakeRoutineRepository(exRepo)
        val firstApply = RoutineTemplates.applyProgram(kbPlan, exRepo, rtRepo, now = 1000L)
        val secondApply = RoutineTemplates.applyProgram(kbPlan, exRepo, rtRepo, now = 2000L)
        assertEquals(kbPlan.routines.size, firstApply.size)
        assertEquals(kbPlan.routines.size, secondApply.size)
        val savedNames = rtRepo.getAllWithExercises().map { it.routine.name }
        assertEquals(savedNames.size, savedNames.distinct().size)
        val savedGoblet = exRepo.getAll().firstOrNull { it.name.contains("Goblet Squat") }
        if (savedGoblet != null) assertEquals(WeightCountMode.TOTAL, savedGoblet.weightCountMode)
    }
}
