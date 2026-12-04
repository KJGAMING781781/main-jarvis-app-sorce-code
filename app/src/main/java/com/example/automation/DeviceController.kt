package com.example.automation

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import com.example.model.DeviceTelemetry
import java.util.Locale

class DeviceController(private val context: Context) {

    @Volatile
    private var flashlightState: Boolean = false

    fun readTelemetry(): DeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val netLabel = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Online"
        }

        val freeGb = runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val bytes = stat.availableBytes
            String.format(Locale.US, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }.getOrDefault("—")

        val hasFlash = runCatching {
            val camMgr = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            camMgr?.cameraIdList?.any { id ->
                camMgr.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } == true
        }.getOrDefault(false)

        val sensorMgr = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val lightSensorAvailable = sensorMgr?.getDefaultSensor(Sensor.TYPE_LIGHT) != null

        return DeviceTelemetry(
            batteryPercent = percent,
            isCharging = charging,
            isNetworkConnected = connected,
            networkLabel = netLabel,
            deviceModel = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            androidVersion = Build.VERSION.RELEASE ?: "14",
            availableStorageGb = freeGb,
            lightLux = if (lightSensorAvailable) 0f else null,
            hasFlashlight = hasFlash,
            isFlashlightOn = flashlightState
        )
    }

    fun toggleFlashlight(enable: Boolean): Result<String> = runCatching {
        val camMgr = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: throw IllegalStateException("Camera service unavailable.")
        val camId = camMgr.cameraIdList.firstOrNull { id ->
            camMgr.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: throw IllegalStateException("No hardware flashlight found on this device.")

        camMgr.setTorchMode(camId, enable)
        flashlightState = enable
        if (enable) "Flashlight enabled" else "Flashlight disabled"
    }

    fun adjustMediaVolume(direction: String, targetPercent: Int? = null): Result<String> = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: throw IllegalStateException("AudioManager unavailable.")
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val next = when (direction.uppercase(Locale.ROOT)) {
            "MUTE" -> 0
            "DOWN" -> (current - (maxVol / 6).coerceAtLeast(1)).coerceAtLeast(0)
            "SET" -> ((targetPercent ?: 50).coerceIn(0, 100) * maxVol) / 100
            else -> (current + (maxVol / 6).coerceAtLeast(1)).coerceAtMost(maxVol)
        }
        am.setStreamVolume(AudioManager.STREAM_MUSIC, next, AudioManager.FLAG_SHOW_UI)
        val pct = if (maxVol > 0) (next * 100) / maxVol else 0
        "Media volume set to $pct%"
    }

    fun getMediaVolumePercent(): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 50
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return (am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100) / maxVol
    }

    fun dispatchMediaCommand(command: String): Result<String> = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: throw IllegalStateException("AudioManager unavailable.")
        val keyCode = when (command.uppercase(Locale.ROOT)) {
            "NEXT" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "PREVIOUS" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        val eventTime = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
        "Media command $command dispatched"
    }

    fun setDoNotDisturb(enable: Boolean): Result<String> = runCatching {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: throw IllegalStateException("NotificationManager unavailable.")
        if (!nm.isNotificationPolicyAccessGranted) {
            openSystemSetting("DND")
            throw IllegalStateException("Grant Do Not Disturb access in Android Settings first.")
        }
        val filter = if (enable) {
            NotificationManager.INTERRUPTION_FILTER_PRIORITY
        } else {
            NotificationManager.INTERRUPTION_FILTER_ALL
        }
        nm.setInterruptionFilter(filter)
        if (enable) "Do Not Disturb enabled" else "Do Not Disturb disabled"
    }

    fun openSystemSetting(settingType: String): Result<String> = runCatching {
        val action = when (settingType.uppercase(Locale.ROOT)) {
            "WIFI" -> Settings.ACTION_WIFI_SETTINGS
            "BLUETOOTH" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "LOCATION" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "DISPLAY" -> Settings.ACTION_DISPLAY_SETTINGS
            "DND" -> Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
            "BATTERY" -> Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        "Opened $settingType settings"
    }
}
