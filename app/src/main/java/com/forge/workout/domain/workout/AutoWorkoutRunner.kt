package com.forge.workout.domain.workout

import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.data.repository.WorkoutRepository
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.util.SpeechScripts
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.service.AlertPlayer
import com.forge.workout.service.VoiceCuePlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

enum class AutoRunnerPhase { IDLE, PREP, WORK, REST, FINISHED }

data class AutoRunnerUiState(
    val isActive: Boolean = false,
    val phase: AutoRunnerPhase = AutoRunnerPhase.IDLE,
    val paused: Boolean = false,
    val currentEntryId: String? = null,
    val currentSetId: String? = null,
    val exerciseName: String = "",
    val setNumber: Int = 0,
    val totalSetsInExercise: Int = 0,
    val setTargetLabel: String = "",
    val remainingSeconds: Int = 0,
    val totalSeconds: Int = 0,
    val nextUpLabel: String = "",
    val hasPrevSet: Boolean = true,
    val hasNextSet: Boolean = true,
)

class AutoWorkoutRunner(
    private val workoutRepo: WorkoutRepository,
    private val workoutEngine: WorkoutEngine,
    private val restTimerController: RestTimerController,
    private val settingsRepo: SettingsRepository,
    private val alertPlayer: AlertPlayer,
    private val voiceCuePlayer: VoiceCuePlayer,
    private val scope: CoroutineScope,
) {
    private val _uiState = MutableStateFlow(AutoRunnerUiState())
    val uiState: StateFlow<AutoRunnerUiState> = _uiState.asStateFlow()

    private var runnerJob: Job? = null
    @Volatile
    private var skipSignal = false

    fun start(startingEntryIndex: Int = 0) {
        stop(clearRest = false)
        skipSignal = false
        runnerJob = scope.launch {
            restTimerController.skip()
            runLoop(startingEntryIndex)
        }
    }

    fun togglePause() {
        val cur = _uiState.value
        if (!cur.isActive || cur.phase == AutoRunnerPhase.FINISHED) return
        _uiState.update { it.copy(paused = !it.paused) }
    }

    fun skipPhase() {
        skipSignal = true
    }

    fun jumpRelative(setDelta: Int) {
        scope.launch {
            val active = workoutRepo.getActiveSession() ?: return@launch
            val flat = flattenSets(active)
            if (flat.isEmpty()) return@launch
            val state = _uiState.value
            val curIdx = flat.indexOfFirst { ref ->
                (state.currentSetId != null && ref.set.id == state.currentSetId) ||
                    (state.currentEntryId != null && ref.entryWithSets.entry.id == state.currentEntryId && ref.set.position + 1 == state.setNumber)
            }.let { if (it >= 0) it else 0 }
            val nextIdx = (curIdx + setDelta).coerceIn(0, flat.lastIndex)
            val targetEntryIdx = active.entries.indexOfFirst {
                it.entry.id == flat[nextIdx].entryWithSets.entry.id
            }.coerceAtLeast(0)
            startFromFlatIndex(flat, nextIdx, targetEntryIdx)
        }
    }

    fun stop(clearRest: Boolean = false) {
        runnerJob?.cancel()
        runnerJob = null
        voiceCuePlayer.stop()
        if (clearRest) {
            scope.launch { restTimerController.skip() }
        }
        _uiState.value = AutoRunnerUiState()
    }

    private fun startFromFlatIndex(
        flat: List<FlatSetRef>,
        flatIdx: Int,
        entryIdx: Int,
    ) {
        stop(clearRest = false)
        skipSignal = false
        runnerJob = scope.launch {
            runLoop(entryIdx, overrideFlatStart = flat[flatIdx].set.id)
        }
    }

    private suspend fun runLoop(
        preferredEntryIndex: Int,
        overrideFlatStart: String? = null,
    ) {
        var forcedSetId = overrideFlatStart
        var lockedSessionId: String? = null

        while (coroutineContext.isActive) {
            val active = workoutRepo.getActiveSession() ?: run {
                _uiState.value = AutoRunnerUiState()
                return
            }
            if (lockedSessionId == null) {
                lockedSessionId = active.session.id
            } else if (active.session.id != lockedSessionId) {
                _uiState.value = AutoRunnerUiState()
                return
            }

            if (active.entries.isEmpty()) {
                _uiState.value = AutoRunnerUiState()
                return
            }

            if (active.session.status == SessionStatus.PAUSED) {
                workoutEngine.resumeWorkout(active.session.id)
            }

            val settings = settingsRepo.getSettings()
            val es = SpeechScripts.isSpanish(settings.language)
            val speechLocale = SpeechScripts.targetLocale(settings.language)
            val flat = flattenSets(active)
            val targetRef = if (forcedSetId != null) {
                val found = flat.firstOrNull { it.set.id == forcedSetId }
                forcedSetId = null
                found
            } else {
                val preferredEntries = active.entries.drop(preferredEntryIndex.coerceIn(0, active.entries.size))
                val firstInPreferred = preferredEntries.firstNotNullOfOrNull { e ->
                    e.sets.firstOrNull { !it.isCompleted }?.let { FlatSetRef(e, it) }
                }
                firstInPreferred ?: flat.firstOrNull { !it.set.isCompleted }
            }

            if (targetRef == null) {
                alertPlayer.playRestComplete(settings.soundEnabled, settings.vibrationEnabled)
                if (settings.autoVoiceCues) {
                    voiceCuePlayer.speak(SpeechScripts.workoutComplete(es), locale = speechLocale)
                }
                _uiState.value = AutoRunnerUiState(
                    isActive = true,
                    phase = AutoRunnerPhase.FINISHED,
                    exerciseName = active.session.routineNameSnapshot.ifBlank {
                        SpeechScripts.defaultWorkoutTitle(es)
                    },
                )
                return
            }

            val entry = targetRef.entryWithSets.entry
            val effKind = entry.effectiveKind
            val modCfg = entry.resolvedModalityConfig()
            val set = targetRef.set
            val flatIdx = flat.indexOfFirst { it.set.id == set.id }
            val hasPrevSet = flatIdx > 0
            val hasNextSet = flatIdx >= 0 && flatIdx < flat.lastIndex
            val targetLabel = formatTargetSpeechAndLabel(set, entry, settings, es)
            val useHalf = entry.unilateralSnapshot && settings.unilateralHalfSets && !effKind.isTimedBlock
            val sideText = when {
                useHalf -> SpeechScripts.sideSuffix(es, secondSide = set.isHalfCompleted)
                else -> ""
            }
            val nextIncomplete = findNextAfter(flat, set.id)
            val nextLabel = nextIncomplete?.let {
                SpeechScripts.nextSetLabel(es, it.entryWithSets.entry.exerciseNameSnapshot, it.set.position + 1)
            } ?: SpeechScripts.workoutFinish(es)

            // 1. PREP phase
            val prepSec = settings.prepCountdownSeconds
            if (prepSec > 0) {
                _uiState.value = AutoRunnerUiState(
                    isActive = true,
                    phase = AutoRunnerPhase.PREP,
                    paused = false,
                    currentEntryId = entry.id,
                    currentSetId = set.id,
                    exerciseName = entry.exerciseNameSnapshot + sideText,
                    setNumber = set.position + 1,
                    totalSetsInExercise = targetRef.entryWithSets.sets.size,
                    setTargetLabel = targetLabel.display,
                    remainingSeconds = prepSec,
                    totalSeconds = prepSec,
                    nextUpLabel = nextLabel,
                    hasPrevSet = hasPrevSet,
                    hasNextSet = hasNextSet,
                )
                if (settings.autoVoiceCues) {
                    voiceCuePlayer.speak(
                        SpeechScripts.nextExerciseSet(es, entry.exerciseNameSnapshot, set.position + 1, targetLabel.speech),
                        locale = speechLocale,
                    )
                }
                countdownSeconds(
                    seconds = prepSec,
                    playFinalTicks = settings.autoCountdownCues,
                    settings = settings,
                    onTick = { rem -> _uiState.update { it.copy(remainingSeconds = rem) } },
                )
                if (!coroutineContext.isActive) return
            } else if (settings.autoVoiceCues) {
                voiceCuePlayer.speak(
                    SpeechScripts.exerciseSet(es, entry.exerciseNameSnapshot, set.position + 1),
                    locale = speechLocale,
                )
            }

            // 2. WORK phase
            val workSec = when (effKind) {
                ExerciseKind.TABATA -> {
                    val rounds = modCfg.resolvedTabataRounds()
                    (rounds * modCfg.resolvedTabataWork() + (rounds - 1).coerceAtLeast(0) * modCfg.resolvedTabataRest())
                        .coerceAtLeast(5)
                }
                ExerciseKind.EMOM -> (modCfg.resolvedEmomRounds() * modCfg.resolvedEmomInterval()).coerceAtLeast(5)
                ExerciseKind.AMRAP -> modCfg.resolvedAmrapDuration().coerceAtLeast(10)
                ExerciseKind.ISOMETRIC_HOLD -> (set.timeSeconds ?: set.targetTimeSeconds ?: modCfg.resolvedHoldTarget()).coerceAtLeast(5)
                ExerciseKind.TEMPO -> {
                    val targetReps = (set.reps ?: set.targetReps ?: 10).coerceAtLeast(1)
                    val secPerRep = modCfg.resolvedTempoQuad().sum().coerceAtLeast(1)
                    (targetReps * secPerRep).coerceAtLeast(5)
                }
                else -> if (effKind.requiresTime) {
                    (set.timeSeconds ?: set.targetTimeSeconds ?: 30).coerceAtLeast(5)
                } else {
                    val targetReps = (set.reps ?: set.targetReps ?: 10).coerceAtLeast(1)
                    (targetReps * settings.autoSecondsPerRep.coerceIn(1, 10)).coerceAtLeast(5)
                }
            }
            _uiState.value = AutoRunnerUiState(
                isActive = true,
                phase = AutoRunnerPhase.WORK,
                paused = false,
                currentEntryId = entry.id,
                currentSetId = set.id,
                exerciseName = entry.exerciseNameSnapshot + sideText,
                setNumber = set.position + 1,
                totalSetsInExercise = targetRef.entryWithSets.sets.size,
                setTargetLabel = targetLabel.display,
                remainingSeconds = workSec,
                totalSeconds = workSec,
                nextUpLabel = nextLabel,
                hasPrevSet = hasPrevSet,
                hasNextSet = hasNextSet,
            )
            alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
            if (settings.autoVoiceCues) {
                voiceCuePlayer.speak(SpeechScripts.go(es), locale = speechLocale)
            }

            countdownSeconds(
                seconds = workSec,
                playFinalTicks = settings.autoCountdownCues,
                settings = settings,
                onTick = { rem -> _uiState.update { it.copy(remainingSeconds = rem) } },
            )
            if (!coroutineContext.isActive) return

            // Mark set complete (never un-complete if already marked done via jump-back)
            val outcome = workoutEngine.toggleSetCompletion(
                sessionId = active.session.id,
                entryId = entry.id,
                setId = set.id,
                forceCompleteOnly = true,
            )
            alertPlayer.playTapHaptic(settings.vibrationEnabled)

            val updatedSession = workoutRepo.getActiveSession()
            val hasMoreWork = updatedSession?.entries?.any { e -> e.sets.any { !it.isCompleted } } == true
            if (!hasMoreWork) {
                alertPlayer.playRestComplete(settings.soundEnabled, settings.vibrationEnabled)
                if (settings.autoVoiceCues) {
                    voiceCuePlayer.speak(SpeechScripts.workoutComplete(es), locale = speechLocale)
                }
                _uiState.value = AutoRunnerUiState(
                    isActive = true,
                    phase = AutoRunnerPhase.FINISHED,
                    exerciseName = active.session.routineNameSnapshot.ifBlank {
                        SpeechScripts.defaultWorkoutTitle(es)
                    },
                )
                return
            }

            // 3. Self-contained wall-clock REST phase (honors WorkoutEngine rules for timed blocks, circuits, supersets)
            val restSec = outcome?.startRestSeconds ?: 0

            if (restSec > 0) {
                _uiState.value = AutoRunnerUiState(
                    isActive = true,
                    phase = AutoRunnerPhase.REST,
                    paused = false,
                    currentEntryId = entry.id,
                    currentSetId = set.id,
                    exerciseName = entry.exerciseNameSnapshot,
                    setNumber = set.position + 1,
                    totalSetsInExercise = targetRef.entryWithSets.sets.size,
                    setTargetLabel = SpeechScripts.restLabel(es),
                    remainingSeconds = restSec,
                    totalSeconds = restSec,
                    nextUpLabel = nextLabel,
                    hasPrevSet = hasPrevSet,
                    hasNextSet = hasNextSet,
                )
                if (settings.autoVoiceCues) {
                    voiceCuePlayer.speak(
                        SpeechScripts.restSecondsNext(es, restSec, nextLabel),
                        locale = speechLocale,
                    )
                }

                val skipped = countdownSeconds(
                    seconds = restSec,
                    playFinalTicks = settings.autoCountdownCues,
                    settings = settings,
                    onTick = { rem -> _uiState.update { it.copy(remainingSeconds = rem) } },
                )
                if (!coroutineContext.isActive) return
                if (!skipped) {
                    alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
                }
            }
        }
    }

    private suspend fun countdownSeconds(
        seconds: Int,
        playFinalTicks: Boolean,
        settings: AppSettings,
        onTick: (Int) -> Unit,
    ): Boolean {
        if (seconds <= 0) return false
        var remainingMs = seconds * 1000L
        var deadlineMs = System.currentTimeMillis() + remainingMs
        var wasPaused = _uiState.value.paused
        var lastDisplayedSec = -1
        var lastTickSec = -1
        skipSignal = false

        while (remainingMs > 0L && !skipSignal && coroutineContext.isActive) {
            val paused = _uiState.value.paused
            if (paused) {
                if (!wasPaused) {
                    remainingMs = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(0L)
                    wasPaused = true
                }
                delay(60L)
                continue
            }
            if (wasPaused) {
                deadlineMs = System.currentTimeMillis() + remainingMs
                wasPaused = false
            }
            remainingMs = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(0L)
            val remSec = ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(0)
            if (remSec != lastDisplayedSec) {
                lastDisplayedSec = remSec
                onTick(remSec)
                val finalTickMax = settings.finalCountdownTickSeconds.coerceIn(0, 10)
                if (playFinalTicks && finalTickMax > 0 && remSec in 1..finalTickMax && remSec != lastTickSec) {
                    lastTickSec = remSec
                    alertPlayer.playCountdownTick(settings.soundEnabled, settings.vibrationEnabled)
                }
            }
            if (remainingMs <= 0L) break
            delay(minOf(100L, remainingMs))
        }
        val wasSkipped = skipSignal
        skipSignal = false
        return wasSkipped
    }

    private data class FlatSetRef(
        val entryWithSets: SessionEntryWithSets,
        val set: LoggedSet,
    )

    private fun flattenSets(session: WorkoutSessionWithDetails): List<FlatSetRef> =
        session.entries.flatMap { e -> e.sets.map { s -> FlatSetRef(e, s) } }

    private fun findNextAfter(flat: List<FlatSetRef>, currentSetId: String): FlatSetRef? {
        val cur = flat.firstOrNull { it.set.id == currentSetId }
        if (cur != null && !cur.set.isCompleted && cur.entryWithSets.entry.unilateralSnapshot && !cur.set.isHalfCompleted) {
            return cur
        }
        val idx = flat.indexOfFirst { it.set.id == currentSetId }
        if (idx < 0) return flat.firstOrNull { !it.set.isCompleted }
        return flat.drop(idx + 1).firstOrNull { !it.set.isCompleted }
            ?: flat.firstOrNull { !it.set.isCompleted && it.set.id != currentSetId }
    }

    private data class TargetText(val display: String, val speech: String)

    private fun formatTargetSpeechAndLabel(
        set: LoggedSet,
        entry: SessionEntry,
        settings: AppSettings,
        es: Boolean,
    ): TargetText {
        val kind = entry.effectiveKind
        val cfg = entry.resolvedModalityConfig()
        when (kind) {
            ExerciseKind.TABATA -> {
                val w = cfg.resolvedTabataWork()
                val r = cfg.resolvedTabataRest()
                val rounds = cfg.resolvedTabataRounds()
                val display = "Tabata ${rounds}×${w}s/${r}s"
                val speech = if (es) "Tábata, $rounds rondas" else "Tabata, $rounds rounds"
                return TargetText(display, speech)
            }
            ExerciseKind.EMOM -> {
                val rounds = cfg.resolvedEmomRounds()
                val interval = cfg.resolvedEmomInterval()
                val reps = cfg.resolvedEmomTargetReps()
                val display = "EMOM ${rounds}×${interval}s · $reps reps"
                val speech = if (es) "EMOM, $rounds rondas de $reps repeticiones" else "EMOM, $rounds rounds of $reps reps"
                return TargetText(display, speech)
            }
            ExerciseKind.AMRAP -> {
                val mins = (cfg.resolvedAmrapDuration() / 60).coerceAtLeast(1)
                val display = "AMRAP $mins min"
                val speech = if (es) "AMRAP, $mins minutos" else "AMRAP, $mins minutes"
                return TargetText(display, speech)
            }
            ExerciseKind.ISOMETRIC_HOLD -> {
                val holdSec = set.timeSeconds ?: set.targetTimeSeconds ?: cfg.resolvedHoldTarget()
                val display = "Hold ${holdSec}s"
                val speech = SpeechScripts.secondsSpeech(es, holdSec)
                return TargetText(display, speech)
            }
            else -> Unit
        }
        val w = set.weightKg ?: set.targetWeightKg
        val r = set.reps ?: set.targetReps
        val t = set.timeSeconds ?: set.targetTimeSeconds
        val d = set.distanceMeters ?: set.targetDistanceMeters

        val parts = mutableListOf<String>()
        val speechParts = mutableListOf<String>()
        if ((kind.requiresWeight || (kind.allowsOptionalWeight && w != null)) && w != null) {
            val formatted = UnitConverter.formatWeight(w, settings.weightUnit)
            parts += if (kind.isAssisted) {
                if (es) "$formatted asist." else "$formatted assist"
            } else formatted
            speechParts += formatted
        }
        if (kind.requiresReps && r != null) {
            parts += SpeechScripts.repsTargetLabel(es, r)
            speechParts += SpeechScripts.repsTargetLabel(es, r)
        }
        if (kind == ExerciseKind.TEMPO) {
            parts += "Tempo ${cfg.tempoNotation()}"
        }
        if (kind.requiresTime && t != null) {
            parts += "${t}s"
            speechParts += SpeechScripts.secondsSpeech(es, t)
        }
        if (kind.requiresDistance && d != null) {
            parts += UnitConverter.formatDistanceMeters(d)
            speechParts += UnitConverter.formatDistanceMeters(d)
        }
        val display = parts.joinToString(" × ").ifBlank { SpeechScripts.workingSetLabel(es) }
        val speech = speechParts.joinToString(", ")
        return TargetText(display, speech)
    }
}
