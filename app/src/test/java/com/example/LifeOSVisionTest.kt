package com.example

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.VisionAiService
import com.example.data.ai.VisionJsonParser
import com.example.data.live.LiveClientEventState
import com.example.data.live.LiveVisionClient
import com.example.data.live.computePcm16Rms
import com.example.data.local.ConsentStore
import com.example.data.local.VisionHistoryStore
import com.example.data.media.VoiceAssistantManager
import com.example.domain.AnalysisUiState
import com.example.domain.ConsentState
import com.example.domain.DetectedObjectInfo
import com.example.domain.LiveCameraStatus
import com.example.domain.LiveSessionStatus
import com.example.domain.LiveTranscriptEntry
import com.example.domain.LiveVisionUiState
import com.example.domain.SavedVisionRecord
import com.example.domain.VisionAnalysisResult
import com.example.domain.VisionChatMessage
import com.example.domain.VisionFocusMode
import com.example.domain.VisionLanguage
import com.example.domain.VisionScreen
import com.example.ui.VisionViewModel
import com.example.ui.screens.CameraScreen
import com.example.ui.screens.LiveConversationOverlay
import com.example.ui.screens.ResultsScreen
import com.example.ui.theme.LifeOSVisionTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class LifeOSVisionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var application: Application

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `json parser extracts objects, text, observations, and uncertainty flags`() {
        val rawJson = """
            {
              "title": "Mechanical Keyboard",
              "detectedObjects": [
                {
                  "name": "Mechanical Keyboard",
                  "category": "Product",
                  "confidence": "High",
                  "description": "Compact wireless keyboard with backlit keys."
                }
              ],
              "summaryExplanation": "This is a compact mechanical keyboard.",
              "sceneDescription": "Placed on a dark desk.",
              "howItWorks": "Each key uses a tactile mechanical switch.",
              "extractedText": "ESC CTRL ALT",
              "observations": ["Has cyan key backlighting", "Compact 75% layout"],
              "isUnclearOrUncertain": true,
              "uncertaintyReason": "Switch brand cannot be read from this angle.",
              "confidenceLevel": "Moderate",
              "suggestedQuestions": ["What switches does it use?"]
            }
        """.trimIndent()

        val parsed = VisionJsonParser.parseAnalysisResult(rawJson)
        assertEquals("Mechanical Keyboard", parsed.title)
        assertEquals(1, parsed.detectedObjects.size)
        assertEquals("ESC CTRL ALT", parsed.extractedText)
        assertTrue(parsed.isUnclearOrUncertain)
        assertEquals("Switch brand cannot be read from this angle.", parsed.uncertaintyReason)
    }

    @Test
    fun `camera capture analyzes image and gates history behind explicit consent`() = runTest(testDispatcher) {
        val fakeAi = FakeVisionAiService()
        val fakeHistory = FakeVisionHistoryStore()
        val fakeConsent = FakeConsentStore()
        val voiceManager = VoiceAssistantManager(application)

        val viewModel = VisionViewModel(
            application = application,
            aiService = fakeAi,
            historyStore = fakeHistory,
            consentRepo = fakeConsent,
            voiceManager = voiceManager,
            liveClient = FakeLiveVisionClient(),
            networkChecker = { true }
        )

        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        viewModel.onImageCaptured(bitmap)
        advanceUntilIdle()

        assertEquals(VisionScreen.RESULTS, viewModel.currentScreen.value)
        assertTrue(viewModel.analysisState.value is AnalysisUiState.Success)
        // Must NOT save without user consent
        assertEquals(0, fakeHistory.savedRecords.value.size)

        // Grant consent -> current result is saved immediately
        viewModel.setHistoryConsent(true)
        advanceUntilIdle()
        assertEquals(1, fakeHistory.savedRecords.value.size)

        voiceManager.release()
    }

    @Test
    fun `gallery uri upload decodes bitmap and runs gemini analysis`() = runTest(testDispatcher) {
        val fakeAi = FakeVisionAiService()
        val fakeHistory = FakeVisionHistoryStore()
        val fakeConsent = FakeConsentStore()
        val voiceManager = VoiceAssistantManager(application)

        val tempFile = File(application.cacheDir, "test_gallery_photo.jpg")
        val sampleBitmap = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        FileOutputStream(tempFile).use { out ->
            sampleBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }

        val viewModel = VisionViewModel(
            application = application,
            aiService = fakeAi,
            historyStore = fakeHistory,
            consentRepo = fakeConsent,
            voiceManager = voiceManager,
            liveClient = FakeLiveVisionClient(),
            networkChecker = { true },
            imageDecoder = { uri ->
                BitmapFactory.decodeFile(uri.path)
            }
        )

        viewModel.onGalleryUriSelected(Uri.fromFile(tempFile))
        advanceUntilIdle()

        assertEquals(VisionScreen.RESULTS, viewModel.currentScreen.value)
        val state = viewModel.analysisState.value
        assertTrue(state is AnalysisUiState.Success)
        assertEquals("Espresso Machine", (state as AnalysisUiState.Success).result.title)

        voiceManager.release()
    }

    @Test
    fun `ask multiple questions streams answers in english and telugu`() = runTest(testDispatcher) {
        val fakeAi = FakeVisionAiService()
        val fakeHistory = FakeVisionHistoryStore()
        val fakeConsent = FakeConsentStore()
        val voiceManager = VoiceAssistantManager(application)

        val viewModel = VisionViewModel(
            application = application,
            aiService = fakeAi,
            historyStore = fakeHistory,
            consentRepo = fakeConsent,
            voiceManager = voiceManager,
            liveClient = FakeLiveVisionClient(),
            networkChecker = { true }
        )

        viewModel.onImageCaptured(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888))
        advanceUntilIdle()

        viewModel.askQuestion("How do I clean it?")
        advanceUntilIdle()

        assertEquals(2, viewModel.chatMessages.value.size)
        assertFalse(viewModel.chatMessages.value[1].isStreaming)
        assertTrue(viewModel.chatMessages.value[1].text.contains("How do I clean it?"))

        viewModel.setLanguage(VisionLanguage.TELUGU)
        advanceUntilIdle()
        viewModel.askQuestion("ఇది ఎలా పనిచేస్తుంది?")
        advanceUntilIdle()

        assertEquals(4, viewModel.chatMessages.value.size)
        assertEquals(VisionLanguage.TELUGU, viewModel.chatMessages.value[3].language)

        voiceManager.release()
    }

    @Test
    fun `offline network state surfaces actionable error on analysis`() = runTest(testDispatcher) {
        val viewModel = VisionViewModel(
            application = application,
            aiService = FakeVisionAiService(),
            historyStore = FakeVisionHistoryStore(),
            consentRepo = FakeConsentStore(),
            voiceManager = VoiceAssistantManager(application),
            liveClient = FakeLiveVisionClient(),
            networkChecker = { false }
        )

        viewModel.onImageCaptured(Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888))
        advanceUntilIdle()

        val state = viewModel.analysisState.value
        assertTrue(state is AnalysisUiState.Error)
        assertTrue((state as AnalysisUiState.Error).isNetworkError)
    }

    @Test
    fun `results screen displays uncertain alert, detected objects, and ask ai input`() {
        val sampleResult = VisionAnalysisResult(
            title = "Monstera Plant",
            detectedObjects = listOf(
                DetectedObjectInfo("Monstera Deliciosa", "Plant", "Moderate", "Broad split leaves")
            ),
            summaryExplanation = "A potted indoor tropical houseplant.",
            sceneDescription = "Placed beside a bright window.",
            howItWorks = "",
            extractedText = "",
            observations = listOf("Needs indirect sunlight"),
            isUnclearOrUncertain = true,
            uncertaintyReason = "Lower stem is partially shadowed.",
            confidenceLevel = "Moderate",
            suggestedQuestions = listOf("How often should I water it?")
        )

        var sentQuestion = ""

        composeTestRule.setContent {
            LifeOSVisionTheme {
                ResultsScreen(
                    bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888),
                    analysisState = AnalysisUiState.Success(sampleResult),
                    chatMessages = emptyList(),
                    selectedLanguage = VisionLanguage.ENGLISH,
                    selectedFocusMode = VisionFocusMode.AUTO_SCAN,
                    consentState = ConsentState.UNDECIDED,
                    isSendingChat = false,
                    isListening = false,
                    partialTranscript = "",
                    speakingMessageId = null,
                    voiceError = null,
                    onBack = {},
                    onSelectLanguage = {},
                    onRetryAnalysis = {},
                    onAskQuestion = { sentQuestion = it },
                    onStartVoiceQuestion = {},
                    onStopVoiceListening = {},
                    onToggleSpeak = { _, _, _ -> },
                    onClearVoiceError = {},
                    onConsentDecision = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("uncertain_alert_banner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("consent_prompt_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Monstera Deliciosa").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("ask_ai_input").performTextInput("Is it pet safe?")
        composeTestRule.onNodeWithTag("send_question_button").performClick()
        assertEquals("Is it pet safe?", sentQuestion)
    }

    @Test
    fun `live session unifies camera streaming, status transitions, language switch, and clean exit`() = runTest(testDispatcher) {
        val fakeLive = FakeLiveVisionClient()
        val voiceManager = VoiceAssistantManager(application)
        val viewModel = VisionViewModel(
            application = application,
            aiService = FakeVisionAiService(),
            historyStore = FakeVisionHistoryStore(),
            consentRepo = FakeConsentStore(),
            voiceManager = voiceManager,
            liveClient = fakeLive,
            networkChecker = { true },
            ioDispatcher = testDispatcher
        )

        viewModel.onLiveCameraAvailabilityChanged(true)
        viewModel.startLiveConversation()
        advanceUntilIdle()

        assertTrue(viewModel.liveUiState.value.isActive)
        assertEquals(LiveSessionStatus.LISTENING, viewModel.liveUiState.value.status)
        assertEquals(LiveCameraStatus.STREAMING, viewModel.liveUiState.value.cameraStatus)

        // Video frame streams while active and unpaused
        viewModel.onLiveCameraFrame(byteArrayOf(1, 2, 3, 4))
        advanceUntilIdle()
        assertEquals(1, fakeLive.sentFrames.size)

        // Simulate multi-turn conversation across moving camera objects
        fakeLive.emitServerTurn(
            userText = "What is this?",
            aiText = "This is a laptop."
        )
        advanceUntilIdle()
        assertEquals(2, viewModel.liveUiState.value.transcripts.size)

        // Switch language mid-session without restarting session
        viewModel.setLanguage(VisionLanguage.TELUGU)
        advanceUntilIdle()
        assertEquals(listOf(VisionLanguage.TELUGU), fakeLive.languageHints)
        assertTrue(viewModel.liveUiState.value.isActive)

        // Mute & Pause gating
        viewModel.toggleLiveMute()
        advanceUntilIdle()
        assertTrue(viewModel.liveUiState.value.isMuted)
        assertEquals(0f, viewModel.liveUiState.value.micLevel)

        viewModel.toggleLivePause()
        advanceUntilIdle()
        assertTrue(viewModel.liveUiState.value.isPaused)
        assertEquals(LiveCameraStatus.PAUSED, viewModel.liveUiState.value.cameraStatus)

        // Video frames must not be forwarded while paused
        viewModel.onLiveCameraFrame(byteArrayOf(5, 6, 7))
        advanceUntilIdle()
        assertEquals(1, fakeLive.sentFrames.size)

        // Resume & toggle video off
        viewModel.toggleLivePause()
        viewModel.toggleLiveVideoStreaming()
        advanceUntilIdle()
        assertFalse(viewModel.liveUiState.value.isVideoStreamingEnabled)
        assertEquals(LiveCameraStatus.PAUSED, viewModel.liveUiState.value.cameraStatus)
        viewModel.onLiveCameraFrame(byteArrayOf(8, 9))
        advanceUntilIdle()
        assertEquals(1, fakeLive.sentFrames.size)

        // End session cleans up state
        viewModel.endLiveConversation()
        advanceUntilIdle()
        assertFalse(viewModel.liveUiState.value.isActive)
        assertEquals(LiveSessionStatus.IDLE, viewModel.liveUiState.value.status)
        assertTrue(fakeLive.endSessionCalled)

        voiceManager.release()
    }

    @Test
    fun `offline live session surfaces error instead of connecting`() = runTest(testDispatcher) {
        val fakeLive = FakeLiveVisionClient()
        val voiceManager = VoiceAssistantManager(application)
        val viewModel = VisionViewModel(
            application = application,
            aiService = FakeVisionAiService(),
            historyStore = FakeVisionHistoryStore(),
            consentRepo = FakeConsentStore(),
            voiceManager = voiceManager,
            liveClient = fakeLive,
            networkChecker = { false }
        )

        viewModel.startLiveConversation()
        advanceUntilIdle()

        assertFalse(fakeLive.startSessionCalled)
        assertEquals(LiveSessionStatus.ERROR, viewModel.liveUiState.value.status)
        assertTrue(viewModel.liveUiState.value.errorMessage?.contains("internet", ignoreCase = true) == true)

        voiceManager.release()
    }

    @Test
    fun `pcm16 rms meter handles silence and active speech samples`() {
        assertEquals(0f, computePcm16Rms(byteArrayOf()), 0.0001f)
        assertEquals(0f, computePcm16Rms(ByteArray(32)), 0.0001f)

        // Little-endian 16-bit sample ~ 8192 (0x00, 0x20)
        val speechSamples = byteArrayOf(0x00, 0x20, 0x00, 0x20, 0x00, 0x20, 0x00, 0x20)
        val level = computePcm16Rms(speechSamples)
        assertTrue(level in 0.5f..1.0f)
    }

    @Test
    fun `live conversation overlay renders HUD, brain, visualizer, transcripts, and controls`() {
        var muteClicked = false
        var pauseClicked = false
        var videoToggled = false
        var endClicked = false
        var retryClicked = false

        val uiState = LiveVisionUiState(
            isActive = true,
            status = LiveSessionStatus.SPEAKING,
            cameraStatus = LiveCameraStatus.STREAMING,
            isMuted = false,
            isPaused = false,
            isVideoStreamingEnabled = true,
            micLevel = 0.25f,
            aiAudioLevel = 0.72f,
            transcripts = listOf(
                LiveTranscriptEntry(id = "1", isUser = true, text = "What is this?"),
                LiveTranscriptEntry(id = "2", isUser = false, text = "This is a laptop.")
            ),
            errorMessage = "Temporary connection drop"
        )

        composeTestRule.setContent {
            LifeOSVisionTheme {
                LiveConversationOverlay(
                    liveState = uiState,
                    selectedLanguage = VisionLanguage.ENGLISH,
                    canSwitchCamera = true,
                    onSelectLanguage = {},
                    onToggleMute = { muteClicked = true },
                    onTogglePause = { pauseClicked = true },
                    onToggleVideoStreaming = { videoToggled = true },
                    onSwitchCamera = {},
                    onRetryConnection = { retryClicked = true },
                    onEndSession = { endClicked = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("live_status_pill").assertIsDisplayed()
        composeTestRule.onNodeWithTag("live_camera_status_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("animated_ai_brain").assertIsDisplayed()
        composeTestRule.onNodeWithTag("live_audio_visualizer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("live_transcript_list").assertIsDisplayed()
        composeTestRule.onNodeWithText("This is a laptop.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("live_error_banner").assertIsDisplayed()

        composeTestRule.onNodeWithTag("live_mute_button").performClick()
        composeTestRule.onNodeWithTag("live_pause_button").performClick()
        composeTestRule.onNodeWithTag("live_video_toggle_button").performClick()
        composeTestRule.onNodeWithTag("live_retry_button").performClick()
        composeTestRule.onNodeWithTag("live_end_button").performClick()

        assertTrue(muteClicked)
        assertTrue(pauseClicked)
        assertTrue(videoToggled)
        assertTrue(retryClicked)
        assertTrue(endClicked)
    }

    @Test
    fun `camera screen displays permission prompt and gallery fallback when camera denied`() {
        Shadows.shadowOf(application).denyPermissions(Manifest.permission.CAMERA)

        composeTestRule.setContent {
            LifeOSVisionTheme {
                CameraScreen(
                    selectedLanguage = VisionLanguage.ENGLISH,
                    selectedFocusMode = VisionFocusMode.AUTO_SCAN,
                    historyCount = 0,
                    cameraError = "Camera permission denied. Enable camera access or upload any photo from your gallery.",
                    liveState = LiveVisionUiState(),
                    onSelectLanguage = {},
                    onSelectFocusMode = {},
                    onImageCaptured = {},
                    onGalleryUriSelected = {},
                    onOpenHistory = {},
                    onCameraFailure = {},
                    onDismissCameraError = {},
                    onStartLiveConversation = {},
                    onEndLiveConversation = {},
                    onToggleLiveMute = {},
                    onToggleLivePause = {},
                    onToggleLiveVideoStreaming = {},
                    onLiveCameraAvailabilityChanged = {},
                    onLiveCameraFrame = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("camera_unavailable_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gallery_fallback_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_live_button").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithTag("camera_preview_view").fetchSemanticsNodes().size)
    }

    @Test
    fun `camera screen mounts real PreviewView when granted and shows retry on hardware failure`() {
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.CAMERA)
        var dismissCalled = false

        composeTestRule.setContent {
            LifeOSVisionTheme {
                CameraScreen(
                    selectedLanguage = VisionLanguage.ENGLISH,
                    selectedFocusMode = VisionFocusMode.AUTO_SCAN,
                    historyCount = 2,
                    cameraError = "No camera detected on this device or emulator.",
                    liveState = LiveVisionUiState(),
                    onSelectLanguage = {},
                    onSelectFocusMode = {},
                    onImageCaptured = {},
                    onGalleryUriSelected = {},
                    onOpenHistory = {},
                    onCameraFailure = {},
                    onDismissCameraError = { dismissCalled = true },
                    onStartLiveConversation = {},
                    onEndLiveConversation = {},
                    onToggleLiveMute = {},
                    onToggleLivePause = {},
                    onToggleLiveVideoStreaming = {},
                    onLiveCameraAvailabilityChanged = {},
                    onLiveCameraFrame = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("camera_preview_view").assertIsDisplayed()
        composeTestRule.onNodeWithTag("camera_unavailable_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("retry_camera_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("retry_camera_button").performClick()
        assertTrue(dismissCalled)
    }
}

private class FakeLiveVisionClient : LiveVisionClient {
    private val _state = MutableStateFlow(LiveClientEventState())
    override val state: StateFlow<LiveClientEventState> = _state

    var startSessionCalled = false
    var endSessionCalled = false
    val sentFrames = mutableListOf<ByteArray>()
    val languageHints = mutableListOf<VisionLanguage>()

    override suspend fun startSession(scope: CoroutineScope, language: VisionLanguage) {
        startSessionCalled = true
        endSessionCalled = false
        _state.value = LiveClientEventState(
            status = LiveSessionStatus.LISTENING,
            micLevel = 0.2f
        )
    }

    override suspend fun sendVideoFrame(jpegBytes: ByteArray) {
        sentFrames.add(jpegBytes)
    }

    override suspend fun setLanguageHint(language: VisionLanguage) {
        languageHints.add(language)
    }

    override fun setMuted(muted: Boolean) {
        _state.value = _state.value.copy(micLevel = if (muted) 0f else _state.value.micLevel)
    }

    override fun setPaused(paused: Boolean) {
        _state.value = _state.value.copy(
            status = if (paused) LiveSessionStatus.PAUSED else LiveSessionStatus.LISTENING
        )
    }

    override suspend fun endSession() {
        endSessionCalled = true
        _state.value = LiveClientEventState(status = LiveSessionStatus.IDLE)
    }

    fun emitServerTurn(userText: String, aiText: String) {
        val current = _state.value.transcripts
        _state.value = _state.value.copy(
            status = LiveSessionStatus.SPEAKING,
            aiAudioLevel = 0.65f,
            transcripts = current +
                LiveTranscriptEntry(isUser = true, text = userText) +
                LiveTranscriptEntry(isUser = false, text = aiText)
        )
    }
}

private class FakeConsentStore : ConsentStore {
    private val _consentState = MutableStateFlow(ConsentState.UNDECIDED)
    override val consentState: Flow<ConsentState> = _consentState

    private val _preferredLanguage = MutableStateFlow(VisionLanguage.ENGLISH)
    override val preferredLanguage: Flow<VisionLanguage> = _preferredLanguage

    override suspend fun setHistoryConsent(granted: Boolean) {
        _consentState.value = if (granted) ConsentState.GRANTED else ConsentState.DECLINED
    }

    override suspend fun setPreferredLanguage(language: VisionLanguage) {
        _preferredLanguage.value = language
    }
}

private class FakeVisionAiService : VisionAiService {
    override suspend fun analyzeImage(
        bitmap: Bitmap,
        focusMode: VisionFocusMode,
        language: VisionLanguage
    ): VisionAnalysisResult {
        return VisionAnalysisResult(
            title = "Espresso Machine",
            detectedObjects = listOf(
                DetectedObjectInfo("Espresso Machine", "Product", "High", "Stainless steel pump brewer")
            ),
            summaryExplanation = "A compact countertop espresso maker.",
            sceneDescription = "Kitchen counter setting.",
            howItWorks = "Heats water and forces it at high pressure through finely ground coffee.",
            extractedText = "POWER STEAM BREW",
            observations = listOf("Built-in steam wand visible", "Removable drip tray"),
            isUnclearOrUncertain = false,
            uncertaintyReason = "",
            confidenceLevel = "High",
            suggestedQuestions = listOf("How do I clean it?")
        )
    }

    override fun askAboutImageStream(
        bitmap: Bitmap,
        initialAnalysis: VisionAnalysisResult,
        history: List<VisionChatMessage>,
        question: String,
        language: VisionLanguage
    ): Flow<String> = flow {
        emit("Answer for: ")
        emit("Answer for: $question (${language.shortCode})")
    }
}

private class FakeVisionHistoryStore : VisionHistoryStore {
    val savedRecords = MutableStateFlow<List<SavedVisionRecord>>(emptyList())
    override val historyRecords: Flow<List<SavedVisionRecord>> = savedRecords

    private var nextId = 1L

    override suspend fun saveRecord(
        bitmap: Bitmap,
        focusMode: VisionFocusMode,
        language: VisionLanguage,
        result: VisionAnalysisResult,
        chatMessages: List<VisionChatMessage>
    ): Long {
        val id = nextId++
        val record = SavedVisionRecord(
            id = id,
            timestampMillis = System.currentTimeMillis(),
            thumbnailPath = null,
            focusMode = focusMode,
            language = language,
            result = result,
            chatMessages = chatMessages
        )
        savedRecords.value = listOf(record) + savedRecords.value
        return id
    }

    override suspend fun updateRecordChat(recordId: Long, chatMessages: List<VisionChatMessage>) {
        savedRecords.value = savedRecords.value.map {
            if (it.id == recordId) it.copy(chatMessages = chatMessages) else it
        }
    }

    override suspend fun deleteRecord(record: SavedVisionRecord) {
        savedRecords.value = savedRecords.value.filterNot { it.id == record.id }
    }

    override suspend fun clearAllHistory() {
        savedRecords.value = emptyList()
    }
}
