package com.forge.workout

import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.RoutineExerciseDetail
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.share.MappingResolution
import com.forge.workout.domain.share.RoutineShareCodec
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineShareCodecTest {

    @Test
    fun `encodeShareUrl and parseSharePlan roundtrip routine metadata and reuse normalized exercises`() = runTest {
        val squat = Exercise(
            id = "ex-sq",
            name = "Split Squat",
            kind = ExerciseKind.WEIGHT_REPS,
            muscleGroups = listOf(MuscleGroup.QUADS, MuscleGroup.GLUTES),
            equipment = listOf(Equipment.DUMBBELL),
            unilateral = true,
            weightCountMode = WeightCountMode.PER_SIDE,
            weightIncludesBar = false,
            customBarWeightKg = 10.0,
        )
        val calf = Exercise(
            id = "ex-cf",
            name = "Standing Calf Raise",
            kind = ExerciseKind.WEIGHT_REPS,
            muscleGroups = listOf(MuscleGroup.CALVES),
            equipment = listOf(Equipment.MACHINE),
        )
        val detail = RoutineWithExercises(
            routine = Routine(
                id = "rt-legs",
                name = "Legs",
                folderGroup = "PPL",
                scheduledDays = listOf(1, 7), // Mon, Sun
                automatic = true,
            ),
            items = listOf(
                RoutineExerciseDetail(
                    prescription = RoutineExercise(
                        id = "rx-1",
                        routineId = "rt-legs",
                        exerciseId = squat.id,
                        position = 0,
                        targetSets = 4,
                        targetWeightKg = 24.0,
                        targetReps = 10,
                        restSeconds = 90,
                        notes = "Slow eccentric",
                    ),
                    exercise = squat,
                ),
                RoutineExerciseDetail(
                    prescription = RoutineExercise(
                        id = "rx-2",
                        routineId = "rt-legs",
                        exerciseId = calf.id,
                        position = 1,
                        targetSets = 3,
                        targetReps = 15,
                        restSeconds = 60,
                    ),
                    exercise = calf,
                ),
            ),
        )

        val shareUrl = RoutineShareCodec.encodeShareUrl(detail)
        assertTrue(shareUrl.startsWith("https://setcounter.app/#share="))

        // Existing user already has "split squat" (different case/spacing) and a "Legs" routine
        val localExistingSquat = squat.copy(id = "local-sq-id", name = "  SPLÍT SQUAT ")
        val plan = RoutineShareCodec.parseSharePlan(
            rawInput = shareUrl,
            existingExercises = listOf(localExistingSquat),
            existingRoutineNames = listOf("Legs"),
            nowEpochMs = 9999L,
        )
        assertNotNull(plan)
        plan!!
        assertEquals("Legs (2)", plan.suggestedRoutineName)
        assertEquals(listOf(1, 7), plan.routine.scheduledDays)
        assertTrue(plan.routine.automatic)
        assertEquals("PPL", plan.routine.folderGroup)

        // Reuse split squat, create standing calf raise
        assertEquals(1, plan.exercisesToCreate.size)
        assertEquals("Standing Calf Raise", plan.exercisesToCreate.single().name)
        assertEquals(MappingResolution.REUSE, plan.mapping[0].kind)
        assertEquals("local-sq-id", plan.mapping[0].localId)
        assertEquals(MappingResolution.CREATE, plan.mapping[1].kind)

        // Verify bare token decoding also works and imports cleanly
        val bareToken = shareUrl.substringAfter("#share=")
        val barePlan = RoutineShareCodec.parseSharePlan(
            rawInput = bareToken,
            existingExercises = listOf(localExistingSquat),
            existingRoutineNames = emptyList(),
        )
        assertNotNull(barePlan)

        val exRepo = FakeExerciseRepository()
        exRepo.upsert(localExistingSquat)
        val rtRepo = FakeRoutineRepository(exRepo)
        val newId = RoutineShareCodec.applyImportPlan(plan, exRepo, rtRepo)
        val loaded = rtRepo.getWithExercises(newId)
        assertNotNull(loaded)
        assertEquals(2, loaded!!.items.size)
        assertEquals("local-sq-id", loaded.items[0].exercise.id)
        assertEquals("Slow eccentric", loaded.items[0].prescription.notes)
    }

    @Test
    fun `parseSharePlan rejects invalid strings and corrupt payloads`() {
        assertNull(RoutineShareCodec.parseSharePlan("not a share url", emptyList(), emptyList()))
        assertNull(RoutineShareCodec.parseSharePlan("https://setcounter.app/#share=!!!", emptyList(), emptyList()))
        assertNull(RoutineShareCodec.parseSharePlan("https://setcounter.app/#share=eyJ2IjoxfQ", emptyList(), emptyList()))
    }

    @Test
    fun `duplicate exercises preserve independent prescriptions by position and populate SharedExerciseWire`() = runTest {
        val bench = Exercise(
            id = "ex-bench",
            name = "Bench Press",
            kind = ExerciseKind.WEIGHT_REPS,
            defaultSets = 3,
            defaultWeightKg = 60.0,
            defaultReps = 10,
        )
        val detail = RoutineWithExercises(
            routine = Routine(id = "rt-dup", name = "Heavy + Backoff"),
            items = listOf(
                RoutineExerciseDetail(
                    prescription = RoutineExercise(
                        id = "rx-0",
                        routineId = "rt-dup",
                        exerciseId = bench.id,
                        position = 0,
                        targetSets = 5,
                        targetWeightKg = 100.0,
                        targetReps = 5,
                        restSeconds = 180,
                        supersetGroup = "ss-a",
                        notes = "Top set",
                    ),
                    exercise = bench,
                ),
                RoutineExerciseDetail(
                    prescription = RoutineExercise(
                        id = "rx-1",
                        routineId = "rt-dup",
                        exerciseId = bench.id,
                        position = 1,
                        targetSets = 3,
                        targetWeightKg = 70.0,
                        targetReps = 12,
                        restSeconds = 90,
                        supersetGroup = "ss-a",
                        notes = "Volume backoff",
                    ),
                    exercise = bench,
                ),
            ),
        )

        val shareUrl = RoutineShareCodec.encodeShareUrl(detail)
        val plan = RoutineShareCodec.parseSharePlan(shareUrl, emptyList(), emptyList())!!
        assertEquals(2, plan.prescriptions.size)
        assertEquals(5, plan.prescriptions[0].targetSets)
        assertEquals(100.0, plan.prescriptions[0].targetWeightKg!!, 0.001)
        assertEquals("Top set", plan.prescriptions[0].notes)
        assertEquals("ss-a", plan.prescriptions[0].supersetGroup)
        assertEquals(3, plan.prescriptions[1].targetSets)
        assertEquals(70.0, plan.prescriptions[1].targetWeightKg!!, 0.001)
        assertEquals("Volume backoff", plan.prescriptions[1].notes)
        assertEquals("ss-a", plan.prescriptions[1].supersetGroup)
    }

    @Test
    fun `granular hypertrophy muscles map to parent in wire muscleGroups and roundtrip cleanly`() = runTest {
        val inclineDb = Exercise(
            id = "ex-incline",
            name = "Incline DB Press",
            kind = ExerciseKind.WEIGHT_REPS,
            muscleGroups = listOf(MuscleGroup.UPPER_CHEST, MuscleGroup.FRONT_DELTS, MuscleGroup.TRICEPS),
        )
        val detail = RoutineWithExercises(
            routine = Routine(id = "rt-push", name = "Push Hypertrophy"),
            items = listOf(
                RoutineExerciseDetail(
                    prescription = RoutineExercise(
                        id = "rx-inc",
                        routineId = "rt-push",
                        exerciseId = inclineDb.id,
                        position = 0,
                        targetSets = 3,
                    ),
                    exercise = inclineDb,
                ),
            ),
        )

        val shareUrl = RoutineShareCodec.encodeShareUrl(detail)
        val plan = RoutineShareCodec.parseSharePlan(shareUrl, emptyList(), emptyList())!!
        val created = plan.exercisesToCreate.single()
        assertEquals(
            listOf(MuscleGroup.UPPER_CHEST, MuscleGroup.FRONT_DELTS, MuscleGroup.TRICEPS),
            created.muscleGroups,
        )
    }
}
