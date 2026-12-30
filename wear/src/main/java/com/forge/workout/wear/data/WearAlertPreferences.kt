package com.forge.workout.wear.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class WearRestSoundOverride {
    FOLLOW_PHONE,
    MUTED,
    ENABLED,
    ;

    companion object {
        fun fromStorageName(raw: String?): WearRestSoundOverride =
            entries.firstOrNull { it.name == raw } ?: FOLLOW_PHONE
    }
}

object WearRestSoundPolicy {
    fun effectiveSoundEnabled(
        phoneSoundEnabled: Boolean,
        override: WearRestSoundOverride,
    ): Boolean = when (override) {
        WearRestSoundOverride.FOLLOW_PHONE -> phoneSoundEnabled
        WearRestSoundOverride.MUTED -> false
        WearRestSoundOverride.ENABLED -> true
    }

    fun toggledOverride(
        phoneSoundEnabled: Boolean,
        currentOverride: WearRestSoundOverride,
    ): WearRestSoundOverride {
        val currentlyEnabled = effectiveSoundEnabled(phoneSoundEnabled, currentOverride)
        val desiredEnabled = !currentlyEnabled
        return when {
            desiredEnabled == phoneSoundEnabled -> WearRestSoundOverride.FOLLOW_PHONE
            desiredEnabled -> WearRestSoundOverride.ENABLED
            else -> WearRestSoundOverride.MUTED
        }
    }
}

class WearAlertPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _restSoundOverride = MutableStateFlow(
        WearRestSoundOverride.fromStorageName(prefs.getString(KEY_REST_SOUND_OVERRIDE, null)),
    )
    val restSoundOverride: StateFlow<WearRestSoundOverride> = _restSoundOverride.asStateFlow()

    @Synchronized
    fun toggleRestSound(phoneSoundEnabled: Boolean): WearRestSoundOverride {
        val next = WearRestSoundPolicy.toggledOverride(
            phoneSoundEnabled = phoneSoundEnabled,
            currentOverride = _restSoundOverride.value,
        )
        prefs.edit { putString(KEY_REST_SOUND_OVERRIDE, next.name) }
        _restSoundOverride.value = next
        return next
    }

    companion object {
        private const val PREFS_NAME = "forge_wear_alert_prefs"
        private const val KEY_REST_SOUND_OVERRIDE = "rest_sound_override"

        fun readRestSoundOverride(context: Context): WearRestSoundOverride {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return WearRestSoundOverride.fromStorageName(prefs.getString(KEY_REST_SOUND_OVERRIDE, null))
        }
    }
}
