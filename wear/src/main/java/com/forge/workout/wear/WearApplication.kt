package com.forge.workout.wear

import android.app.Application
import com.forge.workout.wear.data.WearAlertPlayer
import com.forge.workout.wear.data.WearHaptics
import com.forge.workout.wear.data.WearWorkoutRepository

class WearApplication : Application() {
    lateinit var repository: WearWorkoutRepository
        private set
    lateinit var haptics: WearHaptics
        private set
    lateinit var alertPlayer: WearAlertPlayer
        private set

    override fun onCreate() {
        super.onCreate()
        repository = WearWorkoutRepository(this)
        haptics = WearHaptics(this)
        alertPlayer = WearAlertPlayer(this)
        repository.start()
    }
}
