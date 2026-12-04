package com.example.ui.overlay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ActionStatus
import com.example.model.AssistantState
import com.example.model.HudThemeColor
import com.example.model.JarvisAction
import com.example.model.PersonalityMode
import com.example.model.VoiceProfile
import com.example.ui.components.HudPillButton
import com.example.ui.components.JarvisAvatarBadge
import com.example.ui.components.MicPrivacyIndicatorBadge
import com.example.ui.theme.LocalJarvisPalette
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

data class OverlaySheetState(
    val isVisible: Boolean = false,
    val showPinnedBar: Boolean = false,
    val assistantState: AssistantState = AssistantState.IDLE,
    val wakePhrase: String = "Hey JARVIS",
    val silentMode: Boolean = true,
    val rmsLevel: Float = 0f,
    val partialTranscript: String = "",
    val userQuery: String = "",
    val jarvisReply: String = "",
    val pendingAction: JarvisAction? = null,
    val actionStatus: ActionStatus = ActionStatus.PENDING,
    val statusHint: String? = null,
    val themeColor: HudThemeColor = HudThemeColor.CYAN,
    val personalityMode: PersonalityMode = PersonalityMode.NORMAL,
    val voiceProfile: VoiceProfile = VoiceProfile.CLASSIC_JARVIS
)

@Composable
fun GeminiStyleHomeScreenOverlay(
    state: OverlaySheetState,
    inputDraft: String,
    onInputDraftChange: (String) -> Unit,
    onInputFocusChanged: (Boolean) -> Unit,
    onSubmitText: () -> Unit,
    onMicClick: () -> Unit,
    onStopSpeaking: () -> Unit,
    onReplayVoice: () -> Unit,
    onRunPendingAction: () -> Unit,
    onCancelPendingAction: () -> Unit,
    onOpenFullApp: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onExpandPinnedBar: () -> Unit,
    onCycleVoiceProfile: () -> Unit = {},
    onDismiss: () -> Unit,
    includeScrimDismiss: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter
    ) {
        if (includeScrimDismiss && state.isVisible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        // 1. Expanded Gemini-style Bottom Overlay Sheet
        AnimatedVisibility(
            visible = state.isVisible,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioLowBouncy)
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(180)
            ) + fadeOut(tween(150)),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            GeminiBottomSheetCard(
                state = state,
                inputDraft = inputDraft,
                onInputDraftChange = onInputDraftChange,
                onInputFocusChanged = onInputFocusChanged,
                onSubmitText = onSubmitText,
                onMicClick = onMicClick,
                onStopSpeaking = onStopSpeaking,
                onReplayVoice = onReplayVoice,
                onRunPendingAction = onRunPendingAction,
                onCancelPendingAction = onCancelPendingAction,
                onOpenFullApp = onOpenFullApp,
                onOpenSettings = onOpenSettings,
                onCycleVoiceProfile = onCycleVoiceProfile,
                onDismiss = onDismiss
            )
        }

        // 2. Slim Pinned Home-Screen Bottom Bar Handle (above Android bottom nav bar)
        AnimatedVisibility(
            visible = !state.isVisible && state.showPinnedBar,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 6.dp)
        ) {
            PinnedHomeScreenBottomBar(
                wakePhrase = state.wakePhrase,
                onExpand = onExpandPinnedBar
            )
        }
    }
}

@Composable
private fun GeminiBottomSheetCard(
    state: OverlaySheetState,
    inputDraft: String,
    onInputDraftChange: (String) -> Unit,
    onInputFocusChanged: (Boolean) -> Unit,
    onSubmitText: () -> Unit,
    onMicClick: () -> Unit,
    onStopSpeaking: () -> Unit,
    onReplayVoice: () -> Unit,
    onRunPendingAction: () -> Unit,
    onCancelPendingAction: () -> Unit,
    onOpenFullApp: () -> Unit,
    onOpenSettings: () -> Unit,
    onCycleVoiceProfile: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val infiniteTransition = rememberInfiniteTransition(label = "gemini_overlay_glow")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "glow_sweep"
    )
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "overlay_wave_phase"
    )

    val stateLabel = when (state.assistantState) {
        AssistantState.IDLE -> "Ready, Sir"
        AssistantState.LISTENING -> "Listening…"
        AssistantState.THINKING -> "Thinking…"
        AssistantState.SPEAKING -> "Speaking…"
        AssistantState.ERROR -> "Attention"
    }

    val stateColor by animateColorAsState(
        targetValue = when (state.assistantState) {
            AssistantState.IDLE -> palette.accentPrimary
            AssistantState.LISTENING -> palette.accentPrimary
            AssistantState.THINKING -> palette.accentTertiary
            AssistantState.SPEAKING -> palette.success
            AssistantState.ERROR -> palette.danger
        },
        label = "overlay_state_color"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 580.dp)
            .shadow(
                elevation = 24.dp,
                shape = RoundedCornerShape(28.dp),
                ambientColor = palette.accentPrimary.copy(alpha = 0.55f),
                spotColor = palette.accentTertiary.copy(alpha = 0.45f)
            )
            .clip(RoundedCornerShape(28.dp))
            .drawBehind {
                val corner = 28.dp.toPx()
                rotate(degrees = sweepAngle, pivot = center) {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                palette.accentPrimary,
                                palette.accentSecondary,
                                palette.accentTertiary,
                                palette.accentPrimary
                            )
                        ),
                        radius = size.maxDimension
                    )
                }
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xF5091830), Color(0xFA030914))
                    ),
                    topLeft = Offset(3f, 3f),
                    size = Size(size.width - 6f, size.height - 6f),
                    cornerRadius = CornerRadius(corner, corner)
                )
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Drag handle pill
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 42.dp, height = 4.dp)
                .clip(RoundedCornerShape(50))
                .background(palette.accentPrimary.copy(alpha = 0.45f))
        )

        // Header row: Avatar + JARVIS + state + actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                JarvisAvatarBadge(size = 34.dp)
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "JARVIS",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.5.sp
                            ),
                            color = palette.textPrimary
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(stateColor.copy(alpha = 0.16f))
                                .border(1.dp, stateColor.copy(alpha = 0.7f), RoundedCornerShape(50))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = stateLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = stateColor
                            )
                        }
                        if (state.assistantState == AssistantState.LISTENING) {
                            MicPrivacyIndicatorBadge()
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${state.personalityMode.badge} • ${state.voiceProfile.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.accentSecondary.copy(alpha = 0.16f))
                                .border(1.dp, palette.accentSecondary.copy(alpha = 0.6f), RoundedCornerShape(50))
                                .clickable(onClick = onCycleVoiceProfile)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (state.voiceProfile.preferMale) "Male / Switch" else "Female / Switch",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = palette.accentPrimary
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("overlay_open_settings_btn")) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "API Key & Settings",
                        tint = palette.accentPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onOpenFullApp, modifier = Modifier.testTag("overlay_open_full_app")) {
                    Icon(
                        imageVector = Icons.Filled.OpenInFull,
                        contentDescription = "Open Full JARVIS HUD",
                        tint = palette.accentPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("overlay_dismiss_btn")) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Dismiss Overlay",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Middle Circle Holographic PNG Mask Core + Gemini-style Dynamic Waveform Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HoloMaskMiddleCircleOrb(
                assistantState = state.assistantState,
                rmsLevel = state.rmsLevel,
                sweepAngle = sweepAngle
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                GeminiWaveRibbon(
                    assistantState = state.assistantState,
                    rmsLevel = state.rmsLevel,
                    phase = wavePhase,
                    primary = palette.accentPrimary,
                    secondary = palette.accentSecondary,
                    tertiary = palette.accentTertiary
                )
                Text(
                    text = when (state.assistantState) {
                        AssistantState.LISTENING -> "Mic open — listening for your command, Sir…"
                        AssistantState.THINKING -> "Processing with Gemini intelligence…"
                        AssistantState.SPEAKING -> "Speaking response…"
                        AssistantState.ERROR -> "Tap mic to speak again, Sir"
                        AssistantState.IDLE -> "Say \"${state.wakePhrase}\" or tap mic"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accentPrimary.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Live transcript / conversation card
        val hasContent = state.partialTranscript.isNotBlank() ||
            state.userQuery.isNotBlank() ||
            state.jarvisReply.isNotBlank() ||
            !state.statusHint.isNullOrBlank()

        if (hasContent) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.subCardFill.copy(alpha = 0.9f))
                    .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.partialTranscript.isNotBlank() && state.assistantState == AssistantState.LISTENING) {
                    Text(
                        text = state.partialTranscript,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = palette.accentPrimary
                    )
                } else if (state.userQuery.isNotBlank()) {
                    Text(
                        text = "Sir: ${state.userQuery}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.textPrimary
                    )
                }

                if (state.jarvisReply.isNotBlank()) {
                    if (state.userQuery.isNotBlank()) {
                        HorizontalDivider(color = palette.divider)
                    }
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = state.jarvisReply,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        if (state.assistantState == AssistantState.SPEAKING) {
                            IconButton(onClick = onStopSpeaking, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Filled.Stop, contentDescription = "Stop speaking", tint = palette.danger, modifier = Modifier.size(18.dp))
                            }
                        } else {
                            IconButton(onClick = onReplayVoice, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Filled.VolumeUp, contentDescription = "Replay voice", tint = palette.accentPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                } else if (!state.statusHint.isNullOrBlank()) {
                    Text(
                        text = state.statusHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }

                // Pending automation confirmation inside overlay
                state.pendingAction?.let { action ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0A1931))
                            .border(1.dp, palette.accentSecondary.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(action.title, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                            Text(
                                action.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accentPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (state.actionStatus == ActionStatus.PENDING) {
                            HudPillButton(text = "Run", testTag = "overlay_action_run", onClick = onRunPendingAction)
                            HudPillButton(text = "Cancel", isDanger = true, testTag = "overlay_action_cancel", onClick = onCancelPendingAction)
                        } else {
                            Text(
                                text = state.actionStatus.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.actionStatus == ActionStatus.EXECUTED) palette.success else palette.danger
                            )
                        }
                    }
                }
            }
        }

        // Bottom Gemini-style Input & Glowing Mic Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF081427))
                .border(1.2.dp, palette.accentPrimary.copy(alpha = 0.65f), RoundedCornerShape(28.dp))
                .padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = palette.accentPrimary,
                modifier = Modifier.size(18.dp)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (inputDraft.isEmpty()) {
                    Text(
                        text = if (state.assistantState == AssistantState.LISTENING) "Speak now, Sir…" else "Ask JARVIS on Home Screen…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = inputDraft,
                    onValueChange = onInputDraftChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                    cursorBrush = SolidColor(palette.accentPrimary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSubmitText() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onInputFocusChanged(it.isFocused) }
                )
            }

            if (inputDraft.isNotBlank()) {
                IconButton(onClick = onSubmitText, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send command",
                        tint = palette.accentPrimary
                    )
                }
            }

            OverlayMicButton(
                isListening = state.assistantState == AssistantState.LISTENING,
                rmsLevel = state.rmsLevel,
                onClick = onMicClick
            )
        }
    }
}

@Composable
private fun PinnedHomeScreenBottomBar(
    wakePhrase: String,
    onExpand: () -> Unit
) {
    val palette = LocalJarvisPalette.current

    Surface(
        onClick = onExpand,
        shape = RoundedCornerShape(50),
        color = Color(0xEC061224),
        border = BorderStroke(
            1.2.dp,
            Brush.horizontalGradient(
                listOf(palette.accentPrimary.copy(alpha = 0.75f), palette.accentSecondary.copy(alpha = 0.75f), palette.accentTertiary.copy(alpha = 0.75f))
            )
        ),
        shadowElevation = 12.dp,
        modifier = Modifier
            .height(44.dp)
            .widthIn(min = 196.dp, max = 310.dp)
            .testTag("home_screen_pinned_bar")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            JarvisAvatarBadge(size = 26.dp)
            Text(
                text = "JARVIS • Say \"$wakePhrase\"",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GeminiWaveRibbon(
    assistantState: AssistantState,
    rmsLevel: Float,
    phase: Float,
    primary: Color,
    secondary: Color,
    tertiary: Color
) {
    val barCount = 26
    val energy = when (assistantState) {
        AssistantState.LISTENING -> 0.45f + rmsLevel * 0.9f
        AssistantState.SPEAKING -> 0.72f
        AssistantState.THINKING -> 0.55f
        else -> 0.2f
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
    ) {
        val step = size.width / barCount
        val barWidth = (step * 0.46f).coerceIn(4f, 9f)
        val centerY = size.height / 2f
        for (i in 0 until barCount) {
            val norm = (i - barCount / 2f) / (barCount / 2f)
            val bell = exp(-(norm * norm) / 0.35f)
            val wave = 0.4f + 0.6f * kotlin.math.abs(sin(phase * 1.8f + i * 0.42f))
            val h = (size.height * 0.88f * bell * wave * energy).coerceIn(5f, size.height)
            val color = when {
                i < barCount / 3 -> primary
                i < (barCount * 2) / 3 -> secondary
                else -> tertiary
            }
            drawRoundRect(
                color = color.copy(alpha = 0.92f),
                topLeft = Offset(i * step + (step - barWidth) / 2f, centerY - h / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth, barWidth)
            )
        }
    }
}

@Composable
private fun HoloMaskMiddleCircleOrb(
    assistantState: AssistantState,
    rmsLevel: Float,
    sweepAngle: Float
) {
    val palette = LocalJarvisPalette.current
    val isActive = assistantState == AssistantState.LISTENING ||
        assistantState == AssistantState.SPEAKING ||
        assistantState == AssistantState.THINKING
    val scale by animateFloatAsState(
        targetValue = if (assistantState == AssistantState.LISTENING) 1.04f + rmsLevel * 0.14f else if (isActive) 1.04f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "mask_orb_scale"
    )

    Box(
        modifier = Modifier
            .size(62.dp)
            .scale(scale)
            .testTag("overlay_mask_middle_circle"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        palette.accentPrimary.copy(alpha = if (isActive) 0.36f else 0.18f),
                        Color.Transparent
                    )
                ),
                radius = r
            )
            rotate(degrees = sweepAngle, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(
                            palette.accentPrimary,
                            palette.accentSecondary,
                            palette.accentTertiary,
                            palette.accentPrimary
                        )
                    ),
                    startAngle = 0f,
                    sweepAngle = 260f,
                    useCenter = false,
                    style = Stroke(width = 3f)
                )
            }
            rotate(degrees = -sweepAngle * 1.3f, pivot = center) {
                val innerR = r * 0.84f
                drawArc(
                    color = palette.accentPrimary.copy(alpha = 0.72f),
                    startAngle = 40f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(center.x - innerR, center.y - innerR),
                    size = Size(innerR * 2f, innerR * 2f),
                    style = Stroke(width = 2f)
                )
            }
        }
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(palette.accentSecondary.copy(alpha = 0.25f), Color(0xFF040B18))
                    )
                )
                .border(1.2.dp, palette.accentPrimary.copy(alpha = 0.85f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            JarvisAvatarBadge(
                size = 38.dp
            )
        }
    }
}

@Composable
private fun OverlayMicButton(
    isListening: Boolean,
    rmsLevel: Float,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val scale by animateFloatAsState(
        targetValue = if (isListening) 1.06f + rmsLevel * 0.14f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "overlay_mic_scale"
    )
    Box(
        modifier = Modifier
            .size(44.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    listOf(
                        if (isListening) palette.accentPrimary else palette.accentSecondary.copy(alpha = 0.75f),
                        Color(0xFF061224)
                    )
                )
            )
            .border(1.5.dp, palette.accentPrimary, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
            contentDescription = if (isListening) "Stop listening" else "Speak to JARVIS",
            tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
    }
}
