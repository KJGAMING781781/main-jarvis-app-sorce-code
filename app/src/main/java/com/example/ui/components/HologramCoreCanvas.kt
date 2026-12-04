package com.example.ui.components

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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.model.AssistantState
import com.example.ui.theme.LocalJarvisPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

@Composable
fun HologramCoreCanvas(
    assistantState: AssistantState,
    rmsLevel: Float,
    hologramEnabled: Boolean,
    dynamicWaveformsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val infiniteTransition = rememberInfiniteTransition(label = "hologram_loop")

    val slowClockwise by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "slow_cw"
    )

    val counterClockwise by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "counter_cw"
    )

    val fastSweep by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fast_sweep"
    )

    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val particleProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particles"
    )

    val breathe by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val primaryColor by animateColorAsState(
        targetValue = if (assistantState == AssistantState.ERROR) palette.danger else palette.accentPrimary,
        label = "core_primary"
    )
    val secondaryColor by animateColorAsState(
        targetValue = if (assistantState == AssistantState.ERROR) palette.warning else palette.accentSecondary,
        label = "core_secondary"
    )

    val targetEnergy = when (assistantState) {
        AssistantState.IDLE -> 0.42f
        AssistantState.LISTENING -> 0.85f + rmsLevel * 1.1f
        AssistantState.THINKING -> 1.25f
        AssistantState.SPEAKING -> 1.10f
        AssistantState.ERROR -> 0.72f
    }

    val smoothEnergy by animateFloatAsState(
        targetValue = targetEnergy,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "energy_spring"
    )

    val activeSpeedBoost = when (assistantState) {
        AssistantState.IDLE -> 0f
        AssistantState.LISTENING -> fastSweep * 0.35f
        AssistantState.THINKING -> fastSweep * 1.5f
        AssistantState.SPEAKING -> fastSweep * 0.45f
        AssistantState.ERROR -> fastSweep * 0.15f
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val centerX = w * 0.5f
        val coreCenterY = h * 0.42f
        val baseRadius = min(w * 0.27f, h * 0.35f)
        val platformY = h * 0.87f

        // 1. Ambient deep-space backdrop glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryColor.copy(alpha = 0.22f * breathe),
                    secondaryColor.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                center = Offset(centerX, coreCenterY),
                radius = baseRadius * 2.25f
            ),
            radius = baseRadius * 2.25f,
            center = Offset(centerX, coreCenterY)
        )

        // 2. Side tech circuit trace lines
        drawCircuitTraces(
            centerY = coreCenterY,
            accent = primaryColor,
            secondary = secondaryColor,
            alphaFactor = 0.32f * breathe
        )

        if (hologramEnabled) {
            // 3. Holographic emitter base platform & volumetric light cone
            drawProjectorPlatform(
                centerX = centerX,
                platformY = platformY,
                coreCenterY = coreCenterY,
                baseRadius = baseRadius,
                primary = primaryColor,
                secondary = secondaryColor,
                breathe = breathe,
                energy = smoothEnergy,
                rotationDeg = slowClockwise
            )

            // 4. Rising / swirling particles (intensified during THINKING)
            drawParticles(
                centerX = centerX,
                platformY = platformY,
                coreCenterY = coreCenterY,
                baseRadius = baseRadius,
                progress = particleProgress,
                isThinking = assistantState == AssistantState.THINKING,
                primary = primaryColor,
                secondary = palette.accentTertiary
            )

            // 5. Rotating multi-layer HUD rings
            drawHologramRings(
                center = Offset(centerX, coreCenterY),
                baseRadius = baseRadius,
                cwAngle = slowClockwise + activeSpeedBoost,
                ccwAngle = counterClockwise - activeSpeedBoost * 0.65f,
                sweepAngle = fastSweep,
                assistantState = assistantState,
                energy = smoothEnergy,
                breathe = breathe,
                primary = primaryColor,
                secondary = secondaryColor,
                tertiary = palette.accentTertiary
            )

            // 6. Voice-reactive circular waveform ring when LISTENING or SPEAKING
            if (assistantState == AssistantState.LISTENING || assistantState == AssistantState.SPEAKING) {
                drawCircularReactiveRing(
                    center = Offset(centerX, coreCenterY),
                    radius = baseRadius * 1.18f,
                    phase = wavePhase,
                    energy = smoothEnergy,
                    primary = primaryColor,
                    secondary = secondaryColor
                )
            }

            // 7. Central glowing JARVIS helmet core
            drawJarvisHelmet(
                center = Offset(centerX, coreCenterY),
                radius = baseRadius * 0.48f,
                primary = primaryColor,
                secondary = secondaryColor,
                eyeGlow = (0.72f + 0.28f * breathe) * (if (assistantState == AssistantState.IDLE) 0.85f else 1.0f),
                isSpeakingOrListening = assistantState == AssistantState.SPEAKING || assistantState == AssistantState.LISTENING,
                wavePhase = wavePhase
            )
        }

        // 8. Flanking symmetrical dynamic audio waveforms
        if (dynamicWaveformsEnabled) {
            drawSideWaveforms(
                centerX = centerX,
                centerY = coreCenterY,
                ringRadius = baseRadius * 1.22f,
                maxHalfWidth = w * 0.46f,
                phase = wavePhase,
                energy = smoothEnergy,
                isActive = assistantState != AssistantState.IDLE,
                primary = primaryColor,
                secondary = secondaryColor,
                tertiary = palette.accentTertiary
            )
        }
    }
}

@Composable
fun HologramWatermarkBackground(
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val palette = LocalJarvisPalette.current
    val infiniteTransition = rememberInfiniteTransition(label = "watermark_loop")
    val angle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 36000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "watermark_rot"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val center = Offset(size.width * 0.5f, size.height * 0.42f)
        val radius = min(size.width, size.height) * 0.34f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.accentPrimary.copy(alpha = 0.08f),
                    palette.accentSecondary.copy(alpha = 0.03f),
                    Color.Transparent
                ),
                center = center,
                radius = radius * 1.6f
            ),
            radius = radius * 1.6f,
            center = center
        )

        rotate(degrees = angle, pivot = center) {
            drawCircle(
                color = palette.accentPrimary.copy(alpha = 0.11f),
                radius = radius,
                center = center,
                style = Stroke(
                    width = 2.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(28f, 16f), 0f)
                )
            )
            drawCircle(
                color = palette.accentSecondary.copy(alpha = 0.09f),
                radius = radius * 0.78f,
                center = center,
                style = Stroke(
                    width = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 12f), 0f)
                )
            )
        }

        drawJarvisHelmet(
            center = center,
            radius = radius * 0.44f,
            primary = palette.accentPrimary.copy(alpha = 0.16f),
            secondary = palette.accentSecondary.copy(alpha = 0.12f),
            eyeGlow = 0.22f,
            isSpeakingOrListening = false,
            wavePhase = 0f
        )
    }
}

private fun DrawScope.drawCircularReactiveRing(
    center: Offset,
    radius: Float,
    phase: Float,
    energy: Float,
    primary: Color,
    secondary: Color
) {
    val segments = 48
    for (i in 0 until segments) {
        val angleRad = (i * (360f / segments)) * (PI / 180.0)
        val amp = (0.35f + 0.65f * kotlin.math.abs(sin(phase * 2.2f + i * 0.45f))) * energy * 16f
        val rInner = radius
        val rOuter = radius + amp
        val start = Offset(
            center.x + (rInner * cos(angleRad)).toFloat(),
            center.y + (rInner * sin(angleRad)).toFloat()
        )
        val end = Offset(
            center.x + (rOuter * cos(angleRad)).toFloat(),
            center.y + (rOuter * sin(angleRad)).toFloat()
        )
        drawLine(
            color = if (i % 2 == 0) primary.copy(alpha = 0.85f) else secondary.copy(alpha = 0.75f),
            start = start,
            end = end,
            strokeWidth = 3f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawCircuitTraces(
    centerY: Float,
    accent: Color,
    secondary: Color,
    alphaFactor: Float
) {
    val w = size.width
    val leftPaths = listOf(
        listOf(Offset(0f, centerY - 115f), Offset(w * 0.08f, centerY - 115f), Offset(w * 0.14f, centerY - 58f)),
        listOf(Offset(0f, centerY + 95f), Offset(w * 0.07f, centerY + 95f), Offset(w * 0.13f, centerY + 45f))
    )
    leftPaths.forEach { pts ->
        val p = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            pts.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(p, color = secondary.copy(alpha = alphaFactor), style = Stroke(width = 2f))
        drawCircle(color = accent.copy(alpha = alphaFactor * 1.4f), radius = 4f, center = pts.last())
    }

    val rightPaths = listOf(
        listOf(Offset(w, centerY - 115f), Offset(w * 0.92f, centerY - 115f), Offset(w * 0.86f, centerY - 58f)),
        listOf(Offset(w, centerY + 95f), Offset(w * 0.93f, centerY + 95f), Offset(w * 0.87f, centerY + 45f))
    )
    rightPaths.forEach { pts ->
        val p = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            pts.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(p, color = secondary.copy(alpha = alphaFactor), style = Stroke(width = 2f))
        drawCircle(color = accent.copy(alpha = alphaFactor * 1.4f), radius = 4f, center = pts.last())
    }
}

private fun DrawScope.drawProjectorPlatform(
    centerX: Float,
    platformY: Float,
    coreCenterY: Float,
    baseRadius: Float,
    primary: Color,
    secondary: Color,
    breathe: Float,
    energy: Float,
    rotationDeg: Float
) {
    val beamTopY = coreCenterY + baseRadius * 0.52f
    val conePath = Path().apply {
        moveTo(centerX - baseRadius * 0.42f, platformY)
        lineTo(centerX - baseRadius * 0.96f, beamTopY)
        lineTo(centerX + baseRadius * 0.96f, beamTopY)
        lineTo(centerX + baseRadius * 0.42f, platformY)
        close()
    }
    drawPath(
        path = conePath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                secondary.copy(alpha = 0.14f * energy.coerceAtMost(1.3f)),
                primary.copy(alpha = 0.42f * breathe)
            ),
            startY = beamTopY,
            endY = platformY
        )
    )

    for (i in -3..3) {
        val offsetRatio = i / 3.5f
        val startX = centerX + offsetRatio * baseRadius * 0.34f
        val topX = centerX + offsetRatio * baseRadius * 0.65f
        drawLine(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    primary.copy(alpha = 0.28f * breathe)
                ),
                startY = coreCenterY + baseRadius * 0.45f,
                endY = platformY
            ),
            start = Offset(topX, coreCenterY + baseRadius * 0.45f),
            end = Offset(startX, platformY),
            strokeWidth = 2f
        )
    }

    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.55f * breathe),
                primary.copy(alpha = 0.36f),
                secondary.copy(alpha = 0.12f),
                Color.Transparent
            ),
            center = Offset(centerX, platformY),
            radius = baseRadius * 1.45f
        ),
        topLeft = Offset(centerX - baseRadius * 1.45f, platformY - baseRadius * 0.34f),
        size = Size(baseRadius * 2.9f, baseRadius * 0.68f)
    )

    val rings = listOf(1.35f to 0.35f, 1.05f to 0.55f, 0.72f to 0.8f, 0.40f to 0.95f)
    rings.forEachIndexed { idx, (scale, alpha) ->
        val rx = baseRadius * scale
        val ry = rx * 0.22f
        drawOval(
            color = if (idx % 2 == 0) primary.copy(alpha = alpha) else secondary.copy(alpha = alpha),
            topLeft = Offset(centerX - rx, platformY - ry),
            size = Size(rx * 2f, ry * 2f),
            style = Stroke(
                width = if (idx == 2) 4f else 2.2f,
                pathEffect = if (idx == 0) {
                    PathEffect.dashPathEffect(floatArrayOf(22f, 14f), rotationDeg * 0.4f)
                } else {
                    null
                }
            )
        )
    }
}

private fun DrawScope.drawParticles(
    centerX: Float,
    platformY: Float,
    coreCenterY: Float,
    baseRadius: Float,
    progress: Float,
    isThinking: Boolean,
    primary: Color,
    secondary: Color
) {
    val count = if (isThinking) 26 else 16
    for (i in 0 until count) {
        val phaseOffset = (progress + i / count.toFloat()) % 1f
        if (isThinking) {
            val orbitAngle = phaseOffset * 2f * PI + i
            val orbitR = baseRadius * (0.4f + 0.75f * ((i % 5) / 4f))
            val x = centerX + (orbitR * cos(orbitAngle)).toFloat()
            val y = coreCenterY + (orbitR * sin(orbitAngle)).toFloat()
            drawCircle(
                color = if (i % 2 == 0) primary.copy(alpha = 0.85f) else secondary.copy(alpha = 0.85f),
                radius = 4.2f,
                center = Offset(x, y)
            )
        } else {
            val y = platformY - phaseOffset * (platformY - (coreCenterY - baseRadius * 0.65f))
            val spread = (i % 5 - 2) * baseRadius * 0.24f + sin(phaseOffset * 6.28f + i) * 14f
            val x = centerX + spread
            val alpha = sin(phaseOffset * PI).toFloat().coerceIn(0f, 1f) * 0.75f
            val dotColor = if (i % 3 == 0) secondary else primary
            drawCircle(
                color = dotColor.copy(alpha = alpha),
                radius = if (i % 4 == 0) 3.8f else 2.4f,
                center = Offset(x, y)
            )
        }
    }
}

private fun DrawScope.drawHologramRings(
    center: Offset,
    baseRadius: Float,
    cwAngle: Float,
    ccwAngle: Float,
    sweepAngle: Float,
    assistantState: AssistantState,
    energy: Float,
    breathe: Float,
    primary: Color,
    secondary: Color,
    tertiary: Color
) {
    val pulseScale = 1f + (energy - 0.42f) * 0.05f

    rotate(degrees = cwAngle, pivot = center) {
        val outerR = baseRadius * 1.12f * pulseScale
        val topLeft = Offset(center.x - outerR, center.y - outerR)
        val arcSize = Size(outerR * 2f, outerR * 2f)
        for (i in 0 until 4) {
            drawArc(
                color = secondary.copy(alpha = 0.55f),
                startAngle = i * 90f + 10f,
                sweepAngle = 62f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 3.2f, cap = StrokeCap.Round)
            )
        }
        drawCircle(
            color = primary.copy(alpha = 0.25f),
            radius = outerR * 0.96f,
            center = center,
            style = Stroke(width = 1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 14f)))
        )
    }

    val tickRadiusOuter = baseRadius * 0.99f * pulseScale
    val tickRadiusInner = baseRadius * 0.93f * pulseScale
    rotate(degrees = ccwAngle * 0.5f, pivot = center) {
        val tickCount = 60
        for (i in 0 until tickCount) {
            val rad = (i * (360f / tickCount)) * (PI / 180.0)
            val isMajor = i % 5 == 0
            val rIn = if (isMajor) tickRadiusInner - 6f else tickRadiusInner
            val start = Offset(
                center.x + (rIn * cos(rad)).toFloat(),
                center.y + (rIn * sin(rad)).toFloat()
            )
            val end = Offset(
                center.x + (tickRadiusOuter * cos(rad)).toFloat(),
                center.y + (tickRadiusOuter * sin(rad)).toFloat()
            )
            drawLine(
                color = primary.copy(alpha = if (isMajor) 0.85f else 0.38f),
                start = start,
                end = end,
                strokeWidth = if (isMajor) 3f else 1.5f,
                cap = StrokeCap.Round
            )
        }
    }

    rotate(degrees = ccwAngle, pivot = center) {
        val midR = baseRadius * 0.83f * pulseScale
        val topLeft = Offset(center.x - midR, center.y - midR)
        val arcSize = Size(midR * 2f, midR * 2f)
        drawArc(
            color = primary.copy(alpha = 0.92f),
            startAngle = 18f,
            sweepAngle = 115f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = 6f, cap = StrokeCap.Round)
        )
        drawArc(
            color = primary.copy(alpha = 0.85f),
            startAngle = 162f,
            sweepAngle = 92f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = 5f, cap = StrokeCap.Round)
        )
        drawArc(
            color = secondary.copy(alpha = 0.72f),
            startAngle = 278f,
            sweepAngle = 72f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
        )
    }

    if (assistantState != AssistantState.IDLE) {
        val sweepR = baseRadius * 0.76f * pulseScale
        rotate(degrees = sweepAngle, pivot = center) {
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color.Transparent,
                        tertiary.copy(alpha = 0.25f),
                        primary.copy(alpha = 0.90f)
                    ),
                    center = center
                ),
                startAngle = 0f,
                sweepAngle = 95f,
                useCenter = false,
                topLeft = Offset(center.x - sweepR, center.y - sweepR),
                size = Size(sweepR * 2f, sweepR * 2f),
                style = Stroke(width = 8f, cap = StrokeCap.Round)
            )
        }
    }

    rotate(degrees = cwAngle * 1.4f, pivot = center) {
        val innerR = baseRadius * 0.67f
        drawCircle(
            color = primary.copy(alpha = 0.45f * breathe),
            radius = innerR,
            center = center,
            style = Stroke(
                width = 2.2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
            )
        )
    }
}

private fun DrawScope.drawJarvisHelmet(
    center: Offset,
    radius: Float,
    primary: Color,
    secondary: Color,
    eyeGlow: Float,
    isSpeakingOrListening: Boolean,
    wavePhase: Float
) {
    val w = radius * 1.15f
    val h = radius * 1.48f
    val cx = center.x
    val cy = center.y

    val helmetOutline = Path().apply {
        moveTo(cx, cy - h * 0.64f)
        lineTo(cx + w * 0.44f, cy - h * 0.50f)
        lineTo(cx + w * 0.60f, cy - h * 0.16f)
        lineTo(cx + w * 0.54f, cy + h * 0.26f)
        lineTo(cx + w * 0.34f, cy + h * 0.56f)
        lineTo(cx + w * 0.15f, cy + h * 0.64f)
        lineTo(cx - w * 0.15f, cy + h * 0.64f)
        lineTo(cx - w * 0.34f, cy + h * 0.56f)
        lineTo(cx - w * 0.54f, cy + h * 0.26f)
        lineTo(cx - w * 0.60f, cy - h * 0.16f)
        lineTo(cx - w * 0.44f, cy - h * 0.50f)
        close()
    }

    drawPath(
        path = helmetOutline,
        brush = Brush.verticalGradient(
            colors = listOf(
                secondary.copy(alpha = 0.22f),
                primary.copy(alpha = 0.08f),
                secondary.copy(alpha = 0.26f)
            ),
            startY = cy - h * 0.64f,
            endY = cy + h * 0.64f
        )
    )

    drawPath(
        path = helmetOutline,
        color = primary.copy(alpha = 0.32f),
        style = Stroke(width = 7f, join = StrokeJoin.Round)
    )
    drawPath(
        path = helmetOutline,
        color = primary,
        style = Stroke(width = 2.6f, join = StrokeJoin.Round)
    )

    val faceplate = Path().apply {
        moveTo(cx - w * 0.34f, cy - h * 0.48f)
        lineTo(cx - w * 0.22f, cy - h * 0.18f)
        lineTo(cx + w * 0.22f, cy - h * 0.18f)
        lineTo(cx + w * 0.34f, cy - h * 0.48f)
    }
    drawPath(faceplate, color = primary.copy(alpha = 0.72f), style = Stroke(width = 1.8f, join = StrokeJoin.Round))

    val jawLine = Path().apply {
        moveTo(cx - w * 0.52f, cy + h * 0.08f)
        lineTo(cx - w * 0.30f, cy + h * 0.16f)
        lineTo(cx - w * 0.22f, cy + h * 0.44f)
        lineTo(cx + w * 0.22f, cy + h * 0.44f)
        lineTo(cx + w * 0.30f, cy + h * 0.16f)
        lineTo(cx + w * 0.52f, cy + h * 0.08f)
    }
    drawPath(jawLine, color = secondary.copy(alpha = 0.78f), style = Stroke(width = 1.8f, join = StrokeJoin.Round))

    val mouthPulse = if (isSpeakingOrListening) 0.55f + 0.45f * sin(wavePhase * 2f) else 0.5f
    drawLine(
        color = primary.copy(alpha = 0.55f + 0.4f * mouthPulse),
        start = Offset(cx - w * 0.16f, cy + h * 0.53f),
        end = Offset(cx + w * 0.16f, cy + h * 0.53f),
        strokeWidth = 2.8f,
        cap = StrokeCap.Round
    )

    val leftEye = Path().apply {
        moveTo(cx - w * 0.42f, cy - h * 0.10f)
        lineTo(cx - w * 0.12f, cy - h * 0.03f)
        lineTo(cx - w * 0.17f, cy + h * 0.04f)
        lineTo(cx - w * 0.40f, cy - h * 0.01f)
        close()
    }
    val rightEye = Path().apply {
        moveTo(cx + w * 0.42f, cy - h * 0.10f)
        lineTo(cx + w * 0.12f, cy - h * 0.03f)
        lineTo(cx + w * 0.17f, cy + h * 0.04f)
        lineTo(cx + w * 0.40f, cy - h * 0.01f)
        close()
    }
    val eyeColor = Color(0xFFE8FDFF).copy(alpha = eyeGlow.coerceIn(0.15f, 1f))
    val eyeHalo = primary.copy(alpha = (eyeGlow * 0.48f).coerceIn(0.08f, 0.7f))

    drawPath(leftEye, color = eyeHalo, style = Stroke(width = 6f, join = StrokeJoin.Round))
    drawPath(rightEye, color = eyeHalo, style = Stroke(width = 6f, join = StrokeJoin.Round))
    drawPath(leftEye, color = eyeColor)
    drawPath(rightEye, color = eyeColor)
}

private fun DrawScope.drawSideWaveforms(
    centerX: Float,
    centerY: Float,
    ringRadius: Float,
    maxHalfWidth: Float,
    phase: Float,
    energy: Float,
    isActive: Boolean,
    primary: Color,
    secondary: Color,
    tertiary: Color
) {
    val startOffset = ringRadius * 0.96f
    val availableSpan = (maxHalfWidth - startOffset).coerceAtLeast(28f)
    val barCount = 11
    val step = availableSpan / barCount
    val barWidth = (step * 0.48f).coerceIn(3f, 8f)
    val maxBarHeight = ringRadius * (if (isActive) 0.72f else 0.45f)

    for (i in 0 until barCount) {
        val normIdx = i / (barCount - 1f)
        val bell = exp(-((normIdx - 0.38f) * (normIdx - 0.38f)) / 0.11f)
        val harmonic = 0.55f + 0.45f * sin(phase * (if (isActive) 2.2f else 1.0f) + i * 0.65f)
        val barH = (maxBarHeight * bell * harmonic * energy).coerceIn(8f, ringRadius * 0.92f)

        val barColor = when {
            i < barCount / 3 -> primary
            i < (barCount * 2) / 3 -> secondary
            else -> tertiary
        }

        val rightX = centerX + startOffset + i * step
        val leftX = centerX - startOffset - i * step - barWidth

        drawRoundRect(
            color = barColor.copy(alpha = 0.25f),
            topLeft = Offset(rightX - 2f, centerY - barH * 0.5f - 2f),
            size = Size(barWidth + 4f, barH + 4f),
            cornerRadius = CornerRadius(barWidth, barWidth)
        )
        drawRoundRect(
            color = barColor.copy(alpha = 0.92f),
            topLeft = Offset(rightX, centerY - barH * 0.5f),
            size = Size(barWidth, barH),
            cornerRadius = CornerRadius(barWidth, barWidth)
        )

        drawRoundRect(
            color = barColor.copy(alpha = 0.25f),
            topLeft = Offset(leftX - 2f, centerY - barH * 0.5f - 2f),
            size = Size(barWidth + 4f, barH + 4f),
            cornerRadius = CornerRadius(barWidth, barWidth)
        )
        drawRoundRect(
            color = barColor.copy(alpha = 0.92f),
            topLeft = Offset(leftX, centerY - barH * 0.5f),
            size = Size(barWidth, barH),
            cornerRadius = CornerRadius(barWidth, barWidth)
        )
    }
}
