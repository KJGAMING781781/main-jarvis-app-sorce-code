package com.example.automation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import com.example.data.ConversationDao
import com.example.data.NoteEntity
import com.example.model.JarvisAction
import com.example.services.NotificationInboxBus
import java.net.URLEncoder
import java.util.UUID

class CommandExecutor(
    private val context: Context,
    private val appLauncher: AppLauncher,
    private val deviceController: DeviceController,
    private val dao: ConversationDao
) {

    suspend fun execute(action: JarvisAction): Result<String> {
        return when (action) {
            is JarvisAction.OpenApp -> appLauncher.openApp(action.appName, action.packageName)
            is JarvisAction.GoHome -> {
                if (JarvisAccessibilityService.performHome()) {
                    Result.success("Navigated Home via Accessibility")
                } else {
                    appLauncher.goHome()
                }
            }
            is JarvisAction.ToggleFlashlight -> deviceController.toggleFlashlight(action.enable)
            is JarvisAction.MediaVolume -> deviceController.adjustMediaVolume(action.direction, action.percent)
            is JarvisAction.MediaPlayback -> deviceController.dispatchMediaCommand(action.command)
            is JarvisAction.OpenSystemSetting -> deviceController.openSystemSetting(action.settingType)
            is JarvisAction.SetDoNotDisturb -> deviceController.setDoNotDisturb(action.enable)
            is JarvisAction.SetAlarm -> launchAlarm(action)
            is JarvisAction.SetTimer -> launchTimer(action)
            is JarvisAction.CreateCalendarEvent -> launchCalendarEvent(action)
            is JarvisAction.SaveNote -> {
                dao.upsertNote(
                    NoteEntity(
                        id = UUID.randomUUID().toString(),
                        content = action.noteContent,
                        timestampMillis = System.currentTimeMillis(),
                        isCompleted = false
                    )
                )
                Result.success("Saved note: ${action.noteContent}")
            }
            is JarvisAction.PrepareSms -> launchSmsDraft(action)
            is JarvisAction.PrepareWhatsApp -> launchWhatsAppDraft(action)
            is JarvisAction.InitiateCall -> launchDialer(action)
            is JarvisAction.WebSearch -> launchWebSearch(action.query)
            is JarvisAction.ReadNotifications -> {
                val items = NotificationInboxBus.recentNotifications.value
                if (items.isEmpty()) {
                    Result.success("No active external notifications found (or Notification Access is disabled).")
                } else {
                    val summary = items.take(3).joinToString(" | ") { "${it.appName}: ${it.title} ${it.text}".trim() }
                    Result.success(summary)
                }
            }
            is JarvisAction.SwitchPersonality -> Result.success("Switched to ${action.mode.title}")
            is JarvisAction.SwitchVoice -> Result.success("Voice switched to ${action.profile.label}, Sir.")
            is JarvisAction.SwitchLanguage -> Result.success("Language switched to ${action.language.displayName}, Sir.")
            is JarvisAction.DeviceDiagnostics -> Result.success(action.subtitle)
            is JarvisAction.SetCallerAnnouncement -> Result.success(
                if (action.enable) "Caller announcement enabled, Sir." else "Caller announcement disabled, Sir."
            )
            is JarvisAction.SetAutoAnswerCalls -> Result.success(
                if (action.enable) "Automatic call answering activated, Sir." else "Automatic call answering deactivated, Sir."
            )
        }
    }

    private fun launchAlarm(action: JarvisAction.SetAlarm): Result<String> = runCatching {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, action.hour24)
            putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        "Alarm staged for ${action.subtitle}"
    }

    private fun launchTimer(action: JarvisAction.SetTimer): Result<String> = runCatching {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, action.seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        "Timer started for ${action.subtitle}"
    }

    private fun launchCalendarEvent(action: JarvisAction.CreateCalendarEvent): Result<String> = runCatching {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, action.eventTitle)
            putExtra(CalendarContract.Events.DESCRIPTION, action.description)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        "Calendar editor opened for ${action.eventTitle}"
    }

    private fun launchSmsDraft(action: JarvisAction.PrepareSms): Result<String> = runCatching {
        val uri = Uri.parse("smsto:${Uri.encode(action.recipient)}")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            putExtra("sms_body", action.body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        "SMS composer opened"
    }

    private fun launchWhatsAppDraft(action: JarvisAction.PrepareWhatsApp): Result<String> = runCatching {
        val encoded = URLEncoder.encode(action.message, "UTF-8")
        val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/?text=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(waIntent)
        "WhatsApp message staged"
    }

    private fun launchDialer(action: JarvisAction.InitiateCall): Result<String> = runCatching {
        val digits = action.phoneNumberOrQuery.filter { it.isDigit() || it == '+' }
        val intent = if (digits.length >= 3) {
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits"))
        } else {
            Intent(Intent.ACTION_DIAL)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        "Dialer opened for ${action.phoneNumberOrQuery}"
    }

    private fun launchWebSearch(query: String): Result<String> = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        "Searching Google for \"$query\""
    }
}
