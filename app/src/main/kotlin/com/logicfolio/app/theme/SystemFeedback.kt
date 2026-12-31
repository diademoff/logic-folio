package com.logicfolio.app.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect

/** Share the same battery policy across controls, board feedback and decorative lighting. */
@Composable
internal fun rememberPowerSaveMode(feedback: FolioFeedback): State<Boolean> {
    val context = LocalContext.current.applicationContext
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    val saving = remember(power) { mutableStateOf(power?.isPowerSaveMode == true) }
    LifecycleStartEffect(context, feedback) {
        fun refresh() {
            saving.value = power?.isPowerSaveMode == true
            feedback.refreshSystemFeedback(saving.value)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh()
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED).apply {
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        refresh()
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }
    return saving
}
