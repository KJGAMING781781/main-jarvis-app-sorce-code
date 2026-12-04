package com.example

import com.example.ai.AIResponseParser
import com.example.ai.BehaviorPrompt
import com.example.model.AssistantLanguage
import com.example.model.DeviceTelemetry
import com.example.model.JarvisAction
import com.example.model.PersonalityMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AIResponseParserTest {

    private val parser = AIResponseParser()
    private val telemetry = DeviceTelemetry(
        batteryPercent = 92,
        isCharging = true,
        isNetworkConnected = true,
        networkLabel = "Wi-Fi"
    )

    @Test
    fun `creator questions always return exact required sentence`() {
        val queries = listOf(
            "Who created you?",
            "Who made you",
            "Who is your developer?",
            "Who built you?",
            "Who is your creator?"
        )
        queries.forEach { q ->
            val res = parser.checkDeterministicIdentityOrLocalCommand(
                rawInput = q,
                mode = PersonalityMode.CRAZY,
                language = AssistantLanguage.ENGLISH,
                telemetry = telemetry,
                customCommands = emptyList()
            )
            assertNotNull(res)
            assertEquals(BehaviorPrompt.EXACT_CREATOR_RESPONSE, res!!.spokenAndDisplayText)
        }
    }

    @Test
    fun `name and readiness queries return exact responses`() {
        val nameRes = parser.checkDeterministicIdentityOrLocalCommand(
            "What is your name?",
            PersonalityMode.NORMAL,
            AssistantLanguage.ENGLISH,
            telemetry,
            emptyList()
        )
        assertEquals(BehaviorPrompt.EXACT_NAME_RESPONSE, nameRes?.spokenAndDisplayText)

        val readyRes = parser.checkDeterministicIdentityOrLocalCommand(
            "Are you ready?",
            PersonalityMode.NORMAL,
            AssistantLanguage.ENGLISH,
            telemetry,
            emptyList()
        )
        assertEquals(BehaviorPrompt.EXACT_READY_RESPONSE, readyRes?.spokenAndDisplayText)
    }

    @Test
    fun `personality mode voice switching works`() {
        val res = parser.checkDeterministicIdentityOrLocalCommand(
            "JARVIS, activate Crazy Mode",
            PersonalityMode.NORMAL,
            AssistantLanguage.ENGLISH,
            telemetry,
            emptyList()
        )
        assertTrue(res?.action is JarvisAction.SwitchPersonality)
        assertEquals(PersonalityMode.CRAZY, (res?.action as JarvisAction.SwitchPersonality).mode)
    }

    @Test
    fun `parses structured action block from Gemini output`() {
        val raw = "Certainly, Sir. Opening YouTube.\n[JARVIS_ACTION]{\"type\":\"OPEN_APP\",\"payload\":\"YouTube\"}[/JARVIS_ACTION]"
        val parsed = parser.parseGeminiRawOutput(raw)
        assertEquals("Certainly, Sir. Opening YouTube.", parsed.spokenAndDisplayText)
        assertTrue(parsed.action is JarvisAction.OpenApp)
        assertEquals("YouTube", (parsed.action as JarvisAction.OpenApp).appName)
    }

    @Test
    fun `evaluates safe arithmetic expression`() {
        val res = parser.checkDeterministicIdentityOrLocalCommand(
            "calculate (12 + 8) * 3",
            PersonalityMode.NORMAL,
            AssistantLanguage.ENGLISH,
            telemetry,
            emptyList()
        )
        assertTrue(res?.spokenAndDisplayText?.contains("60") == true)
    }

    @Test
    fun `natural language female and male voice switching works`() {
        val femaleRes = parser.checkDeterministicIdentityOrLocalCommand(
            "Switch to natural female voice",
            PersonalityMode.NORMAL,
            AssistantLanguage.ENGLISH,
            telemetry,
            emptyList()
        )
        assertTrue(femaleRes?.action is JarvisAction.SwitchVoice)
        assertEquals(
            com.example.model.VoiceProfile.FEMALE_NATURAL,
            (femaleRes?.action as JarvisAction.SwitchVoice).profile
        )

        val maleRes = parser.checkDeterministicIdentityOrLocalCommand(
            "Use male assistant voice",
            PersonalityMode.NORMAL,
            AssistantLanguage.ENGLISH,
            telemetry,
            emptyList()
        )
        assertTrue(maleRes?.action is JarvisAction.SwitchVoice)
        assertEquals(
            com.example.model.VoiceProfile.MALE_NATURAL,
            (maleRes?.action as JarvisAction.SwitchVoice).profile
        )
    }

    @Test
    fun `gemini invocation greets as smart jarvis and parses SWITCH_VOICE json`() {
        val greet = parser.checkDeterministicIdentityOrLocalCommand(
            "Hey Gemini",
            PersonalityMode.NORMAL,
            AssistantLanguage.ENGLISH,
            telemetry,
            emptyList()
        )
        assertTrue(greet?.spokenAndDisplayText?.contains("Smart JARVIS") == true)

        val parsed = parser.parseGeminiRawOutput(
            "Switching now, Sir.\n[JARVIS_ACTION]{\"type\":\"SWITCH_VOICE\",\"payload\":\"FEMALE_NATURAL\"}[/JARVIS_ACTION]"
        )
        assertTrue(parsed.action is JarvisAction.SwitchVoice)
        assertEquals(
            com.example.model.VoiceProfile.FEMALE_NATURAL,
            (parsed.action as JarvisAction.SwitchVoice).profile
        )
    }

    @Test
    fun `parses incoming call control voice settings commands and JSON actions`() {
        val enableAnnounce = parser.checkDeterministicIdentityOrLocalCommand(
            "Jarvis, enable caller announcement",
            PersonalityMode.NORMAL,
            AssistantLanguage.ENGLISH,
            telemetry,
            emptyList()
        )
        assertTrue(enableAnnounce?.action is JarvisAction.SetCallerAnnouncement)
        assertEquals(true, (enableAnnounce?.action as JarvisAction.SetCallerAnnouncement).enable)

        val disableAnnounce = parser.checkDeterministicIdentityOrLocalCommand(
            "Jarvis, disable caller announcement",
            PersonalityMode.NORMAL,
            AssistantLanguage.ENGLISH,
            telemetry,
            emptyList()
        )
        assertTrue(disableAnnounce?.action is JarvisAction.SetCallerAnnouncement)
        assertEquals(false, (disableAnnounce?.action as JarvisAction.SetCallerAnnouncement).enable)

        val enableAutoAnswer = parser.checkDeterministicIdentityOrLocalCommand(
            "Jarvis, activate automatic call answering",
            PersonalityMode.NORMAL,
            AssistantLanguage.ENGLISH,
            telemetry,
            emptyList()
        )
        assertTrue(enableAutoAnswer?.action is JarvisAction.SetAutoAnswerCalls)
        assertEquals(true, (enableAutoAnswer?.action as JarvisAction.SetAutoAnswerCalls).enable)

        val parsedJson = parser.parseGeminiRawOutput(
            "Automatic call answering deactivated, Sir.\n[JARVIS_ACTION]{\"type\":\"SET_AUTO_ANSWER\",\"payload\":\"false\"}[/JARVIS_ACTION]"
        )
        assertTrue(parsedJson.action is JarvisAction.SetAutoAnswerCalls)
        assertEquals(false, (parsedJson.action as JarvisAction.SetAutoAnswerCalls).enable)
    }
}
