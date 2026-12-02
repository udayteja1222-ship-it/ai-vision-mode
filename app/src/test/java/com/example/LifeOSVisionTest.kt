package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.VisionAiService
import com.example.data.ai.VisionJsonParser
import com.example.data.local.ConsentStore
import com.example.data.local.VisionHistoryStore
import com.example.data.media.VoiceAssistantManager
import com.example.domain.AnalysisUiState
import com.example.domain.ConsentState
import com.example.domain.DetectedObjectInfo
import com.example.domain.SavedVisionRecord
import com.example.domain.VisionAnalysisResult
import com.example.domain.VisionChatMessage
import com.example.domain.VisionFocusMode
import com.example.domain.VisionLanguage
import com.example.domain.VisionScreen
import com.example.ui.VisionViewModel
import com.example.ui.screens.ResultsScreen
import com.example.ui.theme.LifeOSVisionTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
