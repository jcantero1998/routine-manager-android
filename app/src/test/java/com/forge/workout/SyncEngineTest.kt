package com.forge.workout

import com.forge.workout.data.auth.TrainerProfile
import com.forge.workout.data.auth.UserProfile
import com.forge.workout.data.backup.SerializedSessionBundle
import com.forge.workout.data.sync.CONFLICT_REMOTE_NEWER
import com.forge.workout.data.sync.LocalProfileRecord
import com.forge.workout.data.sync.PullResult
import com.forge.workout.data.sync.PushResult
import com.forge.workout.data.sync.PushStatus
import com.forge.workout.data.sync.PwaSyncCodec
import com.forge.workout.data.sync.RemoteRow
import com.forge.workout.data.sync.SyncApplier
import com.forge.workout.data.sync.SyncApplierBackend
import com.forge.workout.data.sync.SyncApplyOutcome
import com.forge.workout.data.sync.SyncCursorStorage
import com.forge.workout.data.sync.SyncOrchestrator
import com.forge.workout.data.sync.SyncOutboxBackend
import com.forge.workout.data.sync.SyncOutboxItem
import com.forge.workout.data.sync.SyncOutboxStore
import com.forge.workout.data.sync.SyncStatus
import com.forge.workout.data.sync.SyncTable
import com.forge.workout.data.sync.SyncTombstoneRecord
import com.forge.workout.data.sync.SyncTransport
import com.forge.workout.data.sync.outboxKey
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.RoutineExerciseDetail
import com.forge.workout.domain.model.RoutineWithExercises
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncEngineTest {

    @Test
    fun outboxCoalescing_mergesUpsertsAndDeletesAndGuardsConcurrentMarkPushed() = runTest {
        var now = 1000L
        val backend = FakeOutboxBackend()
        val store = SyncOutboxStore(backend, nowMs = { now })

        val ex1 = Exercise(id = "ex-1", name = "Bench", updatedAt = 100L)
        val ex1Edited = ex1.copy(name = "Incline Bench", updatedAt = 200L)

        store.enqueue(SyncTable.EXERCISES, "ex-1", SyncOutboxStore.OP_UPSERT, PwaSyncCodec.encodeExercise(ex1).toString(), 100L)
        now = 1010L
        store.enqueue(SyncTable.EXERCISES, "ex-1", SyncOutboxStore.OP_UPSERT, PwaSyncCodec.encodeExercise(ex1Edited).toString(), 200L)

        // Older out-of-order enqueue must be ignored
        store.enqueue(SyncTable.EXERCISES, "ex-1", SyncOutboxStore.OP_UPSERT, PwaSyncCodec.encodeExercise(ex1).toString(), 150L)

        val afterUpserts = store.getByKey(outboxKey(SyncTable.EXERCISES, "ex-1"))!!
        assertEquals(200L, afterUpserts.updatedAt)
        assertTrue(afterUpserts.payloadJson.contains("Incline Bench"))

        // Downgrading to delete stamps tombstone preserving payload
        store.enqueue(
            SyncTable.EXERCISES,
            "ex-1",
            SyncOutboxStore.OP_DELETE,
            PwaSyncCodec.minimalTombstone("ex-1", 100L, 300L, 300L),
            updatedAt = 300L,
            deletedAt = 300L,
        )
        val deletedItem = store.getByKey(outboxKey(SyncTable.EXERCISES, "ex-1"))!!
        assertEquals(SyncOutboxStore.OP_DELETE, deletedItem.op)
        assertEquals(300L, deletedItem.deletedAt)
        assertTrue(deletedItem.payloadJson.contains("Incline Bench"))

        // Recreating clears tombstone and resets fatal/attempts
        store.markFailed(deletedItem.outboxKey, "some error", fatal = true)
        store.enqueue(SyncTable.EXERCISES, "ex-1", SyncOutboxStore.OP_UPSERT, PwaSyncCodec.encodeExercise(ex1Edited.copy(updatedAt = 400L)).toString(), 400L)
        val recreated = store.getByKey(outboxKey(SyncTable.EXERCISES, "ex-1"))!!
        assertEquals(SyncOutboxStore.OP_UPSERT, recreated.op)
        assertNull(recreated.deletedAt)
        assertEquals(0, recreated.attempts)
        assertEquals(false, recreated.fatal)

        // Concurrent edit during push: markPushed(recreated@400) must NOT delete item@500
        store.enqueue(SyncTable.EXERCISES, "ex-1", SyncOutboxStore.OP_UPSERT, PwaSyncCodec.encodeExercise(ex1Edited.copy(updatedAt = 500L)).toString(), 500L)
        store.markPushed(listOf(recreated))
        val preserved = store.getByKey(outboxKey(SyncTable.EXERCISES, "ex-1"))
        assertNotNull(preserved)
        assertEquals(500L, preserved!!.updatedAt)

        // Matching version is removed cleanly
        store.markPushed(listOf(preserved))
        assertNull(store.getByKey(outboxKey(SyncTable.EXERCISES, "ex-1")))
    }

    @Test
    fun syncApplier_enforcesLwwConflictDetectionTombstonesAndFkSafety() = runTest {
        val outboxBackend = FakeOutboxBackend()
        val applierBackend = FakeApplierBackend(outboxBackend)
        val applier = SyncApplier(applierBackend)

        // 1. Local entity @ 500 vs remote @ 400 -> SKIPPED_STALE
        val localEx = Exercise(id = "ex-1", name = "Local Bench", updatedAt = 500L)
        applierBackend.exercises["ex-1"] = localEx
        val staleRow = RemoteRow("ex-1", PwaSyncCodec.encodeExercise(localEx.copy(name = "Old Remote", updatedAt = 400L)), 400L, null)
        assertEquals(SyncApplyOutcome.SKIPPED_STALE, applier.applyRow(SyncTable.EXERCISES, staleRow))
        assertEquals("Local Bench", applierBackend.exercises["ex-1"]!!.name)

        // 2. Unpushed outbox @ 600 vs newer remote @ 700 -> APPLIED + marks outbox CONFLICT_REMOTE_NEWER
        val store = SyncOutboxStore(outboxBackend)
        store.enqueue(SyncTable.EXERCISES, "ex-1", SyncOutboxStore.OP_UPSERT, PwaSyncCodec.encodeExercise(localEx.copy(updatedAt = 600L)).toString(), 600L)
        val newerRow = RemoteRow("ex-1", PwaSyncCodec.encodeExercise(localEx.copy(name = "Remote Winner", updatedAt = 700L)), 700L, null)
        assertEquals(SyncApplyOutcome.APPLIED, applier.applyRow(SyncTable.EXERCISES, newerRow))
        assertEquals("Remote Winner", applierBackend.exercises["ex-1"]!!.name)
        val conflictOutbox = outboxBackend.getByKey(outboxKey(SyncTable.EXERCISES, "ex-1"))!!
        assertTrue(conflictOutbox.fatal)
        assertEquals(CONFLICT_REMOTE_NEWER, conflictOutbox.lastError)

        // retryFatals must NOT reset CONFLICT_REMOTE_NEWER, only non-conflict fatals
        store.enqueue(SyncTable.BODYWEIGHT, "bw-err", SyncOutboxStore.OP_UPSERT, """{"id":"bw-err","weightKg":80,"date":1,"createdAt":1,"updatedAt":10}""", 10L)
        store.markFailed(outboxKey(SyncTable.BODYWEIGHT, "bw-err"), "pg:42501: rls", fatal = true)
        assertEquals(1, store.retryFatals())
        assertTrue(outboxBackend.getByKey(outboxKey(SyncTable.EXERCISES, "ex-1"))!!.fatal)
        assertEquals(false, outboxBackend.getByKey(outboxKey(SyncTable.BODYWEIGHT, "bw-err"))!!.fatal)
        assertEquals(1, store.discardConflicts())

        // 3. Routine referencing missing exercise ID filters out missing FK safely
        val routineWithMissingEx = Routine(id = "rt-1", name = "Full Body", updatedAt = 800L)
        val routineJson = PwaSyncCodec.encodeRoutine(
            RoutineWithExercises(
                routine = routineWithMissingEx,
                items = listOf(
                    RoutineExerciseDetail(RoutineExercise("rx-ok", "rt-1", "ex-1", 0), localEx),
                    RoutineExerciseDetail(RoutineExercise("rx-missing", "rt-1", "ex-deleted", 1), localEx.copy(id = "ex-deleted")),
                ),
            ),
        )
        assertEquals(SyncApplyOutcome.APPLIED, applier.applyRow(SyncTable.ROUTINES, RemoteRow("rt-1", routineJson, 800L, null)))
        val storedRwe = applierBackend.routines["rt-1"]!!
        assertEquals(listOf("ex-1"), storedRwe.items.map { it.prescription.exerciseId })

        // 4. Remote soft delete creates tombstone and blocks stale non-deleted pull
        val deleteRow = RemoteRow("ex-1", PwaSyncCodec.encodeExercise(localEx, deletedAt = 900L), 900L, 900L)
        assertEquals(SyncApplyOutcome.APPLIED, applier.applyRow(SyncTable.EXERCISES, deleteRow))
        assertNull(applierBackend.exercises["ex-1"])
        assertEquals(900L, applierBackend.getTombstone(SyncTable.EXERCISES, "ex-1")?.deletedAt)
        assertEquals(SyncApplyOutcome.SKIPPED_STALE, applier.applyRow(SyncTable.EXERCISES, newerRow))
    }

    @Test
    fun orchestrator_pullsExercisesBeforeRoutinesPaginatesAndStopsCleanly() = runTest {
        val outboxBackend = FakeOutboxBackend()
        val store = SyncOutboxStore(outboxBackend)
        val applierBackend = FakeApplierBackend(outboxBackend)
        val applier = SyncApplier(applierBackend)
        val cursors = FakeCursorStorage()

        val pullOrder = mutableListOf<SyncTable>()
        val ex1 = Exercise(id = "ex-a", name = "Squat", updatedAt = 100L)
        val ex2 = Exercise(id = "ex-b", name = "Deadlift", updatedAt = 200L)
        var failFirstPush = true
        var pushCalls = 0

        val transport = object : SyncTransport {
            override suspend fun push(entries: List<SyncOutboxItem>): List<PushResult> {
                pushCalls++
                return if (failFirstPush) {
                    failFirstPush = false
                    entries.map { PushResult(it.outboxKey, PushStatus.RETRY, "transient") }
                } else {
                    entries.map { PushResult(it.outboxKey, PushStatus.OK) }
                }
            }

            override suspend fun pull(table: SyncTable, since: Long): PullResult {
                pullOrder += table
                return when (table) {
                    SyncTable.EXERCISES -> when (since) {
                        0L -> PullResult(listOf(RemoteRow("ex-a", PwaSyncCodec.encodeExercise(ex1), 100L, null)), cursor = 100L, hasMore = true)
                        100L -> PullResult(listOf(RemoteRow("ex-b", PwaSyncCodec.encodeExercise(ex2), 200L, null)), cursor = 200L, hasMore = false)
                        else -> PullResult(emptyList(), cursor = since, hasMore = false)
                    }
                    else -> PullResult(emptyList(), cursor = since, hasMore = false)
                }
            }
        }

        val orchestrator = SyncOrchestrator(
            outbox = store,
            cursors = cursors,
            transport = transport,
            applier = applier,
            scope = backgroundScope,
            debounceMs = 10L,
            baseBackoffMs = 50L,
            maxBackoffMs = 200L,
        )

        // When disabled, notifyLocalChange triggers zero network calls
        orchestrator.notifyLocalChange()
        runCurrent()
        assertEquals(0, pushCalls)

        // Enqueue an item and start orchestrator
        val bw = BodyweightEntry("bw-1", 10L, 75.0, createdAt = 10L, updatedAt = 50L)
        store.enqueue(SyncTable.BODYWEIGHT, "bw-1", SyncOutboxStore.OP_UPSERT, PwaSyncCodec.encodeBodyweight(bw).toString(), 50L)

        orchestrator.start(triggerInitialSync = false)
        assertTrue(orchestrator.syncNow().not()) // First push returns RETRY
        assertEquals(SyncStatus.ERROR, orchestrator.state.value.status)

        // Verify strict FK pull order: EXERCISES pages ran before ROUTINES
        val firstExIdx = pullOrder.indexOf(SyncTable.EXERCISES)
        val firstRtIdx = pullOrder.indexOf(SyncTable.ROUTINES)
        assertTrue(firstExIdx in 0 until firstRtIdx)
        assertEquals(200L, cursors.getCursor(SyncTable.EXERCISES))
        assertTrue("ex-b" in applierBackend.exercises)

        // Advance past backoff delay -> automatic retry succeeds and empties outbox
        advanceTimeBy(60L)
        advanceUntilIdle()
        assertEquals(SyncStatus.IDLE, orchestrator.state.value.status)
        assertTrue(store.getAll().isEmpty())

        orchestrator.stop()
        assertEquals(SyncStatus.DISABLED, orchestrator.state.value.status)
        orchestrator.notifyLocalChange()
        val callsBeforeStopCheck = pushCalls
        advanceTimeBy(100L)
        runCurrent()
        assertEquals(callsBeforeStopCheck, pushCalls)
    }

    private class FakeOutboxBackend : SyncOutboxBackend {
        val items = LinkedHashMap<String, SyncOutboxItem>()
        private val flow = MutableStateFlow<List<SyncOutboxItem>>(emptyList())

        override suspend fun <T> inTransaction(block: suspend () -> T): T = block()
        override fun observePendingCount(): Flow<Int> = flow.map { it.size }
        override fun observeFatals(): Flow<List<SyncOutboxItem>> = flow.map { list -> list.filter { it.fatal } }
        override suspend fun getAll(): List<SyncOutboxItem> = items.values.sortedBy { it.enqueuedAt }
        override suspend fun getByKey(key: String): SyncOutboxItem? = items[key]
        override suspend fun peekPushable(limit: Int): List<SyncOutboxItem> =
            items.values.filter { !it.fatal }.sortedBy { it.enqueuedAt }.take(limit)

        override suspend fun upsert(item: SyncOutboxItem) {
            items[item.outboxKey] = item
            flow.value = items.values.toList()
        }

        override suspend fun deleteByKey(key: String) {
            items.remove(key)
            flow.value = items.values.toList()
        }

        override suspend fun retryFatals(): Int {
            val targets = items.values.filter { it.fatal && it.lastError != CONFLICT_REMOTE_NEWER }
            targets.forEach { items[it.outboxKey] = it.copy(attempts = 0, lastError = null, fatal = false) }
            flow.value = items.values.toList()
            return targets.size
        }

        override suspend fun discardFatals(): Int {
            val keys = items.values.filter { it.fatal }.map { it.outboxKey }
            keys.forEach { items.remove(it) }
            flow.value = items.values.toList()
            return keys.size
        }

        override suspend fun discardConflicts(): Int {
            val keys = items.values.filter { it.fatal && it.lastError == CONFLICT_REMOTE_NEWER }.map { it.outboxKey }
            keys.forEach { items.remove(it) }
            flow.value = items.values.toList()
            return keys.size
        }

        override suspend fun deleteAll() {
            items.clear()
            flow.value = emptyList()
        }
    }

    private class FakeCursorStorage : SyncCursorStorage {
        private val cursors = LinkedHashMap<SyncTable, Long>()
        private val flow = MutableStateFlow<Map<SyncTable, Long>>(emptyMap())

        override suspend fun getCursor(table: SyncTable): Long = cursors[table] ?: 0L
        override suspend fun setCursor(table: SyncTable, updatedAt: Long) {
            cursors[table] = updatedAt
            flow.value = cursors.toMap()
        }
        override suspend fun getAllCursors(): Map<SyncTable, Long> = cursors.toMap()
        override fun observeAllCursors(): Flow<Map<SyncTable, Long>> = flow
        override suspend fun clearAll() {
            cursors.clear()
            flow.value = emptyMap()
        }
    }

    private class FakeApplierBackend(
        private val outboxBackend: FakeOutboxBackend,
    ) : SyncApplierBackend {
        val tombstones = LinkedHashMap<String, SyncTombstoneRecord>()
        val exercises = LinkedHashMap<String, Exercise>()
        val routines = LinkedHashMap<String, RoutineWithExercises>()
        val sessions = LinkedHashMap<String, SerializedSessionBundle>()
        val mesocycles = LinkedHashMap<String, Mesocycle>()
        val bodyweights = LinkedHashMap<String, BodyweightEntry>()
        val measurements = LinkedHashMap<String, BodyMeasurementEntry>()
        val profiles = LinkedHashMap<String, LocalProfileRecord>()

        override suspend fun <T> inTransaction(block: suspend () -> T): T = block()
        override suspend fun getTombstone(table: SyncTable, entityId: String) = tombstones[outboxKey(table, entityId)]
        override suspend fun upsertTombstone(record: SyncTombstoneRecord) {
            tombstones[outboxKey(record.table, record.entityId)] = record
        }
        override suspend fun deleteTombstone(table: SyncTable, entityId: String) {
            tombstones.remove(outboxKey(table, entityId))
        }
        override suspend fun getOutboxItem(key: String) = outboxBackend.getByKey(key)
        override suspend fun deleteOutboxKey(key: String) = outboxBackend.deleteByKey(key)
        override suspend fun markOutboxConflict(key: String, error: String) {
            val cur = outboxBackend.getByKey(key) ?: return
            outboxBackend.upsert(cur.copy(fatal = true, lastError = error))
        }
        override suspend fun getExercise(id: String) = exercises[id]
        override suspend fun getAllExercisesMap() = exercises.toMap()
        override suspend fun upsertExercise(exercise: Exercise) { exercises[exercise.id] = exercise }
        override suspend fun deleteExercise(id: String) { exercises.remove(id) }
        override suspend fun getRoutineWithExercises(id: String) = routines[id]
        override suspend fun getAllRoutineNamesMap() = routines.mapValues { it.value.routine.name }
        override suspend fun upsertRoutineWithPrescriptions(routine: Routine, prescriptions: List<RoutineExercise>) {
            val details = prescriptions.mapNotNull { rx -> exercises[rx.exerciseId]?.let { RoutineExerciseDetail(rx, it) } }
            routines[routine.id] = RoutineWithExercises(routine, details)
        }
        override suspend fun deleteRoutine(id: String) { routines.remove(id) }
        override suspend fun getSessionUpdatedAt(id: String) = sessions[id]?.session?.updatedAt
        override suspend fun replaceCompletedSession(bundle: SerializedSessionBundle) { sessions[bundle.session.id] = bundle }
        override suspend fun deleteSession(id: String) { sessions.remove(id) }
        override suspend fun getMesocycle(id: String) = mesocycles[id]
        override suspend fun upsertMesocycle(mesocycle: Mesocycle) { mesocycles[mesocycle.id] = mesocycle }
        override suspend fun deleteMesocycle(id: String) { mesocycles.remove(id) }
        override suspend fun getBodyweightUpdatedAt(id: String) = bodyweights[id]?.updatedAt
        override suspend fun upsertBodyweight(entry: BodyweightEntry) { bodyweights[entry.id] = entry }
        override suspend fun deleteBodyweight(id: String) { bodyweights.remove(id) }
        override suspend fun getMeasurementUpdatedAt(id: String) = measurements[id]?.updatedAt
        override suspend fun upsertMeasurement(entry: BodyMeasurementEntry) { measurements[entry.id] = entry }
        override suspend fun deleteMeasurement(id: String) { measurements.remove(id) }
        override suspend fun getProfileRecord(id: String) = profiles[id]
        override suspend fun upsertProfile(profile: UserProfile) {
            val cur = profiles[profile.id]
            profiles[profile.id] = (cur ?: LocalProfileRecord(profile.id, "")).copy(
                displayName = profile.displayName,
                profileCreatedAt = profile.createdAt,
                profileUpdatedAt = profile.updatedAt,
            )
        }
        override suspend fun clearProfileFields(id: String) { profiles.remove(id) }
        override suspend fun upsertTrainerProfile(trainerProfile: TrainerProfile) {
            val cur = profiles[trainerProfile.id] ?: LocalProfileRecord(trainerProfile.id, "")
            profiles[trainerProfile.id] = cur.copy(trainerBusinessName = trainerProfile.businessName, trainerUpdatedAt = trainerProfile.updatedAt)
        }
        override suspend fun clearTrainerProfileFields(id: String) {
            profiles[id] = profiles[id]?.copy(trainerUpdatedAt = null) ?: return
        }
    }

    @Test
    fun syncApplier_preservesExistingLocalImagePathsWhenRemoteHasNoImages() = runTest {
        val outboxBackend = FakeOutboxBackend()
        val applierBackend = FakeApplierBackend(outboxBackend)
        val applier = SyncApplier(applierBackend)

        val localEx = Exercise(
            id = "ex-photo",
            name = "Front Squat",
            imagePaths = listOf("/data/user/0/com.routinemanager.app/files/exercise_images/ex1.jpg"),
            updatedAt = 100L,
        )
        applierBackend.exercises["ex-photo"] = localEx

        val pwaEditedWithoutImages = PwaSyncCodec.encodeExercise(
            localEx.copy(name = "Front Squat (Paused)", imagePaths = emptyList(), updatedAt = 200L),
        )
        assertEquals(
            SyncApplyOutcome.APPLIED,
            applier.applyRow(SyncTable.EXERCISES, RemoteRow("ex-photo", pwaEditedWithoutImages, 200L, null)),
        )
        val updated = applierBackend.exercises["ex-photo"]!!
        assertEquals("Front Squat (Paused)", updated.name)
        assertEquals(localEx.imagePaths, updated.imagePaths)
    }

    @Test
    fun outboxMarkFailed_ignoresStalePushFailureWhenNewerLocalEditExists() = runTest {
        val backend = FakeOutboxBackend()
        val store = SyncOutboxStore(backend)
        val key = outboxKey(SyncTable.EXERCISES, "ex-race")

        val ex = Exercise(id = "ex-race", name = "Row", updatedAt = 100L)
        store.enqueue(SyncTable.EXERCISES, "ex-race", SyncOutboxStore.OP_UPSERT, PwaSyncCodec.encodeExercise(ex).toString(), 100L)
        // Newer local edit lands before older push returns CONFLICT_REMOTE_NEWER.
        val newer = ex.copy(name = "Seal Row", updatedAt = 200L)
        store.enqueue(SyncTable.EXERCISES, "ex-race", SyncOutboxStore.OP_UPSERT, PwaSyncCodec.encodeExercise(newer).toString(), 200L)

        store.markFailed(
            key = key,
            error = CONFLICT_REMOTE_NEWER,
            fatal = true,
            expectedUpdatedAt = 100L,
            expectedOp = SyncOutboxStore.OP_UPSERT,
        )

        val current = store.getByKey(key)!!
        assertEquals(200L, current.updatedAt)
        assertEquals(false, current.fatal)
        assertNull(current.lastError)
        assertEquals(0, current.attempts)
    }

    @Test
    fun orchestrator_stopAndAwaitCancelsInFlightSync() = runTest {
        val outboxBackend = FakeOutboxBackend()
        val store = SyncOutboxStore(outboxBackend)
        val applier = SyncApplier(FakeApplierBackend(outboxBackend))
        val cursors = FakeCursorStorage()
        val pullStarted = kotlinx.coroutines.CompletableDeferred<Unit>()
        var pullCompleted = false

        val transport = object : SyncTransport {
            override suspend fun push(entries: List<SyncOutboxItem>): List<PushResult> = emptyList()
            override suspend fun pull(table: SyncTable, since: Long): PullResult {
                pullStarted.complete(Unit)
                kotlinx.coroutines.delay(5_000L)
                pullCompleted = true
                return PullResult(emptyList(), cursor = since, hasMore = false)
            }
        }

        val orchestrator = SyncOrchestrator(
            outbox = store,
            cursors = cursors,
            transport = transport,
            applier = applier,
            scope = backgroundScope,
        )
        orchestrator.start(triggerInitialSync = true)
        pullStarted.await()
        orchestrator.stopAndAwait()

        assertEquals(SyncStatus.DISABLED, orchestrator.state.value.status)
        assertEquals(false, pullCompleted)
    }
}
