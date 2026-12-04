package com.example.ai

import com.example.model.AssistantLanguage
import com.example.model.CustomVoiceCommand
import com.example.model.DeviceTelemetry
import com.example.model.JarvisAction
import com.example.model.PersonalityMode
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ParsedAssistantResponse(
    val spokenAndDisplayText: String,
    val action: JarvisAction? = null,
    val handledLocally: Boolean = false
)

class AIResponseParser {

    fun checkDeterministicIdentityOrLocalCommand(
        rawInput: String,
        mode: PersonalityMode,
        language: AssistantLanguage,
        telemetry: DeviceTelemetry,
        customCommands: List<CustomVoiceCommand>
    ): ParsedAssistantResponse? {
        val cleaned = rawInput.trim()
        val lower = cleaned.lowercase(Locale.ROOT)
        val isHi = language == AssistantLanguage.HINDI || containsDevanagari(cleaned)

        // 1. MANDATORY CREATOR IDENTITY RULE (Immutable across all modes)
        if (isCreatorQuery(lower, cleaned)) {
            return ParsedAssistantResponse(
                spokenAndDisplayText = BehaviorPrompt.EXACT_CREATOR_RESPONSE,
                handledLocally = true
            )
        }

        // 2. Identity & Readiness queries
        if (lower.matches(Regex("""^(hey\s+jarvis[,!\s]*)?(what is your name|who are you|your name|tell me your name)\??$"""))) {
            return ParsedAssistantResponse(
                spokenAndDisplayText = BehaviorPrompt.EXACT_NAME_RESPONSE,
                handledLocally = true
            )
        }
        if (lower.matches(Regex("""^(hey\s+jarvis[,!\s]*)?(are you ready|you ready|systems ready)\??$"""))) {
            return ParsedAssistantResponse(
                spokenAndDisplayText = BehaviorPrompt.EXACT_READY_RESPONSE,
                handledLocally = true
            )
        }
        if (lower.matches(Regex("""^(hey\s+gemini|ok\s+gemini|hi\s+gemini|gemini|smart\s+jarvis|hey\s+smart\s+jarvis)[.!?,\s]*$"""))) {
            return ParsedAssistantResponse(
                spokenAndDisplayText = if (isHi) {
                    "स्मार्ट जार्विस ऑनलाइन है, सर। बताइए आज आपकी क्या मदद करूँ?"
                } else {
                    "Smart JARVIS is online with Gemini intelligence, Sir. How may I assist you?"
                },
                handledLocally = true
            )
        }

        // 3. Personality mode switching via voice/chat
        if (lower.contains("crazy mode")) {
            return ParsedAssistantResponse(
                spokenAndDisplayText = "Crazy Mode activated, Sir! Thrusters at maximum—what awesome mission are we tackling first?",
                action = JarvisAction.SwitchPersonality(PersonalityMode.CRAZY),
                handledLocally = true
            )
        }
        if (lower.contains("normal mode")) {
            return ParsedAssistantResponse(
                spokenAndDisplayText = "Certainly, Sir. Switching to Normal Mode. All systems calm and nominal.",
                action = JarvisAction.SwitchPersonality(PersonalityMode.NORMAL),
                handledLocally = true
            )
        }
        if (lower.contains("interesting mode")) {
            return ParsedAssistantResponse(
                spokenAndDisplayText = "Interesting Mode engaged, Sir! Ready to uncover fascinating ideas together.",
                action = JarvisAction.SwitchPersonality(PersonalityMode.INTERESTING),
                handledLocally = true
            )
        }

        // 3b. Natural Male / Female / Classic Voice switching via natural language
        parseVoiceOrLanguageSwitch(cleaned, lower, isHi)?.let { return it }

        // 4. Custom user-configured voice commands
        val matchedCustom = customCommands.firstOrNull { cmd ->
            cmd.triggerPhrase.isNotBlank() && lower.contains(cmd.triggerPhrase.lowercase(Locale.ROOT))
        }
        if (matchedCustom != null) {
            val action = mapStructuredAction(matchedCustom.actionType, matchedCustom.actionPayload, "")
            return ParsedAssistantResponse(
                spokenAndDisplayText = formatModeReply(
                    mode,
                    "Executing your custom command \"${matchedCustom.triggerPhrase}\", Sir.",
                    "Boom! Running custom shortcut \"${matchedCustom.triggerPhrase}\", Sir!",
                    "Custom shortcut \"${matchedCustom.triggerPhrase}\" triggered—clever workflow, Sir!"
                ),
                action = action,
                handledLocally = true
            )
        }

        // 5. Direct device automation & productivity intents
        parseLocalAutomation(cleaned, lower, isHi, mode, telemetry)?.let { return it }

        // 6. Safe arithmetic calculator
        if (lower.startsWith("calculate ") || lower.startsWith("calc ") ||
            Regex("""^\s*[-+]?\d+(?:\.\d+)?\s*[+\-*/^]\s*[-+]?\d+.*$""").matches(lower)
        ) {
            val expr = lower.removePrefix("calculate").removePrefix("calc").trim()
            val result = evaluateArithmetic(expr)
            if (result != null) {
                val formatted = if (result % 1.0 == 0.0) result.toLong().toString() else String.format(Locale.US, "%.4f", result).trimEnd('0').trimEnd('.')
                return ParsedAssistantResponse(
                    spokenAndDisplayText = formatModeReply(
                        mode,
                        "The result is $formatted, Sir.",
                        "Calculated at warp speed, Sir! Answer: $formatted!",
                        "Numerically speaking, Sir, $expr equals $formatted."
                    ),
                    handledLocally = true
                )
            }
        }

        return null
    }

    fun parseGeminiRawOutput(rawOutput: String): ParsedAssistantResponse {
        val regex = Regex("""\[JARVIS_ACTION\](\{.*?\})\[/JARVIS_ACTION\]""", RegexOption.DOT_MATCHES_ALL)
        val match = regex.find(rawOutput)
        val cleanText = rawOutput.replace(regex, "").trim()

        val action = match?.groupValues?.getOrNull(1)?.let { jsonRaw ->
            val fromOrgJson = runCatching {
                val obj = JSONObject(jsonRaw)
                val type = obj.optString("type")
                if (type.isNotBlank()) {
                    mapStructuredAction(
                        type = type,
                        payload = obj.optString("payload"),
                        extra = obj.optString("extra")
                    )
                } else null
            }.getOrNull()
            fromOrgJson ?: run {
                val type = extractJsonString(jsonRaw, "type")
                val payload = extractJsonString(jsonRaw, "payload")
                val extra = extractJsonString(jsonRaw, "extra")
                if (type.isNotBlank()) mapStructuredAction(type, payload, extra) else null
            }
        }

        return ParsedAssistantResponse(
            spokenAndDisplayText = cleanText.ifBlank { "Task prepared, Sir." },
            action = action,
            handledLocally = false
        )
    }

    private fun extractJsonString(json: String, key: String): String {
        val pattern = Regex(""""$key"\s*:\s*"((?:[^"\\]|\\.)*)"""")
        return pattern.find(json)?.groupValues?.getOrNull(1)?.replace("\\\"", "\"").orEmpty()
    }

    private fun parseLocalAutomation(
        cleaned: String,
        lower: String,
        isHi: Boolean,
        mode: PersonalityMode,
        telemetry: DeviceTelemetry
    ): ParsedAssistantResponse? {
        // Incoming Call Voice Control Settings Commands
        if (lower.contains("caller announcement") || lower.contains("call announcement") || lower.contains("announce calls")) {
            val disable = lower.contains("disable") || lower.contains("turn off") || lower.contains("deactivate") || lower.contains("stop")
            return ParsedAssistantResponse(
                spokenAndDisplayText = if (disable) {
                    "Caller announcement disabled, Sir."
                } else {
                    "Caller announcement enabled, Sir. I will announce incoming callers for you."
                },
                action = JarvisAction.SetCallerAnnouncement(enable = !disable),
                handledLocally = true
            )
        }
        if (lower.contains("automatic call answering") || lower.contains("auto call answering") ||
            lower.contains("auto answer call") || lower.contains("auto answer")
        ) {
            val disable = lower.contains("deactivate") || lower.contains("disable") || lower.contains("turn off") || lower.contains("stop")
            return ParsedAssistantResponse(
                spokenAndDisplayText = if (disable) {
                    "Automatic call answering deactivated, Sir."
                } else {
                    "Automatic call answering activated, Sir. Incoming calls will be announced and answered automatically."
                },
                action = JarvisAction.SetAutoAnswerCalls(enable = !disable),
                handledLocally = true
            )
        }

        // Return Home
        if (lower == "go home" || lower == "home screen" || lower == "go to home screen") {
            return ParsedAssistantResponse(
                spokenAndDisplayText = "Returning to the Android home screen, Sir.",
                action = JarvisAction.GoHome(),
                handledLocally = true
            )
        }

        // Flashlight
        if (lower.contains("flashlight") || lower.contains("torch") || cleaned.contains("टॉर्च") || cleaned.contains("फ्लैशलाइट")) {
            val turnOff = lower.contains("off") || lower.contains("disable") || cleaned.contains("बंद")
            return ParsedAssistantResponse(
                spokenAndDisplayText = if (turnOff) {
                    if (isHi) "फ्लैशलाइट बंद कर रहा हूँ, सर।" else "Deactivating the flashlight, Sir."
                } else {
                    if (isHi) "फ्लैशलाइट चालू कर रहा हूँ, सर।" else "Illuminating the flashlight now, Sir."
                },
                action = JarvisAction.ToggleFlashlight(enable = !turnOff),
                handledLocally = true
            )
        }

        // Media Volume
        if (lower.contains("volume")) {
            val dir = when {
                lower.contains("mute") || lower.contains("silent") -> "MUTE"
                lower.contains("down") || lower.contains("decrease") || lower.contains("lower") -> "DOWN"
                else -> "UP"
            }
            return ParsedAssistantResponse(
                spokenAndDisplayText = "Adjusting media volume $dir, Sir.",
                action = JarvisAction.MediaVolume(direction = dir),
                handledLocally = true
            )
        }

        // Media Playback
        if (lower.contains("pause music") || lower.contains("play music") || lower.contains("pause media") || lower.contains("resume music")) {
            return ParsedAssistantResponse(
                spokenAndDisplayText = "Toggling media playback, Sir.",
                action = JarvisAction.MediaPlayback("PLAY_PAUSE"),
                handledLocally = true
            )
        }
        if (lower.contains("next song") || lower.contains("next track") || lower.contains("skip track")) {
            return ParsedAssistantResponse(
                spokenAndDisplayText = "Skipping to the next track, Sir.",
                action = JarvisAction.MediaPlayback("NEXT"),
                handledLocally = true
            )
        }
        if (lower.contains("previous song") || lower.contains("previous track")) {
            return ParsedAssistantResponse(
                spokenAndDisplayText = "Returning to the previous track, Sir.",
                action = JarvisAction.MediaPlayback("PREVIOUS"),
                handledLocally = true
            )
        }

        // Do Not Disturb
        if (lower.contains("do not disturb") || lower.contains("dnd")) {
            val off = lower.contains("off") || lower.contains("disable")
            return ParsedAssistantResponse(
                spokenAndDisplayText = "Do Not Disturb is a system policy change. Please confirm to ${if (off) "disable" else "enable"} it, Sir.",
                action = JarvisAction.SetDoNotDisturb(enable = !off),
                handledLocally = true
            )
        }

        // Read notifications
        if (lower.contains("read notification") || lower.contains("my notifications") || lower.contains("check notifications")) {
            return ParsedAssistantResponse(
                spokenAndDisplayText = "Scanning authorized notifications, Sir.",
                action = JarvisAction.ReadNotifications(),
                handledLocally = true
            )
        }

        // Alarm
        if (lower.contains("alarm") || cleaned.contains("अलार्म")) {
            val (h, m) = parseTime(lower)
            val display = format12Hour(h, m)
            return ParsedAssistantResponse(
                spokenAndDisplayText = if (isHi) "$display के लिए अलार्म तैयार है, सर।" else "Alarm staged for $display, Sir.",
                action = JarvisAction.SetAlarm(hour24 = h, minute = m, subtitle = display),
                handledLocally = true
            )
        }

        // Timer
        if (lower.contains("timer") || cleaned.contains("टाइमर")) {
            val secs = parseTimerSeconds(lower)
            val label = formatDuration(secs)
            return ParsedAssistantResponse(
                spokenAndDisplayText = if (isHi) "$label का टाइमर तैयार है, सर।" else "Timer ready for $label, Sir.",
                action = JarvisAction.SetTimer(seconds = secs, subtitle = label),
                handledLocally = true
            )
        }

        // Calendar Event
        if (lower.contains("calendar") || lower.contains("schedule meeting") || lower.contains("create event")) {
            val title = cleaned.replace(Regex("""^(create|add|schedule)\s*(a\s*)?(calendar\s*event|event|meeting)\s*(for|called|titled)?\s*""", RegexOption.IGNORE_CASE), "").ifBlank { "JARVIS Scheduled Event" }
            return ParsedAssistantResponse(
                spokenAndDisplayText = "Opening your calendar to create \"$title\", Sir.",
                action = JarvisAction.CreateCalendarEvent(eventTitle = title),
                handledLocally = true
            )
        }

        // Take Note / Reminder
        if (lower.startsWith("note ") || lower.contains("take a note") || lower.contains("save note") || lower.contains("remind me")) {
            val content = cleaned.replace(Regex("""^(take a note|save note|note|remind me to|remind me)\s*""", RegexOption.IGNORE_CASE), "").ifBlank { "New JARVIS Note" }
            return ParsedAssistantResponse(
                spokenAndDisplayText = "Saving note: \"$content\", Sir.",
                action = JarvisAction.SaveNote(noteContent = content),
                handledLocally = true
            )
        }

        // Prepare SMS (requires confirmation)
        if (lower.startsWith("send sms") || lower.startsWith("text ") || lower.contains("prepare sms") || lower.contains("send message")) {
            val body = cleaned.replace(Regex("""^(send|prepare)\s*(an\s*)?(sms|text|message)\s*(to)?\s*""", RegexOption.IGNORE_CASE), "").trim()
            return ParsedAssistantResponse(
                spokenAndDisplayText = "I have drafted the SMS. Please review and confirm before opening your messaging app, Sir.",
                action = JarvisAction.PrepareSms(recipient = "", body = body.ifBlank { "Hello" }),
                handledLocally = true
            )
        }

        // Prepare WhatsApp (requires confirmation)
        if (lower.contains("whatsapp")) {
            if (lower.startsWith("open whatsapp")) {
                return ParsedAssistantResponse(
                    spokenAndDisplayText = "Opening WhatsApp, Sir.",
                    action = JarvisAction.OpenApp("WhatsApp", "com.whatsapp"),
                    handledLocally = true
                )
            }
            val msg = cleaned.replace(Regex("""^(send|prepare)\s*(a\s*)?whatsapp\s*(message)?\s*(saying|with)?\s*""", RegexOption.IGNORE_CASE), "").trim()
            return ParsedAssistantResponse(
                spokenAndDisplayText = "WhatsApp message prepared. Confirm to proceed, Sir.",
                action = JarvisAction.PrepareWhatsApp(message = msg.ifBlank { "Hello from JARVIS" }),
                handledLocally = true
            )
        }

        // Call (requires confirmation)
        if (lower.startsWith("call ") || lower.startsWith("dial ")) {
            val target = cleaned.replace(Regex("""^(call|dial)\s+""", RegexOption.IGNORE_CASE), "").trim()
            return ParsedAssistantResponse(
                spokenAndDisplayText = "Call target \"$target\" staged. Please confirm to dial, Sir.",
                action = JarvisAction.InitiateCall(phoneNumberOrQuery = target),
                handledLocally = true
            )
        }

        // Web Search
        if (lower.startsWith("search for ") || lower.startsWith("search ") || lower.startsWith("google ")) {
            val query = cleaned.replace(Regex("""^(search for|search|google)\s+""", RegexOption.IGNORE_CASE), "").trim()
            if (query.isNotBlank()) {
                return ParsedAssistantResponse(
                    spokenAndDisplayText = "Searching the web for \"$query\", Sir.",
                    action = JarvisAction.WebSearch(query = query),
                    handledLocally = true
                )
            }
        }

        // System Settings deep links
        when {
            lower.contains("wifi settings") || lower.contains("wi-fi settings") || lower == "open wifi" ->
                return ParsedAssistantResponse("Opening Wi-Fi settings, Sir.", JarvisAction.OpenSystemSetting("WIFI", "Open Wi-Fi Settings", "Network Controls"), true)
            lower.contains("bluetooth settings") || lower == "open bluetooth" ->
                return ParsedAssistantResponse("Opening Bluetooth settings, Sir.", JarvisAction.OpenSystemSetting("BLUETOOTH", "Open Bluetooth Settings", "Wireless Devices"), true)
            lower.contains("location settings") || lower == "open location" ->
                return ParsedAssistantResponse("Opening Location settings, Sir.", JarvisAction.OpenSystemSetting("LOCATION", "Open Location Settings", "GPS & Privacy"), true)
            lower.contains("display settings") || lower.contains("brightness") ->
                return ParsedAssistantResponse("Opening Display settings, Sir.", JarvisAction.OpenSystemSetting("DISPLAY", "Open Display Settings", "Screen & Brightness"), true)
            lower == "open settings" || lower == "settings" || cleaned.contains("सेटिंग्स खोलो") ->
                return ParsedAssistantResponse("Opening Android Settings, Sir.", JarvisAction.OpenSystemSetting("SETTINGS", "Open Device Settings", "System Preferences"), true)
            lower == "open contacts" || lower == "contacts" ->
                return ParsedAssistantResponse("Opening Contacts, Sir.", JarvisAction.OpenApp("Contacts", null), true)
        }

        // Open Installed Apps
        if (lower.startsWith("open ") || lower.startsWith("launch ")) {
            val appName = cleaned.replace(Regex("""^(open|launch)\s+""", RegexOption.IGNORE_CASE), "").trim()
            if (appName.isNotBlank()) {
                return ParsedAssistantResponse(
                    spokenAndDisplayText = formatModeReply(
                        mode,
                        "Certainly, Sir. Opening $appName.",
                        "Launching $appName at lightspeed, Sir!",
                        "Certainly, Sir! Opening $appName for you now."
                    ),
                    action = JarvisAction.OpenApp(appName = appName),
                    handledLocally = true
                )
            }
        }

        // Time / Date
        if (lower == "time" || lower.contains("what time") || lower.contains("current time") || lower.contains("date today") ||
            cleaned.contains("समय क्या") || cleaned.contains("टाइम बताओ")
        ) {
            val t = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            val d = SimpleDateFormat("EEEE, MMM d, yyyy", Locale.getDefault()).format(Date())
            return ParsedAssistantResponse(
                spokenAndDisplayText = if (isHi) "अभी समय $t है और आज $d है, सर।" else "It is currently $t on $d, Sir.",
                handledLocally = true
            )
        }

        // Device Diagnostics / Battery
        if (lower.contains("battery") || lower.contains("device info") || lower.contains("system status") || lower.contains("diagnostics") ||
            cleaned.contains("बैटरी")
        ) {
            val reply = "Battery is at ${telemetry.batteryPercent}% (${if (telemetry.isCharging) "charging" else "on battery"}). " +
                "Network: ${telemetry.networkLabel}. Device: ${telemetry.deviceModel} running Android ${telemetry.androidVersion}, with ${telemetry.availableStorageGb} free storage, Sir."
            return ParsedAssistantResponse(
                spokenAndDisplayText = reply,
                action = JarvisAction.DeviceDiagnostics(subtitle = "${telemetry.batteryPercent}% • ${telemetry.networkLabel} • ${telemetry.availableStorageGb} free"),
                handledLocally = true
            )
        }

        return null
    }

    fun mapStructuredAction(type: String, payload: String, extra: String): JarvisAction? {
        return when (type.uppercase(Locale.ROOT)) {
            "OPEN_APP" -> JarvisAction.OpenApp(appName = payload.ifBlank { "Settings" })
            "GO_HOME" -> JarvisAction.GoHome()
            "FLASHLIGHT" -> JarvisAction.ToggleFlashlight(enable = !payload.equals("OFF", ignoreCase = true))
            "VOLUME" -> JarvisAction.MediaVolume(direction = payload.uppercase(Locale.ROOT).ifBlank { "UP" })
            "MEDIA" -> JarvisAction.MediaPlayback(command = payload.uppercase(Locale.ROOT).ifBlank { "PLAY_PAUSE" })
            "OPEN_SETTING" -> JarvisAction.OpenSystemSetting(
                settingType = payload.uppercase(Locale.ROOT).ifBlank { "SETTINGS" },
                title = "Open ${payload.ifBlank { "System" }} Settings",
                subtitle = "Android System Preferences"
            )
            "SET_DND" -> JarvisAction.SetDoNotDisturb(enable = !payload.equals("OFF", ignoreCase = true))
            "SET_ALARM" -> {
                val parts = payload.split(":")
                val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
                val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
                JarvisAction.SetAlarm(h, m, extra.ifBlank { "JARVIS Alarm" }, subtitle = format12Hour(h, m))
            }
            "SET_TIMER" -> {
                val secs = payload.toIntOrNull()?.coerceAtLeast(1) ?: 300
                JarvisAction.SetTimer(secs, extra.ifBlank { "JARVIS Timer" }, subtitle = formatDuration(secs))
            }
            "CALENDAR_EVENT" -> JarvisAction.CreateCalendarEvent(eventTitle = payload.ifBlank { "JARVIS Event" })
            "SAVE_NOTE" -> JarvisAction.SaveNote(noteContent = payload.ifBlank { "JARVIS Note" })
            "PREPARE_SMS" -> JarvisAction.PrepareSms(recipient = payload, body = extra.ifBlank { payload })
            "PREPARE_WHATSAPP" -> JarvisAction.PrepareWhatsApp(message = payload.ifBlank { extra })
            "INITIATE_CALL" -> JarvisAction.InitiateCall(phoneNumberOrQuery = payload)
            "WEB_SEARCH" -> JarvisAction.WebSearch(query = payload)
            "SWITCH_MODE" -> {
                val m = runCatching { PersonalityMode.valueOf(payload.uppercase(Locale.ROOT)) }.getOrNull() ?: PersonalityMode.NORMAL
                JarvisAction.SwitchPersonality(m)
            }
            "SWITCH_VOICE" -> {
                val p = runCatching { com.example.model.VoiceProfile.valueOf(payload.uppercase(Locale.ROOT)) }.getOrNull()
                    ?: com.example.model.VoiceProfile.CLASSIC_JARVIS
                JarvisAction.SwitchVoice(p)
            }
            "SWITCH_LANGUAGE" -> {
                val l = if (payload.uppercase(Locale.ROOT).startsWith("HI")) AssistantLanguage.HINDI else AssistantLanguage.ENGLISH
                JarvisAction.SwitchLanguage(l)
            }
            "SET_CALLER_ANNOUNCEMENT" -> JarvisAction.SetCallerAnnouncement(
                enable = !payload.equals("OFF", ignoreCase = true) && !payload.equals("FALSE", ignoreCase = true)
            )
            "SET_AUTO_ANSWER" -> JarvisAction.SetAutoAnswerCalls(
                enable = payload.equals("ON", ignoreCase = true) || payload.equals("TRUE", ignoreCase = true)
            )
            else -> null
        }
    }

    private fun parseVoiceOrLanguageSwitch(
        cleaned: String,
        lower: String,
        isHi: Boolean
    ): ParsedAssistantResponse? {
        val wantsVoiceSwitch = lower.contains("voice") || lower.contains("awaz") || lower.contains("aawaz") ||
            cleaned.contains("आवाज़") || cleaned.contains("आवाज") ||
            lower.contains("speak like") || lower.contains("talk like")

        if (wantsVoiceSwitch) {
            when {
                lower.contains("female") || lower.contains("woman") || lower.contains("girl") ||
                    lower.contains("lady") || lower.contains("ladki") || cleaned.contains("महिला") || cleaned.contains("लड़की") -> {
                    val profile = com.example.model.VoiceProfile.FEMALE_NATURAL
                    return ParsedAssistantResponse(
                        spokenAndDisplayText = if (isHi) {
                            "जी सर, अब मैं नेचुरल फीमेल असिस्टेंट आवाज़ में बात कर रही हूँ।"
                        } else {
                            "Certainly, Sir. Switching to natural female assistant voice now."
                        },
                        action = JarvisAction.SwitchVoice(profile),
                        handledLocally = true
                    )
                }
                lower.contains("male") || lower.contains("man") || lower.contains("boy") ||
                    lower.contains("ladka") || cleaned.contains("पुरुष") || cleaned.contains("लड़का") -> {
                    val profile = com.example.model.VoiceProfile.MALE_NATURAL
                    return ParsedAssistantResponse(
                        spokenAndDisplayText = if (isHi) {
                            "जी सर, अब मैं नेचुरल मेल असिस्टेंट आवाज़ में बात कर रहा हूँ।"
                        } else {
                            "Certainly, Sir. Switching to natural male assistant voice now."
                        },
                        action = JarvisAction.SwitchVoice(profile),
                        handledLocally = true
                    )
                }
                lower.contains("classic jarvis") || lower.contains("jarvis voice") || lower.contains("british") -> {
                    val profile = com.example.model.VoiceProfile.CLASSIC_JARVIS
                    return ParsedAssistantResponse(
                        spokenAndDisplayText = "Restoring Classic JARVIS voice profile, Sir.",
                        action = JarvisAction.SwitchVoice(profile),
                        handledLocally = true
                    )
                }
                lower.contains("futuristic") -> {
                    val profile = com.example.model.VoiceProfile.FUTURISTIC_AI
                    return ParsedAssistantResponse(
                        spokenAndDisplayText = "Engaging Futuristic AI vocal cadence, Sir.",
                        action = JarvisAction.SwitchVoice(profile),
                        handledLocally = true
                    )
                }
                lower.contains("robotic") || lower.contains("robot") -> {
                    val profile = com.example.model.VoiceProfile.ROBOTIC_AI
                    return ParsedAssistantResponse(
                        spokenAndDisplayText = "Robotic AI vocal synthesizer active, Sir.",
                        action = JarvisAction.SwitchVoice(profile),
                        handledLocally = true
                    )
                }
            }
        }

        if (lower.contains("speak in hindi") || lower.contains("switch to hindi") || lower.contains("hindi language") ||
            lower.contains("hindi me baat") || lower.contains("hindi mein baat")
        ) {
            return ParsedAssistantResponse(
                spokenAndDisplayText = "जी सर, अब मैं हिंदी में बात करूँगा। बताइए कैसे मदद करूँ?",
                action = JarvisAction.SwitchLanguage(AssistantLanguage.HINDI),
                handledLocally = true
            )
        }
        if (lower.contains("speak in english") || lower.contains("switch to english") || lower.contains("english language")) {
            return ParsedAssistantResponse(
                spokenAndDisplayText = "Certainly, Sir. Switching back to natural English.",
                action = JarvisAction.SwitchLanguage(AssistantLanguage.ENGLISH),
                handledLocally = true
            )
        }
        return null
    }

    private fun isCreatorQuery(lower: String, raw: String): Boolean {
        val enTriggers = listOf(
            "who created you",
            "who made you",
            "who is your developer",
            "who developed you",
            "who built you",
            "who is your creator",
            "who designed you",
            "who programmed you",
            "your creator",
            "created you"
        )
        val hiTriggers = listOf("किसने बनाया", "तुम्हारा निर्माता", "क्रिएटर कौन")
        return enTriggers.any { lower.contains(it) } || hiTriggers.any { raw.contains(it) }
    }

    private fun formatModeReply(
        mode: PersonalityMode,
        normal: String,
        crazy: String,
        interesting: String
    ): String = when (mode) {
        PersonalityMode.NORMAL -> normal
        PersonalityMode.CRAZY -> crazy
        PersonalityMode.INTERESTING -> interesting
    }

    private fun containsDevanagari(text: String): Boolean = text.any { it in '\u0900'..'\u097F' }

    private fun parseTime(lower: String): Pair<Int, Int> {
        val match = Regex("""(\d{1,2})(?::(\d{2}))?\s*(am|pm|a\.m\.|p\.m\.)?""").find(lower)
        if (match != null) {
            var h = match.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: 7
            val m = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
            val p = match.groupValues[3]
            if (p.startsWith("p") && h in 1..11) h += 12
            else if (p.startsWith("a") && h == 12) h = 0
            return h to m
        }
        return 7 to 0
    }

    private fun format12Hour(h24: Int, m: Int): String {
        val amPm = if (h24 >= 12) "PM" else "AM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.US, "%d:%02d %s", h12, m, amPm)
    }

    private fun parseTimerSeconds(lower: String): Int {
        val match = Regex("""(\d+)\s*(hour|hours|hr|hrs|minute|minutes|min|mins|second|seconds|sec|secs|मिनट|सेकंड)""").find(lower)
        if (match != null) {
            val v = match.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: 5
            val unit = match.groupValues[2]
            return when {
                unit.startsWith("h") -> v * 3600
                unit.startsWith("s") || unit == "सेकंड" -> v
                else -> v * 60
            }
        }
        return 300
    }

    private fun formatDuration(totalSeconds: Int): String {
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return buildString {
            if (h > 0) append("${h}h ")
            if (m > 0) append("${m}m ")
            if (s > 0 || (h == 0 && m == 0)) append("${s}s")
        }.trim()
    }

    // Safe recursive descent arithmetic parser (no eval/ScriptEngine)
    private fun evaluateArithmetic(expr: String): Double? {
        val clean = expr.replace(" ", "").replace("×", "*").replace("÷", "/")
        if (clean.isEmpty() || clean.any { it !in "0123456789.+-*/^()" }) return null
        return runCatching {
            object {
                var pos = -1
                var ch = 0
                fun nextChar() { ch = if (++pos < clean.length) clean[pos].code else -1 }
                fun eat(charToEat: Int): Boolean {
                    while (ch == ' '.code) nextChar()
                    if (ch == charToEat) { nextChar(); return true }
                    return false
                }
                fun parse(): Double {
                    nextChar()
                    val x = parseExpression()
                    if (pos < clean.length) throw IllegalArgumentException("Unexpected")
                    return x
                }
                fun parseExpression(): Double {
                    var x = parseTerm()
                    while (true) {
                        when {
                            eat('+'.code) -> x += parseTerm()
                            eat('-'.code) -> x -= parseTerm()
                            else -> return x
                        }
                    }
                }
                fun parseTerm(): Double {
                    var x = parseFactor()
                    while (true) {
                        when {
                            eat('*'.code) -> x *= parseFactor()
                            eat('/'.code) -> x /= parseFactor()
                            else -> return x
                        }
                    }
                }
                fun parseFactor(): Double {
                    if (eat('+'.code)) return parseFactor()
                    if (eat('-'.code)) return -parseFactor()
                    var x: Double
                    val startPos = pos
                    if (eat('('.code)) {
                        x = parseExpression()
                        if (!eat(')'.code)) throw IllegalArgumentException("Missing )")
                    } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                        while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                        x = clean.substring(startPos, pos).toDouble()
                    } else {
                        throw IllegalArgumentException("Unexpected")
                    }
                    if (eat('^'.code)) x = Math.pow(x, parseFactor())
                    return x
                }
            }.parse()
        }.getOrNull()
    }
}
