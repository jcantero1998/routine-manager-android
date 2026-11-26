package com.forge.workout

import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class RoutinePrescriptionTest {

    @Test
    fun `Scenario A - same exercise has independent prescriptions across routines`() = runTest {
        val exerciseRepo = FakeExerciseRepository()
        val routineRepo = FakeRoutineRepository(exerciseRepo)

        val bench = Exercise(
            id = "ex-bench",
            name = "Barbell Bench Press",
            kind = ExerciseKind.WEIGHT_REPS,
            muscleGroups = listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS),
            equipment = listOf(Equipment.BARBELL),
            defaultSets = 3,
            defaultWeightKg = 80.0,
            defaultReps = 8,
            defaultRepsMax = 10,
            defaultRestSeconds = 120,
        )
        exerciseRepo.upsert(bench)

        val strengthRoutine = Routine(id = "rt-strength", name = "Heavy Upper", scheduledDays = listOf(1))
        val hypertrophyRoutine = Routine(id = "rt-hypertrophy", name = "Volume Push", scheduledDays = listOf(4))

        routineRepo.saveRoutineWithExercises(
            routine = strengthRoutine,
            prescriptions = listOf(
                RoutineExercise(
                    id = "rx-1",
                    routineId = strengthRoutine.id,
                    exerciseId = bench.id,
                    position = 0,
                    targetSets = 3,
                    targetWeightKg = 100.0,
                    targetReps = 6,
                    targetRepsMax = 8,
                    targetRir = 1,
                    restSeconds = 180,
                )
            ),
        )

        routineRepo.saveRoutineWithExercises(
            routine = hypertrophyRoutine,
            prescriptions = listOf(
                RoutineExercise(
                    id = "rx-2",
                    routineId = hypertrophyRoutine.id,
                    exerciseId = bench.id,
                    position = 0,
                    targetSets = 4,
                    targetWeightKg = 75.0,
                    targetReps = 10,
                    targetRepsMax = 12,
                    targetRir = 2,
                    restSeconds = 90,
                )
            ),
        )

        // Modify Heavy Upper prescription
        val loadedStrength = routineRepo.getWithExercises(strengthRoutine.id)!!
        val updatedRx1 = loadedStrength.items.first().prescription.copy(
            targetSets = 5,
            targetWeightKg = 110.0,
            targetReps = 5,
            targetRepsMax = null,
        )
        routineRepo.saveRoutineWithExercises(strengthRoutine, listOf(updatedRx1))

        // Verify Heavy Upper changed
        val strengthAfter = routineRepo.getWithExercises(strengthRoutine.id)!!
        assertEquals(5, strengthAfter.items[0].prescription.targetSets)
        assertEquals(110.0, strengthAfter.items[0].prescription.targetWeightKg!!, 0.001)
        assertEquals(5, strengthAfter.items[0].prescription.targetReps)

        // Verify Volume Push AND Catalog Bench Press remain untouched
        val hypertrophyAfter = routineRepo.getWithExercises(hypertrophyRoutine.id)!!
        val rx2 = hypertrophyAfter.items[0].prescription
        assertEquals(4, rx2.targetSets)
        assertEquals(75.0, rx2.targetWeightKg!!, 0.001)
        assertEquals(10, rx2.targetReps)
        assertEquals(12, rx2.targetRepsMax)
        assertEquals(90, rx2.restSeconds)

        val catalogAfter = exerciseRepo.getById(bench.id)!!
        assertEquals(3, catalogAfter.defaultSets)
        assertEquals(80.0, catalogAfter.defaultWeightKg!!, 0.001)
    }

    @Test
    fun `duplicating routine creates independent prescriptions`() = runTest {
        val exerciseRepo = FakeExerciseRepository()
        val routineRepo = FakeRoutineRepository(exerciseRepo)

        val squat = Exercise(id = "ex-squat", name = "Squat", kind = ExerciseKind.WEIGHT_REPS)
        exerciseRepo.upsert(squat)

        val orig = Routine(id = "rt-orig", name = "Leg Day")
        routineRepo.saveRoutineWithExercises(
            orig,
            listOf(
                RoutineExercise(
                    id = "rx-orig",
                    routineId = orig.id,
                    exerciseId = squat.id,
                    position = 0,
                    targetSets = 3,
                    targetWeightKg = 100.0,
                )
            ),
        )

        val copy = routineRepo.duplicateRoutine(orig.id, "Leg Day Heavy")
        assertNotNull(copy)
        assertNotEquals(orig.id, copy!!.routine.id)
        assertNotEquals("rx-orig", copy.items[0].prescription.id)

        // Mutate copy
        routineRepo.saveRoutineWithExercises(
            copy.routine,
            listOf(copy.items[0].prescription.copy(targetWeightKg = 130.0)),
        )

        val origReloaded = routineRepo.getWithExercises(orig.id)!!
        assertEquals(100.0, origReloaded.items[0].prescription.targetWeightKg!!, 0.001)
    }
}
