package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ai.FirebaseGeminiVisionService
import com.example.data.ai.VisionAiService
import com.example.data.live.FirebaseLiveVisionClient
import com.example.data.live.LiveVisionClient
import com.example.data.local.ConsentPreferencesRepository
import com.example.data.local.ConsentStore
import com.example.data.local.VisionDatabase
import com.example.data.local.VisionHistoryRepository
import com.example.data.local.VisionHistoryStore
import com.example.data.media.ImageUtils
import com.example.data.media.VoiceAssistantManager
import com.example.domain.AnalysisUiState
import com.example.domain.ConsentState
import com.example.domain.LiveCameraStatus
import com.example.domain.LiveSessionStatus
import com.example.domain.LiveVisionUiState
import com.example.domain.SavedVisionRecord
import com.example.domain.VisionChatMessage
import com.example.domain.VisionFocusMode
import com.example.domain.VisionLanguage
import com.example.domain.VisionScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.UnknownHostException
import java.util.UUID

private const val TAG = "VisionViewModel"

class VisionViewModel(
    application: Application,
    private val aiService: VisionAiService,
    private val historyStore: VisionHistoryStore,
    private val consentRepo: ConsentStore,
    private val voiceManager: VoiceAssistantManager,
    private val liveClient: LiveVisionClient = FirebaseLiveVisionClient(),
    private val networkChecker: () -> Boolean = { isDeviceOnline(application) },
    private val imageDecoder: suspend (Uri) -> Bitmap? = { uri ->
        ImageUtils.decodeUriToBitmap(application, uri)
    },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : AndroidViewModel(application) {

    private val _currentScreen = MutableStateFlow(VisionScreen.CAMERA)
    val currentScreen: StateFlow<VisionScreen> = _currentScreen.asStateFlow()

    private val _activeBitmap = MutableStateFlow<Bitmap?>(null)
    val activeBitmap: StateFlow<Bitmap?> = _activeBitmap.asStateFlow()

    private val _analysisState = MutableStateFlow<AnalysisUiState>(AnalysisUiState.Idle)
    val analysisState: StateFlow<AnalysisUiState> = _analysisState.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<VisionChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<VisionChatMessage>> = _chatMessages.asStateFlow()

    private val _selectedFocusMode = MutableStateFlow(VisionFocusMode.AUTO_SCAN)
    val selectedFocusMode: StateFlow<VisionFocusMode> = _selectedFocusMode.asStateFlow()

    private val _cameraError = MutableStateFlow<String?>(null)
    val cameraError: StateFlow<String?> = _cameraError.asStateFlow()

    private val _isSendingChat = MutableStateFlow(false)
    val isSendingChat: StateFlow<Boolean> = _isSendingChat.asStateFlow()

    private val _currentSavedRecordId = MutableStateFlow<Long?>(null)
    val currentSavedRecordId: StateFlow<Long?> = _currentSavedRecordId.asStateFlow()

    private val _selectedLanguage = MutableStateFlow(VisionLanguage.ENGLISH)
    val selectedLanguage: StateFlow<VisionLanguage> = _selectedLanguage.asStateFlow()

    private val _consentState = MutableStateFlow(ConsentState.UNDECIDED)
    val consentState: StateFlow<ConsentState> = _consentState.asStateFlow()

    private val _liveActive = MutableStateFlow(false)
    private val _liveMuted = MutableStateFlow(false)
    private val _livePaused = MutableStateFlow(false)
    private val _liveVideoEnabled = MutableStateFlow(true)
    private val _liveCameraAvailable = MutableStateFlow(false)
    private val _livePreFlightError = MutableStateFlow<String?>(null)

    private data class LiveControlsState(
        val active: Boolean,
        val muted: Boolean,
        val paused: Boolean,
        val videoEnabled: Boolean,
        val cameraAvailable: Boolean,
        val preFlightError: String?
    )

    private val liveControlsFlow = combine(
        _liveActive,
        _liveMuted,
        _livePaused,
        _liveVideoEnabled,
        _liveCameraAvailable
    ) { active, muted, paused, videoEnabled, camAvailable ->
        LiveControlsState(active, muted, paused, videoEnabled, camAvailable, null)
    }.combine(_livePreFlightError) { controls, preError ->
        controls.copy(preFlightError = preError)
    }

    val liveUiState: StateFlow<LiveVisionUiState> = combine(
        liveClient.state,
        liveControlsFlow
    ) { clientState, controls ->
        val cameraStatus = when {
            !controls.active -> LiveCameraStatus.INACTIVE
            !controls.cameraAvailable -> LiveCameraStatus.UNAVAILABLE
            controls.paused || !controls.videoEnabled -> LiveCameraStatus.PAUSED
            else -> LiveCameraStatus.STREAMING
        }
        val effectiveStatus = if (controls.preFlightError != null && clientState.status == LiveSessionStatus.IDLE) {
            LiveSessionStatus.ERROR
        } else {
            clientState.status
        }
        LiveVisionUiState(
            isActive = controls.active,
            status = effectiveStatus,
            cameraStatus = cameraStatus,
            isMuted = controls.muted,
            isPaused = controls.paused,
            isVideoStreamingEnabled = controls.videoEnabled,
            micLevel = if (controls.muted || controls.paused) 0f else clientState.micLevel,
            aiAudioLevel = if (controls.paused) 0f else clientState.aiAudioLevel,
            transcripts = clientState.transcripts,
            errorMessage = controls.preFlightError ?: clientState.errorMessage,
            statusNotice = clientState.statusNotice
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, LiveVisionUiState())

    val historyRecords: StateFlow<List<SavedVisionRecord>> = historyStore.historyRecords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val isListening: StateFlow<Boolean> = voiceManager.isListening
    val partialTranscript: StateFlow<String> = voiceManager.partialTranscript
    val speakingMessageId: StateFlow<String?> = voiceManager.speakingMessageId
    val voiceError: StateFlow<String?> = voiceManager.voiceError
    val teluguTtsSupported: StateFlow<Boolean> = voiceManager.teluguTtsSupported

    private var analysisJob: Job? = null
    private var chatJob: Job? = null
    private var liveSessionJob: Job? = null

    init {
        viewModelScope.launch {
            consentRepo.preferredLanguage.collect { lang ->
                _selectedLanguage.value = lang
            }
        }
        viewModelScope.launch {
            consentRepo.consentState.collect { consent ->
                _consentState.value = consent
            }
        }
    }

    fun selectFocusMode(mode: VisionFocusMode) {
        _selectedFocusMode.value = mode
    }

    fun setLanguage(language: VisionLanguage) {
        voiceManager.stopSpeaking()
        _selectedLanguage.value = language
        viewModelScope.launch {
            consentRepo.setPreferredLanguage(language)
            if (_liveActive.value) {
                liveClient.setLanguageHint(language)
            }
        }
    }

    fun startLiveConversation() {
        voiceManager.stopListening()
        voiceManager.stopSpeaking()
        _cameraError.value = null
        _liveActive.value = true
        _liveMuted.value = false
        _livePaused.value = false
        _liveVideoEnabled.value = true
        _livePreFlightError.value = null

        val language = _selectedLanguage.value
        if (!networkChecker()) {
            _livePreFlightError.value = if (language == VisionLanguage.TELUGU) {
                "ఇంటర్నెట్ కనెక్షన్ లేదు. లైవ్ సంభాషణ కోసం నెట్‌వర్క్ తనిఖీ చేయండి."
            } else {
                "No internet connection detected. Connect to a network to start Gemini Live."
            }
            return
        }

        liveSessionJob?.cancel()
        liveSessionJob = viewModelScope.launch {
            liveClient.startSession(viewModelScope, language)
        }
    }

    fun endLiveConversation() {
        _liveActive.value = false
        _liveMuted.value = false
        _livePaused.value = false
        _livePreFlightError.value = null
        liveSessionJob?.cancel()
        liveSessionJob = null
        viewModelScope.launch {
            liveClient.endSession()
        }
    }

    fun toggleLiveMute() {
        val next = !_liveMuted.value
        _liveMuted.value = next
        liveClient.setMuted(next)
    }

    fun toggleLivePause() {
        val next = !_livePaused.value
        _livePaused.value = next
        liveClient.setPaused(next)
    }

    fun toggleLiveVideoStreaming() {
        _liveVideoEnabled.value = !_liveVideoEnabled.value
    }

    fun onLiveCameraAvailabilityChanged(available: Boolean) {
        _liveCameraAvailable.value = available
    }

    fun onLiveCameraFrame(jpegBytes: ByteArray) {
        if (!_liveActive.value || _livePaused.value || !_liveVideoEnabled.value) return
        viewModelScope.launch(ioDispatcher) {
            liveClient.sendVideoFrame(jpegBytes)
        }
    }

    fun onImageCaptured(bitmap: Bitmap) {
        _cameraError.value = null
        _activeBitmap.value = bitmap
        _chatMessages.value = emptyList()
        _currentSavedRecordId.value = null
        _currentScreen.value = VisionScreen.RESULTS
        analyzeCurrentImage()
    }

    fun onGalleryUriSelected(uri: Uri) {
        viewModelScope.launch {
            val bitmap = imageDecoder(uri)
            if (bitmap != null) {
                onImageCaptured(bitmap)
            } else {
                _cameraError.value = if (_selectedLanguage.value == VisionLanguage.TELUGU) {
                    "ఎంచుకున్న చిత్రాన్ని లోడ్ చేయలేకపోయాము. దయచేసి మరొక ఫోటోను ప్రయత్నించండి."
                } else {
                    "Unable to decode the selected image. Please try another photo."
                }
            }
        }
    }

    fun analyzeCurrentImage() {
        val bitmap = _activeBitmap.value ?: return
        val language = _selectedLanguage.value
        val mode = _selectedFocusMode.value

        analysisJob?.cancel()
        analysisJob = viewModelScope.launch {
            _analysisState.value = AnalysisUiState.Analyzing(
                if (language == VisionLanguage.TELUGU) {
                    "జెమిని AI చిత్రాన్ని విశ్లేషిస్తోంది…"
                } else {
                    "Gemini AI is scanning objects, text & scene…"
                }
            )

            if (!networkChecker()) {
                _analysisState.value = AnalysisUiState.Error(
                    message = if (language == VisionLanguage.TELUGU) {
                        "ఇంటర్నెట్ కనెక్షన్ లేదు. దయచేసి నెట్‌వర్క్ తనిఖీ చేసి మళ్లీ ప్రయత్నించండి."
                    } else {
                        "No internet connection detected. Connect to a network and retry analysis."
                    },
                    isNetworkError = true
                )
                return@launch
            }

            try {
                val result = aiService.analyzeImage(
                    bitmap = bitmap,
                    focusMode = mode,
                    language = language
                )
                _analysisState.value = AnalysisUiState.Success(result)

                if (_consentState.value == ConsentState.GRANTED && _currentSavedRecordId.value == null) {
                    val savedId = historyStore.saveRecord(
                        bitmap = bitmap,
                        focusMode = mode,
                        language = language,
                        result = result,
                        chatMessages = _chatMessages.value
                    )
                    _currentSavedRecordId.value = savedId
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Analysis timed out", e)
                _analysisState.value = AnalysisUiState.Error(
                    message = if (language == VisionLanguage.TELUGU) {
                        "విశ్లేషణకు ఎక్కువ సమయం పట్టింది. దయచేసి మళ్లీ ప్రయత్నించండి."
                    } else {
                        "Analysis timed out after 60 seconds. Please retry."
                    },
                    isNetworkError = true
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image analysis failed", e)
                val isNet = e is IOException || e is UnknownHostException ||
                    (e.localizedMessage?.contains("network", ignoreCase = true) == true) ||
                    (e.localizedMessage?.contains("unable to resolve host", ignoreCase = true) == true)
                _analysisState.value = AnalysisUiState.Error(
                    message = e.localizedMessage ?: "Failed to analyze image with Gemini AI.",
                    isNetworkError = isNet
                )
            }
        }
    }

    fun askQuestion(rawQuestion: String) {
        val question = rawQuestion.trim()
        if (question.isBlank() || _isSendingChat.value) return

        val bitmap = _activeBitmap.value ?: return
        val successState = _analysisState.value as? AnalysisUiState.Success ?: return
        val language = _selectedLanguage.value

        if (!networkChecker()) {
            val errorMsg = VisionChatMessage(
                isUser = false,
                text = if (language == VisionLanguage.TELUGU) {
                    "ఇంటర్నెట్ కనెక్షన్ లేదు. కనెక్ట్ అయిన తర్వాత మళ్లీ అడగండి."
                } else {
                    "You appear to be offline. Please check your connection and try asking again."
                },
                language = language,
                isError = true
            )
            _chatMessages.update {
                it + VisionChatMessage(isUser = true, text = question, language = language) + errorMsg
            }
            return
        }

        val userMsg = VisionChatMessage(isUser = true, text = question, language = language)
        val assistantMsgId = UUID.randomUUID().toString()
        val placeholderMsg = VisionChatMessage(
            id = assistantMsgId,
            isUser = false,
            text = "",
            language = language,
            isStreaming = true
        )

        val priorHistory = _chatMessages.value
        _chatMessages.value = priorHistory + userMsg + placeholderMsg
        _isSendingChat.value = true

        chatJob?.cancel()
        chatJob = viewModelScope.launch {
            try {
                aiService.askAboutImageStream(
                    bitmap = bitmap,
                    initialAnalysis = successState.result,
                    history = priorHistory,
                    question = question,
                    language = language
                ).collect { partialText ->
                    _chatMessages.update { messages ->
                        messages.map { msg ->
                            if (msg.id == assistantMsgId) {
                                msg.copy(text = partialText, isStreaming = true)
                            } else {
                                msg
                            }
                        }
                    }
                }

                _chatMessages.update { messages ->
                    messages.map { msg ->
                        if (msg.id == assistantMsgId) msg.copy(isStreaming = false) else msg
                    }
                }

                val savedId = _currentSavedRecordId.value
                if (savedId != null && _consentState.value == ConsentState.GRANTED) {
                    historyStore.updateRecordChat(savedId, _chatMessages.value)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat timed out", e)
                updateChatError(
                    assistantMsgId,
                    if (language == VisionLanguage.TELUGU) {
                        "సమాధానం రావడానికి సమయం మించిపోయింది. మళ్లీ ప్రయత్నించండి."
                    } else {
                        "Response timed out. Please ask your question again."
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat failed", e)
                updateChatError(
                    assistantMsgId,
                    e.localizedMessage ?: "Failed to get an answer from Gemini AI."
                )
            } finally {
                _isSendingChat.value = false
            }
        }
    }

    private fun updateChatError(messageId: String, errorText: String) {
        _chatMessages.update { messages ->
            messages.map { msg ->
                if (msg.id == messageId) {
                    msg.copy(text = errorText, isError = true, isStreaming = false)
                } else {
                    msg
                }
            }
        }
    }

    fun startVoiceQuestion(onTranscriptReady: (String) -> Unit) {
        voiceManager.startListening(_selectedLanguage.value) { transcript ->
            onTranscriptReady(transcript)
        }
    }

    fun stopVoiceListening() {
        voiceManager.stopListening()
    }

    fun toggleSpeak(messageId: String, text: String, language: VisionLanguage = _selectedLanguage.value) {
        voiceManager.speak(messageId, text, language)
    }

    fun stopSpeaking() {
        voiceManager.stopSpeaking()
    }

    fun clearVoiceError() {
        voiceManager.clearError()
    }

    fun setHistoryConsent(granted: Boolean) {
        _consentState.value = if (granted) ConsentState.GRANTED else ConsentState.DECLINED
        viewModelScope.launch {
            consentRepo.setHistoryConsent(granted)
            if (granted && _currentSavedRecordId.value == null) {
                val bitmap = _activeBitmap.value
                val success = _analysisState.value as? AnalysisUiState.Success
                if (bitmap != null && success != null) {
                    val savedId = historyStore.saveRecord(
                        bitmap = bitmap,
                        focusMode = _selectedFocusMode.value,
                        language = _selectedLanguage.value,
                        result = success.result,
                        chatMessages = _chatMessages.value
                    )
                    _currentSavedRecordId.value = savedId
                }
            }
        }
    }

    fun openHistory() {
        voiceManager.stopListening()
        voiceManager.stopSpeaking()
        if (_liveActive.value) {
            endLiveConversation()
        }
        _currentScreen.value = VisionScreen.HISTORY
    }

    fun openHistoryRecord(record: SavedVisionRecord) {
        viewModelScope.launch {
            val loadedBitmap = record.thumbnailPath?.let { ImageUtils.loadBitmapFromFile(it) }
            _activeBitmap.value = loadedBitmap
            _selectedFocusMode.value = record.focusMode
            _selectedLanguage.value = record.language
            consentRepo.setPreferredLanguage(record.language)
            _analysisState.value = AnalysisUiState.Success(record.result)
            _chatMessages.value = record.chatMessages
            _currentSavedRecordId.value = record.id
            _currentScreen.value = VisionScreen.RESULTS
        }
    }

    fun deleteHistoryRecord(record: SavedVisionRecord) {
        viewModelScope.launch {
            historyStore.deleteRecord(record)
            if (_currentSavedRecordId.value == record.id) {
                _currentSavedRecordId.value = null
            }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            historyStore.clearAllHistory()
            _currentSavedRecordId.value = null
        }
    }

    fun navigateToCamera() {
        voiceManager.stopListening()
        voiceManager.stopSpeaking()
        analysisJob?.cancel()
        chatJob?.cancel()
        _isSendingChat.value = false
        _currentScreen.value = VisionScreen.CAMERA
    }

    fun onCameraFailure(message: String) {
        _cameraError.value = message
    }

    fun clearCameraError() {
        _cameraError.value = null
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.release()
        _liveActive.value = false
        CoroutineScope(Dispatchers.IO).launch {
            liveClient.endSession()
        }
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val db = VisionDatabase.getInstance(application)
                    return VisionViewModel(
                        application = application,
                        aiService = FirebaseGeminiVisionService(),
                        historyStore = VisionHistoryRepository(application, db.visionHistoryDao()),
                        consentRepo = ConsentPreferencesRepository(application),
                        voiceManager = VoiceAssistantManager(application),
                        liveClient = FirebaseLiveVisionClient()
                    ) as T
                }
            }

        private fun isDeviceOnline(context: Context): Boolean {
            return try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    ?: return true
                val network = cm.activeNetwork ?: return false
                val capabilities = cm.getNetworkCapabilities(network) ?: return false
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            } catch (_: Exception) {
                true
            }
        }
    }
}
