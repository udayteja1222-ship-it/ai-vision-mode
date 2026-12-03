package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.LiveCameraStatus
import com.example.domain.LiveSessionStatus
import com.example.domain.VisionLanguage
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BorderGlowBlue
import com.example.ui.theme.CoralError
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedGlassNavy
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AnimatedAiBrain(
    status: LiveSessionStatus,
    audioLevel: Float,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "ai_brain")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (status) {
                    LiveSessionStatus.THINKING -> 1600
                    LiveSessionStatus.SPEAKING -> 1800
                    LiveSessionStatus.CONNECTING, LiveSessionStatus.RECONNECTING -> 2000
                    else -> 3400
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "brain_phase"
    )
    val breathe by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "brain_breathe"
    )
    val smoothedLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = tween(90),
        label = "brain_audio_level"
    )

    val primaryColor by animateColorAsState(
        targetValue = when (status) {
            LiveSessionStatus.SPEAKING -> ElectricCyan
            LiveSessionStatus.THINKING -> NeonPurple
            LiveSessionStatus.LISTENING -> ElectricBlue
            LiveSessionStatus.PAUSED -> TextMuted
            LiveSessionStatus.ERROR -> CoralError
            else -> ElectricCyan
        },
        label = "brain_primary"
    )
    val secondaryColor by animateColorAsState(
        targetValue = when (status) {
            LiveSessionStatus.SPEAKING -> NeonPurple
            LiveSessionStatus.THINKING -> ElectricCyan
            LiveSessionStatus.LISTENING -> ElectricCyan
            LiveSessionStatus.PAUSED -> BorderGlowBlue
            LiveSessionStatus.ERROR -> AmberWarning
            else -> ElectricBlue
        },
        label = "brain_secondary"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.testTag("animated_ai_brain")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val baseRadius = size.minDimension * 0.28f
            val activePulse = if (status == LiveSessionStatus.PAUSED) 1f else breathe + (smoothedLevel * 0.22f)

            // Outer ambient halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.34f + smoothedLevel * 0.2f),
                        secondaryColor.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = baseRadius * 2.1f * activePulse
                ),
                radius = baseRadius * 2.1f * activePulse,
                center = Offset(cx, cy)
            )

            // Harmonic neural waveform ring
            val wavePath = Path()
            val segments = 72
            val waveAmp = when (status) {
                LiveSessionStatus.SPEAKING -> (4.dp.toPx() + smoothedLevel * 12.dp.toPx())
                LiveSessionStatus.LISTENING -> (2.dp.toPx() + smoothedLevel * 9.dp.toPx())
                LiveSessionStatus.THINKING -> 5.dp.toPx()
                else -> 2.dp.toPx()
            }
            for (i in 0..segments) {
                val angle = (i.toFloat() / segments) * (2f * PI).toFloat()
                val harmonic = sin(angle * 5f + phase * 2f) * cos(angle * 3f - phase)
                val r = (baseRadius * 1.25f * activePulse) + (waveAmp * harmonic)
                val x = cx + cos(angle) * r
                val y = cy + sin(angle) * r
                if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
            }
            wavePath.close()
            drawPath(
                path = wavePath,
                brush = Brush.sweepGradient(
                    colors = listOf(primaryColor, secondaryColor, primaryColor),
                    center = Offset(cx, cy)
                ),
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
            )

            // Synaptic orbiting neural nodes
            val nodeCount = 6
            val orbitRadius = baseRadius * 1.48f
            val nodePositions = (0 until nodeCount).map { idx ->
                val theta = phase + (idx * (2f * PI / nodeCount)).toFloat()
                Offset(
                    x = cx + cos(theta) * orbitRadius,
                    y = cy + sin(theta) * orbitRadius * 0.86f
                )
            }
            nodePositions.forEachIndexed { idx, pos ->
                val next = nodePositions[(idx + 2) % nodeCount]
                drawLine(
                    color = secondaryColor.copy(alpha = 0.35f),
                    start = pos,
                    end = next,
                    strokeWidth = 1.dp.toPx()
                )
                drawCircle(
                    color = if (idx % 2 == 0) primaryColor else secondaryColor,
                    radius = 3.2.dp.toPx(),
                    center = pos
                )
            }

            // Inner glowing core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.92f),
                        primaryColor,
                        secondaryColor.copy(alpha = 0.78f)
                    ),
                    center = Offset(cx, cy),
                    radius = baseRadius * 0.72f * activePulse
                ),
                radius = baseRadius * 0.72f * activePulse,
                center = Offset(cx, cy)
            )
        }
    }
}

@Composable
fun LiveAudioVisualizer(
    micLevel: Float,
    aiAudioLevel: Float,
    status: LiveSessionStatus,
    isMuted: Boolean,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "audio_viz")
    val waveShift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "viz_shift"
    )

    val activeEnergy = when (status) {
        LiveSessionStatus.SPEAKING -> aiAudioLevel.coerceAtLeast(0.25f)
        LiveSessionStatus.LISTENING -> if (isMuted) 0f else micLevel.coerceAtLeast(0.08f)
        LiveSessionStatus.THINKING -> 0.22f
        else -> 0.04f
    }

    val animatedEnergy by animateFloatAsState(
        targetValue = activeEnergy,
        animationSpec = tween(80),
        label = "viz_energy"
    )

    val barBrush = when (status) {
        LiveSessionStatus.SPEAKING -> Brush.verticalGradient(listOf(ElectricCyan, NeonPurple))
        LiveSessionStatus.THINKING -> Brush.verticalGradient(listOf(NeonPurple, ElectricBlue))
        LiveSessionStatus.PAUSED -> Brush.verticalGradient(listOf(TextMuted, BorderGlowBlue))
        else -> Brush.verticalGradient(listOf(ElectricCyan, ElectricBlue))
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .testTag("live_audio_visualizer")
    ) {
        val barCount = 26
        val spacing = 4.dp.toPx()
        val barWidth = ((size.width - spacing * (barCount - 1)) / barCount).coerceAtLeast(2.dp.toPx())
        val centerIdx = (barCount - 1) / 2f
        val maxBarHeight = size.height

        for (i in 0 until barCount) {
            val distanceNorm = 1f - (abs(i - centerIdx) / centerIdx).coerceIn(0f, 1f)
            val ripple = (0.55f + 0.45f * sin(waveShift + i * 0.55f))
            val minFraction = 0.14f
            val barFraction = (minFraction + (animatedEnergy * (0.35f + 0.65f * distanceNorm) * ripple))
                .coerceIn(0.12f, 1f)
            val barH = maxBarHeight * barFraction
            val left = i * (barWidth + spacing)
            val top = (maxBarHeight - barH) / 2f

            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(left, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun LiveStatusPill(
    status: LiveSessionStatus,
    isMuted: Boolean,
    selectedLanguage: VisionLanguage,
    modifier: Modifier = Modifier
) {
    val isTe = selectedLanguage == VisionLanguage.TELUGU
    val (label, accentColor, icon) = when {
        status == LiveSessionStatus.PAUSED -> Triple(
            if (isTe) "సెషన్ పాజ్‌లో ఉంది" else "Paused",
            AmberWarning,
            Icons.Rounded.Pause
        )
        isMuted && status == LiveSessionStatus.LISTENING -> Triple(
            if (isTe) "మైక్ మ్యూట్ చేయబడింది" else "Mic Muted",
            AmberWarning,
            Icons.Rounded.MicOff
        )
        status == LiveSessionStatus.CONNECTING -> Triple(
            if (isTe) "కనెక్ట్ అవుతోంది…" else "Connecting…",
            ElectricCyan,
            Icons.Rounded.GraphicEq
        )
        status == LiveSessionStatus.RECONNECTING -> Triple(
            if (isTe) "మళ్లీ కనెక్ట్ అవుతోంది…" else "Reconnecting…",
            AmberWarning,
            Icons.Rounded.GraphicEq
        )
        status == LiveSessionStatus.THINKING -> Triple(
            if (isTe) "ఆలోచిస్తోంది…" else "Thinking…",
            SoftLavender,
            Icons.Rounded.GraphicEq
        )
        status == LiveSessionStatus.SPEAKING -> Triple(
            if (isTe) "మాట్లాడుతోంది…" else "Speaking…",
            ElectricCyan,
            Icons.Rounded.GraphicEq
        )
        status == LiveSessionStatus.ERROR -> Triple(
            if (isTe) "కనెక్షన్ లోపం" else "Connection Issue",
            CoralError,
            Icons.Rounded.GraphicEq
        )
        else -> Triple(
            if (isTe) "వింటోంది…" else "Listening…",
            EmeraldSuccess,
            Icons.Rounded.GraphicEq
        )
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = ElevatedGlassNavy.copy(alpha = 0.90f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.7f)),
        modifier = modifier.testTag("live_status_pill")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun CameraStreamStatusBadge(
    cameraStatus: LiveCameraStatus,
    modifier: Modifier = Modifier
) {
    val (label, color, icon) = when (cameraStatus) {
        LiveCameraStatus.STREAMING -> Triple("CAM LIVE", EmeraldSuccess, Icons.Rounded.Videocam)
        LiveCameraStatus.PAUSED -> Triple("CAM PAUSED", AmberWarning, Icons.Rounded.VideocamOff)
        LiveCameraStatus.UNAVAILABLE -> Triple("NO CAM", CoralError, Icons.Rounded.VideocamOff)
        LiveCameraStatus.INACTIVE -> Triple("CAM OFF", TextSecondary, Icons.Rounded.VideocamOff)
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = DeepSpaceNavy.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.65f)),
        modifier = modifier.testTag("live_camera_status_badge")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "Camera status",
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
