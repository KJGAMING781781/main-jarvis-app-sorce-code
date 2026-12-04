package com.example

import com.example.voice.WakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordMatcherTest {

    @Test
    fun `matches standard and VAD clipped jarvis wake phrases`() {
        assertTrue(WakeWordMatcher.matches("Hey JARVIS", "Hey JARVIS"))
        assertTrue(WakeWordMatcher.matches("hey jarvis what time is it", "Hey JARVIS"))
        assertTrue(WakeWordMatcher.matches("jarvis open youtube", "Hey JARVIS"))
        assertTrue(WakeWordMatcher.matches("ok jarvis", "Hey JARVIS"))
        assertFalse(WakeWordMatcher.matches("hello world how are you", "Hey JARVIS"))
    }

    @Test
    fun `extracts inline trailing command after wake word`() {
        assertEquals(
            "open YouTube",
            WakeWordMatcher.extractTrailingCommand("Hey JARVIS, open YouTube", "Hey JARVIS")
        )
        assertEquals(
            "turn on flashlight",
            WakeWordMatcher.extractTrailingCommand("jarvis turn on flashlight", "Hey JARVIS")
        )
        assertNull(WakeWordMatcher.extractTrailingCommand("Hey JARVIS", "Hey JARVIS"))
    }

    @Test
    fun `supports custom user configured wake phrase`() {
        assertTrue(WakeWordMatcher.matches("computer turn on lights", "Computer"))
        assertEquals(
            "turn on lights",
            WakeWordMatcher.extractTrailingCommand("Computer turn on lights", "Computer")
        )
        assertFalse(WakeWordMatcher.matches("hey jarvis", "Computer"))
    }

    @Test
    fun `supports Hey Gemini and Smart JARVIS wake aliases when enabled`() {
        assertTrue(WakeWordMatcher.matches("Hey Gemini", "Hey JARVIS", acceptGeminiAlias = true))
        assertTrue(WakeWordMatcher.matches("Smart JARVIS", "Hey JARVIS", acceptGeminiAlias = true))
        assertEquals(
            "open YouTube",
            WakeWordMatcher.extractTrailingCommand("Hey Gemini open YouTube", "Hey JARVIS", acceptGeminiAlias = true)
        )
        assertFalse(WakeWordMatcher.matches("Hey Gemini", "Hey JARVIS", acceptGeminiAlias = false))
    }
}
