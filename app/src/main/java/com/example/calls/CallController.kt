package com.example.calls

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
import com.example.services.JarvisNotificationListener

/**
 * Real Android telephony & audio controller for answering, rejecting, and silencing
 * incoming calls without interfering with normal audio after the call ends.
 */
class CallController(private val context: Context) {

    private val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var savedRingVolume: Int? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun answerCall(): Result<Unit> {
        val hasAnswerPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        if (hasAnswerPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val accepted = runCatching {
                telecomManager?.acceptRingingCall()
                true
            }.getOrDefault(false)
            if (accepted) return Result.success(Unit)
        }

        // OEM fallback via Notification Listener action if enabled
        if (JarvisNotificationListener.triggerIncomingCallAction(answer = true)) {
            return Result.success(Unit)
        }

        return Result.failure(
            IllegalStateException(
                if (!hasAnswerPerm) "Grant Answer Phone Calls permission in JARVIS Settings."
                else "Unable to answer call via TelecomManager."
            )
        )
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun rejectCall(): Result<Unit> {
        val hasAnswerPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        if (hasAnswerPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val ended = runCatching {
                telecomManager?.endCall() == true
            }.getOrDefault(false)
            if (ended) return Result.success(Unit)
        }

        // OEM fallback via Notification Listener action if enabled
        if (JarvisNotificationListener.triggerIncomingCallAction(answer = false)) {
            return Result.success(Unit)
        }

        return Result.failure(
            IllegalStateException(
                if (!hasAnswerPerm) "Grant Answer Phone Calls permission in JARVIS Settings."
                else "Unable to reject call via TelecomManager."
            )
        )
    }

    @SuppressLint("MissingPermission")
    fun silenceCall(): Result<Unit> = runCatching {
        val hasReadOrAnswer =
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && hasReadOrAnswer) {
            telecomManager?.silenceRinger()
        } else {
            duckRingtone(targetLevel = 0)
        }
        Unit
    }

    fun prepareAudioForAnnouncement() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest == null) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .build()
                am.requestAudioFocus(req)
                audioFocusRequest = req
            }
        }
        duckRingtone(targetLevel = 1)
    }

    private fun duckRingtone(targetLevel: Int) {
        val am = audioManager ?: return
        runCatching {
            if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                val current = am.getStreamVolume(AudioManager.STREAM_RING)
                if (savedRingVolume == null) {
                    savedRingVolume = current
                }
                if (current > targetLevel) {
                    am.setStreamVolume(AudioManager.STREAM_RING, targetLevel.coerceAtLeast(0), 0)
                }
            }
        }
    }

    fun restoreAudioAfterCall() {
        val am = audioManager ?: return
        savedRingVolume?.let { prev ->
            runCatching {
                if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                    am.setStreamVolume(AudioManager.STREAM_RING, prev, 0)
                }
            }
            savedRingVolume = null
        }
        audioFocusRequest?.let { req ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { am.abandonAudioFocusRequest(req) }
            }
            audioFocusRequest = null
        }
    }
}
