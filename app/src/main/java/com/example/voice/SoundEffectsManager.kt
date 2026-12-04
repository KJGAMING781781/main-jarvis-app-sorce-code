package com.example.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Synthesizes crisp, zero-latency futuristic HUD sound effects via AudioTrack
 * when the microphone is activated, wake word is detected, or actions confirm.
 */
class SoundEffectsManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun playSubtleActivationTone() {
        scope.launch {
            // Subtle, crisp Gemini-inspired futuristic harmonic lock-on pulse (~150ms, gentle gain)
            val sampleRate = 44100
            val durationSec = 0.15
            val numSamples = (sampleRate * durationSec).toInt()
            val pcm = ShortArray(numSamples)

            for (i in 0 until numSamples) {
                val t = i / sampleRate.toDouble()
                val progress = i / numSamples.toDouble()
                val env = sin(PI * progress) * exp(-1.6 * progress)
                val freq = 587.33 + 293.66 * progress * progress // D5 -> A5 smooth glide
                val sample = sin(2.0 * PI * freq * t) * 0.68 +
                    sin(2.0 * PI * (freq * 1.5) * t) * 0.22
                pcm[i] = (sample * env * 10500.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            playPcmBuffer(pcm, sampleRate)
        }
    }

    fun playMicActivateSound() {
        playSubtleActivationTone()
    }

    fun playWakeWordChime() {
        playSubtleActivationTone()
    }

    fun playActionConfirmSound() {
        scope.launch {
            val sampleRate = 44100
            val numSamples = (sampleRate * 0.14).toInt()
            val pcm = ShortArray(numSamples)
            for (i in 0 until numSamples) {
                val t = i / sampleRate.toDouble()
                val p = i / numSamples.toDouble()
                val env = exp(-4.5 * p)
                val sample = sin(2.0 * PI * 1046.5 * t) * 0.6 + sin(2.0 * PI * 1567.98 * t) * 0.3
                pcm[i] = (sample * env * 15000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            playPcmBuffer(pcm, sampleRate)
        }
    }

    fun playErrorPulse() {
        scope.launch {
            val sampleRate = 44100
            val numSamples = (sampleRate * 0.22).toInt()
            val pcm = ShortArray(numSamples)
            for (i in 0 until numSamples) {
                val t = i / sampleRate.toDouble()
                val p = i / numSamples.toDouble()
                val env = sin(PI * p)
                val freq = 340.0 - 110.0 * p
                val sample = sin(2.0 * PI * freq * t) * 0.7
                pcm[i] = (sample * env * 14000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            playPcmBuffer(pcm, sampleRate)
        }
    }

    private fun playPcmBuffer(pcm: ShortArray, sampleRate: Int) {
        runCatching {
            val bufferBytes = pcm.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((pcm.size * 1000L / sampleRate) + 40L)
            track.stop()
            track.release()
        }
    }
}
