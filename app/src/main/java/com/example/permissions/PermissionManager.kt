package com.example.permissions

import android.Manifest
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import androidx.core.content.ContextCompat
import com.example.automation.JarvisAccessibilityService
import com.example.model.PermissionStatusSnapshot
import com.example.services.JarvisNotificationListener

class PermissionManager(private val context: Context) {

    fun snapshot(): PermissionStatusSnapshot {
        return PermissionStatusSnapshot(
            microphoneGranted = hasPermission(Manifest.permission.RECORD_AUDIO),
            notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                hasPermission(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                true
            },
            cameraGranted = hasPermission(Manifest.permission.CAMERA),
            contactsGranted = hasPermission(Manifest.permission.READ_CONTACTS),
            callPhoneGranted = hasPermission(Manifest.permission.CALL_PHONE),
            phoneStateGranted = hasPermission(Manifest.permission.READ_PHONE_STATE),
            callLogGranted = hasPermission(Manifest.permission.READ_CALL_LOG),
            answerPhoneCallsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                hasPermission(Manifest.permission.ANSWER_PHONE_CALLS)
            } else {
                true
            },
            callScreeningRoleHeld = isCallScreeningRoleHeld(),
            notificationListenerEnabled = isNotificationListenerEnabled(),
            accessibilityEnabled = isAccessibilityServiceEnabled(),
            dndPolicyGranted = isDndAccessGranted(),
            batteryOptimizationIgnored = isIgnoringBatteryOptimizations(),
            overlayGranted = isOverlayPermissionGranted()
        )
    }

    fun isCallScreeningRoleHeld(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            val rm = context.getSystemService(RoleManager::class.java)
            rm?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true &&
                rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
        }.getOrDefault(false)
    }

    fun createCallScreeningRoleIntent(): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true) {
                rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
            } else null
        }.getOrNull()
    }

    fun isOverlayPermissionGranted(): Boolean = Settings.canDrawOverlays(context)

    fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun isNotificationListenerEnabled(): Boolean {
        val cn = ComponentName(context, JarvisNotificationListener::class.java)
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        return !flat.isNullOrBlank() && flat.contains(cn.flattenToString())
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        val enabled = Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0)
        if (enabled != 1) return false
        val expected = ComponentName(context, JarvisAccessibilityService::class.java).flattenToString()
        val settingValue = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(settingValue)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expected, ignoreCase = true)) return true
        }
        return false
    }

    fun isDndAccessGranted(): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        return nm?.isNotificationPolicyAccessGranted == true
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    }

    fun openAccessibilitySettings() = launchSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)

    fun openNotificationListenerSettings() = launchSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

    fun openDndPolicySettings() = launchSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)

    fun openOverlaySettings() {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onFailure {
            launchSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
        }
    }

    fun openDefaultAssistantSettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure {
            launchSettings(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        }
    }

    fun openAppDetailsSettings() {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun openBatteryOptimizationSettings() {
        runCatching {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
            } else {
                launchSettings(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            }
        }.onFailure {
            launchSettings(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
    }

    private fun launchSettings(action: String) {
        runCatching {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
