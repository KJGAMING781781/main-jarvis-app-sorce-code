package com.example.automation

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import java.util.Locale

data class QuickLaunchTarget(
    val displayName: String,
    val packageHint: String?,
    val isAvailable: Boolean
)

class AppLauncher(private val context: Context) {

    private val knownPackages = mapOf(
        "youtube" to "com.google.android.youtube",
        "chrome" to "com.android.chrome",
        "whatsapp" to "com.whatsapp",
        "spotify" to "com.spotify.music",
        "maps" to "com.google.android.apps.maps",
        "gmail" to "com.google.android.gm",
        "photos" to "com.google.android.apps.photos"
    )

    fun getQuickLaunchTargets(): List<QuickLaunchTarget> {
        return listOf(
            QuickLaunchTarget("YouTube", "com.google.android.youtube", isPackageInstalled("com.google.android.youtube")),
            QuickLaunchTarget("Chrome", "com.android.chrome", isPackageInstalled("com.android.chrome")),
            QuickLaunchTarget("Camera", null, true),
            QuickLaunchTarget("Gallery", null, true),
            QuickLaunchTarget("WhatsApp", "com.whatsapp", isPackageInstalled("com.whatsapp")),
            QuickLaunchTarget("Contacts", null, true),
            QuickLaunchTarget("Maps", "com.google.android.apps.maps", isPackageInstalled("com.google.android.apps.maps")),
            QuickLaunchTarget("Settings", null, true)
        )
    }

    fun openApp(appName: String, explicitPackage: String? = null): Result<String> {
        val lower = appName.trim().lowercase(Locale.ROOT)
        return runCatching {
            // Special system destinations first
            when {
                lower.contains("camera") -> {
                    val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (intent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(intent)
                        return@runCatching "Opened Camera"
                    }
                }
                lower.contains("gallery") || lower.contains("photos") -> {
                    val photosPkg = knownPackages["photos"]
                    if (photosPkg != null && launchByPackage(photosPkg)) return@runCatching "Opened Gallery / Photos"
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        type = "image/*"
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (intent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(intent)
                        return@runCatching "Opened Gallery"
                    }
                }
                lower.contains("contact") -> {
                    val intent = Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    return@runCatching "Opened Contacts"
                }
                lower == "settings" || lower == "device settings" -> {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    return@runCatching "Opened Settings"
                }
            }

            val pkg = explicitPackage ?: knownPackages.entries.firstOrNull { lower.contains(it.key) }?.value
            if (pkg != null && launchByPackage(pkg)) {
                return@runCatching "Opened $appName"
            }

            // Query launcher activities matching name
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = context.packageManager.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
            val match = resolved.firstOrNull { info ->
                val label = info.loadLabel(context.packageManager).toString().lowercase(Locale.ROOT)
                label.contains(lower) || lower.contains(label)
            }
            if (match != null) {
                val launch = context.packageManager.getLaunchIntentForPackage(match.activityInfo.packageName)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launch)
                    return@runCatching "Opened ${match.loadLabel(context.packageManager)}"
                }
            }

            throw IllegalStateException("$appName is not installed on this device.")
        }
    }

    fun goHome(): Result<String> = runCatching {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(home)
        "Returned to Android Home screen"
    }

    private fun isPackageInstalled(packageName: String): Boolean {
        return context.packageManager.getLaunchIntentForPackage(packageName) != null
    }

    private fun launchByPackage(packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
    }
}
