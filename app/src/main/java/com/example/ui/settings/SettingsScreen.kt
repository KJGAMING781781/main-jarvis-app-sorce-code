package com.example.ui.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PhonelinkSetup
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AiProvider
import com.example.model.ApiConnectionStatus
import com.example.model.GeminiModelOption
import com.example.model.GroqModelOption
import com.example.model.HudThemeColor
import com.example.model.PersonalityMode
import com.example.model.VoiceProfile
import com.example.model.WakeWordSensitivity
import com.example.ui.components.HologramWatermarkBackground
import com.example.ui.components.HudGlassPanel
import com.example.ui.components.HudPillButton
import com.example.ui.components.HudToggleSwitch
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.JarvisUiState
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: JarvisUiState,
    onApiKeyChange: (String) -> Unit,
    onSaveApiKey: () -> Unit,
    onRemoveApiKey: () -> Unit,
    onTestApiConnection: () -> Unit,
    onGroqKeyChange: (String) -> Unit,
    onSaveGroqKey: () -> Unit,
    onRemoveGroqKey: () -> Unit,
    onTestGroqConnection: () -> Unit,
    onAutoFixAllAi: () -> Unit,
    onSetAiProvider: (AiProvider) -> Unit,
    onSetGeminiModel: (GeminiModelOption) -> Unit,
    onSetGroqModel: (GroqModelOption) -> Unit,
    onSetAutoFixAiErrors: (Boolean) -> Unit,
    onSetStreamingEnabled: (Boolean) -> Unit,
    onSetMemoryEnabled: (Boolean) -> Unit,
    onSetPersonalityMode: (PersonalityMode) -> Unit,
    onSetVoiceProfile: (VoiceProfile) -> Unit,
    onSetSpecificVoice: (String?) -> Unit,
    onPreviewVoice: (VoiceProfile) -> Unit,
    onSetVoiceResponseEnabled: (Boolean) -> Unit,
    onSetPairVoiceWithMode: (Boolean) -> Unit,
    onSetSpeechPitch: (Float) -> Unit,
    onSetSpeechRate: (Float) -> Unit,
    onSetWakeWordEnabled: (Boolean) -> Unit,
    onSetSilentWakeWord: (Boolean) -> Unit,
    onSetAcceptGeminiAliasWake: (Boolean) -> Unit,
    onSetHomeScreenOverlay: (Boolean) -> Unit,
    onSetHomeScreenBottomBarPinned: (Boolean) -> Unit,
    onSetWakeWordPhrase: (String) -> Unit,
    onSetWakeWordSensitivity: (WakeWordSensitivity) -> Unit,
    onSetAutoReturnListening: (Boolean) -> Unit,
    onSetContinuousConversation: (Boolean) -> Unit,
    onSetStartOnBoot: (Boolean) -> Unit,
    onSetCallerAnnouncement: (Boolean) -> Unit,
    onSetAutoAnswerCalls: (Boolean) -> Unit,
    onRequestCallScreeningRole: () -> Intent?,
    onSetHologramEnabled: (Boolean) -> Unit,
    onSetThemeColor: (HudThemeColor) -> Unit,
    onSetDynamicWaveforms: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenDndSettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenDefaultAssistantSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenAppDetailsSettings: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onClearAllStoredData: () -> Unit,
    onResetToDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val clipboardManager = LocalClipboardManager.current
    val settings = uiState.settings
    val telemetry = uiState.telemetry
    val perms = uiState.permissions

    var showApiKey by remember { mutableStateOf(false) }
    var showGroqKey by remember { mutableStateOf(false) }
    var wakePhraseDraft by remember(settings.wakeWordPhrase) { mutableStateOf(settings.wakeWordPhrase) }
    var permissionRationale by remember { mutableStateOf<Pair<String, String>?>(null) }

    val runtimePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefreshPermissions()
    }
    val multiPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshPermissions()
    }
    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshPermissions()
    }

    Box(modifier = modifier.fillMaxSize()) {
        HologramWatermarkBackground(enabled = settings.hologramEnabled)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. DUAL AI ENGINE & API KEYS CONFIGURATION (GOOGLE GEMINI + GROQ)
            HudGlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                showTechTicks = true
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("API KEYS & AI SETTINGS", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                    HudPillButton(
                        text = if (uiState.autoDetectBusy) "Detecting…" else "Auto-Fix & Detect",
                        enabled = !uiState.autoDetectBusy,
                        testTag = "auto_fix_ai_btn",
                        onClick = onAutoFixAllAi
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "JARVIS auto-detects AIza… (Gemini) & gsk_… (Groq) keys, selects working models, and auto-recovers from API errors.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text("Active AI Routing Mode", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiProvider.entries.forEach { provider ->
                        val selected = settings.aiProvider == provider
                        Surface(
                            onClick = { onSetAiProvider(provider) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) palette.accentPrimary.copy(alpha = 0.22f) else palette.subCardFill,
                            border = BorderStroke(1.2.dp, if (selected) palette.accentPrimary else palette.divider)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(provider.label, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                Text(provider.summary, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // --- OPTION 1: GOOGLE GEMINI API ---
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.subCardFill.copy(alpha = 0.72f))
                        .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("OPTION 1 • GOOGLE GEMINI API", style = MaterialTheme.typography.labelLarge, color = palette.accentPrimary)
                        if (uiState.geminiKeyAutoFromSecrets) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.success.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, palette.success.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = "Auto-Detected",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.success,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val statusColor = when (uiState.apiConnectionStatus) {
                            ApiConnectionStatus.CONNECTED -> palette.success
                            ApiConnectionStatus.TESTING -> palette.accentPrimary
                            ApiConnectionStatus.ERROR -> palette.danger
                            ApiConnectionStatus.UNCONFIGURED -> palette.warning
                        }
                        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(statusColor))
                        Text(
                            text = "${uiState.apiConnectionStatus.label} • ${uiState.apiStatusMessage}",
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Active Gemini Model: ${settings.resolvedGeminiModelId ?: settings.geminiModel.modelId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = uiState.apiKeyInput,
                        onValueChange = onApiKeyChange,
                        label = { Text("Gemini API Key") },
                        placeholder = { Text("Paste AIza… key from Google AI Studio") },
                        singleLine = true,
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null, tint = palette.accentPrimary) },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        val clip = clipboardManager.getText()?.text?.toString().orEmpty()
                                        if (clip.isNotBlank()) onApiKeyChange(clip)
                                    },
                                    modifier = Modifier.testTag("paste_gemini_key_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentPaste,
                                        contentDescription = "Paste Gemini API Key",
                                        tint = palette.accentPrimary
                                    )
                                }
                                IconButton(onClick = { showApiKey = !showApiKey }) {
                                    Icon(
                                        imageVector = if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (showApiKey) "Hide Gemini API Key" else "Show Gemini API Key",
                                        tint = palette.textSecondary
                                    )
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accentPrimary,
                            unfocusedBorderColor = palette.divider,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            focusedContainerColor = palette.panelFillBottom,
                            unfocusedContainerColor = palette.panelFillBottom,
                            focusedLabelColor = palette.accentPrimary,
                            unfocusedLabelColor = palette.textSecondary,
                            cursorColor = palette.accentPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_api_key_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HudPillButton(text = "Save & Auto-Set", testTag = "save_api_key_btn", onClick = onSaveApiKey)
                        HudPillButton(text = "Auto-Detect Model", testTag = "test_api_key_btn", onClick = onTestApiConnection)
                        if (uiState.hasApiKey) {
                            HudPillButton(text = "Remove", isDanger = true, testTag = "remove_api_key_btn", onClick = onRemoveApiKey)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Gemini Model", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GeminiModelOption.entries.forEach { model ->
                            val selected = (settings.resolvedGeminiModelId ?: settings.geminiModel.modelId)
                                .equals(model.modelId, ignoreCase = true)
                            Surface(
                                onClick = { onSetGeminiModel(model) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) palette.accentPrimary.copy(alpha = 0.22f) else palette.panelFillBottom,
                                border = BorderStroke(1.2.dp, if (selected) palette.accentPrimary else palette.divider)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                    Text(model.displayName, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                    Text(model.summary, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // --- OPTION 2: GROQ CLOUD API ---
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.subCardFill.copy(alpha = 0.72f))
                        .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Text("OPTION 2 • GROQ CLOUD API (ULTRA-FAST)", style = MaterialTheme.typography.labelLarge, color = palette.accentSecondary)
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val groqColor = when (uiState.groqConnectionStatus) {
                            ApiConnectionStatus.CONNECTED -> palette.success
                            ApiConnectionStatus.TESTING -> palette.accentPrimary
                            ApiConnectionStatus.ERROR -> palette.danger
                            ApiConnectionStatus.UNCONFIGURED -> palette.warning
                        }
                        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(groqColor))
                        Text(
                            text = "${uiState.groqConnectionStatus.label} • ${uiState.groqStatusMessage}",
                            style = MaterialTheme.typography.labelMedium,
                            color = groqColor
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Active Groq Model: ${settings.resolvedGroqModelId ?: settings.groqModel.modelId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = uiState.groqApiKeyInput,
                        onValueChange = onGroqKeyChange,
                        label = { Text("Groq API Key") },
                        placeholder = { Text("Paste gsk_… key from Groq Console") },
                        singleLine = true,
                        visualTransformation = if (showGroqKey) VisualTransformation.None else PasswordVisualTransformation(),
                        leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null, tint = palette.accentSecondary) },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        val clip = clipboardManager.getText()?.text?.toString().orEmpty()
                                        if (clip.isNotBlank()) onGroqKeyChange(clip)
                                    },
                                    modifier = Modifier.testTag("paste_groq_key_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentPaste,
                                        contentDescription = "Paste Groq API Key",
                                        tint = palette.accentSecondary
                                    )
                                }
                                IconButton(onClick = { showGroqKey = !showGroqKey }) {
                                    Icon(
                                        imageVector = if (showGroqKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (showGroqKey) "Hide Groq API Key" else "Show Groq API Key",
                                        tint = palette.textSecondary
                                    )
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accentSecondary,
                            unfocusedBorderColor = palette.divider,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            focusedContainerColor = palette.panelFillBottom,
                            unfocusedContainerColor = palette.panelFillBottom,
                            focusedLabelColor = palette.accentSecondary,
                            unfocusedLabelColor = palette.textSecondary,
                            cursorColor = palette.accentSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("groq_api_key_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HudPillButton(text = "Save & Auto-Set", testTag = "save_groq_key_btn", onClick = onSaveGroqKey)
                        HudPillButton(text = "Auto-Detect Model", testTag = "test_groq_key_btn", onClick = onTestGroqConnection)
                        if (uiState.hasGroqApiKey) {
                            HudPillButton(text = "Remove", isDanger = true, testTag = "remove_groq_key_btn", onClick = onRemoveGroqKey)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Groq Model", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GroqModelOption.entries.forEach { model ->
                            val selected = (settings.resolvedGroqModelId ?: settings.groqModel.modelId)
                                .equals(model.modelId, ignoreCase = true)
                            Surface(
                                onClick = { onSetGroqModel(model) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) palette.accentSecondary.copy(alpha = 0.22f) else palette.panelFillBottom,
                                border = BorderStroke(1.2.dp, if (selected) palette.accentSecondary else palette.divider)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                    Text(model.displayName, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                    Text(model.summary, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = palette.divider, modifier = Modifier.padding(vertical = 8.dp))
                SettingSwitchRow(
                    icon = Icons.Filled.AutoFixHigh,
                    label = "Auto-Fix API Errors & Fallback Model",
                    checked = settings.autoFixAiErrors,
                    onCheckedChange = onSetAutoFixAiErrors,
                    testTag = "switch_auto_fix_ai"
                )
                SettingSwitchRow(
                    icon = Icons.Filled.Refresh,
                    label = "Streaming Responses",
                    checked = settings.streamingEnabled,
                    onCheckedChange = onSetStreamingEnabled,
                    testTag = "switch_streaming"
                )
                SettingSwitchRow(
                    icon = Icons.Filled.Psychology,
                    label = "Conversation Memory",
                    checked = settings.conversationMemoryEnabled,
                    onCheckedChange = onSetMemoryEnabled,
                    testTag = "switch_memory"
                )
            }

            // 2. PERSONALITY MODES
            HudGlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                showTechTicks = true
            ) {
                Text("PERSONALITY MODES", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PersonalityMode.entries.forEach { mode ->
                        val selected = settings.personalityMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) palette.accentPrimary.copy(alpha = 0.16f) else palette.subCardFill)
                                .border(1.2.dp, if (selected) palette.accentPrimary else palette.divider, RoundedCornerShape(12.dp))
                                .clickable { onSetPersonalityMode(mode) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Filled.Psychology,
                                contentDescription = mode.title,
                                tint = if (selected) palette.accentPrimary else palette.textSecondary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                Text(mode.description, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                            }
                        }
                    }
                }
            }

            // 3. VOICE & TTS PROFILES (5+ VOICES)
            HudGlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                showTechTicks = true
            ) {
                Text("VOICE & SPEECH ENGINE", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))

                SettingSwitchRow(
                    icon = Icons.Filled.RecordVoiceOver,
                    label = "Voice Response Output",
                    checked = settings.voiceResponseEnabled,
                    onCheckedChange = onSetVoiceResponseEnabled,
                    testTag = "switch_voice_response"
                )
                SettingSwitchRow(
                    icon = Icons.Filled.Mic,
                    label = "Auto-Match Voice to Mode",
                    checked = settings.pairVoiceWithMode,
                    onCheckedChange = onSetPairVoiceWithMode,
                    testTag = "switch_pair_voice_mode"
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text("Natural Assistant Voices (Male & Female • EN / HI)", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                Spacer(modifier = Modifier.height(6.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoiceProfile.entries.forEach { profile ->
                        val selected = settings.voiceProfile == profile
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) palette.accentPrimary.copy(alpha = 0.16f) else palette.subCardFill)
                                .border(1.2.dp, if (selected) palette.accentPrimary else palette.divider, RoundedCornerShape(12.dp))
                                .clickable { onSetVoiceProfile(profile) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(profile.label, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                Text(profile.description, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            }
                            IconButton(onClick = { onPreviewVoice(profile) }) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Preview ${profile.label}", tint = palette.accentPrimary)
                            }
                        }
                    }
                }

                // Device Installed TTS Voices
                if (uiState.availableVoices.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Installed Device TTS Voices (${uiState.availableVoices.size} detected)",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            onClick = { onSetSpecificVoice(null) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (settings.selectedVoiceName == null) palette.accentPrimary.copy(alpha = 0.22f) else palette.subCardFill,
                            border = BorderStroke(1.dp, if (settings.selectedVoiceName == null) palette.accentPrimary else palette.divider)
                        ) {
                            Text("Auto (Profile Match)", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary, modifier = Modifier.padding(8.dp))
                        }
                        uiState.availableVoices.take(6).forEach { v ->
                            val sel = settings.selectedVoiceName == v.name
                            Surface(
                                onClick = { onSetSpecificVoice(v.name) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) palette.accentPrimary.copy(alpha = 0.22f) else palette.subCardFill,
                                border = BorderStroke(1.dp, if (sel) palette.accentPrimary else palette.divider)
                            ) {
                                Text("${v.locale} (${v.name.takeLast(6)})", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary, modifier = Modifier.padding(8.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                // Pitch Slider
                SliderRow(
                    icon = Icons.Filled.GraphicEq,
                    label = "Voice Pitch",
                    valueText = String.format(Locale.US, "%.2fx", settings.speechPitch),
                    value = settings.speechPitch,
                    range = 0.6f..1.5f,
                    onValueChange = onSetSpeechPitch
                )
                // Speed Slider
                SliderRow(
                    icon = Icons.Filled.Speed,
                    label = "Speaking Speed",
                    valueText = String.format(Locale.US, "%.2fx", settings.speechRate),
                    value = settings.speechRate,
                    range = 0.6f..1.8f,
                    onValueChange = onSetSpeechRate
                )
            }

            // 4. WAKE WORD & BACKGROUND SERVICE
            HudGlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                showTechTicks = true
            ) {
                Text("WAKE WORD & BACKGROUND SERVICE", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Service Status: ${uiState.wakeWordServiceStatus}",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (uiState.wakeWordServiceRunning) palette.success else palette.textSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))

                SettingSwitchRow(
                    icon = Icons.Filled.Mic,
                    label = "Background Wake-Word Listening",
                    checked = settings.wakeWordEnabled,
                    onCheckedChange = onSetWakeWordEnabled,
                    testTag = "switch_wake_word"
                )
                SettingSwitchRow(
                    icon = Icons.Filled.GraphicEq,
                    label = "Silent Acoustic Mode (Beep-Free)",
                    checked = settings.silentWakeWord,
                    onCheckedChange = onSetSilentWakeWord,
                    testTag = "switch_silent_wake"
                )
                SettingSwitchRow(
                    icon = Icons.Filled.RecordVoiceOver,
                    label = "Also Wake on \"Hey Gemini\" / \"Smart JARVIS\"",
                    checked = settings.acceptGeminiAliasWake,
                    onCheckedChange = onSetAcceptGeminiAliasWake,
                    testTag = "switch_gemini_alias_wake"
                )
                SettingSwitchRow(
                    icon = Icons.Filled.PhonelinkSetup,
                    label = "Home Screen Bottom Sheet Overlay",
                    checked = settings.homeScreenOverlayEnabled,
                    onCheckedChange = onSetHomeScreenOverlay,
                    testTag = "switch_home_overlay"
                )
                SettingSwitchRow(
                    icon = Icons.Filled.Radar,
                    label = "Pin Bottom Bar on Home Screen",
                    checked = settings.homeScreenBottomBarPinned,
                    onCheckedChange = onSetHomeScreenBottomBarPinned,
                    testTag = "switch_pin_bottom_bar"
                )

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HudPillButton(
                        text = if (perms.overlayGranted) "Overlay Granted" else "Allow Home Overlay",
                        enabled = !perms.overlayGranted,
                        testTag = "grant_overlay_btn",
                        onClick = onOpenOverlaySettings,
                        modifier = Modifier.weight(1f)
                    )
                    HudPillButton(
                        text = "Set Default Assistant",
                        testTag = "default_assistant_btn",
                        onClick = onOpenDefaultAssistantSettings,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = wakePhraseDraft,
                    onValueChange = {
                        wakePhraseDraft = it
                        onSetWakeWordPhrase(it)
                    },
                    label = { Text("Wake-Word Phrase (Default: Hey JARVIS)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text("Detection Sensitivity", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WakeWordSensitivity.entries.forEach { level ->
                        val sel = settings.wakeWordSensitivity == level
                        Surface(
                            onClick = { onSetWakeWordSensitivity(level) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) palette.accentPrimary.copy(alpha = 0.22f) else palette.subCardFill,
                            border = BorderStroke(1.dp, if (sel) palette.accentPrimary else palette.divider),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Text(level.label, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                SettingSwitchRow(
                    icon = Icons.Filled.Refresh,
                    label = "Auto-Return to Wake Listening",
                    checked = settings.autoReturnToListening,
                    onCheckedChange = onSetAutoReturnListening,
                    testTag = "switch_auto_return"
                )
                SettingSwitchRow(
                    icon = Icons.Filled.RecordVoiceOver,
                    label = "Continuous Conversation Mode",
                    checked = settings.continuousConversation,
                    onCheckedChange = onSetContinuousConversation,
                    testTag = "switch_continuous"
                )
                SettingSwitchRow(
                    icon = Icons.Filled.PhonelinkSetup,
                    label = "Start on Boot (Where Android Permits)",
                    checked = settings.startOnBoot,
                    onCheckedChange = onSetStartOnBoot,
                    testTag = "switch_start_boot"
                )

                // Xiaomi / Redmi / Samsung Battery Optimization Guidance
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.subCardFill)
                        .border(1.dp, palette.warning.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.BatteryAlert, contentDescription = null, tint = palette.warning)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Xiaomi / Redmi / Samsung Battery Tip",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.textPrimary
                        )
                        Text(
                            text = if (perms.batteryOptimizationIgnored) {
                                "Unrestricted battery mode enabled."
                            } else {
                                "For reliable screen-off wake-word service on MIUI/HyperOS/OneUI, set Battery Saver to 'No restrictions' and enable Autostart."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }
                    HudPillButton(
                        text = if (perms.batteryOptimizationIgnored) "OK" else "Optimize",
                        testTag = "battery_optimization_btn",
                        onClick = onOpenBatteryOptimizationSettings
                    )
                }
            }

            // 4B. INCOMING CALL VOICE CONTROL
            HudGlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                showTechTicks = true
            ) {
                Text("INCOMING CALL VOICE CONTROL", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(6.dp))

                SettingSwitchRow(
                    icon = Icons.Filled.PhoneInTalk,
                    label = "Caller Announcement (\"Sir, you have a call…\")",
                    checked = settings.callerAnnouncementEnabled,
                    onCheckedChange = onSetCallerAnnouncement,
                    testTag = "switch_caller_announcement"
                )
                SettingSwitchRow(
                    icon = Icons.Filled.Call,
                    label = "Automatic Call Answering",
                    checked = settings.autoAnswerCallsEnabled,
                    onCheckedChange = onSetAutoAnswerCalls,
                    testTag = "switch_auto_answer_calls"
                )

                val callPermsReady = perms.phoneStateGranted && perms.answerPhoneCallsGranted && perms.contactsGranted && perms.microphoneGranted
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.subCardFill)
                        .border(
                            1.dp,
                            if (callPermsReady) palette.success.copy(alpha = 0.55f) else palette.warning.copy(alpha = 0.65f),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (callPermsReady) {
                            "Hands-Free Call Voice Control Ready"
                        } else {
                            "Grant Phone, Call Log, Contacts & Mic permissions for automatic Caller ID announcement and voice Answer/Reject."
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (callPermsReady) palette.success else palette.warning
                    )
                    Text(
                        text = "Voice commands while ringing: \"Receive the call\", \"Answer the call\", \"Yes\", \"Reject the call\", \"Decline the call\", \"No\", \"Wait\", \"Silence the call\", \"Who is calling?\"",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                    Text(
                        text = "Voice settings: \"Jarvis, enable caller announcement\" · \"Jarvis, activate automatic call answering\"",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HudPillButton(
                            text = if (callPermsReady) "Permissions OK" else "Grant Call Perms",
                            enabled = !callPermsReady,
                            testTag = "grant_call_perms_btn",
                            onClick = {
                                val toRequest = buildList {
                                    add(Manifest.permission.READ_PHONE_STATE)
                                    add(Manifest.permission.READ_CALL_LOG)
                                    add(Manifest.permission.READ_CONTACTS)
                                    add(Manifest.permission.RECORD_AUDIO)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        add(Manifest.permission.ANSWER_PHONE_CALLS)
                                    }
                                }.toTypedArray()
                                multiPermLauncher.launch(toRequest)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            HudPillButton(
                                text = if (perms.callScreeningRoleHeld) "Caller ID Role OK" else "Enable Caller ID Role",
                                enabled = !perms.callScreeningRoleHeld,
                                testTag = "grant_call_screening_btn",
                                onClick = {
                                    val roleIntent = onRequestCallScreeningRole()
                                    if (roleIntent != null) {
                                        roleLauncher.launch(roleIntent)
                                    } else {
                                        onOpenDefaultAssistantSettings()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 5. DISPLAY & HUD
            HudGlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                showTechTicks = true
            ) {
                Text("DISPLAY & HUD", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(6.dp))
                SettingSwitchRow(
                    icon = Icons.Filled.Radar,
                    label = "Hologram Visualization",
                    checked = settings.hologramEnabled,
                    onCheckedChange = onSetHologramEnabled,
                    testTag = "switch_hologram"
                )
                SettingSwitchRow(
                    icon = Icons.Filled.GraphicEq,
                    label = "Dynamic Waveforms",
                    checked = settings.dynamicWaveformsEnabled,
                    onCheckedChange = onSetDynamicWaveforms,
                    testTag = "switch_waveforms"
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingIconBadge(Icons.Filled.Palette)
                        Text("Theme Color", style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HudThemeColor.entries.forEach { colorOpt ->
                            val sel = settings.themeColor == colorOpt
                            Surface(
                                onClick = { onSetThemeColor(colorOpt) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) palette.accentPrimary.copy(alpha = 0.22f) else palette.subCardFill,
                                border = BorderStroke(1.2.dp, if (sel) palette.accentPrimary else palette.divider)
                            ) {
                                Text(colorOpt.label, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                            }
                        }
                    }
                }
            }

            // 6. PERMISSIONS & PRIVACY
            HudGlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                showTechTicks = true
            ) {
                Text("PERMISSIONS & PRIVACY", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))

                PermissionRow(
                    title = "Microphone (RECORD_AUDIO)",
                    granted = perms.microphoneGranted,
                    onRequest = {
                        permissionRationale = Manifest.permission.RECORD_AUDIO to
                            "JARVIS uses the microphone only when you tap Voice or enable the visible Wake-Word notification service."
                    }
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PermissionRow(
                        title = "Notifications (POST_NOTIFICATIONS)",
                        granted = perms.notificationsGranted,
                        onRequest = {
                            permissionRationale = Manifest.permission.POST_NOTIFICATIONS to
                                "Required on Android 13+ to show the active JARVIS foreground microphone indicator."
                        }
                    )
                }
                PermissionRow(
                    title = "Camera (Torch & Vision)",
                    granted = perms.cameraGranted,
                    onRequest = {
                        permissionRationale = Manifest.permission.CAMERA to
                            "Optional permission for launching camera workflows directly."
                    }
                )
                PermissionRow(
                    title = "Contacts (READ_CONTACTS)",
                    granted = perms.contactsGranted,
                    onRequest = {
                        permissionRationale = Manifest.permission.READ_CONTACTS to
                            "Required so JARVIS can identify callers by saved contact name during incoming calls."
                    }
                )
                PermissionRow(
                    title = "Phone State (READ_PHONE_STATE)",
                    granted = perms.phoneStateGranted,
                    onRequest = {
                        permissionRationale = Manifest.permission.READ_PHONE_STATE to
                            "Required to automatically detect incoming calls in the background and on the lock screen."
                    }
                )
                PermissionRow(
                    title = "Call Log Caller ID (READ_CALL_LOG)",
                    granted = perms.callLogGranted,
                    onRequest = {
                        permissionRationale = Manifest.permission.READ_CALL_LOG to
                            "Required on Android 9+ to read the incoming caller's phone number for contact lookup."
                    }
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    PermissionRow(
                        title = "Answer / Reject Calls (ANSWER_PHONE_CALLS)",
                        granted = perms.answerPhoneCallsGranted,
                        onRequest = {
                            permissionRationale = Manifest.permission.ANSWER_PHONE_CALLS to
                                "Required so JARVIS can answer or reject incoming calls when you say 'Receive the call' or 'Reject the call'."
                        }
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    PermissionRow(
                        title = "Call Screening Caller ID Role",
                        granted = perms.callScreeningRoleHeld,
                        onRequest = {
                            val roleIntent = onRequestCallScreeningRole()
                            if (roleIntent != null) {
                                roleLauncher.launch(roleIntent)
                            } else {
                                onOpenDefaultAssistantSettings()
                            }
                        }
                    )
                }
                PermissionRow(
                    title = "Display Over Other Apps (Home Screen Overlay)",
                    granted = perms.overlayGranted,
                    onRequest = onOpenOverlaySettings
                )
                PermissionRow(
                    title = "Accessibility Service",
                    granted = perms.accessibilityEnabled,
                    onRequest = onOpenAccessibilitySettings
                )
                PermissionRow(
                    title = "Notification Listener",
                    granted = perms.notificationListenerEnabled,
                    onRequest = onOpenNotificationSettings
                )
                PermissionRow(
                    title = "Do Not Disturb Policy",
                    granted = perms.dndPolicyGranted,
                    onRequest = onOpenDndSettings
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HudPillButton(
                        text = "App Settings",
                        testTag = "open_app_settings_btn",
                        onClick = onOpenAppDetailsSettings,
                        modifier = Modifier.weight(1f)
                    )
                    HudPillButton(
                        text = "Clear Stored Data",
                        isDanger = true,
                        testTag = "clear_all_data_btn",
                        onClick = onClearAllStoredData,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 7. SYSTEM DIAGNOSTICS & ABOUT
            HudGlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                showTechTicks = true
            ) {
                Text("SYSTEM DIAGNOSTICS", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))

                InfoRow("Identity", "JARVIS — Created by Krish Jaiswal")
                InfoRow("Device", "${telemetry.deviceModel} (Android ${telemetry.androidVersion})")
                InfoRow("Free Storage", telemetry.availableStorageGb)
                InfoRow("Network", if (telemetry.isNetworkConnected) telemetry.networkLabel else "Offline")
                InfoRow("Security", "AES-256-GCM Android Keystore")

                Spacer(modifier = Modifier.height(10.dp))
                HudPillButton(
                    text = "Reset All Settings to Defaults",
                    isDanger = true,
                    testTag = "reset_defaults_button",
                    onClick = onResetToDefaults,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    permissionRationale?.let { (permission, rationale) ->
        AlertDialog(
            onDismissRequest = { permissionRationale = null },
            containerColor = palette.panelFillBottom,
            title = { Text("Permission Explanation", color = palette.textPrimary) },
            text = { Text(rationale, color = palette.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    permissionRationale = null
                    runtimePermLauncher.launch(permission)
                }) {
                    Text("Continue", color = palette.accentPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { permissionRationale = null }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SettingIconBadge(icon)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
        }
        HudToggleSwitch(checked = checked, onCheckedChange = onCheckedChange, testTag = testTag)
    }
}

@Composable
private fun SliderRow(
    icon: ImageVector,
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SettingIconBadge(icon)
        Column(modifier = Modifier.weight(1f)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                Text(valueText, style = MaterialTheme.typography.labelLarge, color = palette.accentPrimary)
            }
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = range,
                colors = SliderDefaults.colors(
                    thumbColor = palette.accentPrimary,
                    activeTrackColor = palette.accentPrimary,
                    inactiveTrackColor = palette.subCardFill
                )
            )
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    onRequest: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Text(
                text = if (granted) "Granted" else "Not Granted",
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) palette.success else palette.warning
            )
        }
        HudPillButton(
            text = if (granted) "Granted" else "Grant",
            enabled = !granted,
            testTag = "perm_${title.lowercase().take(12)}",
            onClick = onRequest
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
        Text(value, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
    }
}

@Composable
private fun SettingIconBadge(icon: ImageVector) {
    val palette = LocalJarvisPalette.current
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(palette.accentPrimary.copy(alpha = 0.22f), palette.subCardFill)))
            .border(1.dp, palette.accentSecondary.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = palette.accentPrimary, modifier = Modifier.size(17.dp))
    }
}
