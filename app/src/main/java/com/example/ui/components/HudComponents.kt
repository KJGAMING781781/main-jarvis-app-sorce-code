package com.example.ui.components

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AssistantLanguage
import com.example.model.AssistantState
import com.example.model.DeviceTelemetry
import com.example.model.NavTab
import com.example.model.PersonalityMode
import com.example.ui.theme.LocalJarvisPalette

@Composable
fun JarvisTopBar(
    assistantState: AssistantState,
    personalityMode: PersonalityMode,
    language: AssistantLanguage,
    telemetry: DeviceTelemetry,
    hasAnyApiKey: Boolean = false,
    onCyclePersonalityMode: () -> Unit,
    onToggleLanguage: () -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val infiniteTransition = rememberInfiniteTransition(label = "status_dot")
    val dotPulse by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_pulse"
    )

    val statusText = when (assistantState) {
        AssistantState.IDLE -> stringResource(R.string.status_idle)
        AssistantState.LISTENING -> stringResource(R.string.status_listening)
        AssistantState.THINKING -> stringResource(R.string.status_thinking)
        AssistantState.SPEAKING -> stringResource(R.string.status_speaking)
        AssistantState.ERROR -> stringResource(R.string.status_error)
    }

    val statusColor by animateColorAsState(
        targetValue = when (assistantState) {
            AssistantState.IDLE -> palette.accentPrimary
            AssistantState.LISTENING -> palette.accentPrimary
            AssistantState.THINKING -> palette.accentTertiary
            AssistantState.SPEAKING -> palette.success
            AssistantState.ERROR -> palette.danger
        },
        label = "status_color"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Brand + Mode Chip
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.brand_jarvis),
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 20.sp,
                    letterSpacing = 2.sp
                ),
                color = palette.textPrimary
            )

            Box(
                modifier = Modifier
                    .testTag("topbar_mode_chip")
                    .clip(RoundedCornerShape(50))
                    .background(palette.accentSecondary.copy(alpha = 0.18f))
                    .border(1.dp, palette.accentSecondary.copy(alpha = 0.7f), RoundedCornerShape(50))
                    .clickable(onClick = onCyclePersonalityMode)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = personalityMode.badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                    color = palette.accentPrimary
                )
            }
        }

        // Status Pill
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(palette.subCardFill)
                .border(
                    width = 1.2.dp,
                    brush = Brush.horizontalGradient(
                        listOf(statusColor.copy(alpha = 0.9f), palette.accentSecondary.copy(alpha = 0.7f))
                    ),
                    shape = RoundedCornerShape(50)
                )
                .padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = dotPulse))
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                color = palette.textPrimary
            )
        }

        // Telemetry + EN/HI Toggle + Quick API Key / Settings Access
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(palette.subCardFill.copy(alpha = 0.8f))
                    .border(1.dp, palette.divider, RoundedCornerShape(50))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = if (telemetry.isNetworkConnected) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                    contentDescription = telemetry.networkLabel,
                    tint = if (telemetry.isNetworkConnected) palette.accentPrimary else palette.warning,
                    modifier = Modifier.size(12.dp)
                )
                Icon(
                    imageVector = if (telemetry.isCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryFull,
                    contentDescription = "Battery ${telemetry.batteryPercent}%",
                    tint = if (telemetry.batteryPercent > 20) palette.success else palette.danger,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "${telemetry.batteryPercent}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                    color = palette.textPrimary
                )
            }

            Row(
                modifier = Modifier
                    .testTag("language_toggle_pill")
                    .clip(RoundedCornerShape(50))
                    .background(palette.subCardFill)
                    .border(1.1.dp, palette.accentPrimary.copy(alpha = 0.75f), RoundedCornerShape(50))
                    .clickable(onClick = onToggleLanguage)
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "EN",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = if (language == AssistantLanguage.ENGLISH) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (language == AssistantLanguage.ENGLISH) palette.accentPrimary else palette.textMuted
                )
                Text(text = "/", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = palette.textMuted)
                Text(
                    text = "HI",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = if (language == AssistantLanguage.HINDI) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (language == AssistantLanguage.HINDI) palette.accentPrimary else palette.textMuted
                )
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .testTag("topbar_settings_btn")
                    .clip(CircleShape)
                    .background(
                        if (hasAnyApiKey) palette.subCardFill else palette.warning.copy(alpha = 0.16f)
                    )
                    .border(
                        width = 1.2.dp,
                        color = if (hasAnyApiKey) palette.accentPrimary.copy(alpha = 0.75f) else palette.warning,
                        shape = CircleShape
                    )
                    .clickable(onClick = onOpenSettings),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (hasAnyApiKey) Icons.Filled.Settings else Icons.Filled.Key,
                    contentDescription = "Open API Key & Settings",
                    tint = if (hasAnyApiKey) palette.accentPrimary else palette.warning,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun HudGlassPanel(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    showTechTicks: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalJarvisPalette.current

    Column(
        modifier = modifier
            .shadow(
                elevation = 14.dp,
                shape = RoundedCornerShape(cornerRadius),
                ambientColor = palette.accentPrimary.copy(alpha = 0.25f),
                spotColor = palette.accentSecondary.copy(alpha = 0.3f)
            )
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(palette.panelFillTop, palette.panelFillBottom)
                )
            )
            .drawBehind {
                val radiusPx = cornerRadius.toPx()
                drawRoundRect(
                    color = palette.accentPrimary.copy(alpha = 0.16f),
                    topLeft = Offset(1f, 1f),
                    size = Size(size.width - 2f, size.height - 2f),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = 6f)
                )
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            palette.accentPrimary.copy(alpha = 0.85f),
                            palette.accentSecondary.copy(alpha = 0.55f),
                            palette.accentPrimary.copy(alpha = 0.78f)
                        )
                    ),
                    topLeft = Offset(1.5f, 1.5f),
                    size = Size(size.width - 3f, size.height - 3f),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = 2.2f)
                )
                if (showTechTicks) {
                    val startX = size.width - 96f
                    val yTop = 14f
                    val yBottom = 26f
                    for (i in 0 until 7) {
                        val x = startX + i * 10f
                        drawLine(
                            color = palette.accentPrimary.copy(alpha = 0.45f),
                            start = Offset(x + 6f, yTop),
                            end = Offset(x, yBottom),
                            strokeWidth = 2.4f,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
            .padding(16.dp),
        content = content
    )
}

@Composable
fun HudPillButton(
    text: String,
    isDanger: Boolean = false,
    enabled: Boolean = true,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val borderColor = if (isDanger) palette.danger else palette.accentPrimary
    val bgBrush = if (isDanger) {
        Brush.verticalGradient(listOf(Color(0xAA7F1D1D), Color(0xCC450A0A)))
    } else {
        Brush.verticalGradient(listOf(palette.accentSecondary.copy(alpha = 0.45f), palette.subCardFill))
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = Color.Transparent,
        border = BorderStroke(1.3.dp, if (enabled) borderColor else palette.textMuted.copy(alpha = 0.4f)),
        modifier = modifier
            .testTag(testTag)
            .minimumInteractiveComponentSize()
    ) {
        Box(
            modifier = Modifier
                .background(if (enabled) bgBrush else Brush.verticalGradient(listOf(palette.subCardFill, palette.subCardFill)))
                .padding(horizontal = 16.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) palette.textPrimary else palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun HudToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.accentPrimary.copy(alpha = 0.3f) else palette.subCardFill,
        label = "switch_track"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) palette.accentPrimary else palette.textMuted.copy(alpha = 0.5f),
        label = "switch_border"
    )

    Box(
        modifier = modifier
            .testTag(testTag)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(50.dp)
                .height(27.dp)
                .clip(RoundedCornerShape(50))
                .background(trackColor)
                .border(1.4.dp, borderColor, RoundedCornerShape(50))
                .padding(3.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .size(19.dp)
                    .shadow(6.dp, CircleShape, ambientColor = palette.accentPrimary, spotColor = palette.accentPrimary)
                    .clip(CircleShape)
                    .background(if (checked) palette.accentPrimary else palette.textSecondary)
            )
        }
    }
}

@Composable
fun JarvisAvatarBadge(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    val palette = LocalJarvisPalette.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(palette.accentSecondary.copy(alpha = 0.18f))
            .border(1.3.dp, palette.accentPrimary.copy(alpha = 0.85f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.62f)) {
            val w = this.size.width
            val h = this.size.height
            val cx = w * 0.5f
            val path = Path().apply {
                moveTo(cx, h * 0.06f)
                lineTo(w * 0.84f, h * 0.22f)
                lineTo(w * 0.90f, h * 0.52f)
                lineTo(w * 0.72f, h * 0.86f)
                lineTo(w * 0.28f, h * 0.86f)
                lineTo(w * 0.10f, h * 0.52f)
                lineTo(w * 0.16f, h * 0.22f)
                close()
            }
            drawPath(path, color = palette.accentPrimary, style = Stroke(width = 2.4f))
            drawLine(
                color = Color.White,
                start = Offset(w * 0.26f, h * 0.44f),
                end = Offset(w * 0.44f, h * 0.48f),
                strokeWidth = 2.6f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White,
                start = Offset(w * 0.74f, h * 0.44f),
                end = Offset(w * 0.56f, h * 0.48f),
                strokeWidth = 2.6f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun UserAvatarBadge(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    val palette = LocalJarvisPalette.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(palette.accentSecondary.copy(alpha = 0.16f))
            .border(1.3.dp, palette.accentSecondary.copy(alpha = 0.85f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Person,
            contentDescription = stringResource(R.string.speaker_you),
            tint = palette.accentPrimary,
            modifier = Modifier.size(size * 0.58f)
        )
    }
}

/**
 * Ultra-futuristic floating glassmorphic pill bottom navigation bar:
 * - During idle background wake-word listening: keeps the microphone icon completely hidden,
 *   showing only the minimal 5-tab futuristic navigation bar.
 * - When "Hey JARVIS" activates (or user taps Voice): smoothly morphs inside the bottom
 *   navigation bar to reveal an animated glowing microphone with reactive sound waves
 *   and an Android Microphone Privacy Indicator ("MIC ON" green dot).
 */
@Composable
fun JarvisFloatingBottomNavBar(
    currentTab: NavTab,
    assistantState: AssistantState = AssistantState.IDLE,
    rmsLevel: Float = 0f,
    partialTranscript: String = "",
    wakeWordActive: Boolean = false,
    onMicAction: () -> Unit = {},
    onSelectTab: (NavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val isVoiceActive = assistantState == AssistantState.LISTENING ||
        assistantState == AssistantState.THINKING ||
        assistantState == AssistantState.SPEAKING

    val infiniteTransition = rememberInfiniteTransition(label = "nav_shimmer")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isVoiceActive) 2200 else 5800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "nav_border_sweep"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .shadow(
                    elevation = if (isVoiceActive) 26.dp else 18.dp,
                    shape = RoundedCornerShape(34.dp),
                    ambientColor = palette.accentPrimary.copy(alpha = if (isVoiceActive) 0.78f else 0.40f),
                    spotColor = palette.accentTertiary.copy(alpha = if (isVoiceActive) 0.72f else 0.40f)
                )
                .clip(RoundedCornerShape(34.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xEB091A33),
                            Color(0xF5040B18)
                        )
                    )
                )
                .drawBehind {
                    val corner = 34.dp.toPx()
                    rotate(degrees = sweepAngle, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    palette.accentPrimary.copy(alpha = if (isVoiceActive) 1f else if (wakeWordActive) 0.85f else 0.65f),
                                    palette.accentSecondary.copy(alpha = if (isVoiceActive) 0.78f else 0.35f),
                                    palette.accentTertiary.copy(alpha = if (isVoiceActive) 0.98f else 0.65f),
                                    palette.accentPrimary.copy(alpha = if (isVoiceActive) 1f else if (wakeWordActive) 0.85f else 0.65f)
                                )
                            ),
                            radius = size.width
                        )
                    }
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            listOf(Color(0xEE08172E), Color(0xF6040A17))
                        ),
                        topLeft = Offset(if (isVoiceActive) 3f else 2.2f, if (isVoiceActive) 3f else 2.2f),
                        size = Size(
                            size.width - if (isVoiceActive) 6f else 4.4f,
                            size.height - if (isVoiceActive) 6f else 4.4f
                        ),
                        cornerRadius = CornerRadius(corner, corner)
                    )
                }
                .padding(horizontal = 8.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = isVoiceActive,
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = tween(220)))
                        .togetherWith(fadeOut(tween(160)) + scaleOut(targetScale = 0.96f, animationSpec = tween(160)))
                },
                label = "bottom_nav_voice_morph"
            ) { active ->
                if (!active) {
                    // Idle / Standby: Clean minimal 5-tab bar with NO microphone icon visible
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NavTab.entries.forEach { tab ->
                            val selected = tab == currentTab
                            val label = when (tab) {
                                NavTab.HOME -> stringResource(R.string.nav_home)
                                NavTab.AI_CHAT -> stringResource(R.string.nav_chat)
                                NavTab.AUTOMATION -> stringResource(R.string.nav_automation)
                                NavTab.HISTORY -> stringResource(R.string.nav_history)
                                NavTab.SETTINGS -> stringResource(R.string.nav_settings)
                            }
                            val icon = when (tab) {
                                NavTab.HOME -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
                                NavTab.AI_CHAT -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
                                NavTab.AUTOMATION -> if (selected) Icons.Filled.Bolt else Icons.Outlined.Bolt
                                NavTab.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
                                NavTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
                            }

                            val iconScale by animateFloatAsState(
                                targetValue = if (selected) 1.15f else 0.96f,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "tab_scale_${tab.route}"
                            )

                            val pillBg by animateColorAsState(
                                targetValue = if (selected) palette.accentPrimary.copy(alpha = 0.18f) else Color.Transparent,
                                label = "tab_bg_${tab.route}"
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("nav_tab_${tab.route}")
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(pillBg)
                                    .then(
                                        if (selected) {
                                            Modifier.border(
                                                1.dp,
                                                Brush.verticalGradient(
                                                    listOf(palette.accentPrimary.copy(alpha = 0.85f), palette.accentSecondary.copy(alpha = 0.35f))
                                                ),
                                                RoundedCornerShape(26.dp)
                                            )
                                        } else Modifier
                                    )
                                    .clickable { onSelectTab(tab) },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (selected) {
                                            Canvas(modifier = Modifier.size(28.dp)) {
                                                drawCircle(
                                                    brush = Brush.radialGradient(
                                                        listOf(palette.accentPrimary.copy(alpha = 0.52f), Color.Transparent)
                                                    )
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = label,
                                            tint = if (selected) palette.accentPrimary else palette.textSecondary,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .scale(iconScale)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) palette.accentPrimary else palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Active listening/thinking/speaking: Animated Glowing Microphone + Reactive Sound Waves + Mic Privacy Dot
                    NavBarActiveVoiceBar(
                        assistantState = assistantState,
                        rmsLevel = rmsLevel,
                        partialTranscript = partialTranscript,
                        onMicAction = onMicAction
                    )
                }
            }
        }
    }
}

@Composable
private fun NavBarActiveVoiceBar(
    assistantState: AssistantState,
    rmsLevel: Float,
    partialTranscript: String,
    onMicAction: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val isListening = assistantState == AssistantState.LISTENING
    val infiniteTransition = rememberInfiniteTransition(label = "navbar_voice_anim")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * kotlin.math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "navbar_wave_phase"
    )
    val orbPulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 680, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "navbar_mic_pulse"
    )
    val scale by animateFloatAsState(
        targetValue = if (isListening) 1.0f + rmsLevel * 0.14f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "navbar_mic_scale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .padding(horizontal = 4.dp)
            .testTag("navbar_active_voice_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Animated Glowing Microphone Orb
        Box(
            modifier = Modifier
                .size(52.dp)
                .scale(scale)
                .minimumInteractiveComponentSize()
                .testTag("navbar_glowing_mic_btn")
                .clip(CircleShape)
                .clickable(onClick = onMicAction),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(52.dp)) {
                val r = size.minDimension / 2f
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(
                            palette.accentPrimary.copy(alpha = 0.55f),
                            palette.accentTertiary.copy(alpha = 0.22f),
                            Color.Transparent
                        )
                    ),
                    radius = r * orbPulse.coerceAtMost(1.0f)
                )
                drawCircle(
                    color = palette.accentPrimary.copy(alpha = 0.85f),
                    radius = r * 0.84f,
                    style = Stroke(width = 2.6f)
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .shadow(10.dp, CircleShape, ambientColor = palette.accentPrimary, spotColor = palette.accentPrimary)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                if (isListening) palette.accentPrimary else palette.accentSecondary,
                                Color(0xFF06152B)
                            )
                        )
                    )
                    .border(1.4.dp, Color.White.copy(alpha = 0.65f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = if (isListening) stringResource(R.string.mic_stop_desc) else stringResource(R.string.mic_button_desc),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Reactive Sound Waves + Status/Transcript
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .testTag("navbar_reactive_waves")
            ) {
                val barCount = 24
                val step = size.width / barCount
                val barW = (step * 0.48f).coerceIn(4f, 8f)
                val centerY = size.height / 2f
                val energy = when (assistantState) {
                    AssistantState.LISTENING -> 0.42f + rmsLevel * 0.95f
                    AssistantState.SPEAKING -> 0.72f
                    AssistantState.THINKING -> 0.54f
                    else -> 0.2f
                }
                for (i in 0 until barCount) {
                    val norm = (i - barCount / 2f) / (barCount / 2f)
                    val bell = kotlin.math.exp(-(norm * norm) / 0.38f)
                    val osc = 0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin(wavePhase * 2f + i * 0.46f))
                    val barH = (size.height * 0.92f * bell * osc * energy).coerceIn(5f, size.height)
                    val color = when {
                        i < barCount / 3 -> palette.accentPrimary
                        i < (barCount * 2) / 3 -> palette.accentSecondary
                        else -> palette.accentTertiary
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(i * step + (step - barW) / 2f, centerY - barH / 2f),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW, barW)
                    )
                }
            }
            Text(
                text = when {
                    isListening && partialTranscript.isNotBlank() -> partialTranscript
                    isListening -> "Listening, Sir…"
                    assistantState == AssistantState.THINKING -> "Thinking…"
                    else -> "Speaking…"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = palette.accentPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Android Microphone Privacy Indicator Badge (green privacy dot when mic is capturing)
        if (isListening) {
            MicPrivacyIndicatorBadge()
        }

        // Dismiss / Stop Voice Bar
        Box(
            modifier = Modifier
                .size(40.dp)
                .minimumInteractiveComponentSize()
                .testTag("navbar_voice_stop_btn")
                .clip(CircleShape)
                .background(palette.subCardFill)
                .border(1.dp, palette.divider, CircleShape)
                .clickable(onClick = onMicAction),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Close,
                contentDescription = stringResource(R.string.mic_stop_desc),
                tint = palette.textPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun MicPrivacyIndicatorBadge(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "mic_privacy_dot")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mic_dot_alpha"
    )
    Row(
        modifier = modifier
            .testTag("mic_privacy_indicator")
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF062916))
            .border(1.dp, Color(0xFF22C55E).copy(alpha = 0.85f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(Color(0xFF22C55E).copy(alpha = alpha))
        )
        Text(
            text = stringResource(R.string.mic_privacy_active),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
            color = Color(0xFF86EFAC)
        )
    }
}

@Composable
fun JarvisNavRail(
    currentTab: NavTab,
    onSelectTab: (NavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    NavigationRail(
        modifier = modifier.fillMaxHeight(),
        containerColor = palette.navBackground,
        contentColor = palette.textPrimary
    ) {
        Spacer(modifier = Modifier.height(18.dp))
        NavTab.entries.forEach { tab ->
            val selected = tab == currentTab
            val label = when (tab) {
                NavTab.HOME -> stringResource(R.string.nav_home)
                NavTab.AI_CHAT -> stringResource(R.string.nav_chat)
                NavTab.AUTOMATION -> stringResource(R.string.nav_automation)
                NavTab.HISTORY -> stringResource(R.string.nav_history)
                NavTab.SETTINGS -> stringResource(R.string.nav_settings)
            }
            val icon = when (tab) {
                NavTab.HOME -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
                NavTab.AI_CHAT -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
                NavTab.AUTOMATION -> if (selected) Icons.Filled.Bolt else Icons.Outlined.Bolt
                NavTab.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
                NavTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
            }
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = { Icon(imageVector = icon, contentDescription = label) },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = palette.accentPrimary,
                    selectedTextColor = palette.accentPrimary,
                    indicatorColor = palette.accentPrimary.copy(alpha = 0.18f),
                    unselectedIconColor = palette.textSecondary,
                    unselectedTextColor = palette.textSecondary
                ),
                modifier = Modifier.testTag("rail_tab_${tab.route}")
            )
        }
    }
}
