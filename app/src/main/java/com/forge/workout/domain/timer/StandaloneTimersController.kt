package com.forge.workout.domain.timer

import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.domain.model.AppSettings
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
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class StopwatchPhase { IDLE, PREP, RUNNING, PAUSED }
enum class CountdownPhase { IDLE, PREP, RUNNING, PAUSED, FINISHED }
enum class TabataPhase { IDLE, PREP, WORK, REST, DONE }

@Serializable
data class StopwatchLap(
    val index: Int,
    val splitMs: Long,
    val totalMs: Long,
)

data class StopwatchUiState(
    val phase: StopwatchPhase = StopwatchPhase.IDLE,
    val prepRemainingMs: Long = 0L,
    val elapsedMs: Long = 0L,
    val laps: List<StopwatchLap> = emptyList(),
)

data class CountdownUiState(
    val phase: CountdownPhase = CountdownPhase.IDLE,
    val configuredSeconds: Int = 90,
    val prepRemainingMs: Long = 0L,
    val remainingMs: Long = 90_000L,
    val totalMs: Long = 90_000L,
)

data class TabataUiState(
    val phase: TabataPhase = TabataPhase.IDLE,
    val paused: Boolean = false,
    val workSeconds: Int = 20,
    val restSeconds: Int = 10,
    val totalRounds: Int = 8,
    val currentRound: Int = 1,
    val phaseRemainingMs: Long = 0L,
    val phaseTotalMs: Long = 0L,
)

data class StandaloneTimersUiState(
    val stopwatch: StopwatchUiState = StopwatchUiState(),
    val countdown: CountdownUiState = CountdownUiState(),
    val tabata: TabataUiState = TabataUiState(),
    val settings: AppSettings = AppSettings(),
) {
    val isAnyRunning: Boolean
        get() = stopwatch.phase == StopwatchPhase.PREP ||
            stopwatch.phase == StopwatchPhase.RUNNING ||
            countdown.phase == CountdownPhase.PREP ||
            countdown.phase == CountdownPhase.RUNNING ||
            (tabata.phase != TabataPhase.IDLE && tabata.phase != TabataPhase.DONE && !tabata.paused)

    val isAnyActiveOrPaused: Boolean
        get() = stopwatch.phase != StopwatchPhase.IDLE ||
            (countdown.phase != CountdownPhase.IDLE && countdown.phase != CountdownPhase.FINISHED) ||
            (tabata.phase != TabataPhase.IDLE && tabata.phase != TabataPhase.DONE)

    fun activeSummary(): String? = when {
        stopwatch.phase == StopwatchPhase.RUNNING || stopwatch.phase == StopwatchPhase.PREP || stopwatch.phase == StopwatchPhase.PAUSED ->
            "Stopwatch · ${UnitConverter.formatDurationMs(stopwatch.elapsedMs)}"
        countdown.phase == CountdownPhase.RUNNING || countdown.phase == CountdownPhase.PREP || countdown.phase == CountdownPhase.PAUSED ->
            "Countdown · ${UnitConverter.formatCountdownSeconds(((countdown.remainingMs + 999L) / 1000L).toInt())}"
        tabata.phase != TabataPhase.IDLE && tabata.phase != TabataPhase.DONE ->
            "Tabata · Round ${tabata.currentRound}/${tabata.totalRounds}"
        else -> null
    }
}

@Serializable
private data class StopwatchPersisted(
    val phase: StopwatchPhase = StopwatchPhase.IDLE,
    val anchorMs: Long = 0L,
    val accumulatedMs: Long = 0L,
    val prepEndMs: Long = 0L,
    val prepRemainingMs: Long = 0L,
    val laps: List<StopwatchLap> = emptyList(),
)

@Serializable
private data class CountdownPersisted(
    val phase: CountdownPhase = CountdownPhase.IDLE,
    val configuredSeconds: Int = 90,
    val totalMs: Long = 90_000L,
    val prepEndMs: Long = 0L,
    val endMs: Long = 0L,
    val pausedRemainingMs: Long = 0L,
    val prepRemainingMs: Long = 0L,
)

@Serializable
private data class TabataPersisted(
    val phase: TabataPhase = TabataPhase.IDLE,
    val paused: Boolean = false,
    val workSeconds: Int = 20,
    val restSeconds: Int = 10,
    val totalRounds: Int = 8,
    val currentRound: Int = 1,
    val phaseEndMs: Long = 0L,
    val pausedRemainingMs: Long = 0L,
    val phaseTotalMs: Long = 0L,
)

@Serializable
private data class StandaloneTimersSnapshot(
    val stopwatch: StopwatchPersisted = StopwatchPersisted(),
    val countdown: CountdownPersisted = CountdownPersisted(),
    val tabata: TabataPersisted = TabataPersisted(),
)

class StandaloneTimersController(
    private val settingsRepo: SettingsRepository,
    private val alertPlayer: AlertPlayer? = null,
    private val voiceCuePlayer: VoiceCuePlayer? = null,
    private val scope: CoroutineScope,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    private val _uiState = MutableStateFlow(StandaloneTimersUiState())
    val uiState: StateFlow<StandaloneTimersUiState> = _uiState.asStateFlow()

    private val lock = Any()
    private val json = Json { ignoreUnknownKeys = true }
    private var tickerJob: Job? = null
    private var hasUserMutated = false

    // Internal anchors guarded by [lock]
    private var swAnchorMs = 0L
    private var swAccumulatedMs = 0L
    private var swPrepEndMs = 0L
    private var swLastPrepSec = -1
    private var swLastIntervalBucket = 0

    private var cdPrepEndMs = 0L
    private var cdEndMs = 0L
    private var cdPausedRemainingMs = 0L
    private var cdLastPrepSec = -1
    private var cdLastTickSec = -1
    private var cdLastIntervalBucket = 0

    private var tbPhaseEndMs = 0L
    private var tbPausedRemainingMs = 0L
    private var tbLastTickSec = -1

    init {
        settingsRepo.settingsFlow
            .onEach { s -> _uiState.update { it.copy(settings = s) } }
            .launchIn(scope)

        scope.launch {
            restorePersistedState()
        }
    }

    private suspend fun restorePersistedState() {
        val raw = runCatching { settingsRepo.getStandaloneTimersJson() }.getOrNull() ?: return
        val snap = runCatching { json.decodeFromString<StandaloneTimersSnapshot>(raw) }.getOrNull() ?: return
        val settings = runCatching { settingsRepo.getSettings() }.getOrElse { AppSettings() }
        val now = nowMs()
        var needTicker = false

        synchronized(lock) {
            if (hasUserMutated) return

            val restoredSw = restoreStopwatch(snap.stopwatch, now, settings)
            val restoredCd = restoreCountdown(snap.countdown, now)
            val restoredTb = restoreTabata(snap.tabata, now)

            _uiState.update { cur ->
                cur.copy(
                    stopwatch = restoredSw,
                    countdown = restoredCd,
                    tabata = restoredTb,
                    settings = settings,
                )
            }
            needTicker = _uiState.value.isAnyRunning
        }

        if (needTicker) {
            ensureTicker()
        }
    }

    private fun restoreStopwatch(
        p: StopwatchPersisted,
        now: Long,
        settings: AppSettings,
    ): StopwatchUiState {
        return when (p.phase) {
            StopwatchPhase.PREP -> {
                val rem = p.prepEndMs - now
                if (rem > 0L) {
                    swPrepEndMs = p.prepEndMs
                    swAccumulatedMs = 0L
                    swLastPrepSec = ((rem + 999L) / 1000L).toInt()
                    StopwatchUiState(StopwatchPhase.PREP, prepRemainingMs = rem, elapsedMs = 0L, laps = p.laps)
                } else {
                    swAnchorMs = p.prepEndMs
                    swAccumulatedMs = 0L
                    val elapsed = (now - swAnchorMs).coerceAtLeast(0L)
                    if (settings.intervalBeepEnabled && settings.intervalBeepSeconds > 0) {
                        swLastIntervalBucket = (elapsed / (settings.intervalBeepSeconds * 1000L)).toInt()
                    }
                    StopwatchUiState(StopwatchPhase.RUNNING, prepRemainingMs = 0L, elapsedMs = elapsed, laps = p.laps)
                }
            }
            StopwatchPhase.RUNNING -> {
                swAnchorMs = p.anchorMs
                swAccumulatedMs = p.accumulatedMs
                val elapsed = swAccumulatedMs + (now - swAnchorMs).coerceAtLeast(0L)
                if (settings.intervalBeepEnabled && settings.intervalBeepSeconds > 0) {
                    swLastIntervalBucket = (elapsed / (settings.intervalBeepSeconds * 1000L)).toInt()
                }
                StopwatchUiState(StopwatchPhase.RUNNING, prepRemainingMs = 0L, elapsedMs = elapsed, laps = p.laps)
            }
            StopwatchPhase.PAUSED -> {
                swAccumulatedMs = p.accumulatedMs
                swPrepEndMs = 0L
                StopwatchUiState(
                    phase = StopwatchPhase.PAUSED,
                    prepRemainingMs = p.prepRemainingMs,
                    elapsedMs = p.accumulatedMs,
                    laps = p.laps,
                )
            }
            StopwatchPhase.IDLE -> StopwatchUiState()
        }
    }

    private fun restoreCountdown(p: CountdownPersisted, now: Long): CountdownUiState {
        val total = p.totalMs.coerceAtLeast(1000L)
        return when (p.phase) {
            CountdownPhase.PREP -> {
                val prepRem = p.prepEndMs - now
                if (prepRem > 0L) {
                    cdPrepEndMs = p.prepEndMs
                    cdLastPrepSec = ((prepRem + 999L) / 1000L).toInt()
                    CountdownUiState(CountdownPhase.PREP, p.configuredSeconds, prepRem, total, total)
                } else {
                    val runEnd = p.prepEndMs + total
                    val rem = runEnd - now
                    if (rem > 0L) {
                        cdEndMs = runEnd
                        CountdownUiState(CountdownPhase.RUNNING, p.configuredSeconds, 0L, rem, total)
                    } else {
                        CountdownUiState(CountdownPhase.FINISHED, p.configuredSeconds, 0L, 0L, total)
                    }
                }
            }
            CountdownPhase.RUNNING -> {
                val rem = p.endMs - now
                if (rem > 0L) {
                    cdEndMs = p.endMs
                    cdLastTickSec = -1
                    CountdownUiState(CountdownPhase.RUNNING, p.configuredSeconds, 0L, rem, total)
                } else {
                    CountdownUiState(CountdownPhase.FINISHED, p.configuredSeconds, 0L, 0L, total)
                }
            }
            CountdownPhase.PAUSED -> {
                cdPausedRemainingMs = if (p.prepRemainingMs > 0L) p.prepRemainingMs else p.pausedRemainingMs
                CountdownUiState(
                    phase = CountdownPhase.PAUSED,
                    configuredSeconds = p.configuredSeconds,
                    prepRemainingMs = p.prepRemainingMs,
                    remainingMs = p.pausedRemainingMs,
                    totalMs = total,
                )
            }
            CountdownPhase.FINISHED -> CountdownUiState(
                phase = CountdownPhase.FINISHED,
                configuredSeconds = p.configuredSeconds,
                remainingMs = 0L,
                totalMs = total,
            )
            CountdownPhase.IDLE -> CountdownUiState(
                phase = CountdownPhase.IDLE,
                configuredSeconds = p.configuredSeconds,
                remainingMs = p.configuredSeconds * 1000L,
                totalMs = p.configuredSeconds * 1000L,
            )
        }
    }

    private fun restoreTabata(p: TabataPersisted, now: Long): TabataUiState {
        if (p.phase == TabataPhase.IDLE || p.phase == TabataPhase.DONE) {
            return TabataUiState(
                phase = p.phase,
                workSeconds = p.workSeconds,
                restSeconds = p.restSeconds,
                totalRounds = p.totalRounds,
                currentRound = if (p.phase == TabataPhase.DONE) p.totalRounds else 1,
            )
        }
        if (p.paused) {
            tbPausedRemainingMs = p.pausedRemainingMs
            return TabataUiState(
                phase = p.phase,
                paused = true,
                workSeconds = p.workSeconds,
                restSeconds = p.restSeconds,
                totalRounds = p.totalRounds,
                currentRound = p.currentRound,
                phaseRemainingMs = p.pausedRemainingMs,
                phaseTotalMs = p.phaseTotalMs,
            )
        }
        // Advance through any phase boundaries crossed while process was killed
        var curPhase = p.phase
        var round = p.currentRound
        var phaseEnd = p.phaseEndMs
        var phaseTotal = p.phaseTotalMs
        while (phaseEnd <= now) {
            when (curPhase) {
                TabataPhase.PREP -> {
                    curPhase = TabataPhase.WORK
                    round = 1
                    phaseTotal = p.workSeconds * 1000L
                    phaseEnd += phaseTotal
                }
                TabataPhase.WORK -> {
                    if (round >= p.totalRounds) {
                        return TabataUiState(
                            phase = TabataPhase.DONE,
                            paused = false,
                            workSeconds = p.workSeconds,
                            restSeconds = p.restSeconds,
                            totalRounds = p.totalRounds,
                            currentRound = p.totalRounds,
                        )
                    } else if (p.restSeconds > 0) {
                        curPhase = TabataPhase.REST
                        phaseTotal = p.restSeconds * 1000L
                        phaseEnd += phaseTotal
                    } else {
                        round += 1
                        curPhase = TabataPhase.WORK
                        phaseTotal = p.workSeconds * 1000L
                        phaseEnd += phaseTotal
                    }
                }
                TabataPhase.REST -> {
                    round += 1
                    curPhase = TabataPhase.WORK
                    phaseTotal = p.workSeconds * 1000L
                    phaseEnd += phaseTotal
                }
                else -> break
            }
        }
        tbPhaseEndMs = phaseEnd
        return TabataUiState(
            phase = curPhase,
            paused = false,
            workSeconds = p.workSeconds,
            restSeconds = p.restSeconds,
            totalRounds = p.totalRounds,
            currentRound = round,
            phaseRemainingMs = (phaseEnd - now).coerceAtLeast(0L),
            phaseTotalMs = phaseTotal,
        )
    }

    private fun persistSnapshotAsync() {
        val snap = synchronized(lock) {
            val s = _uiState.value
            StandaloneTimersSnapshot(
                stopwatch = StopwatchPersisted(
                    phase = s.stopwatch.phase,
                    anchorMs = swAnchorMs,
                    accumulatedMs = swAccumulatedMs,
                    prepEndMs = swPrepEndMs,
                    prepRemainingMs = s.stopwatch.prepRemainingMs,
                    laps = s.stopwatch.laps,
                ),
                countdown = CountdownPersisted(
                    phase = s.countdown.phase,
                    configuredSeconds = s.countdown.configuredSeconds,
                    totalMs = s.countdown.totalMs,
                    prepEndMs = cdPrepEndMs,
                    endMs = cdEndMs,
                    pausedRemainingMs = cdPausedRemainingMs,
                    prepRemainingMs = s.countdown.prepRemainingMs,
                ),
                tabata = TabataPersisted(
                    phase = s.tabata.phase,
                    paused = s.tabata.paused,
                    workSeconds = s.tabata.workSeconds,
                    restSeconds = s.tabata.restSeconds,
                    totalRounds = s.tabata.totalRounds,
                    currentRound = s.tabata.currentRound,
                    phaseEndMs = tbPhaseEndMs,
                    pausedRemainingMs = tbPausedRemainingMs,
                    phaseTotalMs = s.tabata.phaseTotalMs,
                ),
            )
        }
        val encoded = json.encodeToString(snap)
        scope.launch {
            settingsRepo.saveStandaloneTimersJson(encoded)
        }
    }

    fun stopAll() {
        synchronized(lock) {
            hasUserMutated = true
            swAnchorMs = 0L
            swAccumulatedMs = 0L
            swPrepEndMs = 0L
            swLastPrepSec = -1
            swLastIntervalBucket = 0
            cdPrepEndMs = 0L
            cdEndMs = 0L
            cdPausedRemainingMs = 0L
            cdLastPrepSec = -1
            cdLastTickSec = -1
            cdLastIntervalBucket = 0
            tbPhaseEndMs = 0L
            tbPausedRemainingMs = 0L
            tbLastTickSec = -1
            _uiState.update {
                it.copy(
                    stopwatch = StopwatchUiState(),
                    countdown = CountdownUiState(
                        phase = CountdownPhase.IDLE,
                        configuredSeconds = it.countdown.configuredSeconds,
                        remainingMs = it.countdown.configuredSeconds * 1000L,
                        totalMs = it.countdown.configuredSeconds * 1000L,
                    ),
                    tabata = it.tabata.copy(
                        phase = TabataPhase.IDLE,
                        paused = false,
                        currentRound = 1,
                        phaseRemainingMs = 0L,
                        phaseTotalMs = 0L,
                    ),
                )
            }
        }
        scope.launch { settingsRepo.saveStandaloneTimersJson(null) }
    }

    // ---- Stopwatch ----

    fun startStopwatch() {
        synchronized(lock) {
            hasUserMutated = true
            val s = _uiState.value.settings
            val now = nowMs()
            swAccumulatedMs = 0L
            swLastIntervalBucket = 0
            if (s.prepCountdownSeconds > 0) {
                swPrepEndMs = now + s.prepCountdownSeconds * 1000L
                swLastPrepSec = s.prepCountdownSeconds + 1
                _uiState.update {
                    it.copy(
                        stopwatch = StopwatchUiState(
                            phase = StopwatchPhase.PREP,
                            prepRemainingMs = s.prepCountdownSeconds * 1000L,
                            elapsedMs = 0L,
                            laps = emptyList(),
                        ),
                    )
                }
            } else {
                swAnchorMs = now
                _uiState.update {
                    it.copy(
                        stopwatch = StopwatchUiState(
                            phase = StopwatchPhase.RUNNING,
                            prepRemainingMs = 0L,
                            elapsedMs = 0L,
                            laps = emptyList(),
                        ),
                    )
                }
            }
        }
        persistSnapshotAsync()
        ensureTicker()
    }

    fun pauseStopwatch() {
        synchronized(lock) {
            hasUserMutated = true
            val now = nowMs()
            _uiState.update { cur ->
                val st = cur.stopwatch
                when (st.phase) {
                    StopwatchPhase.PREP -> {
                        val rem = (swPrepEndMs - now).coerceAtLeast(0L)
                        cur.copy(stopwatch = st.copy(phase = StopwatchPhase.PAUSED, prepRemainingMs = rem))
                    }
                    StopwatchPhase.RUNNING -> {
                        swAccumulatedMs += (now - swAnchorMs).coerceAtLeast(0L)
                        cur.copy(stopwatch = st.copy(phase = StopwatchPhase.PAUSED, elapsedMs = swAccumulatedMs))
                    }
                    else -> cur
                }
            }
        }
        persistSnapshotAsync()
    }

    fun resumeStopwatch() {
        var started = false
        synchronized(lock) {
            hasUserMutated = true
            val now = nowMs()
            _uiState.update { cur ->
                val st = cur.stopwatch
                if (st.phase != StopwatchPhase.PAUSED) return@update cur
                started = true
                if (st.prepRemainingMs > 0L) {
                    swPrepEndMs = now + st.prepRemainingMs
                    cur.copy(stopwatch = st.copy(phase = StopwatchPhase.PREP))
                } else {
                    swAnchorMs = now
                    cur.copy(stopwatch = st.copy(phase = StopwatchPhase.RUNNING))
                }
            }
        }
        if (started) {
            persistSnapshotAsync()
            ensureTicker()
        }
    }

    fun lapStopwatch() {
        var added = false
        synchronized(lock) {
            hasUserMutated = true
            val now = nowMs()
            _uiState.update { cur ->
                val st = cur.stopwatch
                if (st.phase != StopwatchPhase.RUNNING) return@update cur
                added = true
                val total = swAccumulatedMs + (now - swAnchorMs).coerceAtLeast(0L)
                val prevTotal = st.laps.firstOrNull()?.totalMs ?: 0L
                val lap = StopwatchLap(
                    index = st.laps.size + 1,
                    splitMs = (total - prevTotal).coerceAtLeast(0L),
                    totalMs = total,
                )
                cur.copy(stopwatch = st.copy(elapsedMs = total, laps = listOf(lap) + st.laps))
            }
        }
        if (added) persistSnapshotAsync()
    }

    fun resetStopwatch() {
        synchronized(lock) {
            hasUserMutated = true
            swAnchorMs = 0L
            swAccumulatedMs = 0L
            swPrepEndMs = 0L
            swLastPrepSec = -1
            swLastIntervalBucket = 0
            _uiState.update { it.copy(stopwatch = StopwatchUiState()) }
        }
        persistSnapshotAsync()
    }

    // ---- Countdown ----

    fun setCountdownDuration(seconds: Int) {
        val clamped = seconds.coerceIn(5, 36000)
        synchronized(lock) {
            hasUserMutated = true
            _uiState.update { cur ->
                val st = cur.countdown
                if (st.phase == CountdownPhase.IDLE || st.phase == CountdownPhase.FINISHED) {
                    cur.copy(
                        countdown = CountdownUiState(
                            phase = CountdownPhase.IDLE,
                            configuredSeconds = clamped,
                            remainingMs = clamped * 1000L,
                            totalMs = clamped * 1000L,
                        ),
                    )
                } else cur
            }
        }
        persistSnapshotAsync()
    }

    fun startCountdown() {
        synchronized(lock) {
            hasUserMutated = true
            val s = _uiState.value.settings
            val now = nowMs()
            cdLastTickSec = -1
            cdLastIntervalBucket = 0
            _uiState.update { cur ->
                val st = cur.countdown
                val totalMs = st.configuredSeconds.coerceAtLeast(1) * 1000L
                if (s.prepCountdownSeconds > 0) {
                    cdPrepEndMs = now + s.prepCountdownSeconds * 1000L
                    cdLastPrepSec = s.prepCountdownSeconds + 1
                    cur.copy(
                        countdown = st.copy(
                            phase = CountdownPhase.PREP,
                            prepRemainingMs = s.prepCountdownSeconds * 1000L,
                            remainingMs = totalMs,
                            totalMs = totalMs,
                        ),
                    )
                } else {
                    cdEndMs = now + totalMs
                    cur.copy(
                        countdown = st.copy(
                            phase = CountdownPhase.RUNNING,
                            prepRemainingMs = 0L,
                            remainingMs = totalMs,
                            totalMs = totalMs,
                        ),
                    )
                }
            }
        }
        persistSnapshotAsync()
        ensureTicker()
    }

    fun pauseCountdown() {
        synchronized(lock) {
            hasUserMutated = true
            val now = nowMs()
            _uiState.update { cur ->
                val st = cur.countdown
                when (st.phase) {
                    CountdownPhase.PREP -> {
                        cdPausedRemainingMs = (cdPrepEndMs - now).coerceAtLeast(0L)
                        cur.copy(countdown = st.copy(phase = CountdownPhase.PAUSED, prepRemainingMs = cdPausedRemainingMs))
                    }
                    CountdownPhase.RUNNING -> {
                        cdPausedRemainingMs = (cdEndMs - now).coerceAtLeast(0L)
                        cur.copy(countdown = st.copy(phase = CountdownPhase.PAUSED, remainingMs = cdPausedRemainingMs))
                    }
                    else -> cur
                }
            }
        }
        persistSnapshotAsync()
    }

    fun resumeCountdown() {
        var resumed = false
        synchronized(lock) {
            hasUserMutated = true
            val now = nowMs()
            _uiState.update { cur ->
                val st = cur.countdown
                if (st.phase != CountdownPhase.PAUSED) return@update cur
                resumed = true
                if (st.prepRemainingMs > 0L) {
                    cdPrepEndMs = now + st.prepRemainingMs
                    cur.copy(countdown = st.copy(phase = CountdownPhase.PREP))
                } else {
                    cdEndMs = now + st.remainingMs.coerceAtLeast(500L)
                    cur.copy(countdown = st.copy(phase = CountdownPhase.RUNNING))
                }
            }
        }
        if (resumed) {
            persistSnapshotAsync()
            ensureTicker()
        }
    }

    fun adjustCountdown(deltaSeconds: Int) {
        synchronized(lock) {
            hasUserMutated = true
            val now = nowMs()
            _uiState.update { cur ->
                val st = cur.countdown
                when {
                    st.phase == CountdownPhase.IDLE || st.phase == CountdownPhase.FINISHED -> {
                        val clamped = (st.configuredSeconds + deltaSeconds).coerceIn(5, 36000)
                        cur.copy(
                            countdown = CountdownUiState(
                                phase = CountdownPhase.IDLE,
                                configuredSeconds = clamped,
                                remainingMs = clamped * 1000L,
                                totalMs = clamped * 1000L,
                            ),
                        )
                    }
                    st.phase == CountdownPhase.PAUSED && st.prepRemainingMs == 0L -> {
                        val nextRem = (st.remainingMs + deltaSeconds * 1000L).coerceAtLeast(1000L)
                        cdPausedRemainingMs = nextRem
                        cur.copy(
                            countdown = st.copy(
                                remainingMs = nextRem,
                                totalMs = maxOf(st.totalMs, nextRem),
                            ),
                        )
                    }
                    st.phase == CountdownPhase.RUNNING -> {
                        val curRem = (cdEndMs - now).coerceAtLeast(0L)
                        val nextRem = (curRem + deltaSeconds * 1000L).coerceAtLeast(1000L)
                        cdEndMs = now + nextRem
                        cdLastTickSec = -1
                        cur.copy(
                            countdown = st.copy(
                                remainingMs = nextRem,
                                totalMs = maxOf(st.totalMs, nextRem),
                            ),
                        )
                    }
                    else -> cur
                }
            }
        }
        persistSnapshotAsync()
    }

    fun resetCountdown() {
        synchronized(lock) {
            hasUserMutated = true
            cdPrepEndMs = 0L
            cdEndMs = 0L
            cdPausedRemainingMs = 0L
            _uiState.update { cur ->
                val sec = cur.countdown.configuredSeconds
                cur.copy(
                    countdown = CountdownUiState(
                        phase = CountdownPhase.IDLE,
                        configuredSeconds = sec,
                        remainingMs = sec * 1000L,
                        totalMs = sec * 1000L,
                    ),
                )
            }
        }
        persistSnapshotAsync()
    }

    // ---- Tabata ----

    fun configureTabata(workSeconds: Int, restSeconds: Int, rounds: Int) {
        synchronized(lock) {
            hasUserMutated = true
            _uiState.update { cur ->
                val st = cur.tabata
                if (st.phase != TabataPhase.IDLE && st.phase != TabataPhase.DONE) return@update cur
                cur.copy(
                    tabata = st.copy(
                        phase = TabataPhase.IDLE,
                        paused = false,
                        workSeconds = workSeconds.coerceIn(5, 600),
                        restSeconds = restSeconds.coerceIn(0, 600),
                        totalRounds = rounds.coerceIn(1, 50),
                        currentRound = 1,
                    ),
                )
            }
        }
        persistSnapshotAsync()
    }

    fun startTabata() {
        var speech: String? = null
        var speechLocale: java.util.Locale? = null
        synchronized(lock) {
            hasUserMutated = true
            val s = _uiState.value.settings
            val es = SpeechScripts.isSpanish(s.language)
            speechLocale = SpeechScripts.targetLocale(s.language)
            val now = nowMs()
            tbLastTickSec = -1
            _uiState.update { cur ->
                val st = cur.tabata
                if (s.prepCountdownSeconds > 0) {
                    val prepMs = s.prepCountdownSeconds * 1000L
                    tbPhaseEndMs = now + prepMs
                    if (s.autoVoiceCues) speech = SpeechScripts.tabataPrep(es, st.totalRounds)
                    cur.copy(
                        tabata = st.copy(
                            phase = TabataPhase.PREP,
                            paused = false,
                            currentRound = 1,
                            phaseRemainingMs = prepMs,
                            phaseTotalMs = prepMs,
                        ),
                    )
                } else {
                    val workMs = st.workSeconds * 1000L
                    tbPhaseEndMs = now + workMs
                    if (s.autoVoiceCues) speech = SpeechScripts.tabataRoundWork(es, 1, st.totalRounds)
                    cur.copy(
                        tabata = st.copy(
                            phase = TabataPhase.WORK,
                            paused = false,
                            currentRound = 1,
                            phaseRemainingMs = workMs,
                            phaseTotalMs = workMs,
                        ),
                    )
                }
            }
        }
        speech?.let { voiceCuePlayer?.speak(it, locale = speechLocale) }
        persistSnapshotAsync()
        ensureTicker()
    }

    fun pauseTabata() {
        synchronized(lock) {
            hasUserMutated = true
            val now = nowMs()
            _uiState.update { cur ->
                val st = cur.tabata
                if (st.phase == TabataPhase.IDLE || st.phase == TabataPhase.DONE || st.paused) return@update cur
                tbPausedRemainingMs = (tbPhaseEndMs - now).coerceAtLeast(0L)
                cur.copy(tabata = st.copy(paused = true, phaseRemainingMs = tbPausedRemainingMs))
            }
        }
        persistSnapshotAsync()
    }

    fun resumeTabata() {
        var resumed = false
        synchronized(lock) {
            hasUserMutated = true
            val now = nowMs()
            _uiState.update { cur ->
                val st = cur.tabata
                if (!st.paused || st.phase == TabataPhase.IDLE || st.phase == TabataPhase.DONE) return@update cur
                resumed = true
                tbPhaseEndMs = now + tbPausedRemainingMs.coerceAtLeast(300L)
                cur.copy(tabata = st.copy(paused = false))
            }
        }
        if (resumed) {
            persistSnapshotAsync()
            ensureTicker()
        }
    }

    fun skipTabataPhase() {
        synchronized(lock) { hasUserMutated = true }
        advanceTabataPhase(nowMs())
    }

    fun resetTabata() {
        synchronized(lock) {
            hasUserMutated = true
            tbPhaseEndMs = 0L
            tbPausedRemainingMs = 0L
            tbLastTickSec = -1
            _uiState.update { cur ->
                cur.copy(
                    tabata = cur.tabata.copy(
                        phase = TabataPhase.IDLE,
                        paused = false,
                        currentRound = 1,
                        phaseRemainingMs = 0L,
                        phaseTotalMs = 0L,
                    ),
                )
            }
        }
        persistSnapshotAsync()
    }

    // ---- Presets persistence helper ----

    fun savePresets(presetsSeconds: List<Int>) {
        val cleaned = presetsSeconds.map { it.coerceIn(5, 36000) }.distinct().sorted()
        scope.launch {
            settingsRepo.updateSettings { it.copy(timerPresetsSeconds = cleaned) }
        }
    }

    // ---- Internal Ticker ----

    private fun ensureTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (_uiState.value.isAnyRunning) {
                tick(nowMs())
                delay(50L)
            }
            tickerJob = null
        }
    }

    internal fun tick(now: Long) {
        val s = _uiState.value.settings
        val swTransitioned = tickStopwatch(now, s)
        val cdFinished = tickCountdown(now, s)
        val tbTransitioned = tickTabata(now, s)
        if (swTransitioned || cdFinished || tbTransitioned) {
            persistSnapshotAsync()
        }
    }

    private fun tickStopwatch(now: Long, s: AppSettings): Boolean {
        var playPrepTick = false
        var playStartCue = false
        var playIntervalCue = false
        var transitioned = false

        synchronized(lock) {
            _uiState.update { cur ->
                val st = cur.stopwatch
                when (st.phase) {
                    StopwatchPhase.PREP -> {
                        val rem = (swPrepEndMs - now).coerceAtLeast(0L)
                        val sec = ((rem + 999L) / 1000L).toInt()
                        if (sec in 1..3 && sec != swLastPrepSec) {
                            swLastPrepSec = sec
                            playPrepTick = true
                        }
                        if (rem <= 0L) {
                            swAnchorMs = now
                            playStartCue = true
                            transitioned = true
                            cur.copy(
                                stopwatch = st.copy(
                                    phase = StopwatchPhase.RUNNING,
                                    prepRemainingMs = 0L,
                                    elapsedMs = 0L,
                                ),
                            )
                        } else {
                            cur.copy(stopwatch = st.copy(prepRemainingMs = rem))
                        }
                    }
                    StopwatchPhase.RUNNING -> {
                        val elapsed = swAccumulatedMs + (now - swAnchorMs).coerceAtLeast(0L)
                        if (s.intervalBeepEnabled && s.intervalBeepSeconds > 0) {
                            val bucket = (elapsed / (s.intervalBeepSeconds * 1000L)).toInt()
                            if (bucket > swLastIntervalBucket) {
                                swLastIntervalBucket = bucket
                                playIntervalCue = true
                            }
                        }
                        cur.copy(stopwatch = st.copy(elapsedMs = elapsed))
                    }
                    else -> cur
                }
            }
        }

        if (playPrepTick) alertPlayer?.playCountdownTick(s.soundEnabled, s.vibrationEnabled)
        if (playStartCue || playIntervalCue) alertPlayer?.playWarningCue(s.soundEnabled, s.vibrationEnabled)
        return transitioned
    }

    private fun tickCountdown(now: Long, s: AppSettings): Boolean {
        var playPrepTick = false
        var playStartCue = false
        var playIntervalCue = false
        var playFinalTick = false
        var playComplete = false
        var transitioned = false

        synchronized(lock) {
            _uiState.update { cur ->
                val st = cur.countdown
                when (st.phase) {
                    CountdownPhase.PREP -> {
                        val rem = (cdPrepEndMs - now).coerceAtLeast(0L)
                        val sec = ((rem + 999L) / 1000L).toInt()
                        if (sec in 1..3 && sec != cdLastPrepSec) {
                            cdLastPrepSec = sec
                            playPrepTick = true
                        }
                        if (rem <= 0L) {
                            val targetTotal = st.configuredSeconds.coerceAtLeast(1) * 1000L
                            cdEndMs = now + targetTotal
                            playStartCue = true
                            transitioned = true
                            cur.copy(
                                countdown = st.copy(
                                    phase = CountdownPhase.RUNNING,
                                    prepRemainingMs = 0L,
                                    remainingMs = targetTotal,
                                    totalMs = targetTotal,
                                ),
                            )
                        } else {
                            cur.copy(countdown = st.copy(prepRemainingMs = rem))
                        }
                    }
                    CountdownPhase.RUNNING -> {
                        val rem = (cdEndMs - now).coerceAtLeast(0L)
                        val sec = ((rem + 999L) / 1000L).toInt()
                        val elapsed = (st.totalMs - rem).coerceAtLeast(0L)
                        if (s.intervalBeepEnabled && s.intervalBeepSeconds > 0 && rem > 1000L) {
                            val bucket = (elapsed / (s.intervalBeepSeconds * 1000L)).toInt()
                            if (bucket > cdLastIntervalBucket) {
                                cdLastIntervalBucket = bucket
                                playIntervalCue = true
                            }
                        }
                        val finalTickMax = s.finalCountdownTickSeconds.coerceIn(0, 10)
                        if (finalTickMax > 0 && sec in 1..finalTickMax && sec != cdLastTickSec) {
                            cdLastTickSec = sec
                            playFinalTick = true
                        }
                        if (rem <= 0L) {
                            playComplete = true
                            transitioned = true
                            cur.copy(countdown = st.copy(phase = CountdownPhase.FINISHED, remainingMs = 0L))
                        } else {
                            cur.copy(countdown = st.copy(remainingMs = rem))
                        }
                    }
                    else -> cur
                }
            }
        }

        if (playPrepTick || playFinalTick) alertPlayer?.playCountdownTick(s.soundEnabled, s.vibrationEnabled)
        if (playStartCue || playIntervalCue) alertPlayer?.playWarningCue(s.soundEnabled, s.vibrationEnabled)
        if (playComplete) alertPlayer?.playRestComplete(s.soundEnabled, s.vibrationEnabled)
        return transitioned
    }

    private fun tickTabata(now: Long, s: AppSettings): Boolean {
        var playTick = false
        var shouldAdvance = false

        synchronized(lock) {
            _uiState.update { cur ->
                val st = cur.tabata
                if (st.phase == TabataPhase.IDLE || st.phase == TabataPhase.DONE || st.paused) {
                    return@update cur
                }
                val rem = (tbPhaseEndMs - now).coerceAtLeast(0L)
                val sec = ((rem + 999L) / 1000L).toInt()
                if (sec in 1..3 && sec != tbLastTickSec) {
                    tbLastTickSec = sec
                    playTick = true
                }
                if (rem <= 0L) {
                    shouldAdvance = true
                    cur
                } else {
                    cur.copy(tabata = st.copy(phaseRemainingMs = rem))
                }
            }
        }

        if (playTick) alertPlayer?.playCountdownTick(s.soundEnabled, s.vibrationEnabled)
        if (shouldAdvance) {
            advanceTabataPhase(now)
            return true
        }
        return false
    }

    private fun advanceTabataPhase(now: Long) {
        val s = _uiState.value.settings
        val es = SpeechScripts.isSpanish(s.language)
        val speechLocale = SpeechScripts.targetLocale(s.language)
        var warnCue = false
        var completeCue = false
        var speech: String? = null

        synchronized(lock) {
            tbLastTickSec = -1
            _uiState.update { cur ->
                val st = cur.tabata
                when (st.phase) {
                    TabataPhase.PREP -> {
                        val workMs = st.workSeconds * 1000L
                        tbPhaseEndMs = now + workMs
                        warnCue = true
                        if (s.autoVoiceCues) speech = SpeechScripts.tabataRoundWork(es, 1, st.totalRounds)
                        cur.copy(
                            tabata = st.copy(
                                phase = TabataPhase.WORK,
                                paused = false,
                                currentRound = 1,
                                phaseRemainingMs = workMs,
                                phaseTotalMs = workMs,
                            ),
                        )
                    }
                    TabataPhase.WORK -> {
                        if (st.currentRound >= st.totalRounds) {
                            completeCue = true
                            if (s.autoVoiceCues) speech = SpeechScripts.tabataComplete(es)
                            cur.copy(
                                tabata = st.copy(
                                    phase = TabataPhase.DONE,
                                    paused = false,
                                    phaseRemainingMs = 0L,
                                ),
                            )
                        } else if (st.restSeconds > 0) {
                            val restMs = st.restSeconds * 1000L
                            tbPhaseEndMs = now + restMs
                            warnCue = true
                            if (s.autoVoiceCues) speech = SpeechScripts.tabataRest(es)
                            cur.copy(
                                tabata = st.copy(
                                    phase = TabataPhase.REST,
                                    paused = false,
                                    phaseRemainingMs = restMs,
                                    phaseTotalMs = restMs,
                                ),
                            )
                        } else {
                            val nextRound = st.currentRound + 1
                            val workMs = st.workSeconds * 1000L
                            tbPhaseEndMs = now + workMs
                            warnCue = true
                            if (s.autoVoiceCues) speech = SpeechScripts.tabataRoundWork(es, nextRound, st.totalRounds)
                            cur.copy(
                                tabata = st.copy(
                                    phase = TabataPhase.WORK,
                                    paused = false,
                                    currentRound = nextRound,
                                    phaseRemainingMs = workMs,
                                    phaseTotalMs = workMs,
                                ),
                            )
                        }
                    }
                    TabataPhase.REST -> {
                        val nextRound = st.currentRound + 1
                        val workMs = st.workSeconds * 1000L
                        tbPhaseEndMs = now + workMs
                        warnCue = true
                        if (s.autoVoiceCues) speech = SpeechScripts.tabataRoundWork(es, nextRound, st.totalRounds)
                        cur.copy(
                            tabata = st.copy(
                                phase = TabataPhase.WORK,
                                paused = false,
                                currentRound = nextRound,
                                phaseRemainingMs = workMs,
                                phaseTotalMs = workMs,
                            ),
                        )
                    }
                    else -> cur
                }
            }
        }

        if (warnCue) alertPlayer?.playWarningCue(s.soundEnabled, s.vibrationEnabled)
        if (completeCue) alertPlayer?.playRestComplete(s.soundEnabled, s.vibrationEnabled)
        speech?.let { voiceCuePlayer?.speak(it, locale = speechLocale) }
        persistSnapshotAsync()
    }
}
