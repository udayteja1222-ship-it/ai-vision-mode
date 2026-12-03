package com.example.data.live

import android.util.Log
import com.example.domain.LiveSessionStatus
import com.example.domain.LiveTranscriptEntry
import com.example.domain.VisionLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.InlineData
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.LiveServerContent
import com.google.firebase.ai.type.LiveServerGoAway
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.LiveSessionResumptionUpdate
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SessionResumptionConfig
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

private const val TAG = "GeminiLiveSession"
private const val PRIMARY_LIVE_MODEL = "gemini-3.1-flash-live-preview"
private const val FALLBACK_LIVE_MODEL = "gemini-2.5-flash-native-audio-preview-12-2025"

data class LiveClientEventState(
    val status: LiveSessionStatus = LiveSessionStatus.IDLE,
    val micLevel: Float = 0f,
    val aiAudioLevel: Float = 0f,
    val transcripts: List<LiveTranscriptEntry> = emptyList(),
    val errorMessage: String? = null,
    val statusNotice: String? = null
)

interface LiveVisionClient {
    val state: StateFlow<LiveClientEventState>

    suspend fun startSession(scope: CoroutineScope, language: VisionLanguage)
    suspend fun sendVideoFrame(jpegBytes: ByteArray)
    suspend fun setLanguageHint(language: VisionLanguage)
    fun setMuted(muted: Boolean)
    fun setPaused(paused: Boolean)
    suspend fun endSession()
}

@OptIn(PublicPreviewAPI::class)
class FirebaseLiveVisionClient(
    private val audioRecorder: LiveAudioRecorder = LiveAudioRecorder(),
    private val audioPlayer: LiveAudioPlayer = LiveAudioPlayer()
) : LiveVisionClient {

    private val _state = MutableStateFlow(LiveClientEventState())
    override val state: StateFlow<LiveClientEventState> = _state.asStateFlow()

    private val sessionMutex = Mutex()
    private var liveSession: LiveSession? = null
    private var receiveJob: Job? = null
    private var thinkingTimeoutJob: Job? = null
    private var sessionScope: CoroutineScope? = null

    private var activeModelName: String = PRIMARY_LIVE_MODEL
    private var resumptionHandle: String? = null
    private var currentLanguage: VisionLanguage = VisionLanguage.ENGLISH

    @Volatile
    private var isMuted = false

    @Volatile
    private var isPaused = false

    @Volatile
    private var isClosingIntentionally = false

    @Volatile
    private var pendingVideoFrame: ByteArray? = null

    private var lastUserSpeechTimeMs = 0L
    private var hasUserSpokenSinceLastTurn = false
    private var currentUserTranscriptId: String? = null
    private var currentAiTranscriptId: String? = null

    override suspend fun startSession(scope: CoroutineScope, language: VisionLanguage) {
        sessionMutex.withLock {
            closeInternalLocked()
            sessionScope = scope
            currentLanguage = language
            isMuted = false
            isPaused = false
            isClosingIntentionally = false
            resumptionHandle = null
            currentUserTranscriptId = null
            currentAiTranscriptId = null

            _state.value = LiveClientEventState(
                status = LiveSessionStatus.CONNECTING,
                transcripts = emptyList(),
                statusNotice = if (language == VisionLanguage.TELUGU) {
                    "జెమిని లైవ్ AI తో కనెక్ట్ అవుతోంది…"
                } else {
                    "Connecting to Gemini Live…"
                }
            )

            try {
                val session = connectWithModelFallback(language)
                liveSession = session
                audioPlayer.start()
                startReceivingLoop(scope, session)
                startAudioCapture(scope, session)
                pendingVideoFrame?.let { initialFrame ->
                    pendingVideoFrame = null
                    if (!isPaused) {
                        try {
                            session.sendVideoRealtime(InlineData(data = initialFrame, mimeType = "image/jpeg"))
                        } catch (e: Exception) {
                            Log.w(TAG, "Initial sendVideoRealtime failed: ${e.message}")
                        }
                    }
                }

                _state.update {
                    it.copy(
                        status = LiveSessionStatus.LISTENING,
                        errorMessage = null,
                        statusNotice = if (language == VisionLanguage.TELUGU) {
                            "కెమెరా చూపిస్తూ సహజంగా మాట్లాడండి"
                        } else {
                            "Show anything to the camera and speak naturally"
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to establish Gemini Live session", e)
                closeInternalLocked()
                _state.update {
                    it.copy(
                        status = LiveSessionStatus.ERROR,
                        errorMessage = mapConnectionError(e, language),
                        statusNotice = null
                    )
                }
            }
        }
    }

    private suspend fun connectWithModelFallback(language: VisionLanguage): LiveSession {
        return try {
            activeModelName = PRIMARY_LIVE_MODEL
            createLiveModel(PRIMARY_LIVE_MODEL, language).connect(
                sessionResumption = SessionResumptionConfig()
            )
        } catch (primaryError: Exception) {
            if (primaryError is CancellationException) throw primaryError
            Log.w(TAG, "Primary Live model $PRIMARY_LIVE_MODEL failed, trying fallback", primaryError)
            activeModelName = FALLBACK_LIVE_MODEL
            createLiveModel(FALLBACK_LIVE_MODEL, language).connect(
                sessionResumption = SessionResumptionConfig()
            )
        }
    }

    private fun createLiveModel(modelName: String, language: VisionLanguage) =
        Firebase.ai.liveModel(
            modelName = modelName,
            generationConfig = liveGenerationConfig {
                responseModality = ResponseModality.AUDIO
                speechConfig = SpeechConfig(voice = Voice("Aoede"))
                inputAudioTranscription = AudioTranscriptionConfig()
                outputAudioTranscription = AudioTranscriptionConfig()
            },
            systemInstruction = content {
                text(buildSystemPrompt(language))
            }
        )

    private fun buildSystemPrompt(language: VisionLanguage): String {
        val langRule = if (language == VisionLanguage.TELUGU) {
            "Preferred language: Telugu (తెలుగు). Respond warmly in natural spoken Telugu unless the user speaks to you in English, in which case match the user's language seamlessly."
        } else {
            "Preferred language: English. You also understand and speak Telugu fluently if the user switches to Telugu."
        }
        return """
            You are LIFEOS AI, a real-time multimodal voice and vision assistant seeing through the user's Android camera.
            You continuously receive live camera frames and microphone audio in one ongoing conversation.
            Rules:
            - Speak naturally, concisely, and clearly (1-3 helpful sentences per turn unless asked for more detail).
            - Directly reference what is currently visible in the camera feed.
            - If the user moves the camera to a new object or scene, seamlessly adapt to the new view while keeping conversation memory.
            - If the camera view is blurry, dark, or obstructed, honestly ask the user to hold steady, move closer, or add light.
            - $langRule
        """.trimIndent()
    }

    private fun startAudioCapture(scope: CoroutineScope, session: LiveSession) {
        audioRecorder.setMuted(isMuted)
        audioRecorder.setPaused(isPaused)
        audioRecorder.start(
            scope = scope,
            onAudioChunk = { pcmBytes ->
                if (!isClosingIntentionally && !isPaused && !isMuted) {
                    try {
                        session.sendAudioRealtime(
                            InlineData(data = pcmBytes, mimeType = "audio/pcm;rate=16000")
                        )
                    } catch (e: Exception) {
                        if (!isClosingIntentionally) {
                            Log.w(TAG, "sendAudioRealtime failed: ${e.message}")
                        }
                    }
                }
            },
            onMicLevel = { level ->
                _state.update { it.copy(micLevel = level) }
                if (!isPaused && !isMuted && level > 0.08f) {
                    lastUserSpeechTimeMs = System.currentTimeMillis()
                    hasUserSpokenSinceLastTurn = true
                    if (_state.value.status == LiveSessionStatus.THINKING) {
                        _state.update { it.copy(status = LiveSessionStatus.LISTENING) }
                    }
                    scheduleThinkingCheck()
                }
            },
            onError = { micError ->
                _state.update {
                    it.copy(
                        status = LiveSessionStatus.ERROR,
                        errorMessage = micError
                    )
                }
            }
        )
    }

    private fun scheduleThinkingCheck() {
        val scope = sessionScope ?: return
        thinkingTimeoutJob?.cancel()
        thinkingTimeoutJob = scope.launch {
            delay(750L)
            val silenceDuration = System.currentTimeMillis() - lastUserSpeechTimeMs
            if (
                hasUserSpokenSinceLastTurn &&
                silenceDuration >= 700L &&
                !isPaused &&
                _state.value.status == LiveSessionStatus.LISTENING
            ) {
                _state.update { it.copy(status = LiveSessionStatus.THINKING) }
            }
        }
    }

    private fun startReceivingLoop(scope: CoroutineScope, session: LiveSession) {
        receiveJob?.cancel()
        receiveJob = scope.launch(Dispatchers.IO) {
            try {
                session.receive().collect { response ->
                    when (response) {
                        is LiveServerContent -> handleServerContent(response)
                        is LiveSessionResumptionUpdate -> {
                            if (response.resumable == true && !response.newHandle.isNullOrBlank()) {
                                resumptionHandle = response.newHandle
                            }
                        }
                        is LiveServerGoAway -> {
                            Log.i(TAG, "Received LiveServerGoAway, preparing seamless resume")
                            _state.update {
                                it.copy(statusNotice = "Refreshing live session connection…")
                            }
                            attemptReconnect()
                        }
                        else -> Unit
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isClosingIntentionally) {
                    Log.e(TAG, "LiveSession receive loop interrupted", e)
                    if (resumptionHandle != null) {
                        attemptReconnect()
                    } else {
                        _state.update {
                            it.copy(
                                status = LiveSessionStatus.ERROR,
                                errorMessage = mapConnectionError(e, currentLanguage),
                                aiAudioLevel = 0f
                            )
                        }
                    }
                }
            }
        }
    }

    private fun handleServerContent(content: LiveServerContent) {
        if (content.interrupted == true) {
            thinkingTimeoutJob?.cancel()
            hasUserSpokenSinceLastTurn = false
            audioPlayer.interruptAndFlush()
            finalizeAiTranscript()
            _state.update {
                it.copy(
                    status = if (isPaused) LiveSessionStatus.PAUSED else LiveSessionStatus.LISTENING,
                    aiAudioLevel = 0f
                )
            }
            return
        }

        content.inputTranscription?.text?.let { userChunk ->
            if (userChunk.isNotBlank()) {
                hasUserSpokenSinceLastTurn = true
                lastUserSpeechTimeMs = System.currentTimeMillis()
                upsertTranscript(isUser = true, chunkText = userChunk)
            }
        }

        content.outputTranscription?.text?.let { aiChunk ->
            if (aiChunk.isNotBlank()) {
                finalizeUserTranscript()
                upsertTranscript(isUser = false, chunkText = aiChunk)
            }
        }

        content.content?.parts?.forEach { part ->
            when (part) {
                is InlineDataPart -> {
                    if (part.mimeType.startsWith("audio/pcm")) {
                        thinkingTimeoutJob?.cancel()
                        hasUserSpokenSinceLastTurn = false
                        finalizeUserTranscript()
                        val audioLevel = if (!isPaused) {
                            audioPlayer.writePcm24k(part.inlineData)
                        } else {
                            0f
                        }
                        _state.update {
                            it.copy(
                                status = if (isPaused) LiveSessionStatus.PAUSED else LiveSessionStatus.SPEAKING,
                                aiAudioLevel = audioLevel
                            )
                        }
                    }
                }
                is TextPart -> {
                    if (part.text.isNotBlank()) {
                        finalizeUserTranscript()
                        upsertTranscript(isUser = false, chunkText = part.text)
                    }
                }
                else -> Unit
            }
        }

        if (content.turnComplete == true) {
            thinkingTimeoutJob?.cancel()
            hasUserSpokenSinceLastTurn = false
            finalizeUserTranscript()
            finalizeAiTranscript()
            _state.update {
                it.copy(
                    status = if (isPaused) LiveSessionStatus.PAUSED else LiveSessionStatus.LISTENING,
                    aiAudioLevel = 0f
                )
            }
        }
    }

    private fun upsertTranscript(isUser: Boolean, chunkText: String) {
        val activeId = if (isUser) currentUserTranscriptId else currentAiTranscriptId
        if (activeId == null) {
            val newId = UUID.randomUUID().toString()
            if (isUser) currentUserTranscriptId = newId else currentAiTranscriptId = newId
            val entry = LiveTranscriptEntry(id = newId, isUser = isUser, text = chunkText.trim(), isPartial = true)
            _state.update { state ->
                state.copy(transcripts = (state.transcripts + entry).takeLast(40))
            }
        } else {
            _state.update { state ->
                val updated = state.transcripts.map { entry ->
                    if (entry.id == activeId) {
                        val merged = mergeTranscriptText(entry.text, chunkText)
                        entry.copy(text = merged)
                    } else {
                        entry
                    }
                }
                state.copy(transcripts = updated)
            }
        }
    }

    private fun finalizeUserTranscript() {
        val id = currentUserTranscriptId ?: return
        currentUserTranscriptId = null
        _state.update { state ->
            state.copy(
                transcripts = state.transcripts.map {
                    if (it.id == id) it.copy(isPartial = false) else it
                }
            )
        }
    }

    private fun finalizeAiTranscript() {
        val id = currentAiTranscriptId ?: return
        currentAiTranscriptId = null
        _state.update { state ->
            state.copy(
                transcripts = state.transcripts.map {
                    if (it.id == id) it.copy(isPartial = false) else it
                }
            )
        }
    }

    private fun mergeTranscriptText(existing: String, incoming: String): String {
        if (existing.isBlank()) return incoming.trim()
        if (incoming.startsWith(existing)) return incoming.trim()
        val needsSpace = !existing.endsWith(" ") && !incoming.startsWith(" ") &&
            !incoming.first().let { it == '.' || it == ',' || it == '?' || it == '!' }
        return if (needsSpace) "$existing $incoming" else "$existing$incoming"
    }

    private suspend fun attemptReconnect() {
        val handle = resumptionHandle ?: return
        val scope = sessionScope ?: return
        sessionMutex.withLock {
            if (isClosingIntentionally) return
            _state.update {
                it.copy(
                    status = LiveSessionStatus.RECONNECTING,
                    aiAudioLevel = 0f,
                    statusNotice = "Reconnecting live session…"
                )
            }
            try {
                receiveJob?.cancel()
                liveSession?.close()
                val model = createLiveModel(activeModelName, currentLanguage)
                val resumed = model.connect(
                    sessionResumption = SessionResumptionConfig(handle = handle)
                )
                liveSession = resumed
                startReceivingLoop(scope, resumed)
                startAudioCapture(scope, resumed)
                _state.update {
                    it.copy(
                        status = if (isPaused) LiveSessionStatus.PAUSED else LiveSessionStatus.LISTENING,
                        errorMessage = null,
                        statusNotice = "Session reconnected"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Session resumption failed", e)
                _state.update {
                    it.copy(
                        status = LiveSessionStatus.ERROR,
                        errorMessage = mapConnectionError(e, currentLanguage)
                    )
                }
            }
        }
    }

    override suspend fun sendVideoFrame(jpegBytes: ByteArray) {
        if (isClosingIntentionally || isPaused || jpegBytes.isEmpty()) return
        val session = liveSession
        if (session == null) {
            if (_state.value.status == LiveSessionStatus.CONNECTING ||
                _state.value.status == LiveSessionStatus.RECONNECTING
            ) {
                pendingVideoFrame = jpegBytes
            }
            return
        }
        try {
            session.sendVideoRealtime(InlineData(data = jpegBytes, mimeType = "image/jpeg"))
        } catch (e: Exception) {
            if (!isClosingIntentionally) {
                Log.w(TAG, "sendVideoRealtime failed: ${e.message}")
            }
        }
    }

    override suspend fun setLanguageHint(language: VisionLanguage) {
        currentLanguage = language
        val session = liveSession ?: return
        val hint = if (language == VisionLanguage.TELUGU) {
            "From now on, please converse with the user in Telugu (తెలుగు)."
        } else {
            "From now on, please converse with the user in English."
        }
        try {
            session.send(content { text(hint) })
        } catch (e: Exception) {
            Log.w(TAG, "Failed to send language hint", e)
        }
    }

    override fun setMuted(muted: Boolean) {
        isMuted = muted
        audioRecorder.setMuted(muted)
        if (muted) {
            _state.update { it.copy(micLevel = 0f) }
        }
    }

    override fun setPaused(paused: Boolean) {
        isPaused = paused
        audioRecorder.setPaused(paused)
        audioPlayer.setPaused(paused)
        _state.update {
            it.copy(
                status = when {
                    paused -> LiveSessionStatus.PAUSED
                    it.status == LiveSessionStatus.PAUSED -> LiveSessionStatus.LISTENING
                    else -> it.status
                },
                micLevel = if (paused) 0f else it.micLevel,
                aiAudioLevel = if (paused) 0f else it.aiAudioLevel
            )
        }
    }

    override suspend fun endSession() {
        sessionMutex.withLock {
            closeInternalLocked()
            _state.value = LiveClientEventState(status = LiveSessionStatus.IDLE)
        }
    }

    private suspend fun closeInternalLocked() {
        isClosingIntentionally = true
        thinkingTimeoutJob?.cancel()
        thinkingTimeoutJob = null
        receiveJob?.cancel()
        receiveJob = null
        audioRecorder.stop()
        audioPlayer.stop()
        try {
            liveSession?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing LiveSession", e)
        } finally {
            liveSession = null
        }
        pendingVideoFrame = null
        resumptionHandle = null
    }

    private fun mapConnectionError(e: Exception, language: VisionLanguage): String {
        val raw = e.localizedMessage.orEmpty()
        val isTe = language == VisionLanguage.TELUGU
        return when {
            raw.contains("403") || raw.contains("App Check", ignoreCase = true) ->
                if (isTe) "యాప్ చెక్ ధృవీకరణ విఫలమైంది. దయచేసి మళ్లీ ప్రయత్నించండి."
                else "App Check attestation failed (403). Verify Firebase App Check configuration."
            raw.contains("Unable to resolve host", ignoreCase = true) ||
                raw.contains("network", ignoreCase = true) ->
                if (isTe) "నెట్‌వర్క్ కనెక్షన్ లేదు. ఇంటర్నెట్ తనిఖీ చేసి మళ్లీ ప్రయత్నించండి."
                else "Network connection lost. Check your internet and reconnect."
            else -> raw.ifBlank {
                if (isTe) "జెమిని లైవ్ సెషన్‌లో లోపం జరిగింది."
                else "Unable to maintain Gemini Live connection."
            }
        }
    }
}
