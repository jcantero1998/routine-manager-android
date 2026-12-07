package com.forge.workout

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forge.workout.data.backup.ForgeBackupManager
import com.forge.workout.data.backup.ForgeBackupPayload
import com.forge.workout.data.backup.ImportMode
import com.forge.workout.data.backup.RestoreResult
import com.forge.workout.data.backup.SetCounterBackupImporter
import com.forge.workout.data.local.ForgeDatabase
import com.forge.workout.data.local.toDomain
import com.forge.workout.data.local.toEntity
import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.ThemeMode
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.stats.BestMetric
import com.forge.workout.domain.stats.StatsEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ForgeDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun migrate1To2_preservesLegacyDataAndCreatesMesocyclesTable() {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL(
                """
                INSERT INTO exercises (
                    id, name, kind, muscleGroups, equipment, unilateral, alternativeIds, notes, imagePaths,
                    defaultSets, defaultWeightKg, defaultReps, defaultRepsMax, defaultTimeSeconds, defaultDistanceMeters,
                    defaultRir, defaultRirMax, defaultRestSeconds, defaultSetTargets, weightCountMode, weightIncludesBar,
                    customBarWeightKg, isArchived, createdAt, updatedAt
                ) VALUES (
                    'ex-1', 'Bench Press', 'WEIGHT_REPS', '["CHEST"]', '["BARBELL"]', 0, '[]', '', '[]',
                    3, 80.0, 8, NULL, NULL, NULL,
                    2, NULL, 120, '[]', 'TOTAL', 1,
                    NULL, 0, 1000, 1000
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO routines (
                    id, name, description, folderGroup, scheduledDays, isArchived, sortOrder, createdAt, updatedAt
                ) VALUES (
                    'rt-1', 'Push Day', 'Chest + Tri', 'PPL', '[1,4]', 0, 0, 1000, 1000
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO workout_sessions (
                    id, routineId, routineNameSnapshot, status, startedAt, endedAt, pausedAt, totalPausedMs,
                    warmupDurationMs, warmupNotes, cooldownDurationMs, cooldownNotes, notes, createdAt, updatedAt
                ) VALUES (
                    'ses-1', 'rt-1', 'Push Day', 'COMPLETED', 2000, 3602000, NULL, 0,
                    NULL, '', NULL, '', 'Great lift', 2000, 3602000
                )
                """.trimIndent(),
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            TEST_DB,
            2,
            true,
            ForgeDatabase.MIGRATION_1_2,
        )

        migratedDb.query("SELECT id, name, automatic FROM routines WHERE id = 'rt-1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Push Day", c.getString(1))
            assertEquals(0, c.getInt(2))
        }

        migratedDb.query("SELECT id, mesocycleId, mesoWeekIndex, mesoDay FROM workout_sessions WHERE id = 'ses-1'").use { c ->
            assertTrue(c.moveToFirst())
            assertNull(c.getString(1))
            assertTrue(c.isNull(2))
            assertTrue(c.isNull(3))
        }

        migratedDb.execSQL(
            """
            INSERT INTO mesocycles (
                id, name, notes, startDate, weekCount, baseWeek, weekOverrides, progression,
                isArchived, sortOrder, createdAt, updatedAt
            ) VALUES (
                'meso-1', 'Autumn Block', '', 5000, 4, '["rt-1",null,null,null,null,null,null]',
                '[]', '{"mode":"NONE","perWeek":0.0,"deloadWeeks":[],"deloadFactorPct":60}',
                0, 0, 5000, 5000
            )
            """.trimIndent(),
        )

        migratedDb.query("SELECT name, weekCount FROM mesocycles WHERE id = 'meso-1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Autumn Block", c.getString(0))
            assertEquals(4, c.getInt(1))
        }
        migratedDb.close()
    }

    @Test
    fun migrate2To3_preservesExistingDataAndCreatesSyncTables() {
        helper.createDatabase(TEST_DB, 2).apply {
            execSQL(
                """
                INSERT INTO exercises (
                    id, name, kind, muscleGroups, equipment, unilateral, alternativeIds, notes, imagePaths,
                    defaultSets, defaultWeightKg, defaultReps, defaultRepsMax, defaultTimeSeconds, defaultDistanceMeters,
                    defaultRir, defaultRirMax, defaultRestSeconds, defaultSetTargets, weightCountMode, weightIncludesBar,
                    customBarWeightKg, isArchived, createdAt, updatedAt
                ) VALUES (
                    'ex-v2', 'Overhead Press', 'WEIGHT_REPS', '["SHOULDERS"]', '["BARBELL"]', 0, '[]', '', '[]',
                    4, 60.0, 6, NULL, NULL, NULL,
                    2, NULL, 120, '[]', 'TOTAL', 1,
                    NULL, 0, 1000, 2000
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO routines (
                    id, name, description, folderGroup, scheduledDays, automatic, isArchived, sortOrder, createdAt, updatedAt
                ) VALUES (
                    'rt-v2', 'Shoulders', '', '', '[2]', 0, 0, 0, 1000, 2000
                )
                """.trimIndent(),
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            TEST_DB,
            3,
            true,
            ForgeDatabase.MIGRATION_2_3,
        )

        migratedDb.query("SELECT id, name FROM exercises WHERE id = 'ex-v2'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Overhead Press", c.getString(1))
        }

        migratedDb.execSQL(
            """
            INSERT INTO sync_outbox (
                outboxKey, tableName, entityId, op, payloadJson, updatedAt, deletedAt, enqueuedAt, attempts, lastError, fatal
            ) VALUES ('exercises:ex-v2', 'exercises', 'ex-v2', 'upsert', '{"id":"ex-v2"}', 2000, NULL, 2001, 0, NULL, 0)
            """.trimIndent(),
        )
        migratedDb.execSQL(
            """
            INSERT INTO sync_cursors (tableName, lastUpdatedAt) VALUES ('exercises', 2000)
            """.trimIndent(),
        )
        migratedDb.execSQL(
            """
            INSERT INTO sync_tombstones (tombstoneKey, tableName, entityId, deletedAt, updatedAt)
            VALUES ('routines:old-rt', 'routines', 'old-rt', 1500, 1500)
            """.trimIndent(),
        )
        migratedDb.execSQL(
            """
            INSERT INTO user_profiles (id, displayName, isTrainer, profileCreatedAt, profileUpdatedAt)
            VALUES ('user-1', 'Tester', 0, 1000, 2000)
            """.trimIndent(),
        )

        migratedDb.query("SELECT tableName, entityId FROM sync_outbox WHERE outboxKey = 'exercises:ex-v2'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("ex-v2", c.getString(1))
        }
        migratedDb.query("SELECT lastUpdatedAt FROM sync_cursors WHERE tableName = 'exercises'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(2000L, c.getLong(0))
        }
        migratedDb.query("SELECT displayName FROM user_profiles WHERE id = 'user-1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Tester", c.getString(0))
        }
        migratedDb.close()
    }

    @Test
    fun migrate3To4_addsSupersetGroupColumns() {
        helper.createDatabase(TEST_DB, 3).apply {
            execSQL(
                """
                INSERT INTO exercises (
                    id, name, kind, muscleGroups, equipment, unilateral, alternativeIds, notes, imagePaths,
                    defaultSets, defaultWeightKg, defaultReps, defaultRepsMax, defaultTimeSeconds, defaultDistanceMeters,
                    defaultRir, defaultRirMax, defaultRestSeconds, defaultSetTargets, weightCountMode, weightIncludesBar,
                    customBarWeightKg, isArchived, createdAt, updatedAt
                ) VALUES (
                    'ex-ss', 'Pull-Up', 'BODYWEIGHT_REPS', '["BACK"]', '["BODYWEIGHT"]', 0, '[]', '', '[]',
                    3, NULL, 10, NULL, NULL, NULL,
                    NULL, NULL, 90, '[]', 'TOTAL', 1,
                    NULL, 0, 1000, 1000
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO routines (
                    id, name, description, folderGroup, scheduledDays, automatic, isArchived, sortOrder, createdAt, updatedAt
                ) VALUES (
                    'rt-ss', 'Upper', '', '', '[]', 0, 0, 0, 1000, 1000
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO routine_exercises (
                    id, routineId, exerciseId, position, targetSets, setTargets, notes
                ) VALUES (
                    'rx-ss', 'rt-ss', 'ex-ss', 0, 3, '[]', ''
                )
                """.trimIndent(),
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            TEST_DB,
            4,
            true,
            ForgeDatabase.MIGRATION_3_4,
        )

        migratedDb.query("SELECT id, supersetGroup FROM routine_exercises WHERE id = 'rx-ss'").use { c ->
            assertTrue(c.moveToFirst())
            assertNull(c.getString(1))
        }
        migratedDb.close()
    }

    @Test
    fun migrate4To5_addsSplitSideColumns() {
        helper.createDatabase(TEST_DB, 4).apply {
            execSQL(
                """
                INSERT INTO workout_sessions (
                    id, routineId, routineNameSnapshot, status, startedAt, endedAt, pausedAt, totalPausedMs,
                    warmupDurationMs, warmupNotes, cooldownDurationMs, cooldownNotes, notes,
                    mesocycleId, mesoWeekIndex, mesoDay, createdAt, updatedAt
                ) VALUES (
                    'ses-v4', NULL, 'Upper', 'COMPLETED', 1000, 2000, NULL, 0,
                    NULL, '', NULL, '', '',
                    NULL, NULL, NULL, 1000, 2000
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO session_entries (
                    id, sessionId, exerciseId, position, exerciseNameSnapshot, exerciseKindSnapshot,
                    unilateralSnapshot, weightCountModeSnapshot, weightIncludesBarSnapshot,
                    barWeightKgSnapshot, defaultRestSecondsSnapshot, targetSummarySnapshot, supersetGroup, notes
                ) VALUES (
                    'entry-v4', 'ses-v4', 'ex-1', 0, 'Single-Arm Row', 'WEIGHT_REPS',
                    1, 'PER_SIDE', 1,
                    NULL, 60, '', NULL, ''
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO logged_sets (
                    id, sessionEntryId, position, setType, side, weightKg, reps, timeSeconds, distanceMeters,
                    rpe, rir, targetWeightKg, targetReps, targetRepsMax, targetTimeSeconds, targetDistanceMeters,
                    targetRir, targetRirMax, restOverrideSeconds, firstHalfCompletedAt, completedAt, notes
                ) VALUES (
                    'set-v4', 'entry-v4', 0, 'WORKING', 'BOTH', 24.0, 10, NULL, NULL,
                    8.0, NULL, NULL, NULL, NULL, NULL, NULL,
                    NULL, NULL, NULL, NULL, 1500, ''
                )
                """.trimIndent(),
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            TEST_DB,
            5,
            true,
            ForgeDatabase.MIGRATION_4_5,
        )

        migratedDb.query("SELECT weightKg, reps, rightWeightKg, rightReps FROM logged_sets WHERE id = 'set-v4'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(24.0, c.getDouble(0), 0.001)
            assertEquals(10, c.getInt(1))
            assertTrue(c.isNull(2))
            assertTrue(c.isNull(3))
        }

        migratedDb.execSQL(
            """
            INSERT INTO logged_sets (
                id, sessionEntryId, position, setType, side, weightKg, reps, rightWeightKg, rightReps,
                timeSeconds, distanceMeters, rpe, rir, targetWeightKg, targetReps, targetRepsMax,
                targetTimeSeconds, targetDistanceMeters, targetRir, targetRirMax, restOverrideSeconds,
                firstHalfCompletedAt, completedAt, notes
            ) VALUES (
                'set-v5-split', 'entry-v4', 1, 'WORKING', 'BOTH', 24.0, 10, 22.0, 12,
                NULL, NULL, NULL, NULL, NULL, NULL, NULL,
                NULL, NULL, NULL, NULL, NULL,
                NULL, 1600, ''
            )
            """.trimIndent(),
        )
        migratedDb.query("SELECT rightWeightKg, rightReps FROM logged_sets WHERE id = 'set-v5-split'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(22.0, c.getDouble(0), 0.001)
            assertEquals(12, c.getInt(1))
        }
        migratedDb.close()
    }

    @Test
    fun migrate5To6_addsTabataColumns() {
        helper.createDatabase(TEST_DB, 5).apply {
            execSQL(
                """
                INSERT INTO exercises (
                    id, name, kind, muscleGroups, equipment, unilateral, alternativeIds, notes, imagePaths,
                    defaultSets, defaultWeightKg, defaultReps, defaultRepsMax, defaultTimeSeconds, defaultDistanceMeters,
                    defaultRir, defaultRirMax, defaultRestSeconds, defaultSetTargets, weightCountMode, weightIncludesBar,
                    customBarWeightKg, isArchived, createdAt, updatedAt
                ) VALUES (
                    'ex-tab', 'Battle Ropes', 'TIME_ONLY', '["CARDIO"]', '["OTHER"]', 0, '[]', '', '[]',
                    1, NULL, NULL, NULL, 20, NULL,
                    NULL, NULL, 10, '[]', 'TOTAL', 1,
                    NULL, 0, 1000, 1000
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO routines (
                    id, name, description, folderGroup, scheduledDays, automatic, isArchived, sortOrder, createdAt, updatedAt
                ) VALUES (
                    'rt-tab', 'Conditioning', '', '', '[]', 0, 0, 0, 1000, 1000
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO routine_exercises (
                    id, routineId, exerciseId, position, targetSets, targetWeightKg, targetReps, targetRepsMax,
                    targetTimeSeconds, targetDistanceMeters, targetRir, targetRirMax, restSeconds, setTargets,
                    supersetGroup, notes
                ) VALUES (
                    'rx-tab', 'rt-tab', 'ex-tab', 0, 1, NULL, NULL, NULL,
                    20, NULL, NULL, NULL, 10, '[]',
                    NULL, ''
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO workout_sessions (
                    id, routineId, routineNameSnapshot, status, startedAt, endedAt, pausedAt, totalPausedMs,
                    warmupDurationMs, warmupNotes, cooldownDurationMs, cooldownNotes, notes,
                    mesocycleId, mesoWeekIndex, mesoDay, createdAt, updatedAt
                ) VALUES (
                    'ses-tab', 'rt-tab', 'Conditioning', 'COMPLETED', 1000, 2000, NULL, 0,
                    NULL, '', NULL, '', '',
                    NULL, NULL, NULL, 1000, 2000
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO session_entries (
                    id, sessionId, exerciseId, position, exerciseNameSnapshot, exerciseKindSnapshot,
                    unilateralSnapshot, weightCountModeSnapshot, weightIncludesBarSnapshot,
                    barWeightKgSnapshot, defaultRestSecondsSnapshot, targetSummarySnapshot, supersetGroup, notes
                ) VALUES (
                    'entry-tab', 'ses-tab', 'ex-tab', 0, 'Battle Ropes', 'TIME_ONLY',
                    0, 'TOTAL', 1,
                    NULL, 10, '', NULL, ''
                )
                """.trimIndent(),
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            TEST_DB,
            6,
            true,
            ForgeDatabase.MIGRATION_5_6,
        )

        migratedDb.query("SELECT tabataWorkSeconds, tabataRestSeconds, tabataRounds FROM routine_exercises WHERE id = 'rx-tab'").use { c ->
            assertTrue(c.moveToFirst())
            assertTrue(c.isNull(0))
            assertTrue(c.isNull(1))
            assertTrue(c.isNull(2))
        }
        migratedDb.query("SELECT tabataWorkSeconds, tabataRestSeconds, tabataRounds FROM session_entries WHERE id = 'entry-tab'").use { c ->
            assertTrue(c.moveToFirst())
            assertTrue(c.isNull(0))
            assertTrue(c.isNull(1))
            assertTrue(c.isNull(2))
        }

        migratedDb.execSQL(
            """
            INSERT INTO routine_exercises (
                id, routineId, exerciseId, position, targetSets, targetWeightKg, targetReps, targetRepsMax,
                targetTimeSeconds, targetDistanceMeters, targetRir, targetRirMax, restSeconds, setTargets,
                supersetGroup, tabataWorkSeconds, tabataRestSeconds, tabataRounds, notes
            ) VALUES (
                'rx-tab-2', 'rt-tab', 'ex-tab', 1, 1, NULL, NULL, NULL,
                20, NULL, NULL, NULL, 10, '[]',
                NULL, 20, 10, 8, ''
            )
            """.trimIndent(),
        )
        migratedDb.query("SELECT tabataWorkSeconds, tabataRestSeconds, tabataRounds FROM routine_exercises WHERE id = 'rx-tab-2'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(20, c.getInt(0))
            assertEquals(10, c.getInt(1))
            assertEquals(8, c.getInt(2))
        }
        migratedDb.close()
    }

    @Test
    fun migrate6To7_addsModalityColumnsAndBackfillsTabata() {
        helper.createDatabase(TEST_DB, 6).apply {
            execSQL(
                """
                INSERT INTO exercises (
                    id, name, kind, muscleGroups, equipment, unilateral, alternativeIds, notes, imagePaths,
                    defaultSets, defaultWeightKg, defaultReps, defaultRepsMax, defaultTimeSeconds, defaultDistanceMeters,
                    defaultRir, defaultRirMax, defaultRestSeconds, defaultSetTargets, weightCountMode, weightIncludesBar,
                    customBarWeightKg, isArchived, createdAt, updatedAt
                ) VALUES (
                    'ex-v6-tab', 'Sled Sprint', 'TIME_ONLY', '["CARDIO"]', '["OTHER"]', 0, '[]', '', '[]',
                    1, NULL, NULL, NULL, 20, NULL,
                    NULL, NULL, 10, '[]', 'TOTAL', 1,
                    NULL, 0, 1000, 1000
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO routines (
                    id, name, description, folderGroup, scheduledDays, automatic, isArchived, sortOrder, createdAt, updatedAt
                ) VALUES (
                    'rt-v6', 'HIIT', '', '', '[]', 0, 0, 0, 1000, 1000
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO routine_exercises (
                    id, routineId, exerciseId, position, targetSets, targetWeightKg, targetReps, targetRepsMax,
                    targetTimeSeconds, targetDistanceMeters, targetRir, targetRirMax, restSeconds, setTargets,
                    supersetGroup, tabataWorkSeconds, tabataRestSeconds, tabataRounds, notes
                ) VALUES (
                    'rx-v6-tab', 'rt-v6', 'ex-v6-tab', 0, 1, NULL, NULL, NULL,
                    20, NULL, NULL, NULL, 10, '[]',
                    NULL, 30, 15, 6, ''
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO workout_sessions (
                    id, routineId, routineNameSnapshot, status, startedAt, endedAt, pausedAt, totalPausedMs,
                    warmupDurationMs, warmupNotes, cooldownDurationMs, cooldownNotes, notes,
                    mesocycleId, mesoWeekIndex, mesoDay, createdAt, updatedAt
                ) VALUES (
                    'ses-v6', 'rt-v6', 'HIIT', 'COMPLETED', 1000, 2000, NULL, 0,
                    NULL, '', NULL, '', '',
                    NULL, NULL, NULL, 1000, 2000
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO session_entries (
                    id, sessionId, exerciseId, position, exerciseNameSnapshot, exerciseKindSnapshot,
                    unilateralSnapshot, weightCountModeSnapshot, weightIncludesBarSnapshot,
                    barWeightKgSnapshot, defaultRestSecondsSnapshot, targetSummarySnapshot, supersetGroup,
                    tabataWorkSeconds, tabataRestSeconds, tabataRounds, notes
                ) VALUES (
                    'entry-v6-tab', 'ses-v6', 'ex-v6-tab', 0, 'Sled Sprint', 'TIME_ONLY',
                    0, 'TOTAL', 1,
                    NULL, 10, '', NULL,
                    30, 15, 6, ''
                )
                """.trimIndent(),
            )
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(
            TEST_DB,
            7,
            true,
            ForgeDatabase.MIGRATION_6_7,
        )

        migratedDb.query("SELECT modalityConfig FROM exercises WHERE id = 'ex-v6-tab'").use { c ->
            assertTrue(c.moveToFirst())
            assertTrue(c.isNull(0))
        }
        migratedDb.query("SELECT kindOverride, modalityConfig FROM routine_exercises WHERE id = 'rx-v6-tab'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("TABATA", c.getString(0))
            val json = c.getString(1)
            assertTrue(json.contains("\"tabataWorkSeconds\":30"))
            assertTrue(json.contains("\"tabataRestSeconds\":15"))
            assertTrue(json.contains("\"tabataRounds\":6"))
        }
        migratedDb.query("SELECT exerciseKindSnapshot, modalityConfig FROM session_entries WHERE id = 'entry-v6-tab'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("TABATA", c.getString(0))
            val json = c.getString(1)
            assertTrue(json.contains("\"tabataWorkSeconds\":30"))
        }
        migratedDb.close()
    }

    @Test
    fun backupManager_mergeAddMissingPreservesExistingAndResetWipesAll() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, ForgeDatabase::class.java).build()
        val settingsRepo = InMemorySettingsRepo(AppSettings(weightUnit = WeightUnit.LB))
        val backupManager = ForgeBackupManager(db, settingsRepo)
        try {
            db.exerciseDao().upsert(Exercise(id = "ex-keep", name = "Existing Bench", kind = ExerciseKind.WEIGHT_REPS).toEntity())
            db.routineDao().saveRoutineWithExercises(
                Routine(id = "rt-keep", name = "Original Push").toEntity(),
                listOf(RoutineExercise(id = "rx-keep", routineId = "rt-keep", exerciseId = "ex-keep", position = 0).toEntity()),
            )
            db.mesocycleDao().upsert(Mesocycle(id = "meso-keep", name = "Original Block", weekCount = 4).toEntity())

            val payload = ForgeBackupPayload(
                exercises = listOf(
                    Exercise(id = "ex-keep", name = "OVERWRITTEN", kind = ExerciseKind.WEIGHT_REPS),
                    Exercise(id = "ex-new", name = "Romanian Deadlift", kind = ExerciseKind.WEIGHT_REPS),
                ),
                routines = listOf(
                    Routine(id = "rt-keep", name = "OVERWRITTEN ROUTINE"),
                    Routine(id = "rt-new", name = "New Pull"),
                ),
                routineExercises = listOf(
                    RoutineExercise(id = "rx-overwrite", routineId = "rt-keep", exerciseId = "ex-new", position = 9),
                    RoutineExercise(id = "rx-new", routineId = "rt-new", exerciseId = "ex-new", position = 0),
                ),
                bodyweight = listOf(BodyweightEntry(id = "bw-new", takenAt = 10_000L, weightKg = 80.5)),
                measurements = listOf(BodyMeasurementEntry(id = "meas-new", takenAt = 10_000L, chestCm = 102.0)),
                mesocycles = listOf(
                    Mesocycle(id = "meso-keep", name = "OVERWRITTEN BLOCK", weekCount = 6),
                    Mesocycle(id = "meso-new", name = "Merged Block", weekCount = 5),
                ),
            )

            val mergeResult = backupManager.restoreBackup(payload, ImportMode.MERGE_ADD_MISSING)
            assertEquals(1, mergeResult.exercisesAdded)
            assertEquals(1, mergeResult.routinesAdded)
            assertEquals(1, mergeResult.mesocyclesAdded)
            assertEquals(1, mergeResult.bodyweightAdded)
            assertEquals(1, mergeResult.measurementsAdded)

            val exercises = db.exerciseDao().getAll()
            assertEquals(2, exercises.size)
            assertEquals("Existing Bench", exercises.first { it.id == "ex-keep" }.name)
            assertEquals("Romanian Deadlift", exercises.first { it.id == "ex-new" }.name)

            val routines = db.routineDao().getAllRoutines()
            assertEquals(2, routines.size)
            assertEquals("Original Push", routines.first { it.id == "rt-keep" }.name)
            assertEquals(2, db.routineDao().getAllRoutineExercises().size)

            val mesocycles = db.mesocycleDao().getAll()
            assertEquals(2, mesocycles.size)
            assertEquals("Original Block", mesocycles.first { it.id == "meso-keep" }.name)
            assertEquals("Merged Block", mesocycles.first { it.id == "meso-new" }.name)
            assertEquals(1, db.metricsDao().getAllBodyweight().size)
            assertEquals(1, db.metricsDao().getAllMeasurements().size)

            backupManager.resetAllLocalData()

            assertTrue(db.exerciseDao().getAll().isEmpty())
            assertTrue(db.routineDao().getAllRoutines().isEmpty())
            assertTrue(db.routineDao().getAllRoutineExercises().isEmpty())
            assertTrue(db.workoutDao().getAllSessions().isEmpty())
            assertTrue(db.metricsDao().getAllBodyweight().isEmpty())
            assertTrue(db.metricsDao().getAllMeasurements().isEmpty())
            assertTrue(db.mesocycleDao().getAll().isEmpty())
            assertTrue(db.syncOutboxDao().getAll().isEmpty())
            assertTrue(db.syncTombstoneDao().getAll().isEmpty())
            assertTrue(db.syncCursorDao().getAll().isEmpty())
            assertEquals(AppSettings(), settingsRepo.getSettings())
        } finally {
            db.close()
        }
    }

    @Test
    fun pwaFixture_importExportRoundTrip_preservesTombstoneSnapshotsAndRestoresToRoom() = runBlocking {
        val testCtx = InstrumentationRegistry.getInstrumentation().context
        val appCtx = ApplicationProvider.getApplicationContext<Context>()
        val rawFixture = testCtx.assets.open("setcounter_pwa_serializer_fixture.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }

        val preview = SetCounterBackupImporter.parseSetCounterSnapshot(rawFixture).getOrThrow()
        val db = Room.inMemoryDatabaseBuilder(appCtx, ForgeDatabase::class.java).build()
        val settingsRepo = InMemorySettingsRepo(AppSettings())
        val backupManager = ForgeBackupManager(db, settingsRepo)
        try {
            val replaceRes = backupManager.restoreBackup(preview.payload, ImportMode.REPLACE_ALL)
            assertEquals(8, replaceRes.exercisesAdded)
            assertEquals(2, replaceRes.routinesAdded)
            assertEquals(2, replaceRes.sessionsAdded)
            assertEquals(1, replaceRes.mesocyclesAdded)

            // Verify Room state
            assertEquals(8, db.exerciseDao().getAll().size)
            val savedRoutines = db.routineDao().getAllRoutines()
            assertEquals(2, savedRoutines.size)
            val savedSessions = db.workoutDao().getAllSessions().map { it.toDomain() }
            assertEquals(2, savedSessions.size)
            assertTrue(savedSessions.all { it.session.status == SessionStatus.COMPLETED })

            val legacySes = savedSessions.first { it.session.id == "ses-legacy-null-ended" }
            assertEquals("Retired 2023 Program", legacySes.session.routineNameSnapshot)
            val legacyEntry = legacySes.entries.single().entry
            assertEquals("Deleted Overhead Machine", legacyEntry.exerciseNameSnapshot)
            assertEquals(ExerciseKind.WEIGHT_TIME, legacyEntry.exerciseKindSnapshot)
            assertEquals(WeightCountMode.PER_SIDE, legacyEntry.weightCountModeSnapshot)
            assertEquals(false, legacyEntry.weightIncludesBarSnapshot)

            val savedMeso = db.mesocycleDao().getAll().single().toDomain()
            assertEquals(listOf("rt-mon", null, null, null, null, null, "rt-sun"), savedMeso.baseWeek)
            assertEquals(ThemeMode.DARK, settingsRepo.getSettings().themeMode)
            assertEquals(5, settingsRepo.getSettings().prepCountdownSeconds)
            assertEquals(false, settingsRepo.getSettings().autoVoiceCues)

            // Export Forge v2 JSON and re-parse -> exact roundtrip fidelity
            val exportedJson = backupManager.exportJson()
            val reparsed = backupManager.parseBackup(exportedJson).getOrThrow()
            assertEquals(8, reparsed.exercises.size)
            assertEquals(2, reparsed.routines.size)
            assertEquals(2, reparsed.sessions.size)
            assertEquals(1, reparsed.mesocycles.size)

            // Re-running MERGE_ADD_MISSING produces 0 duplicates
            val secondMerge = backupManager.restoreBackup(reparsed, ImportMode.MERGE_ADD_MISSING)
            assertEquals(RestoreResult(0, 0, 0, 0, 0, 0), secondMerge)
        } finally {
            db.close()
        }
    }

    @Test
    fun roomDatabase_handlesLargeDataset_60Exercises120Sessions2400Sets() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, ForgeDatabase::class.java).build()
        val settingsRepo = InMemorySettingsRepo(AppSettings())
        val backupManager = ForgeBackupManager(db, settingsRepo)
        try {
            val exercises = (0 until 60).map { i ->
                Exercise(
                    id = "ex-$i",
                    name = "Exercise $i",
                    kind = ExerciseKind.WEIGHT_REPS,
                    muscleGroups = listOf(MuscleGroup.entries[i % MuscleGroup.entries.size]),
                )
            }
            val baseTime = 1_700_000_000_000L
            val sessions = (0 until 120).map { sIdx ->
                val sesId = "ses-$sIdx"
                val t = baseTime + sIdx * 86_400_000L
                val entries = (0 until 5).map { slot ->
                    val ex = exercises[(sIdx * 5 + slot) % 60]
                    val entryId = "e-$sIdx-$slot"
                    val sets = (0 until 4).map { setIdx ->
                        LoggedSet(
                            id = "st-$sIdx-$slot-$setIdx",
                            sessionEntryId = entryId,
                            position = setIdx,
                            weightKg = 60.0 + sIdx * 0.5 + setIdx * 2.5,
                            reps = 8,
                            completedAt = t + setIdx * 60_000L,
                        )
                    }
                    com.forge.workout.data.backup.SerializedEntryBundle(
                        entry = SessionEntry(entryId, sesId, ex.id, slot, ex.name, ex.kind),
                        sets = sets,
                    )
                }
                com.forge.workout.data.backup.SerializedSessionBundle(
                    session = WorkoutSession(sesId, null, "Day ${sIdx % 3}", SessionStatus.COMPLETED, t, t + 3_600_000L),
                    entries = entries,
                )
            }

            val res = backupManager.restoreBackup(
                ForgeBackupPayload(exercises = exercises, sessions = sessions),
                ImportMode.REPLACE_ALL,
            )
            assertEquals(60, res.exercisesAdded)
            assertEquals(120, res.sessionsAdded)

            val loadedSessions = db.workoutDao().getAllSessions().map { it.toDomain() }
            assertEquals(120, loadedSessions.size)
            assertEquals(2400, loadedSessions.sumOf { s -> s.entries.sumOf { it.sets.size } })
            val best = StatsEngine.bestRecord(loadedSessions, "ex-0", BestMetric.E1RM)
            val series = StatsEngine.bestPerSessionSeries(loadedSessions, "ex-0", BestMetric.WEIGHT)
            assertTrue(best != null && best.value > 0.0)
            assertTrue(series.isNotEmpty())
        } finally {
            db.close()
        }
    }

    private class InMemorySettingsRepo(initial: AppSettings) : SettingsRepository {
        private val settings = MutableStateFlow(initial)
        private val rest = MutableStateFlow(ActiveRestTimerState())
        private var timersJson: String? = null
        override val settingsFlow: Flow<AppSettings> = settings
        override val restTimerStateFlow: Flow<ActiveRestTimerState> = rest
        override suspend fun getSettings(): AppSettings = settings.value
        override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
            settings.value = transform(settings.value)
        }
        override suspend fun replaceSettings(settings: AppSettings) {
            this.settings.value = settings
        }
        override suspend fun getRestTimerState(): ActiveRestTimerState = rest.value
        override suspend fun saveRestTimerState(state: ActiveRestTimerState) {
            rest.value = state
        }
        override suspend fun clearRestTimerState() {
            rest.value = ActiveRestTimerState()
        }
        override suspend fun getStandaloneTimersJson(): String? = timersJson
        override suspend fun saveStandaloneTimersJson(json: String?) {
            timersJson = json
        }
    }

    companion object {
        private const val TEST_DB = "forge-migration-test.db"
    }
}
