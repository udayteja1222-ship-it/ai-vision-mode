package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.AnalysisUiState
import com.example.domain.ConsentState
import com.example.domain.DetectedObjectInfo
import com.example.domain.VisionAnalysisResult
import com.example.domain.VisionChatMessage
import com.example.domain.VisionFocusMode
import com.example.domain.VisionLanguage
import com.example.ui.components.LanguagePillToggle
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BorderGlowBlue
import com.example.ui.theme.CoralError
import com.example.ui.theme.DeepCobalt
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedGlassNavy
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SurfaceCardNavy
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ResultsScreen(
    bitmap: Bitmap?,
    analysisState: AnalysisUiState,
    chatMessages: List<VisionChatMessage>,
    selectedLanguage: VisionLanguage,
    selectedFocusMode: VisionFocusMode,
    consentState: ConsentState,
    isSendingChat: Boolean,
    isListening: Boolean,
    partialTranscript: String,
    speakingMessageId: String?,
    voiceError: String?,
    onBack: () -> Unit,
    onSelectLanguage: (VisionLanguage) -> Unit,
    onRetryAnalysis: () -> Unit,
    onAskQuestion: (String) -> Unit,
    onStartVoiceQuestion: ((String) -> Unit) -> Unit,
    onStopVoiceListening: () -> Unit,
    onToggleSpeak: (String, String, VisionLanguage) -> Unit,
    onClearVoiceError: () -> Unit,
    onConsentDecision: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var questionInput by remember { mutableStateOf("") }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            onStartVoiceQuestion { transcript ->
                questionInput = transcript
                onAskQuestion(transcript)
                questionInput = ""
            }
        } else {
            Toast.makeText(
                context,
                "Microphone permission is required for voice questions.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val handleMicClick = {
        if (isListening) {
            onStopVoiceListening()
        } else if (hasAudioPermission) {
            onStartVoiceQuestion { transcript ->
                questionInput = ""
                onAskQuestion(transcript)
            }
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Scaffold(
        containerColor = DeepSpaceNavy,
        topBar = {
            ResultsTopBar(
                selectedLanguage = selectedLanguage,
                canReanalyze = bitmap != null && analysisState !is AnalysisUiState.Analyzing,
                onBack = onBack,
                onSelectLanguage = onSelectLanguage,
                onReanalyze = onRetryAnalysis
            )
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            val isExpanded = maxWidth >= 840.dp

            if (isExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight()
                    ) {
                        item {
                            HeroImageCard(
                                bitmap = bitmap,
                                focusMode = selectedFocusMode,
                                analysisState = analysisState,
                                selectedLanguage = selectedLanguage,
                                speakingMessageId = speakingMessageId,
                                onToggleSpeakSummary = { text ->
                                    onToggleSpeak("summary_utterance", text, selectedLanguage)
                                }
                            )
                        }
                        item {
                            AnalysisBodyItems(
                                analysisState = analysisState,
                                selectedLanguage = selectedLanguage,
                                consentState = consentState,
                                speakingMessageId = speakingMessageId,
                                onRetry = onRetryAnalysis,
                                onNewScan = onBack,
                                onConsentDecision = onConsentDecision,
                                onToggleSpeak = onToggleSpeak
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.9f)
                            .fillMaxHeight()
                            .navigationBarsPadding()
                    ) {
                        AskAiChatPanel(
                            analysisState = analysisState,
                            chatMessages = chatMessages,
                            selectedLanguage = selectedLanguage,
                            speakingMessageId = speakingMessageId,
                            isListening = isListening,
                            partialTranscript = partialTranscript,
                            voiceError = voiceError,
                            onSelectSuggestion = { onAskQuestion(it) },
                            onToggleSpeak = onToggleSpeak,
                            onClearVoiceError = onClearVoiceError,
                            onStopVoiceListening = onStopVoiceListening,
                            modifier = Modifier.weight(1f)
                        )
                        AskAiInputBar(
                            value = questionInput,
                            onValueChange = { questionInput = it },
                            enabled = analysisState is AnalysisUiState.Success && !isSendingChat,
                            isListening = isListening,
                            selectedLanguage = selectedLanguage,
                            onMicClick = handleMicClick,
                            onSendClick = {
                                val text = questionInput.trim()
                                if (text.isNotEmpty()) {
                                    onAskQuestion(text)
                                    questionInput = ""
                                }
                            }
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                ) {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .align(Alignment.CenterHorizontally)
                    ) {
                        item {
                            HeroImageCard(
                                bitmap = bitmap,
                                focusMode = selectedFocusMode,
                                analysisState = analysisState,
                                selectedLanguage = selectedLanguage,
                                speakingMessageId = speakingMessageId,
                                onToggleSpeakSummary = { text ->
                                    onToggleSpeak("summary_utterance", text, selectedLanguage)
                                }
                            )
                        }

                        item {
                            AnalysisBodyItems(
                                analysisState = analysisState,
                                selectedLanguage = selectedLanguage,
                                consentState = consentState,
                                speakingMessageId = speakingMessageId,
                                onRetry = onRetryAnalysis,
                                onNewScan = onBack,
                                onConsentDecision = onConsentDecision,
                                onToggleSpeak = onToggleSpeak
                            )
                        }

                        if (analysisState is AnalysisUiState.Success) {
                            item {
                                AskAiSectionHeader(
                                    suggestedQuestions = analysisState.result.suggestedQuestions,
                                    selectedLanguage = selectedLanguage,
                                    onSelectSuggestion = onAskQuestion
                                )
                            }

                            items(chatMessages, key = { it.id }) { msg ->
                                ChatBubbleItem(
                                    message = msg,
                                    isSpeaking = speakingMessageId == msg.id,
                                    onToggleSpeak = {
                                        onToggleSpeak(msg.id, msg.text, msg.language)
                                    }
                                )
                            }
                        }

                        item {
                            VoiceFeedbackBanner(
                                isListening = isListening,
                                partialTranscript = partialTranscript,
                                voiceError = voiceError,
                                selectedLanguage = selectedLanguage,
                                onStopListening = onStopVoiceListening,
                                onDismissError = onClearVoiceError
                            )
                        }
                    }

                    AskAiInputBar(
                        value = questionInput,
                        onValueChange = { questionInput = it },
                        enabled = analysisState is AnalysisUiState.Success && !isSendingChat,
                        isListening = isListening,
                        selectedLanguage = selectedLanguage,
                        onMicClick = handleMicClick,
                        onSendClick = {
                            val text = questionInput.trim()
                            if (text.isNotEmpty()) {
                                onAskQuestion(text)
                                questionInput = ""
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .align(Alignment.CenterHorizontally)
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultsTopBar(
    selectedLanguage: VisionLanguage,
    canReanalyze: Boolean,
    onBack: () -> Unit,
    onSelectLanguage: (VisionLanguage) -> Unit,
    onReanalyze: () -> Unit
) {
    Surface(
        color = MidnightNavy.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, BorderGlowBlue.copy(alpha = 0.5f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("results_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_to_camera),
                        tint = TextPrimary
                    )
                }
                Column {
                    Text(
                        text = if (selectedLanguage == VisionLanguage.TELUGU) "విజన్ ఫలితాలు" else "Vision Results",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "GEMINI AI ANALYSIS",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LanguagePillToggle(
                    selectedLanguage = selectedLanguage,
                    onSelect = onSelectLanguage
                )
                IconButton(
                    onClick = onReanalyze,
                    enabled = canReanalyze,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("reanalyze_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.retry_analysis),
                        tint = if (canReanalyze) ElectricCyan else TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroImageCard(
    bitmap: Bitmap?,
    focusMode: VisionFocusMode,
    analysisState: AnalysisUiState,
    selectedLanguage: VisionLanguage,
    speakingMessageId: String?,
    onToggleSpeakSummary: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ElevatedGlassNavy,
        border = BorderStroke(1.dp, BorderGlowBlue),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Captured scan preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(SurfaceCardNavy)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = ElectricCyan.copy(alpha = 0.5f),
                        modifier = Modifier.size(48.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                DeepSpaceNavy.copy(alpha = 0.85f)
                            )
                        )
                    )
            )

            // Top Left Focus Badge
            Surface(
                shape = RoundedCornerShape(50),
                color = DeepSpaceNavy.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
            ) {
                Text(
                    text = if (selectedLanguage == VisionLanguage.TELUGU) focusMode.labelTe else focusMode.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            // Bottom Overlay Title + Confidence + Speak Button
            if (analysisState is AnalysisUiState.Success) {
                val res = analysisState.result
                val badgeColor = when {
                    res.isUnclearOrUncertain -> AmberWarning
                    res.confidenceLevel.equals("High", ignoreCase = true) -> EmeraldSuccess
                    else -> ElectricCyan
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = res.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = badgeColor.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.65f))
                        ) {
                            Text(
                                text = "Confidence: ${res.confidenceLevel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    val isSpeakingSummary = speakingMessageId == "summary_utterance"
                    Surface(
                        shape = CircleShape,
                        color = if (isSpeakingSummary) NeonPurple else ElectricCyan,
                        modifier = Modifier.size(48.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val speechText = buildString {
                                    append(res.summaryExplanation)
                                    if (res.observations.isNotEmpty()) {
                                        append(". ")
                                        append(res.observations.take(2).joinToString(". "))
                                    }
                                }
                                onToggleSpeakSummary(speechText)
                            },
                            modifier = Modifier.testTag("speak_summary_button")
                        ) {
                            Icon(
                                imageVector = if (isSpeakingSummary) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = if (isSpeakingSummary) {
                                    stringResource(R.string.stop_speaking)
                                } else {
                                    stringResource(R.string.read_aloud)
                                },
                                tint = DeepSpaceNavy
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnalysisBodyItems(
    analysisState: AnalysisUiState,
    selectedLanguage: VisionLanguage,
    consentState: ConsentState,
    speakingMessageId: String?,
    onRetry: () -> Unit,
    onNewScan: () -> Unit,
    onConsentDecision: (Boolean) -> Unit,
    onToggleSpeak: (String, String, VisionLanguage) -> Unit
) {
    val context = LocalContext.current

    when (analysisState) {
        is AnalysisUiState.Idle -> Unit

        is AnalysisUiState.Analyzing -> {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ElevatedGlassNavy,
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("analyzing_indicator")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(20.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            color = ElectricCyan,
                            strokeWidth = 3.dp
                        )
                        Text(
                            text = analysisState.statusText,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    LinearProgressIndicator(
                        color = ElectricCyan,
                        trackColor = SurfaceCardNavy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                    )
                    Text(
                        text = if (selectedLanguage == VisionLanguage.TELUGU) {
                            "వస్తువులు, టెక్స్ట్, దృశ్యం మరియు వివరాలను పరిశీలిస్తోంది…"
                        } else {
                            "Detecting objects, reading visible text, and understanding scene context…"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        is AnalysisUiState.Error -> {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceCardNavy,
                border = BorderStroke(1.dp, CoralError.copy(alpha = 0.75f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("analysis_error_card")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(20.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (analysisState.isNetworkError) Icons.Rounded.WifiOff else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = CoralError,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = if (analysisState.isNetworkError) "Network Connection Issue" else "Analysis Failed",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = analysisState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = DeepSpaceNavy
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("retry_analysis_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.retry_analysis), fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onNewScan,
                            border = BorderStroke(1.dp, BorderGlowBlue),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.retake_photo))
                        }
                    }
                }
            }
        }

        is AnalysisUiState.Success -> {
            val result = analysisState.result

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Unclear or Uncertain Banner
                if (result.isUnclearOrUncertain) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = AmberWarning.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.75f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("uncertain_alert_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = AmberWarning,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = stringResource(R.string.uncertain_banner_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = AmberWarning
                                )
                                Text(
                                    text = result.uncertaintyReason.ifBlank {
                                        "Some details in this image are blurry, dimly lit, or partially obscured. Try moving closer or improving lighting."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }

                // Consent Prompt Banner (Only shown when user hasn't decided yet)
                if (consentState == ConsentState.UNDECIDED) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ElevatedGlassNavy,
                        border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("consent_prompt_card")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = SoftLavender,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.consent_prompt_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                            }
                            Text(
                                text = stringResource(R.string.consent_prompt_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = { onConsentDecision(true) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricCyan,
                                        contentColor = DeepSpaceNavy
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("consent_allow_button")
                                ) {
                                    Text(stringResource(R.string.consent_allow), fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { onConsentDecision(false) },
                                    border = BorderStroke(1.dp, BorderGlowBlue),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("consent_decline_button")
                                ) {
                                    Text(stringResource(R.string.consent_decline), color = TextSecondary)
                                }
                            }
                        }
                    }
                } else if (consentState == ConsentState.GRANTED) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldSuccess,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (selectedLanguage == VisionLanguage.TELUGU) {
                                "మీ అనుమతితో ఈ స్కాన్ లోకల్ హిస్టరీలో సేవ్ చేయబడింది"
                            } else {
                                "Saved to local Vision History with your consent"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                // Detected Objects
                if (result.detectedObjects.isNotEmpty()) {
                    VisionSectionCard(
                        icon = Icons.Rounded.AutoAwesome,
                        title = stringResource(R.string.detected_objects_title),
                        accentColor = ElectricCyan
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            result.detectedObjects.forEach { obj ->
                                DetectedObjectChip(obj = obj)
                            }
                        }
                    }
                }

                // Simple Explanation
                if (result.summaryExplanation.isNotBlank()) {
                    VisionSectionCard(
                        icon = Icons.Rounded.Visibility,
                        title = stringResource(R.string.simple_explanation_title),
                        accentColor = ElectricBlue,
                        trailingAction = {
                            val isSpeaking = speakingMessageId == "explanation_card"
                            IconButton(
                                onClick = {
                                    onToggleSpeak("explanation_card", result.summaryExplanation, selectedLanguage)
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = stringResource(R.string.read_aloud),
                                    tint = ElectricCyan
                                )
                            }
                        }
                    ) {
                        Text(
                            text = result.summaryExplanation,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary
                        )
                    }
                }

                // Useful Observations
                if (result.observations.isNotEmpty()) {
                    VisionSectionCard(
                        icon = Icons.Rounded.Lightbulb,
                        title = stringResource(R.string.observations_title),
                        accentColor = NeonPurple
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            result.observations.forEach { obs ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 7.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(ElectricCyan)
                                    )
                                    Text(
                                        text = obs,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                // How It Works
                if (result.howItWorks.isNotBlank()) {
                    VisionSectionCard(
                        icon = Icons.Rounded.Build,
                        title = stringResource(R.string.how_it_works_title),
                        accentColor = ElectricCyan
                    ) {
                        Text(
                            text = result.howItWorks,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }

                // Detected Text (OCR)
                if (result.extractedText.isNotBlank()) {
                    VisionSectionCard(
                        icon = Icons.Rounded.Description,
                        title = stringResource(R.string.extracted_text_title),
                        accentColor = ElectricBlue,
                        trailingAction = {
                            Row {
                                val isSpeakingOcr = speakingMessageId == "ocr_card"
                                IconButton(
                                    onClick = {
                                        onToggleSpeak("ocr_card", result.extractedText, selectedLanguage)
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = if (isSpeakingOcr) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = stringResource(R.string.read_aloud),
                                        tint = ElectricCyan
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(
                                            ClipData.newPlainText("Detected Text", result.extractedText)
                                        )
                                        Toast.makeText(context, "Text copied", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy detected text",
                                        tint = TextSecondary
                                    )
                                }
                            }
                        }
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = DeepSpaceNavy.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, BorderGlowBlue.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = result.extractedText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            )
                        }
                    }
                }

                // Scene & Surroundings
                if (result.sceneDescription.isNotBlank()) {
                    VisionSectionCard(
                        icon = Icons.Rounded.Public,
                        title = stringResource(R.string.scene_context_title),
                        accentColor = SoftLavender
                    ) {
                        Text(
                            text = result.sceneDescription,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VisionSectionCard(
    icon: ImageVector,
    title: String,
    accentColor: Color,
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ElevatedGlassNavy.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, BorderGlowBlue.copy(alpha = 0.75f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
                trailingAction?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun DetectedObjectChip(obj: DetectedObjectInfo) {
    val dotColor = when {
        obj.confidence.equals("High", ignoreCase = true) -> EmeraldSuccess
        obj.confidence.equals("Low", ignoreCase = true) -> AmberWarning
        else -> ElectricCyan
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SurfaceCardNavy,
        border = BorderStroke(1.dp, BorderGlowBlue)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = obj.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Text(
                    text = obj.category.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }
            if (obj.description.isNotBlank()) {
                Text(
                    text = obj.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun AskAiSectionHeader(
    suggestedQuestions: List<String>,
    selectedLanguage: VisionLanguage,
    onSelectSuggestion: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (selectedLanguage == VisionLanguage.TELUGU) {
                    "ఈ చిత్రం గురించి AI ని అడగండి"
                } else {
                    stringResource(R.string.ask_ai_section_title)
                },
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
        }

        if (suggestedQuestions.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(suggestedQuestions) { suggestion ->
                    SuggestionChip(
                        onClick = { onSelectSuggestion(suggestion) },
                        label = {
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.bodySmall,
                                color = ElectricCyan
                            )
                        },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = SurfaceCardNavy
                        ),
                        border = BorderStroke(1.dp, BorderGlowBlue)
                    )
                }
            }
        }
    }
}

@Composable
private fun AskAiChatPanel(
    analysisState: AnalysisUiState,
    chatMessages: List<VisionChatMessage>,
    selectedLanguage: VisionLanguage,
    speakingMessageId: String?,
    isListening: Boolean,
    partialTranscript: String,
    voiceError: String?,
    onSelectSuggestion: (String) -> Unit,
    onToggleSpeak: (String, String, VisionLanguage) -> Unit,
    onClearVoiceError: () -> Unit,
    onStopVoiceListening: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MidnightNavy,
        border = BorderStroke(1.dp, BorderGlowBlue),
        modifier = modifier.padding(top = 12.dp)
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (analysisState is AnalysisUiState.Success) {
                item {
                    AskAiSectionHeader(
                        suggestedQuestions = analysisState.result.suggestedQuestions,
                        selectedLanguage = selectedLanguage,
                        onSelectSuggestion = onSelectSuggestion
                    )
                }
            }

            items(chatMessages, key = { it.id }) { msg ->
                ChatBubbleItem(
                    message = msg,
                    isSpeaking = speakingMessageId == msg.id,
                    onToggleSpeak = { onToggleSpeak(msg.id, msg.text, msg.language) }
                )
            }

            item {
                VoiceFeedbackBanner(
                    isListening = isListening,
                    partialTranscript = partialTranscript,
                    voiceError = voiceError,
                    selectedLanguage = selectedLanguage,
                    onStopListening = onStopVoiceListening,
                    onDismissError = onClearVoiceError
                )
            }
        }
    }
}

@Composable
private fun ChatBubbleItem(
    message: VisionChatMessage,
    isSpeaking: Boolean,
    onToggleSpeak: () -> Unit
) {
    val alignment = if (message.isUser) Alignment.CenterEnd else Alignment.CenterStart
    val bubbleBrush = when {
        message.isUser -> Brush.linearGradient(listOf(DeepCobalt, ElectricBlue))
        message.isError -> Brush.linearGradient(listOf(SurfaceCardNavy, SurfaceCardNavy))
        else -> Brush.linearGradient(listOf(ElevatedGlassNavy, SurfaceCardNavy))
    }
    val borderColor = when {
        message.isUser -> ElectricCyan.copy(alpha = 0.5f)
        message.isError -> CoralError.copy(alpha = 0.7f)
        else -> BorderGlowBlue
    }

    Box(
        contentAlignment = alignment,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (message.isUser) 18.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 18.dp
            ),
            color = Color.Transparent,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .background(bubbleBrush, RoundedCornerShape(18.dp))
                .testTag(if (message.isUser) "user_chat_bubble" else "ai_chat_bubble")
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (message.isStreaming && message.text.isBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = ElectricCyan,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "Gemini is thinking…",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                } else {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (message.isError) CoralError else TextPrimary
                    )
                }

                if (!message.isUser && !message.isError && message.text.isNotBlank() && !message.isStreaming) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onToggleSpeak)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = stringResource(R.string.read_aloud),
                                tint = if (isSpeaking) NeonPurple else ElectricCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isSpeaking) "Stop" else "Listen",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSpeaking) SoftLavender else ElectricCyan
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceFeedbackBanner(
    isListening: Boolean,
    partialTranscript: String,
    voiceError: String?,
    selectedLanguage: VisionLanguage,
    onStopListening: () -> Unit,
    onDismissError: () -> Unit
) {
    AnimatedVisibility(visible = isListening || voiceError != null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isListening) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ElectricBlue.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, ElectricCyan)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = ElectricCyan
                            )
                            Text(
                                text = partialTranscript.ifBlank {
                                    if (selectedLanguage == VisionLanguage.TELUGU) "తెలుగులో వింటోంది…" else stringResource(R.string.listening_now)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                        TextButton(onClick = onStopListening) {
                            Text("Stop", color = ElectricCyan)
                        }
                    }
                }
            }

            if (voiceError != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceCardNavy,
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.7f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = voiceError,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissError) {
                            Text("OK", color = AmberWarning)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AskAiInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    isListening: Boolean,
    selectedLanguage: VisionLanguage,
    onMicClick: () -> Unit,
    onSendClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MidnightNavy,
        border = BorderStroke(1.dp, BorderGlowBlue.copy(alpha = 0.75f)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                placeholder = {
                    Text(
                        text = if (selectedLanguage == VisionLanguage.TELUGU) {
                            stringResource(R.string.ask_ai_placeholder_te)
                        } else {
                            stringResource(R.string.ask_ai_placeholder)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = BorderGlowBlue,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = ElevatedGlassNavy,
                    unfocusedContainerColor = ElevatedGlassNavy
                ),
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSendClick() }),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .testTag("ask_ai_input")
            )

            // Microphone Voice Assistant Button
            Surface(
                shape = CircleShape,
                color = if (isListening) NeonPurple else ElevatedGlassNavy,
                border = BorderStroke(1.dp, if (isListening) ElectricCyan else BorderGlowBlue),
                modifier = Modifier.size(48.dp)
            ) {
                IconButton(
                    onClick = onMicClick,
                    enabled = enabled || isListening,
                    modifier = Modifier.testTag("voice_mic_button")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = stringResource(R.string.voice_ask),
                        tint = if (isListening) TextPrimary else ElectricCyan
                    )
                }
            }

            // Send Question Button
            Surface(
                shape = CircleShape,
                color = if (enabled && value.isNotBlank()) ElectricCyan else ElevatedGlassNavy,
                border = BorderStroke(1.dp, if (enabled && value.isNotBlank()) ElectricCyan else BorderGlowBlue),
                modifier = Modifier.size(48.dp)
            ) {
                IconButton(
                    onClick = onSendClick,
                    enabled = enabled && value.isNotBlank(),
                    modifier = Modifier.testTag("send_question_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send question",
                        tint = if (enabled && value.isNotBlank()) DeepSpaceNavy else TextMuted
                    )
                }
            }
        }
    }
}
