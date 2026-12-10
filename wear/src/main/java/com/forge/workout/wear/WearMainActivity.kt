package com.forge.workout.wear

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forge.workout.wear.data.WearOngoingActivityHelper
import com.forge.workout.wear.ui.WearWorkoutScreen

class WearMainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as WearApplication

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestPermissions(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQ_POST_NOTIFICATIONS,
                )
            }
        }

        setContent {
            val snapshot by app.repository.snapshot.collectAsStateWithLifecycle()
            val connectionState by app.repository.connectionState.collectAsStateWithLifecycle()

            WearWorkoutScreen(
                snapshot = snapshot,
                connectionState = connectionState,
                haptics = app.haptics,
                alertPlayer = app.alertPlayer,
                onSendCommand = app.repository::sendCommand,
                onRequestSync = app.repository::requestSync,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        WearOngoingActivityHelper.cancelOpenPrompt(this)
        (application as WearApplication).repository.requestSync()
    }

    @Suppress("DEPRECATION")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_POST_NOTIFICATIONS &&
            grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        ) {
            (application as WearApplication).repository.requestSync()
        }
    }

    private companion object {
        const val REQ_POST_NOTIFICATIONS = 1001
    }
}
