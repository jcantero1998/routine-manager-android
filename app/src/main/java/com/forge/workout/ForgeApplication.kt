package com.forge.workout

import android.app.Application
import com.forge.workout.di.AppContainer

class ForgeApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.syncBootstrap.start()
        container.maintenanceScheduler.scheduleOnBoot()
    }
}
