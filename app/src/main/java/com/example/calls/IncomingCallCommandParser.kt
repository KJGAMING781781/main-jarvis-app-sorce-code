package com.example.calls

import java.util.Locale

enum class CallVoiceIntent {
    ANSWER,
    REJECT,
    WAIT,
    SILENCE,
    WHO_IS_CALLING,
    UNCLEAR
}

/**
 * Pure-Kotlin natural language & accent-tolerant parser for incoming call voice commands.
 * Designed to avoid false positives on unrelated background speech.
 */
object IncomingCallCommandParser {

    private val exactAnswerPhrases = setOf(
        "yes",
        "yeah",
        "yep",
        "yup",
        "sure",
        "okay",
        "ok",
        "haan",
        "haanji",
        "ha",
        "receive",
        "answer",
        "accept",
        "pick up",
        "pickup"
    )

    private val answerPatterns = listOf(
        "receive the call",
        "receive call",
        "receive this call",
        "receive it",
        "answer the call",
        "answer call",
        "answer this call",
        "answer it",
        "accept the call",
        "accept call",
        "pick up the call",
        "pick up call",
        "pickup the call",
        "take the call",
        "take this call",
        "attend the call",
        "yes receive",
        "yes answer",
        "yes please",
        "yes sir",
        "yes jarvis",
        "ok answer",
        "ok receive",
        "okay answer",
        "okay receive",
        "call uthao",
        "phone uthao",
        "कॉल उठाओ",
        "फोन उठाओ",
        "हां उठाओ"
    )

    private val exactRejectPhrases = setOf(
        "no",
        "nope",
        "nah",
        "reject",
        "decline",
        "dismiss",
        "ignore",
        "cut",
        "nahi",
        "nhi",
        "mat uthao"
    )

    private val rejectPatterns = listOf(
        "reject the call",
        "reject call",
        "reject this call",
        "reject it",
        "decline the call",
        "decline call",
        "decline this call",
        "decline it",
        "cut the call",
        "cut call",
        "cut it",
        "end the call",
        "end call",
        "hang up",
        "dismiss the call",
        "ignore the call",
        "don't answer",
        "do not answer",
        "don't receive",
        "do not receive",
        "no reject",
        "no decline",
        "no thanks",
        "no sir",
        "no jarvis",
        "call kaat do",
        "call kato",
        "कॉल काटो",
        "फोन काटो",
        "नहीं"
    )

    private val silencePatterns = listOf(
        "silence the call",
        "silence call",
        "silence ringtone",
        "silence ringer",
        "silence it",
        "silence",
        "silent the call",
        "silent",
        "mute the call",
        "mute call",
        "mute ringtone",
        "mute ringer",
        "mute it",
        "stop ringing",
        "quiet",
        "ringtone band karo",
        "साइलेंट"
    )

    private val waitPatterns = listOf(
        "wait",
        "wait a second",
        "wait a moment",
        "wait please",
        "wait sir",
        "wait jarvis",
        "hold on",
        "hold",
        "give me a second",
        "give me a moment",
        "one second",
        "one moment",
        "just a second",
        "just a moment",
        "ruko",
        "एक मिनट",
        "रुको"
    )

    private val whoCallingPatterns = listOf(
        "who is calling",
        "whos calling",
        "who's calling",
        "who is it",
        "who calling",
        "who is on the phone",
        "caller name",
        "repeat caller",
        "say that again",
        "repeat that",
        "whose call",
        "kaun hai",
        "kaun call kar raha",
        "कौन है",
        "किसका कॉल है"
    )

    fun parse(rawTranscript: String): CallVoiceIntent {
        val cleaned = rawTranscript.trim()
        if (cleaned.isEmpty()) return CallVoiceIntent.UNCLEAR

        val norm = cleaned.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\u0900-\\u097F'\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (norm.isEmpty()) return CallVoiceIntent.UNCLEAR

        val strippedWake = norm
            .removePrefix("hey jarvis ")
            .removePrefix("jarvis ")
            .removePrefix("ok jarvis ")
            .trim()

        // 1. Repeat caller identity first so "who is calling" is never misread
        if (whoCallingPatterns.any { containsPhrase(norm, it) || containsPhrase(strippedWake, it) }) {
            return CallVoiceIntent.WHO_IS_CALLING
        }

        // 2. Silence ringtone without ending call
        if (silencePatterns.any { containsPhrase(norm, it) || containsPhrase(strippedWake, it) }) {
            return CallVoiceIntent.SILENCE
        }

        // 3. Explicit Reject phrases (checked before Answer for negations like "don't answer" / "no answer")
        if (strippedWake in exactRejectPhrases ||
            rejectPatterns.any { containsPhrase(norm, it) || containsPhrase(strippedWake, it) }
        ) {
            return CallVoiceIntent.REJECT
        }

        // 4. Explicit Answer phrases
        if (strippedWake in exactAnswerPhrases ||
            answerPatterns.any { containsPhrase(norm, it) || containsPhrase(strippedWake, it) }
        ) {
            return CallVoiceIntent.ANSWER
        }

        // 5. Wait / Hold on
        if (waitPatterns.any { strippedWake == it || containsExactShortCommand(strippedWake, it) }) {
            return CallVoiceIntent.WAIT
        }

        return CallVoiceIntent.UNCLEAR
    }

    private fun containsExactShortCommand(text: String, candidate: String): Boolean {
        if (text == candidate) return true
        // Guard against long background chatter accidentally containing "wait" or "hold"
        if (text.split(' ').size > 6) return false
        return containsPhrase(text, candidate)
    }

    private fun containsPhrase(haystack: String, needle: String): Boolean {
        if (haystack == needle) return true
        return haystack.startsWith("$needle ") ||
            haystack.endsWith(" $needle") ||
            haystack.contains(" $needle ")
    }
}
