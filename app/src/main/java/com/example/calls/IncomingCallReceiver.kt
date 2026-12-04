package com.example.calls

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import com.example.JarvisApplication

/**
 * Listens for Android incoming call state broadcasts (works even when app is closed or screen is locked)
 * and forwards real call state changes to IncomingCallCoordinator.
 */
class IncomingCallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val stateExtra = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        @Suppress("DEPRECATION")
        val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

        val app = context.applicationContext as? JarvisApplication ?: return
        val coordinator = app.incomingCallCoordinator

        when (stateExtra) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                coordinator.onCallRingingDetected(
                    source = "receiver",
                    rawPhoneNumber = incomingNumber,
                    fallbackDisplayName = null
                )
            }
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                coordinator.onCallOffHookOrAnsweredExternally()
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                coordinator.onCallEndedOrIdle()
            }
        }
    }
}
