package com.forge.workout.wear

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forge.workout.wear.data.WearOngoingActivityHelper
import com.forge.workout.wear.ui.WearWorkoutScreen

class WearMainActivity : ComponentActivity() {

    // WearMainActivity extends ComponentActivity (not FragmentActivity), so the transitive
    // androidx.fragment:1.1.0 pulled by play-services-basement does not affect this launcher.
    @SuppressLint("InvalidFragmentVersionForActivityResult")
    private val requestNotificationsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                (application as WearApplication).repository.requestSync(force = true)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as WearApplication

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            val snapshot by app.repository.snapshot.collectAsStateWithLifecycle()
            val clockAnchor by app.repository.clockAnchor.collectAsStateWithLifecycle()
            val connectionState by app.repository.connectionState.collectAsStateWithLifecycle()
            val restSoundOverride by app.alertPreferences.restSoundOverride.collectAsStateWithLifecycle()

            WearWorkoutScreen(
                snapshot = snapshot,
                clockAnchor = clockAnchor,
                connectionState = connectionState,
                restSoundOverride = restSoundOverride,
                haptics = app.haptics,
                alertPlayer = app.alertPlayer,
                onToggleRestSound = {
                    app.alertPreferences.toggleRestSound(app.repository.snapshot.value.soundEnabled)
                },
                onSendCommand = app.repository::sendCommand,
                onRequestSync = { app.repository.requestSync(force = true) },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        val app = application as WearApplication
        app.isActivityResumed.set(true)
        WearOngoingActivityHelper.cancelOpenPrompt(this)
        app.repository.requestSync()
    }

    override fun onPause() {
        (application as WearApplication).isActivityResumed.set(false)
        super.onPause()
    }
}
