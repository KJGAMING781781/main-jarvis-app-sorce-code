package com.example.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.ActionStatus
import com.example.model.AssistantLanguage
import com.example.model.AssistantState
import com.example.model.ConversationTurn
import com.example.model.JarvisAction
import com.example.model.NavTab
import com.example.model.PersonalityMode
import com.example.model.VoiceProfile
import com.example.ui.components.HologramCoreCanvas
import com.example.ui.components.HudGlassPanel
import com.example.ui.components.HudPillButton
import com.example.ui.components.JarvisAvatarBadge
import com.example.ui.components.MicPrivacyIndicatorBadge
import com.example.ui.components.UserAvatarBadge
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.JarvisUiState

@Composable
fun HomeScreen(
    uiState: JarvisUiState,
    onToggleVoiceListening: () -> Unit,
    onStopSpeaking: () -> Unit,
    onSelectPersonality: (PersonalityMode) -> Unit,
    onSelectVoiceProfile: (VoiceProfile) -> Unit,
    onRunAction: (ConversationTurn) -> Unit,
    onCancelAction: (ConversationTurn) -> Unit,
    onReplayTurn: (ConversationTurn) -> Unit,
    onNavigateTab: (NavTab) -> Unit,
    onQuickWebSearch: (String) -> Unit,
    onAttachImageForChat: (Uri) -> Unit,
    onQuickToolAction: (JarvisAction) -> Unit,
    onClearError: () -> Unit,
    onPermissionDeniedMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val palette = LocalJarvisPalette.current

    var showSearchDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showToolsDialog by remember { mutableStateOf(false) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onToggleVoiceListening()
        } else {
            onPermissionDeniedMessage("Microphone permission is needed for voice interaction. Please grant it in Settings.")
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachImageForChat(uri)
            onNavigateTab(NavTab.AI_CHAT)
        }
    }

    val handleVoiceClick: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            onToggleVoiceListening()
        } else {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 680.dp

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    HeroCoreSection(uiState = uiState)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    PersonalitySelectorRow(
                        selected = uiState.settings.personalityMode,
                        onSelect = onSelectPersonality
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    VoicePersonaQuickRow(
                        selected = uiState.settings.voiceProfile,
                        onSelect = onSelectVoiceProfile
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    HomeGreetingAndTurnCard(
                        uiState = uiState,
                        onRunAction = onRunAction,
                        onCancelAction = onCancelAction,
                        onReplayTurn = onReplayTurn,
                        onStopSpeaking = onStopSpeaking,
                        onClearError = onClearError,
                        onOpenSettings = { onNavigateTab(NavTab.SETTINGS) },
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    HomeQuickActionDock(
                        assistantState = uiState.assistantState,
                        rmsLevel = uiState.rmsLevel,
                        onAiChat = { onNavigateTab(NavTab.AI_CHAT) },
                        onSearch = { showSearchDialog = true },
                        onImage = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onVoice = handleVoiceClick,
                        onAutomation = { onNavigateTab(NavTab.AUTOMATION) },
                        onTools = { showToolsDialog = true }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Hero JARVIS Hologram Core
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    HeroCoreSection(uiState = uiState)
                }

                PersonalitySelectorRow(
                    selected = uiState.settings.personalityMode,
                    onSelect = onSelectPersonality
                )

                Spacer(modifier = Modifier.height(6.dp))

                VoicePersonaQuickRow(
                    selected = uiState.settings.voiceProfile,
                    onSelect = onSelectVoiceProfile
                )

                Spacer(modifier = Modifier.height(8.dp))

                HomeGreetingAndTurnCard(
                    uiState = uiState,
                    onRunAction = onRunAction,
                    onCancelAction = onCancelAction,
                    onReplayTurn = onReplayTurn,
                    onStopSpeaking = onStopSpeaking,
                    onClearError = onClearError,
                    onOpenSettings = { onNavigateTab(NavTab.SETTINGS) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Separate Floating Quick-Action Dock above the Floating Bottom Navigation
                HomeQuickActionDock(
                    assistantState = uiState.assistantState,
                    rmsLevel = uiState.rmsLevel,
                    onAiChat = { onNavigateTab(NavTab.AI_CHAT) },
                    onSearch = { showSearchDialog = true },
                    onImage = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onVoice = handleVoiceClick,
                    onAutomation = { onNavigateTab(NavTab.AUTOMATION) },
                    onTools = { showToolsDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                )

                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }

    if (showSearchDialog) {
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            containerColor = palette.panelFillBottom,
            title = {
                Text("Web & Knowledge Search", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
            },
            text = {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search query") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (searchQuery.isNotBlank()) {
                            onQuickWebSearch(searchQuery.trim())
                            searchQuery = ""
                        }
                        showSearchDialog = false
                    }
                ) {
                    Text("Search", color = palette.accentPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSearchDialog = false }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }

    if (showToolsDialog) {
        AlertDialog(
            onDismissRequest = { showToolsDialog = false },
            containerColor = palette.panelFillBottom,
            title = {
                Text("JARVIS Quick Tools", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickToolOptionRow(
                        icon = Icons.Filled.Key,
                        label = "API Keys & AI Settings (Gemini / Groq)"
                    ) {
                        showToolsDialog = false
                        onNavigateTab(NavTab.SETTINGS)
                    }
                    QuickToolOptionRow(
                        icon = Icons.Filled.FlashlightOn,
                        label = if (uiState.telemetry.isFlashlightOn) "Turn Flashlight Off" else "Turn Flashlight On",
                        enabled = uiState.telemetry.hasFlashlight
                    ) {
                        onQuickToolAction(JarvisAction.ToggleFlashlight(!uiState.telemetry.isFlashlightOn))
                        showToolsDialog = false
                    }
                    QuickToolOptionRow(
                        icon = Icons.Filled.VolumeUp,
                        label = "Boost Media Volume"
                    ) {
                        onQuickToolAction(JarvisAction.MediaVolume("UP"))
                        showToolsDialog = false
                    }
                    QuickToolOptionRow(
                        icon = Icons.Filled.Alarm,
                        label = "Set 7:00 AM Alarm"
                    ) {
                        onQuickToolAction(JarvisAction.SetAlarm(7, 0, subtitle = "7:00 AM"))
                        showToolsDialog = false
                    }
                    QuickToolOptionRow(
                        icon = Icons.Filled.Bolt,
                        label = "Device Diagnostics"
                    ) {
                        onQuickToolAction(
                            JarvisAction.OpenSystemSetting("SETTINGS", "System Settings", "Android Preferences")
                        )
                        showToolsDialog = false
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showToolsDialog = false }) {
                    Text("Close", color = palette.accentPrimary)
                }
            }
        )
    }
}

@Composable
private fun QuickToolOptionRow(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.subCardFill)
            .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) palette.accentPrimary else palette.textMuted)
        Text(
            text = if (enabled) label else "$label (Unsupported)",
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) palette.textPrimary else palette.textMuted
        )
    }
}

@Composable
private fun HeroCoreSection(uiState: JarvisUiState) {
    val palette = LocalJarvisPalette.current
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        HologramCoreCanvas(
            assistantState = uiState.assistantState,
            rmsLevel = uiState.rmsLevel,
            hologramEnabled = uiState.settings.hologramEnabled,
            dynamicWaveformsEnabled = uiState.settings.dynamicWaveformsEnabled,
            modifier = Modifier.fillMaxSize()
        )

        // Creator & Wake-word micro badge at top of core
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(50))
                .background(palette.subCardFill.copy(alpha = 0.72f))
                .border(1.dp, palette.divider, RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = null,
                tint = if (uiState.wakeWordServiceRunning) palette.success else palette.accentPrimary,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = if (uiState.wakeWordServiceRunning) {
                    val modeTag = if (uiState.settings.silentWakeWord) "Silent" else "Wake"
                    "$modeTag \"${uiState.settings.wakeWordPhrase}\" Active"
                } else {
                    "Created by Krish Jaiswal"
                },
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
        }

        // Live listening transcript overlay
        AnimatedVisibility(
            visible = uiState.assistantState == AssistantState.LISTENING,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
        ) {
            val transcript = uiState.partialTranscript.ifBlank {
                if (uiState.settings.language == AssistantLanguage.HINDI) "सुन रहा हूँ, सर…" else "Listening, Sir…"
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(palette.subCardFill.copy(alpha = 0.94f))
                    .border(1.2.dp, palette.accentPrimary, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MicPrivacyIndicatorBadge()
                Text(
                    text = transcript,
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.accentPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PersonalitySelectorRow(
    selected: PersonalityMode,
    onSelect: (PersonalityMode) -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        PersonalityMode.entries.forEach { mode ->
            val isSelected = mode == selected
            Surface(
                onClick = { onSelect(mode) },
                shape = RoundedCornerShape(50),
                color = if (isSelected) palette.accentPrimary.copy(alpha = 0.22f) else palette.subCardFill.copy(alpha = 0.85f),
                border = BorderStroke(
                    1.2.dp,
                    if (isSelected) palette.accentPrimary else palette.divider
                ),
                modifier = Modifier.testTag("home_mode_${mode.name.lowercase()}")
            ) {
                Text(
                    text = mode.title,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (isSelected) palette.accentPrimary else palette.textSecondary,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun VoicePersonaQuickRow(
    selected: VoiceProfile,
    onSelect: (VoiceProfile) -> Unit
) {
    val palette = LocalJarvisPalette.current
    val quickOptions = listOf(
        VoiceProfile.CLASSIC_JARVIS to "Jarvis",
        VoiceProfile.MALE_NATURAL to "Male",
        VoiceProfile.FEMALE_NATURAL to "Female"
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Filled.VolumeUp,
            contentDescription = "Voice gender",
            tint = palette.accentPrimary,
            modifier = Modifier.size(14.dp)
        )
        quickOptions.forEach { (profile, shortLabel) ->
            val isSelected = selected == profile
            Surface(
                onClick = { onSelect(profile) },
                shape = RoundedCornerShape(50),
                color = if (isSelected) palette.accentSecondary.copy(alpha = 0.24f) else palette.subCardFill.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, if (isSelected) palette.accentPrimary else palette.divider),
                modifier = Modifier.testTag("home_voice_${profile.name.lowercase()}")
            ) {
                Text(
                    text = shortLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (isSelected) palette.accentPrimary else palette.textSecondary,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun HomeGreetingAndTurnCard(
    uiState: JarvisUiState,
    onRunAction: (ConversationTurn) -> Unit,
    onCancelAction: (ConversationTurn) -> Unit,
    onReplayTurn: (ConversationTurn) -> Unit,
    onStopSpeaking: () -> Unit,
    onClearError: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val turn = uiState.activeTurn
    val hasAnyApiKey = uiState.hasApiKey || uiState.hasGroqApiKey

    HudGlassPanel(modifier = modifier, cornerRadius = 18.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!hasAnyApiKey) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_add_api_key_banner")
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.warning.copy(alpha = 0.14f))
                        .border(1.dp, palette.warning.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenSettings)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Key, contentDescription = "API Key", tint = palette.warning, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Add Gemini or Groq API Key in Settings",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Filled.Settings, contentDescription = "Open Settings", tint = palette.accentPrimary, modifier = Modifier.size(17.dp))
                }
            }

            if (uiState.assistantState == AssistantState.ERROR && uiState.errorMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.dangerFill)
                        .border(1.dp, palette.danger, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = "Error", tint = palette.danger)
                    Text(
                        text = uiState.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClearError) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Recover", tint = palette.accentPrimary)
                    }
                }
            }

            if (turn == null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    JarvisAvatarBadge(size = 38.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.speaker_jarvis),
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.accentPrimary
                        )
                        Text(
                            text = uiState.settings.personalityMode.greetingExample,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary
                        )
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UserAvatarBadge(size = 32.dp)
                    Text(
                        text = turn.userText,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = palette.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = palette.divider)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    JarvisAvatarBadge(size = 32.dp)
                    Text(
                        text = if (turn.isStreaming && turn.jarvisReply.isBlank()) "Thinking, Sir…" else turn.jarvisReply,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (uiState.assistantState == AssistantState.SPEAKING) {
                        IconButton(onClick = onStopSpeaking) {
                            Icon(Icons.Filled.Stop, contentDescription = "Stop speaking", tint = palette.danger)
                        }
                    } else {
                        IconButton(onClick = { onReplayTurn(turn) }) {
                            Icon(Icons.Filled.VolumeUp, contentDescription = "Speak reply", tint = palette.accentPrimary)
                        }
                    }
                }

                if (turn.pendingAction != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.subCardFill)
                            .border(1.dp, palette.accentSecondary.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = turn.pendingAction.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = turn.pendingAction.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accentPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (turn.actionStatus == ActionStatus.PENDING) {
                            HudPillButton(
                                text = stringResource(R.string.action_run),
                                testTag = "home_action_run",
                                onClick = { onRunAction(turn) }
                            )
                            HudPillButton(
                                text = stringResource(R.string.action_cancel),
                                isDanger = true,
                                testTag = "home_action_cancel",
                                onClick = { onCancelAction(turn) }
                            )
                        } else {
                            Text(
                                text = turn.actionStatus.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (turn.actionStatus == ActionStatus.EXECUTED) palette.success else palette.danger
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Separate floating shortcut dock above the bottom navigation bar with
 * AI Chat, Search, Image, prominent Voice Mic, Automation, and Tools.
 */
@Composable
private fun HomeQuickActionDock(
    assistantState: AssistantState,
    rmsLevel: Float,
    onAiChat: () -> Unit,
    onSearch: () -> Unit,
    onImage: () -> Unit,
    onVoice: () -> Unit,
    onAutomation: () -> Unit,
    onTools: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val isListening = assistantState == AssistantState.LISTENING

    Row(
        modifier = modifier
            .shadow(14.dp, RoundedCornerShape(26.dp), ambientColor = palette.accentPrimary.copy(alpha = 0.35f))
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.verticalGradient(listOf(palette.panelFillTop, palette.panelFillBottom))
            )
            .border(
                width = 1.2.dp,
                brush = Brush.horizontalGradient(
                    listOf(palette.accentSecondary, palette.accentPrimary, palette.accentTertiary)
                ),
                shape = RoundedCornerShape(26.dp)
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        DockShortcutItem(
            icon = Icons.Filled.AutoAwesome,
            label = "AI Chat",
            testTag = "dock_ai_chat",
            onClick = onAiChat,
            modifier = Modifier.weight(1f)
        )
        DockShortcutItem(
            icon = Icons.Filled.Search,
            label = "Search",
            testTag = "dock_search",
            onClick = onSearch,
            modifier = Modifier.weight(1f)
        )
        DockShortcutItem(
            icon = Icons.Filled.Image,
            label = "Image",
            testTag = "dock_image",
            onClick = onImage,
            modifier = Modifier.weight(1f)
        )

        // Prominent Center Animated Microphone Shortcut
        ProminentVoiceMicOrb(
            isListening = isListening,
            rmsLevel = rmsLevel,
            onClick = onVoice
        )

        DockShortcutItem(
            icon = Icons.Filled.Bolt,
            label = "Auto",
            testTag = "dock_automation",
            onClick = onAutomation,
            modifier = Modifier.weight(1f)
        )
        DockShortcutItem(
            icon = Icons.Filled.Build,
            label = "Tools",
            testTag = "dock_tools",
            onClick = onTools,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun DockShortcutItem(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    Column(
        modifier = modifier
            .testTag(testTag)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = palette.accentPrimary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ProminentVoiceMicOrb(
    isListening: Boolean,
    rmsLevel: Float,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val infiniteTransition = rememberInfiniteTransition(label = "voice_orb")
    val ringPulse by infiniteTransition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening) 550 else 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )
    val reactiveScale by animateFloatAsState(
        targetValue = if (isListening) 1.06f + rmsLevel * 0.14f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "orb_scale"
    )

    Box(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .size(62.dp)
            .scale(reactiveScale)
            .testTag("home_voice_mic_button")
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(
                color = palette.accentPrimary.copy(alpha = if (isListening) 0.45f else 0.22f),
                radius = r * ringPulse,
                style = Stroke(width = 3.5f)
            )
            drawCircle(
                color = palette.accentTertiary.copy(alpha = if (isListening) 0.55f else 0.28f),
                radius = r * 0.86f,
                style = Stroke(width = 2.4f)
            )
        }
        Box(
            modifier = Modifier
                .size(46.dp)
                .shadow(10.dp, CircleShape, ambientColor = palette.accentPrimary, spotColor = palette.accentPrimary)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            if (isListening) palette.accentPrimary else palette.accentSecondary.copy(alpha = 0.65f),
                            palette.subCardFill
                        )
                    )
                )
                .border(1.8.dp, palette.accentPrimary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                contentDescription = if (isListening) stringResource(R.string.mic_stop_desc) else stringResource(R.string.mic_button_desc),
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
