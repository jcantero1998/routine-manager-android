package com.forge.workout.data.backup

import com.forge.workout.FakeExerciseRepository
import com.forge.workout.FakeSettingsRepository
import com.forge.workout.data.ai.InMemoryLocalBackupSnapshotStore
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MuscleGroup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MaintenanceSchedulerTest {

    private class StubBackupGateway : ForgeBackupGateway {
        var exportCalls = 0
        override suspend fun exportJson(): String {
            exportCalls += 1
            return """{"format":"forge_backup","schemaVersion":2,"call":$exportCalls}"""
        }

        override fun parseBackup(rawJson: String): Result<ForgeBackupPayload> =
            Result.success(ForgeBackupPayload())

        override suspend fun restoreBackup(payload: ForgeBackupPayload, mode: ImportMode): RestoreResult =
            RestoreResult(0, 0, 0, 0, 0, 0)

        override suspend fun resetAllLocalData() = Unit
    }

    @Test
    fun `creates automatic backup when due, prunes old copies, and runs orphan GC`() = runTest {
        var now = 1_000_000L
        val settingsRepo = FakeSettingsRepository(
            AppSettings(
                autoBackupEnabled = true,
                autoBackupIntervalDays = 7,
                autoBackupKeepCopies = 2,
                gcAutoEnabled = true,
                gcIntervalDays = 30,
            ),
        )
        val exerciseRepo = FakeExerciseRepository()
        exerciseRepo.upsert(
            Exercise(
                id = "ex-1",
                name = "Squat",
                kind = ExerciseKind.WEIGHT_REPS,
                muscleGroups = listOf(MuscleGroup.QUADS),
                equipment = listOf(Equipment.BARBELL),
                imagePaths = listOf("keep.jpg"),
                createdAt = 1L,
                updatedAt = 1L,
            ),
        )
        val snapshots = InMemoryLocalBackupSnapshotStore(clockMs = now)
        snapshots.create("old-1")
        snapshots.create("old-2")
        val gateway = StubBackupGateway()
        var lastPruneRefs: Set<String>? = null
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val scheduler = MaintenanceScheduler(
            settingsRepo = settingsRepo,
            backupManager = gateway,
            backupSnapshots = snapshots,
            exerciseRepo = exerciseRepo,
            pruneOrphanImages = { refs ->
                lastPruneRefs = refs
                3
            },
            scope = scope,
            nowMs = { now },
        )

        try {
            val first = scheduler.runIfNeeded()
            assertNotNull(first.backupCreatedKey)
            assertEquals(1, first.prunedBackupsCount)
            assertEquals(3, first.orphanPhotosRemoved)
            assertEquals(2, snapshots.list().size)
            assertEquals(setOf("keep.jpg"), lastPruneRefs)

            // Same day again -> neither backup nor GC runs
            now += 86_400_000L
            val second = scheduler.runIfNeeded()
            assertNull(second.backupCreatedKey)
            assertEquals(0, second.orphanPhotosRemoved)
            assertEquals(1, gateway.exportCalls)

            // Advance 7 days -> backup runs again, GC still skips (<30d)
            now += 7 * 86_400_000L
            val third = scheduler.runIfNeeded()
            assertNotNull(third.backupCreatedKey)
            assertEquals(0, third.orphanPhotosRemoved)
            assertEquals(2, gateway.exportCalls)
        } finally {
            scope.cancel()
        }
    }
}
