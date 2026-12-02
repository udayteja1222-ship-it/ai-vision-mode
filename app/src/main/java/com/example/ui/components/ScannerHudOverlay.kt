package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.VisionLanguage
import com.example.ui.theme.BorderGlowBlue
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedGlassNavy
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ScannerReticleOverlay(
    isActiveScanning: Boolean,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "scanner_hud")
    val scanProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_beam"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "reticle_pulse"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val boxW = w * 0.78f
        val boxH = h * 0.50f
        val left = (w - boxW) / 2f
        val top = (h - boxH) / 2f
        val right = left + boxW
        val bottom = top + boxH
        val cornerLen = minOf(boxW, boxH) * 0.14f
        val strokePx = 3.5.dp.toPx()

        // Subtle dark vignette outside reticle
        val vignetteBrush = Brush.radialGradient(
            colors = listOf(Color.Transparent, DeepSpaceNavy.copy(alpha = 0.42f)),
            center = Offset(w / 2f, h / 2f),
            radius = maxOf(w, h) * 0.65f
        )
        drawRect(brush = vignetteBrush)

        // Sweeping laser scan beam
        val beamY = top + (boxH * scanProgress)
        val beamGlowHeight = 44.dp.toPx()
        val beamGradient = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                ElectricCyan.copy(alpha = if (isActiveScanning) 0.28f else 0.14f),
                ElectricBlue.copy(alpha = if (isActiveScanning) 0.45f else 0.24f),
                Color.Transparent
            ),
            startY = (beamY - beamGlowHeight / 2f).coerceAtLeast(top),
            endY = (beamY + beamGlowHeight / 2f).coerceAtMost(bottom)
        )
        drawRect(
            brush = beamGradient,
            topLeft = Offset(left + 6.dp.toPx(), (beamY - beamGlowHeight / 2f).coerceAtLeast(top)),
            size = androidx.compose.ui.geometry.Size(
                width = boxW - 12.dp.toPx(),
                height = beamGlowHeight.coerceAtMost(bottom - top)
            )
        )
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    ElectricCyan.copy(alpha = 0.9f),
                    NeonPurple.copy(alpha = 0.85f),
                    Color.Transparent
                )
            ),
            start = Offset(left + 8.dp.toPx(), beamY),
            end = Offset(right - 8.dp.toPx(), beamY),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Glowing corner brackets
        val bracketBrush = Brush.linearGradient(
            colors = listOf(
                ElectricCyan.copy(alpha = pulseAlpha),
                ElectricBlue.copy(alpha = pulseAlpha),
                NeonPurple.copy(alpha = pulseAlpha)
            ),
            start = Offset(left, top),
            end = Offset(right, bottom)
        )

        val corners = Path().apply {
            // Top-left
            moveTo(left, top + cornerLen)
            lineTo(left, top)
            lineTo(left + cornerLen, top)
            // Top-right
            moveTo(right - cornerLen, top)
            lineTo(right, top)
            lineTo(right, top + cornerLen)
            // Bottom-left
            moveTo(left, bottom - cornerLen)
            lineTo(left, bottom)
            lineTo(left + cornerLen, bottom)
            // Bottom-right
            moveTo(right - cornerLen, bottom)
            lineTo(right, bottom)
            lineTo(right, bottom - cornerLen)
        }
        drawPath(
            path = corners,
            brush = bracketBrush,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )

        // Center optical crosshair
        val cx = w / 2f
        val cy = h / 2f
        val crossSize = 10.dp.toPx()
        drawCircle(
            color = ElectricCyan.copy(alpha = 0.35f),
            radius = 22.dp.toPx(),
            center = Offset(cx, cy),
            style = Stroke(width = 1.2.dp.toPx())
        )
        drawLine(
            color = ElectricCyan.copy(alpha = 0.6f),
            start = Offset(cx - crossSize, cy),
            end = Offset(cx + crossSize, cy),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = ElectricCyan.copy(alpha = 0.6f),
            start = Offset(cx, cy - crossSize),
            end = Offset(cx, cy + crossSize),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun GlowingCaptureButton(
    enabled: Boolean,
    isCapturing: Boolean,
    contentDesc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "shutter_pulse")
    val glowScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_scale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(84.dp)
            .semantics { contentDescription = contentDesc }
            .testTag("capture_button")
            .clip(CircleShape)
            .clickable(
                enabled = enabled && !isCapturing,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        // Outer luminous ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = (size.minDimension / 2f) * glowScale
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(ElectricCyan, ElectricBlue, NeonPurple, ElectricCyan)
                ),
                radius = radius - 4.dp.toPx(),
                style = Stroke(width = 3.dp.toPx())
            )
        }

        // Inner core button
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(
                    brush = if (enabled) {
                        Brush.linearGradient(
                            colors = listOf(ElectricCyan, ElectricBlue, NeonPurple)
                        )
                    } else {
                        Brush.linearGradient(
                            colors = listOf(ElevatedGlassNavy, ElevatedGlassNavy)
                        )
                    }
                )
                .border(1.5.dp, Color.White.copy(alpha = 0.45f), CircleShape)
        ) {
            if (isCapturing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    color = DeepSpaceNavy,
                    strokeWidth = 2.5.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    tint = if (enabled) DeepSpaceNavy else TextSecondary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
fun LanguagePillToggle(
    selectedLanguage: VisionLanguage,
    onSelect: (VisionLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = ElevatedGlassNavy.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, BorderGlowBlue),
        modifier = modifier.testTag("language_toggle")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(3.dp)
        ) {
            VisionLanguage.entries.forEach { lang ->
                val isSelected = lang == selectedLanguage
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) ElectricCyan else Color.Transparent,
                    label = "lang_bg"
                )
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) DeepSpaceNavy else TextSecondary,
                    label = "lang_fg"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .background(bgColor)
                        .clickable(role = Role.RadioButton) { onSelect(lang) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("language_option_${lang.shortCode.lowercase()}")
                ) {
                    Text(
                        text = lang.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = textColor
                    )
                }
            }
        }
    }
}

@Composable
fun NeuralBadgeChip(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = ElevatedGlassNavy.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary
            )
        }
    }
}
