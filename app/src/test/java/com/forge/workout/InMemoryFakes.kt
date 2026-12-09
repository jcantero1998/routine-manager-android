package com.forge.workout

import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.data.repository.ExerciseRepository
import com.forge.workout.data.repository.MesocycleRepository
import com.forge.workout.data.repository.MetricsRepository
import com.forge.workout.data.repository.RoutineRepository
import com.forge.workout.data.repository.WorkoutRepository
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.RoutineExerciseDetail
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.workout.RestServiceBridge
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.util.UUID

class FakeSettingsRepository(
    initialSettings: AppSettings = AppSettings(),
) : SettingsRepository {
    private val settingsState = MutableStateFlow(initialSettings)
    private val restState = MutableStateFlow(ActiveRestTimerState())
    private var standaloneTimersJson: String? = null
    private var lastAutoBackupAt: Long? = null
    private var lastGcAt: Long? = null
    private val repeatedSessionIdState = MutableStateFlow<String?>(null)

    override val settingsFlow: Flow<AppSettings> = settingsState
    override val restTimerStateFlow: Flow<ActiveRestTimerState> = restState
    override val repeatedActiveSessionIdFlow: Flow<String?> = repeatedSessionIdState

    override suspend fun getSettings(): AppSettings = settingsState.value

    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settingsState.value = transform(settingsState.value)
    }

    override suspend fun replaceSettings(settings: AppSettings) {
        settingsState.value = settings
    }

    override suspend fun getRestTimerState(): ActiveRestTimerState = restState.value

    override suspend fun saveRestTimerState(state: ActiveRestTimerState) {
        restState.value = state
    }

    override suspend fun clearRestTimerState() {
        restState.value = ActiveRestTimerState()
    }

    override suspend fun getStandaloneTimersJson(): String? = standaloneTimersJson

    override suspend fun saveStandaloneTimersJson(json: String?) {
        standaloneTimersJson = json
    }

    override suspend fun getLastAutoBackupAt(): Long? = lastAutoBackupAt

    override suspend fun setLastAutoBackupAt(ts: Long) {
        lastAutoBackupAt = ts
    }

    override suspend fun getLastGcAt(): Long? = lastGcAt

    override suspend fun setLastGcAt(ts: Long) {
        lastGcAt = ts
    }

    override suspend fun setRepeatedActiveSessionId(sessionId: String?) {
        repeatedSessionIdState.value = sessionId?.takeIf { it.isNotBlank() }
    }
}

class FakeRestServiceBridge : RestServiceBridge {
    var starts = 0
    var pauses = 0
    var stops = 0
    var lastState: ActiveRestTimerState? = null

    override fun onRestStartedOrUpdated(state: ActiveRestTimerState) {
        starts += 1
        lastState = state
    }

    override fun onRestPaused(state: ActiveRestTimerState) {
        pauses += 1
        lastState = state
    }

    override fun onRestStopped() {
        stops += 1
        lastState = null
    }
}

class FakeExerciseRepository : ExerciseRepository {
    private val store = MutableStateFlow<Map<String, Exercise>>(emptyMap())

    override fun observeAll(): Flow<List<Exercise>> = store.map { it.values.sortedBy { e -> e.name } }

    override fun observeById(id: String): Flow<Exercise?> = store.map { it[id] }

    override suspend fun getAll(): List<Exercise> = store.value.values.sortedBy { it.name }

    override suspend fun getById(id: String): Exercise? = store.value[id]

    override suspend fun upsert(exercise: Exercise) {
        store.value = store.value + (exercise.id to exercise)
    }

    override suspend fun upsertAll(exercises: List<Exercise>) {
        store.value = store.value + exercises.associateBy { it.id }
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        store.value[id]?.let { upsert(it.copy(isArchived = archived)) }
    }

    override suspend fun deleteExercise(id: String) {
        val next = store.value.toMutableMap()
        next.remove(id)
        next.forEach { (k, v) ->
            if (id in v.alternativeIds) {
                next[k] = v.copy(alternativeIds = v.alternativeIds.filterNot { it == id })
            }
        }
        store.value = next
    }

    override suspend fun hasWorkoutHistory(exerciseId: String): Boolean = false
    override suspend fun countRoutinesUsing(exerciseId: String): Int = 0

    override suspend fun duplicate(exerciseId: String): Exercise? {
        val src = getById(exerciseId) ?: return null
        val copy = src.copy(
            id = UUID.randomUUID().toString(),
            name = "${src.name} (Copy)",
            updatedAt = System.currentTimeMillis(),
        )
        upsert(copy)
        return copy
    }
}

class FakeRoutineRepository(
    private val exerciseRepo: ExerciseRepository,
) : RoutineRepository {
    private val routines = MutableStateFlow<Map<String, Routine>>(emptyMap())
    private val prescriptions = MutableStateFlow<Map<String, List<RoutineExercise>>>(emptyMap())

    override fun observeAllWithExercises(): Flow<List<RoutineWithExercises>> =
        routines.map { getAllWithExercises() }

    override fun observeWithExercises(id: String): Flow<RoutineWithExercises?> =
        routines.map { getWithExercises(id) }

    override suspend fun getAllWithExercises(): List<RoutineWithExercises> {
        return routines.value.values.sortedBy { it.sortOrder }.mapNotNull { r ->
            getWithExercises(r.id)
        }
    }

    override suspend fun getWithExercises(id: String): RoutineWithExercises? {
        val routine = routines.value[id] ?: return null
        val items = prescriptions.value[id].orEmpty()
            .sortedBy { it.position }
            .mapNotNull { rx ->
                val ex = exerciseRepo.getById(rx.exerciseId) ?: return@mapNotNull null
                RoutineExerciseDetail(rx, ex)
            }
        return RoutineWithExercises(routine, items)
    }

    override suspend fun saveRoutineWithExercises(
        routine: Routine,
        prescriptions: List<RoutineExercise>,
    ) {
        routines.value = routines.value + (routine.id to routine)
        val normalized = prescriptions.mapIndexed { idx, p ->
            p.copy(routineId = routine.id, position = idx)
        }
        this.prescriptions.value = this.prescriptions.value + (routine.id to normalized)
    }

    override suspend fun duplicateRoutine(
        routineId: String,
        newName: String,
    ): RoutineWithExercises? {
        val src = getWithExercises(routineId) ?: return null
        val copyId = UUID.randomUUID().toString()
        val copyRoutine = src.routine.copy(id = copyId, name = newName)
        val copyItems = src.items.mapIndexed { idx, d ->
            d.prescription.copy(id = UUID.randomUUID().toString(), routineId = copyId, position = idx)
        }
        saveRoutineWithExercises(copyRoutine, copyItems)
        return getWithExercises(copyId)
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        routines.value[id]?.let { routines.value = routines.value + (id to it.copy(isArchived = archived)) }
    }

    override suspend fun deleteRoutine(id: String) {
        routines.value = routines.value - id
        prescriptions.value = prescriptions.value - id
    }

    override suspend fun reorderRoutines(orderedIds: List<String>) {
        val next = routines.value.toMutableMap()
        orderedIds.forEachIndexed { idx, id ->
            next[id]?.let { next[id] = it.copy(sortOrder = idx) }
        }
        routines.value = next
    }
}

class FakeWorkoutRepository : WorkoutRepository {
    private val sessions = MutableStateFlow<Map<String, WorkoutSessionWithDetails>>(emptyMap())

    override fun observeActiveSession(): Flow<WorkoutSessionWithDetails?> =
        sessions.map { map ->
            map.values.firstOrNull { it.session.status != SessionStatus.COMPLETED }
        }

    override suspend fun getActiveSession(): WorkoutSessionWithDetails? =
        sessions.value.values.firstOrNull { it.session.status != SessionStatus.COMPLETED }

    override fun observeCompletedSessions(): Flow<List<WorkoutSessionWithDetails>> =
        sessions.map { map ->
            map.values.filter { it.session.status == SessionStatus.COMPLETED }
                .sortedByDescending { it.session.startedAt }
        }

    override suspend fun getCompletedSessions(): List<WorkoutSessionWithDetails> =
        sessions.value.values.filter { it.session.status == SessionStatus.COMPLETED }
            .sortedByDescending { it.session.startedAt }

    override fun observeSessionById(sessionId: String): Flow<WorkoutSessionWithDetails?> =
        sessions.map { it[sessionId] }

    override suspend fun getSessionById(sessionId: String): WorkoutSessionWithDetails? =
        sessions.value[sessionId]

    override suspend fun saveFullSession(details: WorkoutSessionWithDetails) {
        sessions.value = sessions.value + (details.session.id to details)
    }

    override suspend fun updateSession(session: WorkoutSession) {
        val current = sessions.value[session.id] ?: WorkoutSessionWithDetails(session, emptyList())
        sessions.value = sessions.value + (session.id to current.copy(session = session))
    }

    override suspend fun upsertEntry(entry: SessionEntry) {
        val current = sessions.value[entry.sessionId] ?: return
        val existingIdx = current.entries.indexOfFirst { it.entry.id == entry.id }
        val updatedEntries = current.entries.toMutableList()
        if (existingIdx >= 0) {
            updatedEntries[existingIdx] = updatedEntries[existingIdx].copy(entry = entry)
        } else {
            updatedEntries.add(SessionEntryWithSets(entry, emptyList()))
        }
        updatedEntries.sortBy { it.entry.position }
        sessions.value = sessions.value + (entry.sessionId to current.copy(entries = updatedEntries))
    }

    override suspend fun replaceEntryWithSets(entry: SessionEntry, sets: List<LoggedSet>) {
        val current = sessions.value[entry.sessionId] ?: return
        val updatedEntries = current.entries.toMutableList()
        val existingIdx = updatedEntries.indexOfFirst { it.entry.id == entry.id }
        val replacement = SessionEntryWithSets(entry, sets.sortedBy { it.position })
        if (existingIdx >= 0) {
            updatedEntries[existingIdx] = replacement
        } else {
            updatedEntries.add(replacement)
        }
        updatedEntries.sortBy { it.entry.position }
        sessions.value = sessions.value + (entry.sessionId to current.copy(entries = updatedEntries))
    }

    override suspend fun upsertEntries(entries: List<SessionEntry>) {
        entries.forEach { upsertEntry(it) }
    }

    override suspend fun getSetById(setId: String): LoggedSet? =
        sessions.value.values
            .flatMap { it.entries }
            .flatMap { it.sets }
            .firstOrNull { it.id == setId }

    override suspend fun upsertSet(set: LoggedSet) {
        for ((sId, details) in sessions.value) {
            val eIdx = details.entries.indexOfFirst { it.entry.id == set.sessionEntryId }
            if (eIdx >= 0) {
                val entryWithSets = details.entries[eIdx]
                val mutableSets = entryWithSets.sets.toMutableList()
                val setIdx = mutableSets.indexOfFirst { it.id == set.id }
                if (setIdx >= 0) mutableSets[setIdx] = set else mutableSets.add(set)
                mutableSets.sortBy { it.position }
                val nextEntries = details.entries.toMutableList()
                nextEntries[eIdx] = entryWithSets.copy(sets = mutableSets)
                sessions.value = sessions.value + (sId to details.copy(entries = nextEntries))
                return
            }
        }
    }

    override suspend fun upsertSets(sets: List<LoggedSet>) {
        sets.forEach { upsertSet(it) }
    }

    override suspend fun deleteSet(setId: String) {
        for ((sId, details) in sessions.value) {
            val nextEntries = details.entries.map { e ->
                e.copy(sets = e.sets.filterNot { it.id == setId })
            }
            sessions.value = sessions.value + (sId to details.copy(entries = nextEntries))
        }
    }

    override suspend fun deleteEntry(entryId: String) {
        for ((sId, details) in sessions.value) {
            val nextEntries = details.entries.filterNot { it.entry.id == entryId }
            sessions.value = sessions.value + (sId to details.copy(entries = nextEntries))
        }
    }

    override suspend fun deleteSession(sessionId: String) {
        sessions.value = sessions.value - sessionId
    }

    override suspend fun runInTransaction(block: suspend () -> Unit) {
        block()
    }
}

class FakeMetricsRepository : MetricsRepository {
    private val bw = MutableStateFlow<List<BodyweightEntry>>(emptyList())
    private val meas = MutableStateFlow<List<BodyMeasurementEntry>>(emptyList())

    override fun observeBodyweight(): Flow<List<BodyweightEntry>> = bw
    override suspend fun getAllBodyweight(): List<BodyweightEntry> = bw.value
    override suspend fun upsertBodyweight(entry: BodyweightEntry) {
        bw.value = (bw.value.filterNot { it.id == entry.id } + entry).sortedByDescending { it.takenAt }
    }
    override suspend fun deleteBodyweight(id: String) {
        bw.value = bw.value.filterNot { it.id == id }
    }

    override fun observeMeasurements(): Flow<List<BodyMeasurementEntry>> = meas
    override suspend fun getAllMeasurements(): List<BodyMeasurementEntry> = meas.value
    override suspend fun upsertMeasurement(entry: BodyMeasurementEntry) {
        meas.value = (meas.value.filterNot { it.id == entry.id } + entry).sortedByDescending { it.takenAt }
    }
    override suspend fun deleteMeasurement(id: String) {
        meas.value = meas.value.filterNot { it.id == id }
    }
}

class FakeMesocycleRepository : MesocycleRepository {
    private val store = MutableStateFlow<Map<String, com.forge.workout.domain.model.Mesocycle>>(emptyMap())

    override fun observeAll(): Flow<List<com.forge.workout.domain.model.Mesocycle>> =
        store.map { it.values.sortedWith(compareBy({ m -> m.sortOrder }, { m -> -m.createdAt })) }

    override suspend fun getAll(): List<com.forge.workout.domain.model.Mesocycle> =
        store.value.values.sortedWith(compareBy({ it.sortOrder }, { -it.createdAt }))

    override fun observeById(id: String): Flow<com.forge.workout.domain.model.Mesocycle?> =
        store.map { it[id] }

    override suspend fun getById(id: String): com.forge.workout.domain.model.Mesocycle? =
        store.value[id]

    override suspend fun upsert(mesocycle: com.forge.workout.domain.model.Mesocycle) {
        store.value = store.value + (mesocycle.id to mesocycle)
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        store.value[id]?.let { upsert(it.copy(isArchived = archived)) }
    }

    override suspend fun delete(id: String) {
        store.value = store.value - id
    }
}
