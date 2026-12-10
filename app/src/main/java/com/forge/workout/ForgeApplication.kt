package com.forge.workout

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.forge.workout.di.AppContainer
import com.forge.workout.widget.ActiveWorkoutWidgetProvider
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

class ForgeApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val startedActivities = AtomicInteger(0)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: Activity) {
                    val wasInForeground = container.isAppInForeground
                    container.isAppInForeground = startedActivities.incrementAndGet() > 0
                    if (!wasInForeground && container.isAppInForeground) {
                        container.activeWorkoutNotificationCoordinator.onAppEnteredForeground()
                    }
                }

                override fun onActivityStopped(activity: Activity) {
                    val remaining = startedActivities.decrementAndGet().coerceAtLeast(0)
                    if (remaining == 0) {
                        startedActivities.set(0)
                        container.appScope.launch {
                            runCatching { ActiveWorkoutWidgetProvider.updateAll(this@ForgeApplication) }
                        }
                    }
                    container.isAppInForeground = remaining > 0
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )
        container.activeWorkoutNotificationCoordinator.start()
        container.wearWorkoutSyncBridge.start()
        container.syncBootstrap.start()
        container.maintenanceScheduler.scheduleOnBoot()
    }
}
