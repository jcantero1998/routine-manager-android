package com.forge.workout.domain.workout

import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.data.repository.WorkoutRepository
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.ModalityConfig
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.timer.TabataPhase
import com.forge.workout.domain.util.SpeechScripts
import com.forge.workout.service.AlertPlayer
import com.forge.workout.service.VoiceCuePlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class WorkoutTabataState(
    val entryId: String? = null,
    val entryName: String = "",
    val phase: TabataPhase = TabataPhase.IDLE,
    val paused: Boolean = false,
    val workSeconds: Int = 20,
    val restSeconds: Int = 10,
    val totalRounds: Int = 8,
    val currentRound: Int = 1,
    val phaseRemainingMs: Long = 0L,
    val phaseTotalMs: Long = 0L,
) {
    val isRunning: Boolean
        get() = !paused && (phase == TabataPhase.PREP || phase == TabataPhase.WORK || phase == TabataPhase.REST)

    val isActiveOrPaused: Boolean
        get() = entryId != null && phase != TabataPhase.IDLE && phase != TabataPhase.DONE
}

enum class ModalityRunnerPhase {
    IDLE,
    PREP,
    ACTIVE,
    REST,
    MINI_SET_PROMPT,
    DONE,
}

data class WorkoutModalityRunnerState(
    val entryId: String? = null,
    val entryName: String = "",
    val kind: ExerciseKind? = null,
    val phase: ModalityRunnerPhase = ModalityRunnerPhase.IDLE,
    val paused: Boolean = false,
    val currentRound: Int = 1,
    val totalRounds: Int = 1,
    val phaseRemainingMs: Long = 0L,
    val phaseTotalMs: Long = 0L,
    val elapsedMs: Long = 0L,
    val targetReps: Int = 0,
    val loggedRepsTotal: Int = 0,
    val amrapRounds: Int = 0,
    val restPauseChain: List<Int> = emptyList(),
    val restPauseThreshold: Int = 3,
    val tempoPhaseIndex: Int = 0,
    val tempoQuad: List<Int> = listOf(3, 1, 1, 0),
    val tempoRepCount: Int = 0,
    val circuitStationWorkSec: Int? = null,
) {
    val isRunning: Boolean
        get() = !paused && (phase == ModalityRunnerPhase.PREP || phase == ModalityRunnerPhase.ACTIVE || phase == ModalityRunnerPhase.REST)

    val isActiveOrPaused: Boolean
        get() = entryId != null && phase != ModalityRunnerPhase.IDLE && phase != ModalityRunnerPhase.DONE
}

data class ModalityAutoCompletedEvent(
    val entryId: String,
    val setId: String,
    val nextEntryIndex: Int?,
    val entryAllDone: Boolean,
)

interface ModalityNotificationBridge {
    fun showRunning(
        title: String,
        subtitle: String,
        phaseEndsAtEpochMs: Long,
        language: AppLanguage,
    )

    fun showPaused(
        title: String,
        remainingSeconds: Int,
        language: AppLanguage,
    )

    fun cancel()
}

class WorkoutModalityRunnerController(
    private val workoutRepo: WorkoutRepository,
    private val workoutEngine: WorkoutEngine,
    private val restTimerController: RestTimerController,
    private val settingsRepo: SettingsRepository,
    private val alertPlayer: AlertPlayer,
    private val voiceCuePlayer: VoiceCuePlayer,
    private val notificationBridge: ModalityNotificationBridge,
    private val formatBlockOrSetLabel: (isTimedBlock: Boolean, position: Int, language: AppLanguage) -> String,
    private val scope: CoroutineScope,
) {
    private val mutationMutex = Mutex()
    private val _tabataState = MutableStateFlow(WorkoutTabataState())
    val tabataState: StateFlow<WorkoutTabataState> = _tabataState.asStateFlow()

    private val _modalityRunnerState = MutableStateFlow(WorkoutModalityRunnerState())
    val modalityRunnerState: StateFlow<WorkoutModalityRunnerState> = _modalityRunnerState.asStateFlow()

    private val _autoCompletedEvents = MutableSharedFlow<ModalityAutoCompletedEvent>(extraBufferCapacity = 4)
    val autoCompletedEvents: SharedFlow<ModalityAutoCompletedEvent> = _autoCompletedEvents.asSharedFlow()

    @Volatile
    private var latestSettings: AppSettings = AppSettings()

    private var tabataTickerJob: Job? = null
    private var tabataPhaseEndMs: Long = 0L
    private var tabataLastTickSec: Int = -1
    private var tabataTargetSetId: String? = null

    private var modalityTickerJob: Job? = null
    private var modalityPhaseEndMs: Long = 0L
    private var modalityStartedAtMs: Long = 0L
    private var modalityLastTickSec: Int = -1
    private var modalityTargetSetId: String? = null
    private var modalityHalfwaySpoken: Boolean = false
    private var modalityConfigSnapshot: ModalityConfig = ModalityConfig()
    private var modalityEntryName: String = ""

    init {
        settingsRepo.settingsFlow
            .onEach { settings ->
                latestSettings = settings
                if (!settings.showRestCountdownNotification) {
                    notificationBridge.cancel()
                }
            }
            .launchIn(scope)
    }

    fun syncTabataConfigIfIdle(entryId: String, workSeconds: Int?, restSeconds: Int?, rounds: Int?) {
        if (workSeconds == null || rounds == null) {
            if (_tabataState.value.entryId == entryId) {
                resetWorkoutTabata()
            }
            return
        }
        val cur = _tabataState.value
        if (cur.entryId == entryId && (cur.phase == TabataPhase.IDLE || cur.phase == TabataPhase.DONE)) {
            _tabataState.value = cur.copy(
                workSeconds = workSeconds.coerceIn(5, 600),
                restSeconds = (restSeconds ?: 10).coerceIn(0, 600),
                totalRounds = rounds.coerceIn(1, 50),
            )
        }
    }

    fun resetForEntry(entryId: String) {
        if (_tabataState.value.entryId == entryId) {
            resetWorkoutTabata()
        }
        if (_modalityRunnerState.value.entryId == entryId) {
            resetModalityRunner()
        }
    }

    fun resetAll() {
        resetWorkoutTabata()
        resetModalityRunner()
    }

    // -------------------------------------------------------------------------
    // Tabata
    // -------------------------------------------------------------------------

    fun startWorkoutTabata(
        entry: SessionEntryWithSets,
        targetSetId: String?,
        workSeconds: Int,
        restSeconds: Int,
        rounds: Int,
    ) {
        val cleanWork = workSeconds.coerceIn(5, 600)
        val cleanRest = restSeconds.coerceIn(0, 600)
        val cleanRounds = rounds.coerceIn(1, 50)
        val settings = latestSettings
        val now = System.currentTimeMillis()
        val prepSec = settings.prepCountdownSeconds.coerceIn(0, 60)
        val es = SpeechScripts.isSpanish(settings.language)
        val speechLocale = SpeechScripts.targetLocale(settings.language)

        tabataTargetSetId = targetSetId
        tabataLastTickSec = -1
        if (prepSec > 0) {
            val prepMs = prepSec * 1000L
            tabataPhaseEndMs = now + prepMs
            _tabataState.value = WorkoutTabataState(
                entryId = entry.entry.id,
                entryName = entry.entry.exerciseNameSnapshot,
                phase = TabataPhase.PREP,
                paused = false,
                workSeconds = cleanWork,
                restSeconds = cleanRest,
                totalRounds = cleanRounds,
                currentRound = 1,
                phaseRemainingMs = prepMs,
                phaseTotalMs = prepMs,
            )
            alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
            if (settings.autoVoiceCues) {
                voiceCuePlayer.speak(SpeechScripts.tabataPrep(es, cleanRounds), locale = speechLocale)
            }
        } else {
            val workMs = cleanWork * 1000L
            tabataPhaseEndMs = now + workMs
            _tabataState.value = WorkoutTabataState(
                entryId = entry.entry.id,
                entryName = entry.entry.exerciseNameSnapshot,
                phase = TabataPhase.WORK,
                paused = false,
                workSeconds = cleanWork,
                restSeconds = cleanRest,
                totalRounds = cleanRounds,
                currentRound = 1,
                phaseRemainingMs = workMs,
                phaseTotalMs = workMs,
            )
            alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
            if (settings.autoVoiceCues) {
                voiceCuePlayer.speak(
                    SpeechScripts.tabataRoundWork(es, 1, cleanRounds),
                    locale = speechLocale,
                )
            }
        }
        publishTabataNotification(_tabataState.value, settings)
        ensureTabataTicker()
    }

    fun pauseWorkoutTabata() {
        val cur = _tabataState.value
        if (cur.paused || cur.phase == TabataPhase.IDLE || cur.phase == TabataPhase.DONE) return
        val rem = (tabataPhaseEndMs - System.currentTimeMillis()).coerceAtLeast(0L)
        val pausedState = cur.copy(paused = true, phaseRemainingMs = rem)
        _tabataState.value = pausedState
        tabataTickerJob?.cancel()
        publishTabataNotification(pausedState, latestSettings)
    }

    fun resumeWorkoutTabata() {
        val cur = _tabataState.value
        if (!cur.paused) return
        tabataPhaseEndMs = System.currentTimeMillis() + cur.phaseRemainingMs
        val resumed = cur.copy(paused = false)
        _tabataState.value = resumed
        publishTabataNotification(resumed, latestSettings)
        ensureTabataTicker()
    }

    fun skipWorkoutTabataPhase() {
        advanceWorkoutTabataPhase(System.currentTimeMillis())
    }

    fun resetWorkoutTabata() {
        tabataTickerJob?.cancel()
        tabataTargetSetId = null
        tabataLastTickSec = -1
        _tabataState.value = WorkoutTabataState()
        syncNotificationAfterClear()
    }

    private fun ensureTabataTicker() {
        tabataTickerJob?.cancel()
        tabataTickerJob = scope.launch {
            while (true) {
                val cur = _tabataState.value
                if (cur.paused || cur.phase == TabataPhase.IDLE || cur.phase == TabataPhase.DONE) {
                    break
                }
                val now = System.currentTimeMillis()
                val rem = (tabataPhaseEndMs - now).coerceAtLeast(0L)
                val sec = ((rem + 999L) / 1000L).toInt()
                val settings = latestSettings
                if (sec in 1..3 && sec != tabataLastTickSec) {
                    tabataLastTickSec = sec
                    alertPlayer.playCountdownTick(settings.soundEnabled, settings.vibrationEnabled)
                }
                if (rem <= 0L) {
                    advanceWorkoutTabataPhase(now)
                } else {
                    _tabataState.value = cur.copy(phaseRemainingMs = rem)
                }
                delay(50L)
            }
        }
    }

    private fun advanceWorkoutTabataPhase(now: Long) {
        val cur = _tabataState.value
        val settings = latestSettings
        val es = SpeechScripts.isSpanish(settings.language)
        val speechLocale = SpeechScripts.targetLocale(settings.language)
        tabataLastTickSec = -1

        when (cur.phase) {
            TabataPhase.PREP -> {
                val workMs = cur.workSeconds * 1000L
                tabataPhaseEndMs = now + workMs
                _tabataState.value = cur.copy(
                    phase = TabataPhase.WORK,
                    paused = false,
                    currentRound = 1,
                    phaseRemainingMs = workMs,
                    phaseTotalMs = workMs,
                )
                alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
                if (settings.autoVoiceCues) {
                    voiceCuePlayer.speak(
                        SpeechScripts.tabataRoundWork(es, 1, cur.totalRounds),
                        locale = speechLocale,
                    )
                }
                publishTabataNotification(_tabataState.value, settings)
            }
            TabataPhase.WORK -> {
                if (cur.currentRound >= cur.totalRounds) {
                    tabataTickerJob?.cancel()
                    _tabataState.value = cur.copy(
                        phase = TabataPhase.DONE,
                        paused = false,
                        phaseRemainingMs = 0L,
                    )
                    syncNotificationAfterClear()
                    alertPlayer.playRestComplete(settings.soundEnabled, settings.vibrationEnabled)
                    if (settings.autoVoiceCues) {
                        voiceCuePlayer.speak(SpeechScripts.tabataComplete(es), locale = speechLocale)
                    }
                    autoCompleteTabataSet(cur)
                } else if (cur.restSeconds > 0) {
                    val restMs = cur.restSeconds * 1000L
                    tabataPhaseEndMs = now + restMs
                    _tabataState.value = cur.copy(
                        phase = TabataPhase.REST,
                        paused = false,
                        phaseRemainingMs = restMs,
                        phaseTotalMs = restMs,
                    )
                    alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
                    if (settings.autoVoiceCues) {
                        voiceCuePlayer.speak(SpeechScripts.tabataRest(es), locale = speechLocale)
                    }
                    publishTabataNotification(_tabataState.value, settings)
                } else {
                    val nextRound = cur.currentRound + 1
                    val workMs = cur.workSeconds * 1000L
                    tabataPhaseEndMs = now + workMs
                    _tabataState.value = cur.copy(
                        phase = TabataPhase.WORK,
                        paused = false,
                        currentRound = nextRound,
                        phaseRemainingMs = workMs,
                        phaseTotalMs = workMs,
                    )
                    alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
                    if (settings.autoVoiceCues) {
                        voiceCuePlayer.speak(
                            SpeechScripts.tabataRoundWork(es, nextRound, cur.totalRounds),
                            locale = speechLocale,
                        )
                    }
                    publishTabataNotification(_tabataState.value, settings)
                }
            }
            TabataPhase.REST -> {
                val nextRound = cur.currentRound + 1
                val workMs = cur.workSeconds * 1000L
                tabataPhaseEndMs = now + workMs
                _tabataState.value = cur.copy(
                    phase = TabataPhase.WORK,
                    paused = false,
                    currentRound = nextRound,
                    phaseRemainingMs = workMs,
                    phaseTotalMs = workMs,
                )
                alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
                if (settings.autoVoiceCues) {
                    voiceCuePlayer.speak(
                        SpeechScripts.tabataRoundWork(es, nextRound, cur.totalRounds),
                        locale = speechLocale,
                    )
                }
                publishTabataNotification(_tabataState.value, settings)
            }
            else -> Unit
        }
    }

    private fun autoCompleteTabataSet(completedTabata: WorkoutTabataState) {
        val entryId = completedTabata.entryId ?: return
        val totalWorkSec = (completedTabata.totalRounds * completedTabata.workSeconds).coerceAtLeast(1)
        val targetSetId = tabataTargetSetId
        autoCompleteModalitySet(
            entryId = entryId,
            targetSetId = targetSetId,
            timeSeconds = totalWorkSec,
        )
    }

    // -------------------------------------------------------------------------
    // EMOM / AMRAP / Hold / Rest-Pause / Tempo / Circuit Station Clock
    // -------------------------------------------------------------------------

    fun startEmom(entry: SessionEntryWithSets, targetSetId: String?, config: ModalityConfig) {
        val intervalSec = config.resolvedEmomInterval()
        val rounds = config.resolvedEmomRounds()
        val targetReps = config.resolvedEmomTargetReps()
        val settings = latestSettings
        val now = System.currentTimeMillis()
        val prepSec = settings.prepCountdownSeconds.coerceIn(0, 60)
        val es = SpeechScripts.isSpanish(settings.language)
        val speechLocale = SpeechScripts.targetLocale(settings.language)

        modalityTargetSetId = targetSetId
        modalityLastTickSec = -1
        modalityConfigSnapshot = config
        modalityEntryName = entry.entry.exerciseNameSnapshot
        modalityHalfwaySpoken = false

        if (prepSec > 0) {
            val prepMs = prepSec * 1000L
            modalityPhaseEndMs = now + prepMs
            modalityStartedAtMs = now
            _modalityRunnerState.value = WorkoutModalityRunnerState(
                entryId = entry.entry.id,
                entryName = modalityEntryName,
                kind = ExerciseKind.EMOM,
                phase = ModalityRunnerPhase.PREP,
                currentRound = 1,
                totalRounds = rounds,
                phaseRemainingMs = prepMs,
                phaseTotalMs = prepMs,
                targetReps = targetReps,
            )
            alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
            if (settings.autoVoiceCues) {
                voiceCuePlayer.speak(SpeechScripts.emomPrep(es, rounds), locale = speechLocale)
            }
        } else {
            val intervalMs = intervalSec * 1000L
            modalityPhaseEndMs = now + intervalMs
            modalityStartedAtMs = now
            _modalityRunnerState.value = WorkoutModalityRunnerState(
                entryId = entry.entry.id,
                entryName = modalityEntryName,
                kind = ExerciseKind.EMOM,
                phase = ModalityRunnerPhase.ACTIVE,
                currentRound = 1,
                totalRounds = rounds,
                phaseRemainingMs = intervalMs,
                phaseTotalMs = intervalMs,
                targetReps = targetReps,
            )
            alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
            if (settings.autoVoiceCues) {
                voiceCuePlayer.speak(
                    SpeechScripts.emomIntervalStart(es, 1, rounds, targetReps),
                    locale = speechLocale,
                )
            }
        }
        publishModalityNotification(_modalityRunnerState.value, settings)
        ensureModalityTicker()
    }

    fun markEmomIntervalDone() {
        val cur = _modalityRunnerState.value
        if (cur.kind != ExerciseKind.EMOM || cur.phase != ModalityRunnerPhase.ACTIVE) return
        val settings = latestSettings
        alertPlayer.playTapHaptic(settings.vibrationEnabled)
        val updated = cur.copy(
            phase = ModalityRunnerPhase.REST,
            loggedRepsTotal = cur.loggedRepsTotal + cur.targetReps,
        )
        _modalityRunnerState.value = updated
        publishModalityNotification(updated, settings)
    }

    fun startAmrap(entry: SessionEntryWithSets, targetSetId: String?, config: ModalityConfig) {
        val durSec = config.resolvedAmrapDuration()
        val settings = latestSettings
        val now = System.currentTimeMillis()
        val prepSec = settings.prepCountdownSeconds.coerceIn(0, 60)
        val es = SpeechScripts.isSpanish(settings.language)
        val speechLocale = SpeechScripts.targetLocale(settings.language)

        modalityTargetSetId = targetSetId
        modalityLastTickSec = -1
        modalityConfigSnapshot = config
        modalityEntryName = entry.entry.exerciseNameSnapshot
        modalityHalfwaySpoken = false

        if (prepSec > 0) {
            val prepMs = prepSec * 1000L
            modalityPhaseEndMs = now + prepMs
            modalityStartedAtMs = now
            _modalityRunnerState.value = WorkoutModalityRunnerState(
                entryId = entry.entry.id,
                entryName = modalityEntryName,
                kind = ExerciseKind.AMRAP,
                phase = ModalityRunnerPhase.PREP,
                phaseRemainingMs = prepMs,
                phaseTotalMs = prepMs,
            )
            alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
            if (settings.autoVoiceCues) {
                voiceCuePlayer.speak(
                    SpeechScripts.amrapPrep(es, (durSec / 60).coerceAtLeast(1)),
                    locale = speechLocale,
                )
            }
        } else {
            val durMs = durSec * 1000L
            modalityPhaseEndMs = now + durMs
            modalityStartedAtMs = now
            _modalityRunnerState.value = WorkoutModalityRunnerState(
                entryId = entry.entry.id,
                entryName = modalityEntryName,
                kind = ExerciseKind.AMRAP,
                phase = ModalityRunnerPhase.ACTIVE,
                phaseRemainingMs = durMs,
                phaseTotalMs = durMs,
            )
            alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
        }
        publishModalityNotification(_modalityRunnerState.value, settings)
        ensureModalityTicker()
    }

    fun incrementAmrapRound() {
        val cur = _modalityRunnerState.value
        if (cur.kind != ExerciseKind.AMRAP || cur.phase == ModalityRunnerPhase.IDLE || cur.phase == ModalityRunnerPhase.DONE) return
        alertPlayer.playTapHaptic(latestSettings.vibrationEnabled)
        val updated = cur.copy(amrapRounds = cur.amrapRounds + 1)
        _modalityRunnerState.value = updated
        publishModalityNotification(updated, latestSettings)
    }

    fun decrementAmrapRound() {
        val cur = _modalityRunnerState.value
        if (cur.kind != ExerciseKind.AMRAP || cur.phase == ModalityRunnerPhase.IDLE || cur.phase == ModalityRunnerPhase.DONE) return
        alertPlayer.playTapHaptic(latestSettings.vibrationEnabled)
        val updated = cur.copy(amrapRounds = (cur.amrapRounds - 1).coerceAtLeast(0))
        _modalityRunnerState.value = updated
        publishModalityNotification(updated, latestSettings)
    }

    fun finishAmrapEarly() {
        val cur = _modalityRunnerState.value
        if (cur.kind != ExerciseKind.AMRAP || cur.phase == ModalityRunnerPhase.IDLE) return
        val settings = latestSettings
        val es = SpeechScripts.isSpanish(settings.language)
        val speechLocale = SpeechScripts.targetLocale(settings.language)
        val elapsedSec = if (cur.phase == ModalityRunnerPhase.ACTIVE) {
            ((cur.phaseTotalMs - cur.phaseRemainingMs) / 1000L).toInt().coerceAtLeast(1)
        } else {
            1
        }
        modalityTickerJob?.cancel()
        _modalityRunnerState.value = cur.copy(
            phase = ModalityRunnerPhase.DONE,
            paused = false,
            phaseRemainingMs = 0L,
        )
        syncNotificationAfterClear()
        alertPlayer.playRestComplete(settings.soundEnabled, settings.vibrationEnabled)
        if (settings.autoVoiceCues) {
            voiceCuePlayer.speak(
                SpeechScripts.amrapComplete(es, cur.amrapRounds),
                locale = speechLocale,
            )
        }
        autoCompleteModalitySet(
            entryId = cur.entryId,
            targetSetId = modalityTargetSetId,
            reps = cur.amrapRounds,
            timeSeconds = elapsedSec,
        )
    }

    fun startHold(entry: SessionEntryWithSets, targetSetId: String?, config: ModalityConfig) {
        val targetSec = config.resolvedHoldTarget()
        val prepSec = config.resolvedHoldPrep()
        val settings = latestSettings
        val now = System.currentTimeMillis()
        val es = SpeechScripts.isSpanish(settings.language)
        val speechLocale = SpeechScripts.targetLocale(settings.language)

        modalityTargetSetId = targetSetId
        modalityLastTickSec = -1
        modalityConfigSnapshot = config
        modalityEntryName = entry.entry.exerciseNameSnapshot
        modalityHalfwaySpoken = false

        if (prepSec > 0) {
            val prepMs = prepSec * 1000L
            modalityPhaseEndMs = now + prepMs
            modalityStartedAtMs = now
            _modalityRunnerState.value = WorkoutModalityRunnerState(
                entryId = entry.entry.id,
                entryName = modalityEntryName,
                kind = ExerciseKind.ISOMETRIC_HOLD,
                phase = ModalityRunnerPhase.PREP,
                phaseRemainingMs = prepMs,
                phaseTotalMs = prepMs,
            )
            alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
            if (settings.autoVoiceCues) {
                voiceCuePlayer.speak(SpeechScripts.holdPrep(es), locale = speechLocale)
            }
        } else {
            val holdMs = targetSec * 1000L
            modalityPhaseEndMs = now + holdMs
            modalityStartedAtMs = now
            _modalityRunnerState.value = WorkoutModalityRunnerState(
                entryId = entry.entry.id,
                entryName = modalityEntryName,
                kind = ExerciseKind.ISOMETRIC_HOLD,
                phase = ModalityRunnerPhase.ACTIVE,
                phaseRemainingMs = holdMs,
                phaseTotalMs = holdMs,
            )
            alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
            if (settings.autoVoiceCues) {
                voiceCuePlayer.speak(SpeechScripts.holdStart(es, targetSec), locale = speechLocale)
            }
        }
        publishModalityNotification(_modalityRunnerState.value, settings)
        ensureModalityTicker()
    }

    fun stopHoldAndLog() {
        val cur = _modalityRunnerState.value
        if (cur.kind != ExerciseKind.ISOMETRIC_HOLD || cur.phase != ModalityRunnerPhase.ACTIVE) return
        val settings = latestSettings
        val es = SpeechScripts.isSpanish(settings.language)
        val speechLocale = SpeechScripts.targetLocale(settings.language)
        val heldSec = ((cur.phaseTotalMs - cur.phaseRemainingMs) / 1000L).toInt().coerceAtLeast(1)
        modalityTickerJob?.cancel()
        _modalityRunnerState.value = cur.copy(
            phase = ModalityRunnerPhase.DONE,
            paused = false,
            phaseRemainingMs = 0L,
            elapsedMs = heldSec * 1000L,
        )
        syncNotificationAfterClear()
        alertPlayer.playRestComplete(settings.soundEnabled, settings.vibrationEnabled)
        if (settings.autoVoiceCues) {
            voiceCuePlayer.speak(SpeechScripts.holdComplete(es), locale = speechLocale)
        }
        autoCompleteModalitySet(
            entryId = cur.entryId,
            targetSetId = modalityTargetSetId,
            timeSeconds = heldSec,
        )
    }

    fun startRestPauseMiniRest(
        entry: SessionEntryWithSets,
        targetSetId: String?,
        activationReps: Int,
        config: ModalityConfig,
    ) {
        val miniRestSec = config.resolvedRestPauseMiniRest()
        val maxMiniSets = config.resolvedRestPauseTargetMiniSets()
        val threshold = config.resolvedRestPauseRepThreshold()
        val settings = latestSettings
        val now = System.currentTimeMillis()
        val es = SpeechScripts.isSpanish(settings.language)
        val speechLocale = SpeechScripts.targetLocale(settings.language)

        modalityTargetSetId = targetSetId
        modalityLastTickSec = -1
        modalityConfigSnapshot = config
        modalityEntryName = entry.entry.exerciseNameSnapshot

        val restMs = miniRestSec * 1000L
        modalityPhaseEndMs = now + restMs
        modalityStartedAtMs = now
        _modalityRunnerState.value = WorkoutModalityRunnerState(
            entryId = entry.entry.id,
            entryName = modalityEntryName,
            kind = ExerciseKind.REST_PAUSE,
            phase = ModalityRunnerPhase.REST,
            currentRound = 1,
            totalRounds = maxMiniSets,
            phaseRemainingMs = restMs,
            phaseTotalMs = restMs,
            restPauseChain = listOf(activationReps.coerceAtLeast(1)),
            restPauseThreshold = threshold,
        )
        alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
        if (settings.autoVoiceCues) {
            voiceCuePlayer.speak(SpeechScripts.restPauseMiniRest(es, miniRestSec), locale = speechLocale)
        }
        publishModalityNotification(_modalityRunnerState.value, settings)
        ensureModalityTicker()
    }

    fun submitRestPauseMiniSet(reps: Int) {
        val cur = _modalityRunnerState.value
        if (cur.kind != ExerciseKind.REST_PAUSE || cur.phase != ModalityRunnerPhase.MINI_SET_PROMPT) return
        val cleanReps = reps.coerceAtLeast(0)
        val nextChain = cur.restPauseChain + cleanReps
        val miniSetsLogged = nextChain.size - 1
        if (cleanReps < cur.restPauseThreshold || miniSetsLogged >= cur.totalRounds) {
            finishRestPauseChain(cur, nextChain)
        } else {
            val settings = latestSettings
            val es = SpeechScripts.isSpanish(settings.language)
            val speechLocale = SpeechScripts.targetLocale(settings.language)
            val miniRestSec = modalityConfigSnapshot.resolvedRestPauseMiniRest()
            val restMs = miniRestSec * 1000L
            modalityPhaseEndMs = System.currentTimeMillis() + restMs
            modalityLastTickSec = -1
            _modalityRunnerState.value = cur.copy(
                phase = ModalityRunnerPhase.REST,
                paused = false,
                currentRound = miniSetsLogged + 1,
                phaseRemainingMs = restMs,
                phaseTotalMs = restMs,
                restPauseChain = nextChain,
            )
            alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
            if (settings.autoVoiceCues) {
                voiceCuePlayer.speak(SpeechScripts.restPauseMiniRest(es, miniRestSec), locale = speechLocale)
            }
            publishModalityNotification(_modalityRunnerState.value, settings)
            ensureModalityTicker()
        }
    }

    fun finishRestPauseNow() {
        val cur = _modalityRunnerState.value
        if (cur.kind != ExerciseKind.REST_PAUSE) return
        finishRestPauseChain(cur, cur.restPauseChain)
    }

    private fun finishRestPauseChain(cur: WorkoutModalityRunnerState, chain: List<Int>) {
        modalityTickerJob?.cancel()
        val settings = latestSettings
        alertPlayer.playRestComplete(settings.soundEnabled, settings.vibrationEnabled)
        _modalityRunnerState.value = cur.copy(
            phase = ModalityRunnerPhase.DONE,
            paused = false,
            phaseRemainingMs = 0L,
            restPauseChain = chain,
        )
        syncNotificationAfterClear()
        val totalReps = chain.sum().coerceAtLeast(1)
        val chainNote = chain.joinToString("+")
        autoCompleteModalitySet(
            entryId = cur.entryId,
            targetSetId = modalityTargetSetId,
            reps = totalReps,
            noteSuffix = chainNote,
        )
    }

    fun startTempo(entry: SessionEntryWithSets, targetSetId: String?, config: ModalityConfig) {
        val quad = config.resolvedTempoQuad()
        val firstIdx = nextTempoPhaseIndex(quad, startFrom = 0)
        val phaseSec = quad[firstIdx].coerceAtLeast(1)
        val phaseMs = phaseSec * 1000L
        val settings = latestSettings
        val now = System.currentTimeMillis()

        modalityTargetSetId = targetSetId
        modalityLastTickSec = -1
        modalityConfigSnapshot = config
        modalityEntryName = entry.entry.exerciseNameSnapshot
        modalityPhaseEndMs = now + phaseMs
        modalityStartedAtMs = now

        _modalityRunnerState.value = WorkoutModalityRunnerState(
            entryId = entry.entry.id,
            entryName = modalityEntryName,
            kind = ExerciseKind.TEMPO,
            phase = ModalityRunnerPhase.ACTIVE,
            phaseRemainingMs = phaseMs,
            phaseTotalMs = phaseMs,
            tempoPhaseIndex = firstIdx,
            tempoQuad = quad,
            tempoRepCount = 0,
        )
        speakTempoPhaseCue(firstIdx, settings)
        ensureModalityTicker()
    }

    fun stopTempoAndLog() {
        val cur = _modalityRunnerState.value
        if (cur.kind != ExerciseKind.TEMPO || (cur.phase != ModalityRunnerPhase.ACTIVE && !cur.paused)) return
        val settings = latestSettings
        val es = SpeechScripts.isSpanish(settings.language)
        val speechLocale = SpeechScripts.targetLocale(settings.language)
        val repsLogged = cur.tempoRepCount.coerceAtLeast(1)
        val safeEntryId = cur.entryId
        val targetSetId = modalityTargetSetId
        modalityTickerJob?.cancel()
        modalityTargetSetId = null
        modalityLastTickSec = -1
        _modalityRunnerState.value = WorkoutModalityRunnerState()
        syncNotificationAfterClear()
        alertPlayer.playRestComplete(settings.soundEnabled, settings.vibrationEnabled)
        if (settings.autoVoiceCues) {
            voiceCuePlayer.speak(SpeechScripts.tempoComplete(es), locale = speechLocale)
        }
        if (safeEntryId != null) {
            scope.launch {
                val active = workoutRepo.getActiveSession() ?: return@launch
                val entryWithSets = active.entries.firstOrNull { it.entry.id == safeEntryId } ?: return@launch
                val set = (targetSetId?.let { id -> entryWithSets.sets.firstOrNull { it.id == id } }
                    ?: entryWithSets.sets.firstOrNull { !it.isCompleted }) ?: return@launch
                mutationMutex.withLock {
                    val fresh = workoutRepo.getSetById(set.id) ?: set
                    workoutEngine.updateSet(fresh.copy(reps = repsLogged))
                }
            }
        }
    }

    fun startCircuitStationClock(entry: SessionEntryWithSets, targetSetId: String?, workSeconds: Int) {
        val cleanWork = workSeconds.coerceIn(5, 600)
        val settings = latestSettings
        val now = System.currentTimeMillis()
        val prepSec = settings.prepCountdownSeconds.coerceIn(0, 60)
        val es = SpeechScripts.isSpanish(settings.language)
        val speechLocale = SpeechScripts.targetLocale(settings.language)

        modalityTargetSetId = targetSetId
        modalityLastTickSec = -1
        modalityConfigSnapshot = entry.entry.resolvedModalityConfig()
        modalityEntryName = entry.entry.exerciseNameSnapshot

        if (prepSec > 0) {
            val prepMs = prepSec * 1000L
            modalityPhaseEndMs = now + prepMs
            modalityStartedAtMs = now
            _modalityRunnerState.value = WorkoutModalityRunnerState(
                entryId = entry.entry.id,
                entryName = modalityEntryName,
                kind = null,
                phase = ModalityRunnerPhase.PREP,
                phaseRemainingMs = prepMs,
                phaseTotalMs = prepMs,
                circuitStationWorkSec = cleanWork,
            )
            alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
        } else {
            val workMs = cleanWork * 1000L
            modalityPhaseEndMs = now + workMs
            modalityStartedAtMs = now
            _modalityRunnerState.value = WorkoutModalityRunnerState(
                entryId = entry.entry.id,
                entryName = modalityEntryName,
                kind = null,
                phase = ModalityRunnerPhase.ACTIVE,
                phaseRemainingMs = workMs,
                phaseTotalMs = workMs,
                circuitStationWorkSec = cleanWork,
            )
            alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
            if (settings.autoVoiceCues) {
                voiceCuePlayer.speak(
                    SpeechScripts.circuitStationStart(es, modalityEntryName),
                    locale = speechLocale,
                )
            }
        }
        publishModalityNotification(_modalityRunnerState.value, settings)
        ensureModalityTicker()
    }

    fun pauseModalityRunner() {
        val cur = _modalityRunnerState.value
        if (!cur.isRunning) return
        val rem = (modalityPhaseEndMs - System.currentTimeMillis()).coerceAtLeast(0L)
        val pausedState = cur.copy(paused = true, phaseRemainingMs = rem)
        _modalityRunnerState.value = pausedState
        modalityTickerJob?.cancel()
        publishModalityNotification(pausedState, latestSettings)
    }

    fun resumeModalityRunner() {
        val cur = _modalityRunnerState.value
        if (!cur.paused) return
        modalityPhaseEndMs = System.currentTimeMillis() + cur.phaseRemainingMs
        val resumed = cur.copy(paused = false)
        _modalityRunnerState.value = resumed
        publishModalityNotification(resumed, latestSettings)
        ensureModalityTicker()
    }

    fun resetModalityRunner() {
        modalityTickerJob?.cancel()
        modalityTargetSetId = null
        modalityLastTickSec = -1
        modalityHalfwaySpoken = false
        _modalityRunnerState.value = WorkoutModalityRunnerState()
        syncNotificationAfterClear()
    }

    private fun ensureModalityTicker() {
        modalityTickerJob?.cancel()
        modalityTickerJob = scope.launch {
            while (true) {
                val cur = _modalityRunnerState.value
                if (!cur.isRunning) break
                val now = System.currentTimeMillis()
                val rem = (modalityPhaseEndMs - now).coerceAtLeast(0L)
                val sec = ((rem + 999L) / 1000L).toInt()
                val settings = latestSettings
                if (cur.kind == ExerciseKind.TEMPO && cur.phase == ModalityRunnerPhase.ACTIVE) {
                    if (sec != modalityLastTickSec && rem > 0L) {
                        modalityLastTickSec = sec
                        alertPlayer.playCountdownTick(settings.soundEnabled, vibrationEnabled = false)
                    }
                } else if (sec in 1..3 && sec != modalityLastTickSec) {
                    modalityLastTickSec = sec
                    alertPlayer.playCountdownTick(settings.soundEnabled, settings.vibrationEnabled)
                }
                if (cur.kind == ExerciseKind.AMRAP &&
                    cur.phase == ModalityRunnerPhase.ACTIVE &&
                    !modalityHalfwaySpoken &&
                    cur.phaseTotalMs >= 60_000L &&
                    rem <= cur.phaseTotalMs / 2L &&
                    rem > 0L
                ) {
                    modalityHalfwaySpoken = true
                    alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
                    if (settings.autoVoiceCues) {
                        voiceCuePlayer.speak(
                            SpeechScripts.amrapHalfway(SpeechScripts.isSpanish(settings.language)),
                            locale = SpeechScripts.targetLocale(settings.language),
                        )
                    }
                }
                if (rem <= 0L) {
                    advanceModalityPhase(now)
                } else {
                    _modalityRunnerState.value = cur.copy(phaseRemainingMs = rem)
                }
                delay(50L)
            }
        }
    }

    private fun advanceModalityPhase(now: Long) {
        val cur = _modalityRunnerState.value
        val settings = latestSettings
        val es = SpeechScripts.isSpanish(settings.language)
        val speechLocale = SpeechScripts.targetLocale(settings.language)
        modalityLastTickSec = -1

        if (cur.kind == null && cur.circuitStationWorkSec != null) {
            if (cur.phase == ModalityRunnerPhase.PREP) {
                val workMs = cur.circuitStationWorkSec * 1000L
                modalityPhaseEndMs = now + workMs
                _modalityRunnerState.value = cur.copy(
                    phase = ModalityRunnerPhase.ACTIVE,
                    phaseRemainingMs = workMs,
                    phaseTotalMs = workMs,
                )
                alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
                if (settings.autoVoiceCues) {
                    voiceCuePlayer.speak(
                        SpeechScripts.circuitStationStart(es, modalityEntryName),
                        locale = speechLocale,
                    )
                }
                publishModalityNotification(_modalityRunnerState.value, settings)
            } else if (cur.phase == ModalityRunnerPhase.ACTIVE) {
                modalityTickerJob?.cancel()
                _modalityRunnerState.value = cur.copy(phase = ModalityRunnerPhase.DONE, phaseRemainingMs = 0L)
                syncNotificationAfterClear()
                alertPlayer.playRestComplete(settings.soundEnabled, settings.vibrationEnabled)
                autoCompleteModalitySet(
                    entryId = cur.entryId,
                    targetSetId = modalityTargetSetId,
                    timeSeconds = cur.circuitStationWorkSec,
                )
            }
            return
        }

        when (cur.kind) {
            ExerciseKind.EMOM -> {
                val intervalSec = modalityConfigSnapshot.resolvedEmomInterval()
                val intervalMs = intervalSec * 1000L
                if (cur.phase == ModalityRunnerPhase.PREP) {
                    modalityPhaseEndMs = now + intervalMs
                    _modalityRunnerState.value = cur.copy(
                        phase = ModalityRunnerPhase.ACTIVE,
                        currentRound = 1,
                        phaseRemainingMs = intervalMs,
                        phaseTotalMs = intervalMs,
                    )
                    alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
                    if (settings.autoVoiceCues) {
                        voiceCuePlayer.speak(
                            SpeechScripts.emomIntervalStart(es, 1, cur.totalRounds, cur.targetReps),
                            locale = speechLocale,
                        )
                    }
                    publishModalityNotification(_modalityRunnerState.value, settings)
                } else if (cur.currentRound >= cur.totalRounds) {
                    modalityTickerJob?.cancel()
                    val finalReps = if (cur.phase == ModalityRunnerPhase.ACTIVE) {
                        cur.loggedRepsTotal + cur.targetReps
                    } else {
                        cur.loggedRepsTotal
                    }
                    _modalityRunnerState.value = cur.copy(
                        phase = ModalityRunnerPhase.DONE,
                        paused = false,
                        phaseRemainingMs = 0L,
                        loggedRepsTotal = finalReps,
                    )
                    syncNotificationAfterClear()
                    alertPlayer.playRestComplete(settings.soundEnabled, settings.vibrationEnabled)
                    if (settings.autoVoiceCues) {
                        voiceCuePlayer.speak(SpeechScripts.emomComplete(es), locale = speechLocale)
                    }
                    autoCompleteModalitySet(
                        entryId = cur.entryId,
                        targetSetId = modalityTargetSetId,
                        reps = finalReps.coerceAtLeast(1),
                        timeSeconds = cur.totalRounds * intervalSec,
                    )
                } else {
                    val carriedReps = if (cur.phase == ModalityRunnerPhase.ACTIVE) {
                        cur.loggedRepsTotal + cur.targetReps
                    } else {
                        cur.loggedRepsTotal
                    }
                    val nextRound = cur.currentRound + 1
                    modalityPhaseEndMs = now + intervalMs
                    _modalityRunnerState.value = cur.copy(
                        phase = ModalityRunnerPhase.ACTIVE,
                        currentRound = nextRound,
                        loggedRepsTotal = carriedReps,
                        phaseRemainingMs = intervalMs,
                        phaseTotalMs = intervalMs,
                    )
                    alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
                    if (settings.autoVoiceCues) {
                        voiceCuePlayer.speak(
                            SpeechScripts.emomIntervalStart(es, nextRound, cur.totalRounds, cur.targetReps),
                            locale = speechLocale,
                        )
                    }
                    publishModalityNotification(_modalityRunnerState.value, settings)
                }
            }
            ExerciseKind.AMRAP -> {
                if (cur.phase == ModalityRunnerPhase.PREP) {
                    val durMs = modalityConfigSnapshot.resolvedAmrapDuration() * 1000L
                    modalityPhaseEndMs = now + durMs
                    _modalityRunnerState.value = cur.copy(
                        phase = ModalityRunnerPhase.ACTIVE,
                        phaseRemainingMs = durMs,
                        phaseTotalMs = durMs,
                    )
                    alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
                    publishModalityNotification(_modalityRunnerState.value, settings)
                } else if (cur.phase == ModalityRunnerPhase.ACTIVE) {
                    modalityTickerJob?.cancel()
                    val durSec = (cur.phaseTotalMs / 1000L).toInt().coerceAtLeast(1)
                    _modalityRunnerState.value = cur.copy(
                        phase = ModalityRunnerPhase.DONE,
                        paused = false,
                        phaseRemainingMs = 0L,
                    )
                    syncNotificationAfterClear()
                    alertPlayer.playRestComplete(settings.soundEnabled, settings.vibrationEnabled)
                    if (settings.autoVoiceCues) {
                        voiceCuePlayer.speak(
                            SpeechScripts.amrapComplete(es, cur.amrapRounds),
                            locale = speechLocale,
                        )
                    }
                    autoCompleteModalitySet(
                        entryId = cur.entryId,
                        targetSetId = modalityTargetSetId,
                        reps = cur.amrapRounds,
                        timeSeconds = durSec,
                    )
                }
            }
            ExerciseKind.ISOMETRIC_HOLD -> {
                val targetSec = modalityConfigSnapshot.resolvedHoldTarget()
                if (cur.phase == ModalityRunnerPhase.PREP) {
                    val holdMs = targetSec * 1000L
                    modalityPhaseEndMs = now + holdMs
                    _modalityRunnerState.value = cur.copy(
                        phase = ModalityRunnerPhase.ACTIVE,
                        phaseRemainingMs = holdMs,
                        phaseTotalMs = holdMs,
                    )
                    alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
                    if (settings.autoVoiceCues) {
                        voiceCuePlayer.speak(SpeechScripts.holdStart(es, targetSec), locale = speechLocale)
                    }
                    publishModalityNotification(_modalityRunnerState.value, settings)
                } else if (cur.phase == ModalityRunnerPhase.ACTIVE) {
                    modalityTickerJob?.cancel()
                    _modalityRunnerState.value = cur.copy(
                        phase = ModalityRunnerPhase.DONE,
                        paused = false,
                        phaseRemainingMs = 0L,
                        elapsedMs = targetSec * 1000L,
                    )
                    syncNotificationAfterClear()
                    alertPlayer.playRestComplete(settings.soundEnabled, settings.vibrationEnabled)
                    if (settings.autoVoiceCues) {
                        voiceCuePlayer.speak(SpeechScripts.holdComplete(es), locale = speechLocale)
                    }
                    autoCompleteModalitySet(
                        entryId = cur.entryId,
                        targetSetId = modalityTargetSetId,
                        timeSeconds = targetSec,
                    )
                }
            }
            ExerciseKind.REST_PAUSE -> {
                if (cur.phase == ModalityRunnerPhase.REST) {
                    modalityTickerJob?.cancel()
                    _modalityRunnerState.value = cur.copy(
                        phase = ModalityRunnerPhase.MINI_SET_PROMPT,
                        paused = false,
                        phaseRemainingMs = 0L,
                    )
                    syncNotificationAfterClear()
                    alertPlayer.playRestComplete(settings.soundEnabled, settings.vibrationEnabled)
                    if (settings.autoVoiceCues) {
                        voiceCuePlayer.speak(
                            SpeechScripts.restPauseNextMiniSet(es, cur.restPauseChain.size),
                            locale = speechLocale,
                        )
                    }
                }
            }
            ExerciseKind.TEMPO -> {
                if (cur.phase == ModalityRunnerPhase.ACTIVE) {
                    val quad = cur.tempoQuad
                    val (nextIdx, wrapped) = nextTempoStep(quad, cur.tempoPhaseIndex)
                    val nextReps = if (wrapped) cur.tempoRepCount + 1 else cur.tempoRepCount
                    val phaseMs = quad[nextIdx].coerceAtLeast(1) * 1000L
                    modalityPhaseEndMs = now + phaseMs
                    _modalityRunnerState.value = cur.copy(
                        tempoPhaseIndex = nextIdx,
                        tempoRepCount = nextReps,
                        phaseRemainingMs = phaseMs,
                        phaseTotalMs = phaseMs,
                    )
                    speakTempoPhaseCue(nextIdx, settings)
                }
            }
            else -> Unit
        }
    }

    private fun nextTempoPhaseIndex(quad: List<Int>, startFrom: Int): Int {
        for (i in 0 until 4) {
            val idx = (startFrom + i) % 4
            if (quad.getOrElse(idx) { 0 } > 0) return idx
        }
        return 0
    }

    private fun nextTempoStep(quad: List<Int>, currentIdx: Int): Pair<Int, Boolean> {
        for (offset in 1..4) {
            val candidate = (currentIdx + offset) % 4
            val wrapped = currentIdx + offset >= 4
            if (quad.getOrElse(candidate) { 0 } > 0) {
                return candidate to wrapped
            }
        }
        return currentIdx to true
    }

    private fun speakTempoPhaseCue(phaseIndex: Int, settings: AppSettings) {
        alertPlayer.playWarningCue(settings.soundEnabled, settings.vibrationEnabled)
        if (!settings.autoVoiceCues) return
        val es = SpeechScripts.isSpanish(settings.language)
        val locale = SpeechScripts.targetLocale(settings.language)
        val text = when (phaseIndex) {
            0 -> SpeechScripts.tempoEccentric(es)
            1 -> SpeechScripts.tempoBottomPause(es)
            2 -> SpeechScripts.tempoConcentric(es)
            else -> SpeechScripts.tempoTopPause(es)
        }
        voiceCuePlayer.speak(text, locale = locale)
    }

    private fun autoCompleteModalitySet(
        entryId: String?,
        targetSetId: String?,
        reps: Int? = null,
        timeSeconds: Int? = null,
        noteSuffix: String? = null,
    ) {
        val safeEntryId = entryId ?: return
        scope.launch {
            mutationMutex.withLock {
                val active = workoutRepo.getActiveSession() ?: return@withLock
                val entryWithSets = active.entries.firstOrNull { it.entry.id == safeEntryId } ?: return@withLock
                val set = (targetSetId?.let { id -> entryWithSets.sets.firstOrNull { it.id == id } }
                    ?: entryWithSets.sets.firstOrNull { !it.isCompleted }) ?: return@withLock
                if (set.isCompleted) return@withLock

                val fresh = workoutRepo.getSetById(set.id) ?: set
                val updated = fresh.copy(
                    reps = reps ?: fresh.reps,
                    timeSeconds = timeSeconds ?: fresh.timeSeconds,
                    notes = if (noteSuffix != null && fresh.notes.isBlank()) noteSuffix else fresh.notes,
                )
                workoutEngine.updateSet(updated)

                val outcome = workoutEngine.toggleSetCompletion(
                    sessionId = active.session.id,
                    entryId = entryWithSets.entry.id,
                    setId = set.id,
                    forceCompleteOnly = true,
                ) ?: return@withLock

                val settings = settingsRepo.getSettings()
                val restSec = outcome.startRestSeconds
                if (restSec != null && restSec > 0) {
                    val label = formatBlockOrSetLabel(
                        entryWithSets.entry.effectiveKind.isTimedBlock,
                        set.position + 1,
                        settings.language,
                    )
                    restTimerController.start(
                        durationSeconds = restSec,
                        exerciseName = entryWithSets.entry.exerciseNameSnapshot,
                        setLabel = label,
                    )
                }

                val entryAllDone = entryWithSets.sets.all { it.id == set.id || it.isCompleted }
                _autoCompletedEvents.tryEmit(
                    ModalityAutoCompletedEvent(
                        entryId = safeEntryId,
                        setId = set.id,
                        nextEntryIndex = outcome.nextEntryIndex,
                        entryAllDone = entryAllDone,
                    ),
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // Lock-screen & notification countdown sync
    // -------------------------------------------------------------------------

    private fun publishTabataNotification(state: WorkoutTabataState, settings: AppSettings) {
        if (!settings.showRestCountdownNotification || !state.isActiveOrPaused) return
        val es = SpeechScripts.isSpanish(settings.language)
        val title = buildString {
            append("Tabata")
            if (state.entryName.isNotBlank()) {
                append(" · ")
                append(state.entryName)
            }
        }
        if (state.paused) {
            val remSec = ((state.phaseRemainingMs + 999L) / 1000L).toInt()
            notificationBridge.showPaused(title, remSec, settings.language)
        } else {
            val subtitle = when (state.phase) {
                TabataPhase.PREP -> if (es) "Prepárate" else "Get ready"
                TabataPhase.WORK -> if (es) "Trabajo · Ronda ${state.currentRound}/${state.totalRounds}" else "Work · Round ${state.currentRound}/${state.totalRounds}"
                TabataPhase.REST -> if (es) "Descanso · Ronda ${state.currentRound}/${state.totalRounds}" else "Rest · Round ${state.currentRound}/${state.totalRounds}"
                else -> ""
            }
            notificationBridge.showRunning(title, subtitle, tabataPhaseEndMs, settings.language)
        }
    }

    private fun publishModalityNotification(state: WorkoutModalityRunnerState, settings: AppSettings) {
        if (!settings.showRestCountdownNotification || !state.isActiveOrPaused) return
        if (state.kind == ExerciseKind.TEMPO || state.phase == ModalityRunnerPhase.MINI_SET_PROMPT) return
        val es = SpeechScripts.isSpanish(settings.language)
        val kindLabel = when (state.kind) {
            ExerciseKind.EMOM -> "EMOM"
            ExerciseKind.AMRAP -> "AMRAP"
            ExerciseKind.ISOMETRIC_HOLD -> "Hold"
            ExerciseKind.REST_PAUSE -> "Rest-Pause"
            null -> if (es) "Circuito" else "Circuit"
            else -> state.kind.shortLabel
        }
        val title = buildString {
            append(kindLabel)
            if (state.entryName.isNotBlank()) {
                append(" · ")
                append(state.entryName)
            }
        }
        if (state.paused) {
            val remSec = ((state.phaseRemainingMs + 999L) / 1000L).toInt()
            notificationBridge.showPaused(title, remSec, settings.language)
        } else {
            val subtitle = when {
                state.phase == ModalityRunnerPhase.PREP -> if (es) "Prepárate" else "Get ready"
                state.kind == ExerciseKind.EMOM && state.phase == ModalityRunnerPhase.REST ->
                    if (es) "Minuto ${state.currentRound}/${state.totalRounds} · Descanso" else "Minute ${state.currentRound}/${state.totalRounds} · Rest"
                state.kind == ExerciseKind.EMOM ->
                    if (es) "Minuto ${state.currentRound}/${state.totalRounds} · ${state.targetReps} reps" else "Minute ${state.currentRound}/${state.totalRounds} · ${state.targetReps} reps"
                state.kind == ExerciseKind.AMRAP ->
                    if (es) "${state.amrapRounds} rondas" else "${state.amrapRounds} rounds"
                state.kind == ExerciseKind.ISOMETRIC_HOLD ->
                    if (es) "¡Aguanta!" else "Hold!"
                state.kind == ExerciseKind.REST_PAUSE ->
                    if (es) "Minidescanso ${state.currentRound}/${state.totalRounds}" else "Mini-rest ${state.currentRound}/${state.totalRounds}"
                else -> if (es) "Estación en curso" else "Station active"
            }
            notificationBridge.showRunning(title, subtitle, modalityPhaseEndMs, settings.language)
        }
    }

    private fun syncNotificationAfterClear() {
        val settings = latestSettings
        val tab = _tabataState.value
        val mod = _modalityRunnerState.value
        when {
            tab.isActiveOrPaused -> publishTabataNotification(tab, settings)
            mod.isActiveOrPaused -> publishModalityNotification(mod, settings)
            else -> notificationBridge.cancel()
        }
    }
}
