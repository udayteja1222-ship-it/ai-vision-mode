package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.configureAppCheck
import com.example.domain.VisionScreen
import com.example.ui.VisionViewModel
import com.example.ui.screens.CameraScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ResultsScreen
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.LifeOSVisionTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            LifeOSVisionTheme {
                Surface(
                    color = DeepSpaceNavy,
                    modifier = Modifier.fillMaxSize()
                ) {
                    val visionViewModel: VisionViewModel = viewModel(
                        factory = VisionViewModel.factory(application)
                    )
                    LifeOSVisionApp(viewModel = visionViewModel)
                }
            }
        }
    }
}

@Composable
fun LifeOSVisionApp(viewModel: VisionViewModel) {
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val activeBitmap by viewModel.activeBitmap.collectAsStateWithLifecycle()
    val analysisState by viewModel.analysisState.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val selectedFocusMode by viewModel.selectedFocusMode.collectAsStateWithLifecycle()
    val consentState by viewModel.consentState.collectAsStateWithLifecycle()
    val historyRecords by viewModel.historyRecords.collectAsStateWithLifecycle()
    val cameraError by viewModel.cameraError.collectAsStateWithLifecycle()
    val liveState by viewModel.liveUiState.collectAsStateWithLifecycle()
    val isSendingChat by viewModel.isSendingChat.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val speakingMessageId by viewModel.speakingMessageId.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()

    AnimatedContent(
        targetState = currentScreen,
        transitionSpec = {
            fadeIn(tween(240)) togetherWith fadeOut(tween(180))
        },
        label = "vision_screen_transition"
    ) { screen ->
        when (screen) {
            VisionScreen.CAMERA -> {
                CameraScreen(
                    selectedLanguage = selectedLanguage,
                    selectedFocusMode = selectedFocusMode,
                    historyCount = historyRecords.size,
                    cameraError = cameraError,
                    liveState = liveState,
                    onSelectLanguage = viewModel::setLanguage,
                    onSelectFocusMode = viewModel::selectFocusMode,
                    onImageCaptured = viewModel::onImageCaptured,
                    onGalleryUriSelected = viewModel::onGalleryUriSelected,
                    onOpenHistory = viewModel::openHistory,
                    onCameraFailure = viewModel::onCameraFailure,
                    onDismissCameraError = viewModel::clearCameraError,
                    onStartLiveConversation = viewModel::startLiveConversation,
                    onEndLiveConversation = viewModel::endLiveConversation,
                    onToggleLiveMute = viewModel::toggleLiveMute,
                    onToggleLivePause = viewModel::toggleLivePause,
                    onToggleLiveVideoStreaming = viewModel::toggleLiveVideoStreaming,
                    onLiveCameraAvailabilityChanged = viewModel::onLiveCameraAvailabilityChanged,
                    onLiveCameraFrame = viewModel::onLiveCameraFrame
                )
            }

            VisionScreen.RESULTS -> {
                ResultsScreen(
                    bitmap = activeBitmap,
                    analysisState = analysisState,
                    chatMessages = chatMessages,
                    selectedLanguage = selectedLanguage,
                    selectedFocusMode = selectedFocusMode,
                    consentState = consentState,
                    isSendingChat = isSendingChat,
                    isListening = isListening,
                    partialTranscript = partialTranscript,
                    speakingMessageId = speakingMessageId,
                    voiceError = voiceError,
                    onBack = viewModel::navigateToCamera,
                    onSelectLanguage = viewModel::setLanguage,
                    onRetryAnalysis = viewModel::analyzeCurrentImage,
                    onAskQuestion = viewModel::askQuestion,
                    onStartVoiceQuestion = viewModel::startVoiceQuestion,
                    onStopVoiceListening = viewModel::stopVoiceListening,
                    onToggleSpeak = viewModel::toggleSpeak,
                    onClearVoiceError = viewModel::clearVoiceError,
                    onConsentDecision = viewModel::setHistoryConsent
                )
            }

            VisionScreen.HISTORY -> {
                HistoryScreen(
                    records = historyRecords,
                    consentState = consentState,
                    onToggleConsent = viewModel::setHistoryConsent,
                    onOpenRecord = viewModel::openHistoryRecord,
                    onDeleteRecord = viewModel::deleteHistoryRecord,
                    onClearAll = viewModel::clearAllHistory,
                    onBack = viewModel::navigateToCamera
                )
            }
        }
    }
}
