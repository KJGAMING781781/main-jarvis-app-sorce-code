package com.example

import com.example.calls.CallVoiceIntent
import com.example.calls.ContactLookupHelper
import com.example.calls.IncomingCallCommandParser
import org.junit.Assert.assertEquals
import org.junit.Test

class IncomingCallCommandParserTest {

    @Test
    fun `parses answer call commands accurately`() {
        val inputs = listOf(
            "Receive the call",
            "Answer the call",
            "Yes",
            "Hey JARVIS, receive the call",
            "Yes please",
            "Pick up the call"
        )
        inputs.forEach { text ->
            assertEquals(
                "Expected ANSWER for '$text'",
                CallVoiceIntent.ANSWER,
                IncomingCallCommandParser.parse(text)
            )
        }
    }

    @Test
    fun `parses reject call commands accurately`() {
        val inputs = listOf(
            "Reject the call",
            "Decline the call",
            "No",
            "Don't answer",
            "No, decline",
            "Hey Jarvis reject it"
        )
        inputs.forEach { text ->
            assertEquals(
                "Expected REJECT for '$text'",
                CallVoiceIntent.REJECT,
                IncomingCallCommandParser.parse(text)
            )
        }
    }

    @Test
    fun `parses wait silence and who is calling commands`() {
        assertEquals(CallVoiceIntent.WAIT, IncomingCallCommandParser.parse("Wait"))
        assertEquals(CallVoiceIntent.WAIT, IncomingCallCommandParser.parse("Hold on please"))
        assertEquals(CallVoiceIntent.SILENCE, IncomingCallCommandParser.parse("Silence the call"))
        assertEquals(CallVoiceIntent.SILENCE, IncomingCallCommandParser.parse("Mute ringtone"))
        assertEquals(CallVoiceIntent.WHO_IS_CALLING, IncomingCallCommandParser.parse("Who is calling?"))
        assertEquals(CallVoiceIntent.WHO_IS_CALLING, IncomingCallCommandParser.parse("Say that again"))
    }

    @Test
    fun `ignores background chatter as unclear`() {
        val noise = listOf(
            "",
            "   ",
            "I am going to the market later today",
            "turn up the brightness on the screen",
            "someone is talking in the hallway while we wait for dinner"
        )
        noise.forEach { text ->
            assertEquals(
                "Expected UNCLEAR for '$text'",
                CallVoiceIntent.UNCLEAR,
                IncomingCallCommandParser.parse(text)
            )
        }
    }

    @Test
    fun `formats exact incoming call announcement dialogues`() {
        assertEquals(
            "Sir, you have a call from Rahul. Do you want to receive the call?",
            ContactLookupHelper.buildIncomingCallAnnouncement("Rahul")
        )
        assertEquals(
            "Sir, you have a call from Papa. Do you want to receive the call?",
            ContactLookupHelper.buildIncomingCallAnnouncement("Papa")
        )
        assertEquals(
            "Sir, you have a call from an unknown number. Do you want to receive the call?",
            ContactLookupHelper.buildIncomingCallAnnouncement(null)
        )
        assertEquals(
            "Sir, you have a call from an unknown number. Do you want to receive the call?",
            ContactLookupHelper.buildIncomingCallAnnouncement("Unknown")
        )
    }
}
