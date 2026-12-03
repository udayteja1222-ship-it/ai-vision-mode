package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.LiveSessionStatus
import com.example.domain.LiveTranscriptEntry
import com.example.domain.LiveVisionUiState
import com.example.domain.VisionLanguage
import com.example.ui.components.AnimatedAiBrain
import com.example.ui.components.CameraStreamStatusBadge
import com.example.ui.components.LanguagePillToggle
import com.example.ui.components.LiveAudioVisualizer
import com.example.ui.components.LiveStatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BorderGlowBlue
import com.example.ui.theme.CoralError
import com.example.ui.theme.DeepCobalt
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedGlassNavy
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun LiveConversationOverlay(
    liveState: LiveVisionUiState,
    selectedLanguage: VisionLanguage,
    canSwitchCamera: Boolean,
    onSelectLanguage: (VisionLanguage) -> Unit,
    onToggleMute: () -> Unit,
    onTogglePause: () -> Unit,
    onToggleVideoStreaming: () -> Unit,
    onSwitchCamera: () -> Unit,
    onRetryConnection: () -> Unit,
    onEndSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onEndSession() }

    val listState = rememberLazyListState()
    LaunchedEffect(liveState.transcripts.size, liveState.transcripts.lastOrNull()?.text) {
        if (liveState.transcripts.isNotEmpty()) {
            listState.animateScrollToItem(liveState.transcripts.lastIndex)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Top HUD Header: Brand, Status Pill, Camera Status, Language Toggle
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            DeepSpaceNavy.copy(alpha = 0.88f),
                            DeepSpaceNavy.copy(alpha = 0.50f),
                            Color.Transparent
                        )
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "LIFEOS LIVE AI",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (selectedLanguage == VisionLanguage.TELUGU) {
                                "రియల్-టైమ్ వాయిస్ + విజన్"
                            } else {
                                "REAL-TIME VISION & VOICE"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LanguagePillToggle(
                        selectedLanguage = selectedLanguage,
                        onSelect = onSelectLanguage
                    )
                    if (canSwitchCamera) {
                        Surface(
                            shape = CircleShape,
                            color = ElevatedGlassNavy.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, BorderGlowBlue)
                        ) {
                            IconButton(
                                onClick = onSwitchCamera,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("live_switch_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Cameraswitch,
                                    contentDescription = "Switch camera",
                                    tint = TextPrimary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                LiveStatusPill(
                    status = liveState.status,
                    isMuted = liveState.isMuted,
                    selectedLanguage = selectedLanguage
                )
                CameraStreamStatusBadge(cameraStatus = liveState.cameraStatus)
            }
        }

        // Bottom Interactive Zone: Animated Brain + Live Transcripts + Audio Visualizer + Controls
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            DeepSpaceNavy.copy(alpha = 0.72f),
                            DeepSpaceNavy.copy(alpha = 0.96f)
                        )
                    )
                )
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            // Live Error / Retry Banner if connection failed
            if (liveState.errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MidnightNavy.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, CoralError.copy(alpha = 0.75f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 580.dp)
                        .padding(bottom = 10.dp)
                        .testTag("live_error_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = liveState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onRetryConnection,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = DeepSpaceNavy
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("live_retry_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Retry", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Live Transcript Stream (shows user speech & Gemini answers)
            if (liveState.transcripts.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MidnightNavy.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, BorderGlowBlue.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 580.dp)
                        .heightIn(max = 170.dp)
                        .padding(bottom = 10.dp)
                        .testTag("live_transcript_list")
                ) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(liveState.transcripts, key = { it.id }) { entry ->
                            LiveTranscriptBubble(entry = entry)
                        }
                    }
                }
            } else if (liveState.statusNotice != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ElevatedGlassNavy.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, BorderGlowBlue),
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    Text(
                        text = liveState.statusNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }

            // Animated AI Brain + Live Audio Visualizer row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp)
                    .padding(bottom = 14.dp)
            ) {
                AnimatedAiBrain(
                    status = liveState.status,
                    audioLevel = if (liveState.status == LiveSessionStatus.SPEAKING) {
                        liveState.aiAudioLevel
                    } else {
                        liveState.micLevel
                    },
                    modifier = Modifier.size(66.dp)
                )

                LiveAudioVisualizer(
                    micLevel = liveState.micLevel,
                    aiAudioLevel = liveState.aiAudioLevel,
                    status = liveState.status,
                    isMuted = liveState.isMuted,
                    modifier = Modifier.weight(1f)
                )
            }

            // Control Dock: Mute | Pause | Video Stream | End Conversation
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
            ) {
                // Mute / Unmute Microphone
                LiveControlCircleButton(
                    icon = if (liveState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    label = if (liveState.isMuted) "Unmute" else "Mute",
                    contentDesc = if (liveState.isMuted) "Unmute microphone" else "Mute microphone",
                    active = liveState.isMuted,
                    activeColor = AmberWarning,
                    testTag = "live_mute_button",
                    onClick = onToggleMute
                )

                // Pause / Resume Session
                LiveControlCircleButton(
                    icon = if (liveState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    label = if (liveState.isPaused) "Resume" else "Pause",
                    contentDesc = if (liveState.isPaused) "Resume conversation" else "Pause conversation",
                    active = liveState.isPaused,
                    activeColor = ElectricCyan,
                    testTag = "live_pause_button",
                    onClick = onTogglePause
                )

                // Toggle Live Camera Video Feed
                LiveControlCircleButton(
                    icon = if (liveState.isVideoStreamingEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                    label = if (liveState.isVideoStreamingEnabled) "Cam On" else "Cam Off",
                    contentDesc = "Toggle live camera video stream",
                    active = !liveState.isVideoStreamingEnabled,
                    activeColor = AmberWarning,
                    testTag = "live_video_toggle_button",
                    onClick = onToggleVideoStreaming
                )

                // End Conversation Button
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = CoralError,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        modifier = Modifier.height(54.dp)
                    ) {
                        Button(
                            onClick = onEndSession,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CoralError,
                                contentColor = TextPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("live_end_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = "End conversation",
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (selectedLanguage == VisionLanguage.TELUGU) "ముగించు" else "End",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (selectedLanguage == VisionLanguage.TELUGU) "సెషన్ ఆపు" else "End Session",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveControlCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    contentDesc: String,
    active: Boolean,
    activeColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = if (active) activeColor.copy(alpha = 0.22f) else ElevatedGlassNavy.copy(alpha = 0.92f),
            border = BorderStroke(1.2.dp, if (active) activeColor else BorderGlowBlue)
        ) {
            IconButton(
                onClick = onClick,
                modifier = Modifier
                    .size(54.dp)
                    .testTag(testTag)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDesc,
                    tint = if (active) activeColor else TextPrimary
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) activeColor else TextSecondary
        )
    }
}

@Composable
private fun LiveTranscriptBubble(entry: LiveTranscriptEntry) {
    val alignment = if (entry.isUser) Alignment.CenterEnd else Alignment.CenterStart
    val bgBrush = if (entry.isUser) {
        Brush.linearGradient(listOf(DeepCobalt.copy(alpha = 0.9f), ElectricBlue.copy(alpha = 0.85f)))
    } else {
        Brush.linearGradient(listOf(ElevatedGlassNavy, MidnightNavy))
    }
    val border = if (entry.isUser) ElectricCyan.copy(alpha = 0.45f) else BorderGlowBlue

    Box(
        contentAlignment = alignment,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, border),
            modifier = Modifier
                .widthIn(max = 420.dp)
                .background(bgBrush, RoundedCornerShape(14.dp))
        ) {
            Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)) {
                Text(
                    text = if (entry.isUser) "You" else "LIFEOS AI",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (entry.isUser) ElectricCyan else Color(0xFFC77DFF),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = entry.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary
                )
            }
        }
    }
}
