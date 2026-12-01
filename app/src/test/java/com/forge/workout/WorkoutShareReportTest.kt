package com.forge.workout

import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.ui.progress.buildProgressShareMetrics
import com.forge.workout.ui.progress.computeBodyweightDeltaText
import com.forge.workout.ui.workout.buildShareMetrics
import com.forge.workout.ui.workout.computeAverageRpe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutShareReportTest {

    @Test
    fun `buildShareMetrics packs reps and records without empty slot when volume is zero`() {
        val metrics = buildShareMetrics(
            durationLabel = "DURATION",
            durationValue = "00:26",
            setsLabel = "SETS",
            setsValue = "23/23",
            volumeLabel = "VOLUME",
            volumeValue = null,
            volumeDeltaText = null,
            volumeDeltaPositive = true,
            repsLabel = "REPS",
            totalCompletedReps = 180,
            prsLabel = "RECORDS",
            prCount = 7,
            avgRpeLabel = "AVG RPE",
            avgRpeText = "8.5",
        )

        assertEquals(listOf("DURATION", "SETS", "REPS", "RECORDS"), metrics.map { it.label })
        assertEquals("180", metrics[2].value)
        assertEquals("7 PR", metrics[3].value)
        assertTrue(metrics[3].accentValue)
    }

    @Test
    fun `buildShareMetrics falls back to avg RPE when no PRs and no reps`() {
        val metrics = buildShareMetrics(
            durationLabel = "DURATION",
            durationValue = "45:00",
            setsLabel = "SETS",
            setsValue = "4/4",
            volumeLabel = "VOLUME",
            volumeValue = "3200 kg",
            volumeDeltaText = "+200 kg (+6%) vs last",
            volumeDeltaPositive = true,
            repsLabel = "REPS",
            totalCompletedReps = 0,
            prsLabel = "RECORDS",
            prCount = 0,
            avgRpeLabel = "AVG RPE",
            avgRpeText = "8.0",
        )

        assertEquals(listOf("DURATION", "SETS", "VOLUME", "AVG RPE"), metrics.map { it.label })
        assertEquals("8.0", metrics[3].value)
    }

    @Test
    fun `computeAverageRpe averages only completed working sets with non-null RPE`() {
        val ses = WorkoutSessionWithDetails(
            session = WorkoutSession("s1", null, "Push", SessionStatus.COMPLETED, 1_000L, 2_000L),
            entries = listOf(
                SessionEntryWithSets(
                    SessionEntry("e1", "s1", "ex1", 0, "Bench", ExerciseKind.WEIGHT_REPS),
                    listOf(
                        LoggedSet("st1", "e1", 0, setType = SetType.WARMUP, rpe = 5.0, completedAt = 1_100L),
                        LoggedSet("st2", "e1", 1, setType = SetType.WORKING, rpe = 8.0, completedAt = 1_200L),
                        LoggedSet("st3", "e1", 2, setType = SetType.WORKING, rpe = 9.0, completedAt = 1_300L),
                        LoggedSet("st4", "e1", 3, setType = SetType.WORKING, rpe = 10.0, completedAt = null),
                    ),
                ),
            ),
        )
        assertEquals(8.5, computeAverageRpe(ses)!!, 0.001)

        val noRpe = ses.copy(
            entries = listOf(
                ses.entries.first().copy(sets = listOf(LoggedSet("st5", "e1", 0, completedAt = 1_200L))),
            ),
        )
        assertNull(computeAverageRpe(noRpe))
    }

    @Test
    fun `buildProgressShareMetrics packs non-empty tiles without gaps`() {
        val full = buildProgressShareMetrics(
            workoutsLabel = "WORKOUTS",
            totalWorkouts = 18,
            monthlySessionCount = 6,
            thisMonthSupporting = "6 this month",
            streakLabel = "STREAK",
            streakValue = "5d",
            bestStreakSupporting = "Best: 12d",
            monthVolumeLabel = "MONTH VOLUME",
            monthlyVolumeText = "18,400 kg",
            activeDaysSupporting = "5 active days",
            activeDaysLabel = "ACTIVE DAYS",
            monthlyActiveDays = 5,
            exercisesLabel = "EXERCISES",
            trainedExerciseCount = 10,
            bodyweightLabel = "BODYWEIGHT",
            latestBodyweightText = "78.4 kg",
            bodyweightDeltaText = "-1.2 kg",
            recentPrsLabel = "RECENT PRS",
            recentPrCount = 4,
            prCountValueText = "4 PR",
        )
        assertEquals(listOf("WORKOUTS", "STREAK", "MONTH VOLUME", "BODYWEIGHT"), full.map { it.label })
        assertEquals("-1.2 kg", full[3].supporting)
        assertEquals(false, full[3].supportingPositive)

        val noBwWithPrs = buildProgressShareMetrics(
            workoutsLabel = "WORKOUTS",
            totalWorkouts = 4,
            monthlySessionCount = 4,
            thisMonthSupporting = "4 this month",
            streakLabel = "STREAK",
            streakValue = "2d",
            bestStreakSupporting = "Best: 2d",
            monthVolumeLabel = "MONTH VOLUME",
            monthlyVolumeText = null,
            activeDaysSupporting = null,
            activeDaysLabel = "ACTIVE DAYS",
            monthlyActiveDays = 0,
            exercisesLabel = "EXERCISES",
            trainedExerciseCount = 7,
            bodyweightLabel = "BODYWEIGHT",
            latestBodyweightText = null,
            bodyweightDeltaText = null,
            recentPrsLabel = "RECENT PRS",
            recentPrCount = 3,
            prCountValueText = "3 PR",
        )
        assertEquals(listOf("WORKOUTS", "STREAK", "EXERCISES", "RECENT PRS"), noBwWithPrs.map { it.label })
        assertTrue(noBwWithPrs[3].accentValue)
    }

    @Test
    fun `computeBodyweightDeltaText calculates latest vs earliest in both units`() {
        assertNull(computeBodyweightDeltaText(emptyList(), WeightUnit.KG))
        val single = listOf(BodyweightEntry("bw1", 2_000L, 80.0))
        assertNull(computeBodyweightDeltaText(single, WeightUnit.KG))

        val negligible = listOf(
            BodyweightEntry("bw2", 2_000L, 80.02),
            BodyweightEntry("bw1", 1_000L, 80.0),
        )
        assertNull(computeBodyweightDeltaText(negligible, WeightUnit.KG))

        val gained = listOf(
            BodyweightEntry("bw3", 3_000L, 81.5),
            BodyweightEntry("bw2", 2_000L, 80.8),
            BodyweightEntry("bw1", 1_000L, 80.0),
        )
        assertEquals("+1.5 kg", computeBodyweightDeltaText(gained, WeightUnit.KG))

        val lost = listOf(
            BodyweightEntry("bw2", 2_000L, 78.0),
            BodyweightEntry("bw1", 1_000L, 80.0),
        )
        assertEquals("-2 kg", computeBodyweightDeltaText(lost, WeightUnit.KG))
        assertEquals("-4.4 lb", computeBodyweightDeltaText(lost, WeightUnit.LB))
    }

    @Test
    fun `formatLoggedSetSummary formats split L R sets cleanly for equal asymmetric and bodyweight loads`() {
        val equalWeight = LoggedSet(
            id = "s1",
            sessionEntryId = "e1",
            position = 0,
            weightKg = 12.5,
            reps = 11,
            rightWeightKg = 12.5,
            rightReps = 12,
        )
        assertEquals(
            "12.5 kg × L11 / R12",
            com.forge.workout.ui.workout.formatLoggedSetSummary(equalWeight, WeightUnit.KG),
        )
        assertEquals(
            "12.5 kg × I11 / D12",
            com.forge.workout.ui.workout.formatLoggedSetSummary(equalWeight, WeightUnit.KG, leftCode = "I", rightCode = "D"),
        )

        val asymmetric = LoggedSet(
            id = "s2",
            sessionEntryId = "e1",
            position = 1,
            weightKg = 12.5,
            reps = 11,
            rightWeightKg = 10.0,
            rightReps = 12,
        )
        assertEquals(
            "L 12.5 kg × 11 · R 10 kg × 12",
            com.forge.workout.ui.workout.formatLoggedSetSummary(asymmetric, WeightUnit.KG),
        )

        val bodyweight = LoggedSet(
            id = "s3",
            sessionEntryId = "e1",
            position = 2,
            weightKg = null,
            reps = 11,
            rightWeightKg = null,
            rightReps = 12,
        )
        assertEquals(
            "L11 / R12 reps",
            com.forge.workout.ui.workout.formatLoggedSetSummary(bodyweight, WeightUnit.KG),
        )
    }
}
