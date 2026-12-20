package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.RoseCoral
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceElevated
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hero circular acoustic visualizer that reacts to microphone, playback, and live monitor energy.
 */
@Composable
fun VocalOrbitVisualizer(
    audioLevel: Float,
    isRecording: Boolean,
    isPlaying: Boolean,
    isProcessing: Boolean,
    isLiveMonitoring: Boolean,
    isFeminizedMode: Boolean,
    modifier: Modifier = Modifier,
    centerContent: @Composable () -> Unit = {},
) {
    val smoothedLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "audio_level",
    )

    val primaryGlow by animateColorAsState(
        targetValue = when {
            isRecording -> RoseCoral
            isLiveMonitoring -> ChampagneGold
            isFeminizedMode -> RoseCoral
            else -> ElectricCyan
        },
        animationSpec = tween(360, easing = FastOutSlowInEasing),
        label = "orb_primary_glow",
    )

    val secondaryGlow by animateColorAsState(
        targetValue = when {
            isRecording -> ChampagneGold
            isLiveMonitoring -> RoseCoral
            isFeminizedMode -> ElectricCyan
            else -> RoseCoral.copy(alpha = 0.45f)
        },
        animationSpec = tween(360, easing = FastOutSlowInEasing),
        label = "orb_secondary_glow",
    )

    val infiniteTransition = rememberInfiniteTransition(label = "orbit_pulse")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isProcessing) 1400 else if (isRecording || isLiveMonitoring) 2400 else 5200,
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbit_phase",
    )

    val breath by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orbit_breath",
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val minDim = size.minDimension
            val baseRadius = minDim * 0.30f
            val activeEnergy = if (isRecording || isPlaying || isLiveMonitoring) {
                0.20f + smoothedLevel * 0.80f
            } else if (isProcessing) {
                0.55f
            } else {
                0.08f
            }

            // Ambient radial halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryGlow.copy(alpha = (0.28f + activeEnergy * 0.24f).coerceAtMost(0.55f)),
                        secondaryGlow.copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = minDim * 0.50f * breath,
                ),
                radius = minDim * 0.50f * breath,
                center = center,
            )

            // Outer subtle guide ring
            drawCircle(
                color = StudioOutline.copy(alpha = 0.55f),
                radius = baseRadius * 1.48f,
                center = center,
                style = Stroke(width = 1.2.dp.toPx()),
            )

            // 56 radial acoustic spectrum bars
            val barCount = 56
            val innerR = baseRadius * 1.08f
            val maxBarLen = minDim * 0.145f
            for (i in 0 until barCount) {
                val angle = (2.0 * PI * i / barCount) - PI / 2.0
                val waveA = sin(angle * 3.0 + phase * (if (isProcessing) 3f else 1f)).toFloat()
                val waveB = cos(angle * 5.0 - phase * 1.7f).toFloat()
                val harmonic = ((waveA * 0.55f + waveB * 0.45f) * 0.5f + 0.5f)
                val barLen = maxBarLen * (0.14f + harmonic * activeEnergy * 0.92f)

                val cosA = cos(angle).toFloat()
                val sinA = sin(angle).toFloat()
                val start = Offset(center.x + cosA * innerR, center.y + sinA * innerR)
                val end = Offset(center.x + cosA * (innerR + barLen), center.y + sinA * (innerR + barLen))

                val blend = (i.toFloat() / barCount)
                val barColor = if (blend < 0.5f) {
                    lerpColor(primaryGlow, secondaryGlow, blend * 2f)
                } else {
                    lerpColor(secondaryGlow, primaryGlow, (blend - 0.5f) * 2f)
                }

                drawLine(
                    color = barColor.copy(alpha = if (isProcessing || isRecording || isPlaying || isLiveMonitoring) 0.90f else 0.42f),
                    start = start,
                    end = end,
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Inner glowing disc
            val discRadius = baseRadius * (0.98f + smoothedLevel * 0.08f)
            drawCircle(
                color = StudioSurfaceElevated,
                radius = discRadius,
                center = center,
            )
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(primaryGlow, secondaryGlow, primaryGlow),
                    center = center,
                ),
                radius = discRadius,
                center = center,
                style = Stroke(width = (2f + smoothedLevel * 2f).dp.toPx()),
            )
        }
        centerContent()
    }
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * t,
        green = start.green + (end.green - start.green) * t,
        blue = start.blue + (end.blue - start.blue) * t,
        alpha = start.alpha + (end.alpha - start.alpha) * t,
    )
}

/**
 * Interactive touch-scrubbable waveform bar visualizer for playback A/B preview.
 */
@Composable
fun InteractiveWaveformScrubber(
    waveform: List<Float>,
    progress: Float,
    activeColor: Color,
    inactiveColor: Color = StudioOutline,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .height(64.dp)
            .pointerInput(waveform.size) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeek(frac)
                }
            }
            .pointerInput(waveform.size) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeek(frac)
                }
            },
    ) {
        if (waveform.isEmpty()) return@Canvas
        val count = waveform.size
        val slotW = size.width / count
        val barW = (slotW * 0.62f).coerceAtLeast(2.dp.toPx())
        val midY = size.height / 2f
        val maxH = size.height * 0.86f
        val clampedProg = progress.coerceIn(0f, 1f)

        for (i in 0 until count) {
            val amp = waveform[i].coerceIn(0.08f, 1f)
            val barH = maxH * amp
            val x = i * slotW + (slotW - barW) / 2f
            val y = midY - barH / 2f
            val barFrac = i.toFloat() / count
            val color = if (barFrac <= clampedProg) activeColor else inactiveColor.copy(alpha = 0.72f)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }

        // Playhead line
        val headX = clampedProg * size.width
        drawLine(
            color = Color.White.copy(alpha = 0.92f),
            start = Offset(headX, 2.dp.toPx()),
            end = Offset(headX, size.height - 2.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Compact decorative waveform preview for saved clip rows in Library.
 */
@Composable
fun MiniWaveformBars(
    waveform: List<Float>,
    progress: Float,
    activeColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (waveform.isEmpty()) return@Canvas
        val count = waveform.size
        val slotW = size.width / count
        val barW = (slotW * 0.56f).coerceAtLeast(1.6.dp.toPx())
        val midY = size.height / 2f
        val maxH = size.height * 0.9f
        for (i in 0 until count) {
            val amp = waveform[i].coerceIn(0.10f, 1f)
            val barH = maxH * amp
            val x = i * slotW + (slotW - barW) / 2f
            val frac = i.toFloat() / count
            drawRoundRect(
                color = if (progress > 0f && frac <= progress) activeColor else activeColor.copy(alpha = 0.34f),
                topLeft = Offset(x, midY - barH / 2f),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}
