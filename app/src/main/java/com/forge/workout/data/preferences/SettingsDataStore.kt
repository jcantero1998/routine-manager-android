package com.forge.workout.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.ThemeColor
import com.forge.workout.domain.model.ThemeMode
import com.forge.workout.domain.model.WeightUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

private val Context.forgePrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "forge_preferences",
)

interface SettingsRepository {
    val settingsFlow: Flow<AppSettings>
    val restTimerStateFlow: Flow<ActiveRestTimerState>

    suspend fun getSettings(): AppSettings
    suspend fun updateSettings(transform: (AppSettings) -> AppSettings)
    suspend fun replaceSettings(settings: AppSettings)

    suspend fun getRestTimerState(): ActiveRestTimerState
    suspend fun saveRestTimerState(state: ActiveRestTimerState)
    suspend fun clearRestTimerState()

    suspend fun getStandaloneTimersJson(): String? = null
    suspend fun saveStandaloneTimersJson(json: String?) {}

    suspend fun getLastAutoBackupAt(): Long? = null
    suspend fun setLastAutoBackupAt(ts: Long) {}
    suspend fun getLastGcAt(): Long? = null
    suspend fun setLastGcAt(ts: Long) {}

    /** Whether the user dismissed the first-run "how it works" tip of the active workout. */
    val workoutGuideSeenFlow: Flow<Boolean> get() = flowOf(true)
    suspend fun setWorkoutGuideSeen(seen: Boolean) {}

    /** Whether legacy TWA -> native upgrade migration check has already been resolved. */
    suspend fun isLegacyMigrationHandled(): Boolean = true
    suspend fun setLegacyMigrationHandled(handled: Boolean) {}

    /** Session ID of an active workout started via [com.forge.workout.domain.workout.WorkoutEngine.repeatSession], or null. */
    val repeatedActiveSessionIdFlow: Flow<String?> get() = flowOf(null)
    suspend fun setRepeatedActiveSessionId(sessionId: String?) {}
}

internal fun resolveStoredThemeColor(
    storedName: String?,
    userSelected: Boolean,
    defaultColor: ThemeColor = ThemeColor.VIBRANT,
): ThemeColor {
    val parsed = storedName?.let { runCatching { ThemeColor.valueOf(it) }.getOrNull() }
        ?: return defaultColor
    return if (!userSelected && parsed == ThemeColor.COBALT) defaultColor else parsed
}

class DataStoreSettingsRepository(
    private val context: Context,
) : SettingsRepository {

    private val dataStore = context.forgePrefsDataStore

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_COLOR = stringPreferencesKey("theme_color")
        val THEME_COLOR_USER_SELECTED = booleanPreferencesKey("theme_color_user_selected")
        val LANGUAGE = stringPreferencesKey("language")
        val WEIGHT_UNIT = stringPreferencesKey("weight_unit")
        val DEFAULT_BARBELL_KG = doublePreferencesKey("default_barbell_kg")
        val AVAILABLE_PLATES_KG = stringPreferencesKey("available_plates_kg")
        val DEFAULT_REST_SECONDS = intPreferencesKey("default_rest_seconds")
        val WARMUP_REST_SECONDS = intPreferencesKey("warmup_rest_seconds")
        val PRE_WARNING_SECONDS = intPreferencesKey("pre_warning_seconds")
        val FINAL_COUNTDOWN_TICK_SECONDS = intPreferencesKey("final_countdown_tick_seconds")
        val AUTO_REST_TIMER = booleanPreferencesKey("auto_rest_timer")
        val AUTO_CLOSE_REST = booleanPreferencesKey("auto_close_rest")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val VIBRATE_IN_BACKGROUND = booleanPreferencesKey("vibrate_in_background")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val SHOW_REST_COUNTDOWN_NOTIFICATION = booleanPreferencesKey("show_rest_countdown_notification")
        val SHOW_ACTIVE_WORKOUT_NOTIFICATION = booleanPreferencesKey("show_active_workout_notification")
        val WARMUP_SCREEN_ENABLED = booleanPreferencesKey("warmup_screen_enabled")
        val COOLDOWN_SCREEN_ENABLED = booleanPreferencesKey("cooldown_screen_enabled")
        val UNILATERAL_HALF_SETS = booleanPreferencesKey("unilateral_half_sets")
        val UNILATERAL_HALF_REST_SECONDS = intPreferencesKey("unilateral_half_rest_seconds")
        val SHOW_EFFECTIVE_WEIGHT = booleanPreferencesKey("show_effective_weight")
        val INCLUDE_BODYWEIGHT_IN_E1RM = booleanPreferencesKey("include_bodyweight_in_e1rm")
        val FIRST_DAY_OF_WEEK = intPreferencesKey("first_day_of_week")
        val TIMER_PRESETS_SECONDS = stringPreferencesKey("timer_presets_seconds")
        val PREP_COUNTDOWN_SECONDS = intPreferencesKey("prep_countdown_seconds")
        val INTERVAL_BEEP_ENABLED = booleanPreferencesKey("interval_beep_enabled")
        val INTERVAL_BEEP_SECONDS = intPreferencesKey("interval_beep_seconds")
        val AUTO_SECONDS_PER_REP = intPreferencesKey("auto_seconds_per_rep")
        val AUTO_VOICE_CUES = booleanPreferencesKey("auto_voice_cues")
        val AUTO_COUNTDOWN_CUES = booleanPreferencesKey("auto_countdown_cues")
        val OLED_DIM_ENABLED = booleanPreferencesKey("oled_dim_enabled")
        val OLED_DIM_AFTER_SECONDS = intPreferencesKey("oled_dim_after_seconds")
        val AUTO_OPEN_SET_DIALOG = booleanPreferencesKey("auto_open_set_dialog")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val AUTO_BACKUP_INTERVAL_DAYS = intPreferencesKey("auto_backup_interval_days")
        val AUTO_BACKUP_KEEP_COPIES = intPreferencesKey("auto_backup_keep_copies")
        val GC_AUTO_ENABLED = booleanPreferencesKey("gc_auto_enabled")
        val GC_INTERVAL_DAYS = intPreferencesKey("gc_interval_days")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val LAST_AUTO_BACKUP_AT = longPreferencesKey("last_auto_backup_at")
        val LAST_GC_AT = longPreferencesKey("last_gc_at")
        val WORKOUT_GUIDE_SEEN = booleanPreferencesKey("workout_guide_seen")
        val LEGACY_MIGRATION_HANDLED = booleanPreferencesKey("legacy_migration_handled")
        val REPEATED_ACTIVE_SESSION_ID = stringPreferencesKey("repeated_active_session_id")

        // Persisted Active Rest Timer State
        val REST_ACTIVE = booleanPreferencesKey("rest_active")
        val REST_STARTED_AT = longPreferencesKey("rest_started_at")
        val REST_TARGET_ENDS_AT = longPreferencesKey("rest_target_ends_at")
        val REST_PAUSED_AT = longPreferencesKey("rest_paused_at")
        val REST_HAS_PAUSED_AT = booleanPreferencesKey("rest_has_paused_at")
        val REST_TOTAL_SECONDS = intPreferencesKey("rest_total_seconds")
        val REST_EXERCISE_NAME = stringPreferencesKey("rest_exercise_name")
        val REST_SET_LABEL = stringPreferencesKey("rest_set_label")
        val REST_HAS_LAST_ALERTED = booleanPreferencesKey("rest_has_last_alerted")
        val REST_LAST_ALERTED_TARGET = longPreferencesKey("rest_last_alerted_target")

        // Persisted Standalone Timers Snapshot
        val STANDALONE_TIMERS_JSON = stringPreferencesKey("standalone_timers_state")
    }

    override val settingsFlow: Flow<AppSettings> = dataStore.data.map { prefs ->
        mapSettings(prefs)
    }

    override val restTimerStateFlow: Flow<ActiveRestTimerState> = dataStore.data.map { prefs ->
        mapRestState(prefs)
    }

    override suspend fun getSettings(): AppSettings = settingsFlow.first()

    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val current = mapSettings(prefs)
            val next = transform(current)
            if (next.themeColor != current.themeColor) {
                prefs[Keys.THEME_COLOR_USER_SELECTED] = true
            }
            writeSettings(prefs, next)
        }
    }

    override suspend fun replaceSettings(settings: AppSettings) {
        dataStore.edit { prefs ->
            prefs[Keys.THEME_COLOR_USER_SELECTED] = true
            writeSettings(prefs, settings)
        }
    }

    override suspend fun getRestTimerState(): ActiveRestTimerState = restTimerStateFlow.first()

    override suspend fun saveRestTimerState(state: ActiveRestTimerState) {
        dataStore.edit { prefs ->
            prefs[Keys.REST_ACTIVE] = state.isActive
            prefs[Keys.REST_STARTED_AT] = state.startedAtEpochMs
            prefs[Keys.REST_TARGET_ENDS_AT] = state.targetEndsAtEpochMs
            if (state.pausedAtEpochMs != null) {
                prefs[Keys.REST_HAS_PAUSED_AT] = true
                prefs[Keys.REST_PAUSED_AT] = state.pausedAtEpochMs
            } else {
                prefs[Keys.REST_HAS_PAUSED_AT] = false
                prefs.remove(Keys.REST_PAUSED_AT)
            }
            prefs[Keys.REST_TOTAL_SECONDS] = state.totalDurationSeconds
            prefs[Keys.REST_EXERCISE_NAME] = state.exerciseName
            prefs[Keys.REST_SET_LABEL] = state.setLabel
            if (state.lastAlertedTargetEpochMs != null) {
                prefs[Keys.REST_HAS_LAST_ALERTED] = true
                prefs[Keys.REST_LAST_ALERTED_TARGET] = state.lastAlertedTargetEpochMs
            } else {
                prefs[Keys.REST_HAS_LAST_ALERTED] = false
                prefs.remove(Keys.REST_LAST_ALERTED_TARGET)
            }
        }
    }

    override suspend fun clearRestTimerState() {
        saveRestTimerState(ActiveRestTimerState())
    }

    override suspend fun getStandaloneTimersJson(): String? =
        dataStore.data.first()[Keys.STANDALONE_TIMERS_JSON]

    override suspend fun saveStandaloneTimersJson(json: String?) {
        dataStore.edit { prefs ->
            if (json.isNullOrBlank()) {
                prefs.remove(Keys.STANDALONE_TIMERS_JSON)
            } else {
                prefs[Keys.STANDALONE_TIMERS_JSON] = json
            }
        }
    }

    override suspend fun getLastAutoBackupAt(): Long? =
        dataStore.data.first()[Keys.LAST_AUTO_BACKUP_AT]

    override suspend fun setLastAutoBackupAt(ts: Long) {
        dataStore.edit { prefs -> prefs[Keys.LAST_AUTO_BACKUP_AT] = ts }
    }

    override val workoutGuideSeenFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.WORKOUT_GUIDE_SEEN] ?: false
    }

    override suspend fun setWorkoutGuideSeen(seen: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.WORKOUT_GUIDE_SEEN] = seen }
    }

    override suspend fun getLastGcAt(): Long? =
        dataStore.data.first()[Keys.LAST_GC_AT]

    override suspend fun setLastGcAt(ts: Long) {
        dataStore.edit { prefs -> prefs[Keys.LAST_GC_AT] = ts }
    }

    override suspend fun isLegacyMigrationHandled(): Boolean =
        dataStore.data.first()[Keys.LEGACY_MIGRATION_HANDLED] ?: false

    override suspend fun setLegacyMigrationHandled(handled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.LEGACY_MIGRATION_HANDLED] = handled }
    }

    override val repeatedActiveSessionIdFlow: Flow<String?> = dataStore.data.map { prefs ->
        prefs[Keys.REPEATED_ACTIVE_SESSION_ID]
    }

    override suspend fun setRepeatedActiveSessionId(sessionId: String?) {
        dataStore.edit { prefs ->
            if (sessionId.isNullOrBlank()) {
                prefs.remove(Keys.REPEATED_ACTIVE_SESSION_ID)
            } else {
                prefs[Keys.REPEATED_ACTIVE_SESSION_ID] = sessionId
            }
        }
    }

    private fun mapSettings(prefs: Preferences): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: defaults.themeMode,
            themeColor = resolveStoredThemeColor(
                storedName = prefs[Keys.THEME_COLOR],
                userSelected = prefs[Keys.THEME_COLOR_USER_SELECTED] == true,
                defaultColor = defaults.themeColor,
            ),
            language = prefs[Keys.LANGUAGE]
                ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: defaults.language,
            weightUnit = prefs[Keys.WEIGHT_UNIT]
                ?.let { runCatching { WeightUnit.valueOf(it) }.getOrNull() }
                ?: defaults.weightUnit,
            defaultBarbellKg = prefs[Keys.DEFAULT_BARBELL_KG] ?: defaults.defaultBarbellKg,
            availablePlatesKg = prefs[Keys.AVAILABLE_PLATES_KG]
                ?.split(",")
                ?.mapNotNull { it.trim().toDoubleOrNull() }
                ?.filter { it > 0.0 }
                ?.takeIf { it.isNotEmpty() }
                ?: defaults.availablePlatesKg,
            defaultRestSeconds = prefs[Keys.DEFAULT_REST_SECONDS] ?: defaults.defaultRestSeconds,
            warmupRestSeconds = prefs[Keys.WARMUP_REST_SECONDS] ?: defaults.warmupRestSeconds,
            preWarningSeconds = prefs[Keys.PRE_WARNING_SECONDS] ?: defaults.preWarningSeconds,
            finalCountdownTickSeconds = prefs[Keys.FINAL_COUNTDOWN_TICK_SECONDS] ?: defaults.finalCountdownTickSeconds,
            autoRestTimer = prefs[Keys.AUTO_REST_TIMER] ?: defaults.autoRestTimer,
            autoCloseRest = prefs[Keys.AUTO_CLOSE_REST] ?: defaults.autoCloseRest,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: defaults.keepScreenOn,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: defaults.soundEnabled,
            vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: defaults.vibrationEnabled,
            vibrateInBackground = prefs[Keys.VIBRATE_IN_BACKGROUND] ?: defaults.vibrateInBackground,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: defaults.notificationsEnabled,
            showRestCountdownNotification = prefs[Keys.SHOW_REST_COUNTDOWN_NOTIFICATION] ?: defaults.showRestCountdownNotification,
            showActiveWorkoutNotification = prefs[Keys.SHOW_ACTIVE_WORKOUT_NOTIFICATION] ?: defaults.showActiveWorkoutNotification,
            warmupScreenEnabled = prefs[Keys.WARMUP_SCREEN_ENABLED] ?: defaults.warmupScreenEnabled,
            cooldownScreenEnabled = prefs[Keys.COOLDOWN_SCREEN_ENABLED] ?: defaults.cooldownScreenEnabled,
            unilateralHalfSets = prefs[Keys.UNILATERAL_HALF_SETS] ?: defaults.unilateralHalfSets,
            unilateralHalfRestSeconds = prefs[Keys.UNILATERAL_HALF_REST_SECONDS] ?: defaults.unilateralHalfRestSeconds,
            showEffectiveWeight = prefs[Keys.SHOW_EFFECTIVE_WEIGHT] ?: defaults.showEffectiveWeight,
            includeBodyweightInE1rm = prefs[Keys.INCLUDE_BODYWEIGHT_IN_E1RM] ?: defaults.includeBodyweightInE1rm,
            firstDayOfWeek = prefs[Keys.FIRST_DAY_OF_WEEK] ?: defaults.firstDayOfWeek,
            timerPresetsSeconds = prefs[Keys.TIMER_PRESETS_SECONDS]
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?.filter { it in 5..36000 }
                ?.takeIf { it.isNotEmpty() }
                ?: defaults.timerPresetsSeconds,
            prepCountdownSeconds = prefs[Keys.PREP_COUNTDOWN_SECONDS] ?: defaults.prepCountdownSeconds,
            intervalBeepEnabled = prefs[Keys.INTERVAL_BEEP_ENABLED] ?: defaults.intervalBeepEnabled,
            intervalBeepSeconds = prefs[Keys.INTERVAL_BEEP_SECONDS] ?: defaults.intervalBeepSeconds,
            autoSecondsPerRep = prefs[Keys.AUTO_SECONDS_PER_REP] ?: defaults.autoSecondsPerRep,
            autoVoiceCues = prefs[Keys.AUTO_VOICE_CUES] ?: defaults.autoVoiceCues,
            autoCountdownCues = prefs[Keys.AUTO_COUNTDOWN_CUES] ?: defaults.autoCountdownCues,
            oledDimEnabled = prefs[Keys.OLED_DIM_ENABLED] ?: defaults.oledDimEnabled,
            oledDimAfterSeconds = prefs[Keys.OLED_DIM_AFTER_SECONDS] ?: defaults.oledDimAfterSeconds,
            autoOpenSetDialog = prefs[Keys.AUTO_OPEN_SET_DIALOG] ?: defaults.autoOpenSetDialog,
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: defaults.autoBackupEnabled,
            autoBackupIntervalDays = prefs[Keys.AUTO_BACKUP_INTERVAL_DAYS] ?: defaults.autoBackupIntervalDays,
            autoBackupKeepCopies = prefs[Keys.AUTO_BACKUP_KEEP_COPIES] ?: defaults.autoBackupKeepCopies,
            gcAutoEnabled = prefs[Keys.GC_AUTO_ENABLED] ?: defaults.gcAutoEnabled,
            gcIntervalDays = prefs[Keys.GC_INTERVAL_DAYS] ?: defaults.gcIntervalDays,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: defaults.onboardingCompleted,
        )
    }

    private fun writeSettings(prefs: androidx.datastore.preferences.core.MutablePreferences, s: AppSettings) {
        prefs[Keys.THEME_MODE] = s.themeMode.name
        prefs[Keys.THEME_COLOR] = s.themeColor.name
        prefs[Keys.LANGUAGE] = s.language.name
        prefs[Keys.WEIGHT_UNIT] = s.weightUnit.name
        prefs[Keys.DEFAULT_BARBELL_KG] = s.defaultBarbellKg
        prefs[Keys.AVAILABLE_PLATES_KG] = s.availablePlatesKg.joinToString(",")
        prefs[Keys.DEFAULT_REST_SECONDS] = s.defaultRestSeconds
        prefs[Keys.WARMUP_REST_SECONDS] = s.warmupRestSeconds
        prefs[Keys.PRE_WARNING_SECONDS] = s.preWarningSeconds
        prefs[Keys.FINAL_COUNTDOWN_TICK_SECONDS] = s.finalCountdownTickSeconds
        prefs[Keys.AUTO_REST_TIMER] = s.autoRestTimer
        prefs[Keys.AUTO_CLOSE_REST] = s.autoCloseRest
        prefs[Keys.KEEP_SCREEN_ON] = s.keepScreenOn
        prefs[Keys.SOUND_ENABLED] = s.soundEnabled
        prefs[Keys.VIBRATION_ENABLED] = s.vibrationEnabled
        prefs[Keys.VIBRATE_IN_BACKGROUND] = s.vibrateInBackground
        prefs[Keys.NOTIFICATIONS_ENABLED] = s.notificationsEnabled
        prefs[Keys.SHOW_REST_COUNTDOWN_NOTIFICATION] = s.showRestCountdownNotification
        prefs[Keys.SHOW_ACTIVE_WORKOUT_NOTIFICATION] = s.showActiveWorkoutNotification
        prefs[Keys.WARMUP_SCREEN_ENABLED] = s.warmupScreenEnabled
        prefs[Keys.COOLDOWN_SCREEN_ENABLED] = s.cooldownScreenEnabled
        prefs[Keys.UNILATERAL_HALF_SETS] = s.unilateralHalfSets
        prefs[Keys.UNILATERAL_HALF_REST_SECONDS] = s.unilateralHalfRestSeconds
        prefs[Keys.SHOW_EFFECTIVE_WEIGHT] = s.showEffectiveWeight
        prefs[Keys.INCLUDE_BODYWEIGHT_IN_E1RM] = s.includeBodyweightInE1rm
        prefs[Keys.FIRST_DAY_OF_WEEK] = s.firstDayOfWeek
        prefs[Keys.TIMER_PRESETS_SECONDS] = s.timerPresetsSeconds.joinToString(",")
        prefs[Keys.PREP_COUNTDOWN_SECONDS] = s.prepCountdownSeconds
        prefs[Keys.INTERVAL_BEEP_ENABLED] = s.intervalBeepEnabled
        prefs[Keys.INTERVAL_BEEP_SECONDS] = s.intervalBeepSeconds
        prefs[Keys.AUTO_SECONDS_PER_REP] = s.autoSecondsPerRep
        prefs[Keys.AUTO_VOICE_CUES] = s.autoVoiceCues
        prefs[Keys.AUTO_COUNTDOWN_CUES] = s.autoCountdownCues
        prefs[Keys.OLED_DIM_ENABLED] = s.oledDimEnabled
        prefs[Keys.OLED_DIM_AFTER_SECONDS] = s.oledDimAfterSeconds
        prefs[Keys.AUTO_OPEN_SET_DIALOG] = s.autoOpenSetDialog
        prefs[Keys.AUTO_BACKUP_ENABLED] = s.autoBackupEnabled
        prefs[Keys.AUTO_BACKUP_INTERVAL_DAYS] = s.autoBackupIntervalDays
        prefs[Keys.AUTO_BACKUP_KEEP_COPIES] = s.autoBackupKeepCopies
        prefs[Keys.GC_AUTO_ENABLED] = s.gcAutoEnabled
        prefs[Keys.GC_INTERVAL_DAYS] = s.gcIntervalDays
        prefs[Keys.ONBOARDING_COMPLETED] = s.onboardingCompleted
    }

    private fun mapRestState(prefs: Preferences): ActiveRestTimerState {
        val active = prefs[Keys.REST_ACTIVE] ?: false
        if (!active) return ActiveRestTimerState()
        val hasPaused = prefs[Keys.REST_HAS_PAUSED_AT] ?: false
        return ActiveRestTimerState(
            isActive = true,
            startedAtEpochMs = prefs[Keys.REST_STARTED_AT] ?: 0L,
            targetEndsAtEpochMs = prefs[Keys.REST_TARGET_ENDS_AT] ?: 0L,
            pausedAtEpochMs = if (hasPaused) prefs[Keys.REST_PAUSED_AT] else null,
            totalDurationSeconds = prefs[Keys.REST_TOTAL_SECONDS] ?: 0,
            exerciseName = prefs[Keys.REST_EXERCISE_NAME] ?: "",
            setLabel = prefs[Keys.REST_SET_LABEL] ?: "",
            lastAlertedTargetEpochMs = if (prefs[Keys.REST_HAS_LAST_ALERTED] == true) {
                prefs[Keys.REST_LAST_ALERTED_TARGET]
            } else null,
        )
    }
}
