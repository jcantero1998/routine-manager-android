package com.forge.workout.wear

import android.app.Application
import com.forge.workout.wear.data.WearAlertPlayer
import com.forge.workout.wear.data.WearAlertPreferences
import com.forge.workout.wear.data.WearHaptics
import com.forge.workout.wear.data.WearRestAlertTracker
import com.forge.workout.wear.data.WearWorkoutRepository
import java.util.concurrent.atomic.AtomicBoolean

class WearApplication : Application() {
    val isActivityResumed = AtomicBoolean(false)

    lateinit var repository: WearWorkoutRepository
        private set
    lateinit var haptics: WearHaptics
        private set
    lateinit var alertPlayer: WearAlertPlayer
        private set
    lateinit var alertPreferences: WearAlertPreferences
        private set

    override fun onCreate() {
        super.onCreate()
        repository = WearWorkoutRepository(this)
        haptics = WearHaptics(this)
        alertPlayer = WearAlertPlayer(this)
        alertPreferences = WearAlertPreferences(this)
        WearRestAlertTracker.preloadAsync(this)
        repository.start()
    }
}
