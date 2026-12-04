package com.example.services

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Restarts JARVIS background wake-word service after device reboot only when user has enabled
 * Start on Boot, Wake-Word is enabled, microphone permission is granted, and Android permits
 * foreground service launch from boot.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = SettingsRepository(context.applicationContext).getCurrentSettings()
                val hasMic = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED

                // Android 15 (API 35) restricts microphone FGS starts from BOOT_COMPLETED without user interaction
                val bootFgsAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM
                if (settings.startOnBoot && settings.wakeWordEnabled && hasMic && bootFgsAllowed) {
                    runCatching { JarvisForegroundService.start(context.applicationContext) }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
