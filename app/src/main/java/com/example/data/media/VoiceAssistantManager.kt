package com.example.data.media

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.domain.VisionLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

private const val TAG = "VoiceAssistantManager"

class VoiceAssistantManager(context: Context) {

    private val appContext = context.applicationContext

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var isTtsReady = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _speakingMessageId = MutableStateFlow<String?>(null)
    val speakingMessageId: StateFlow<String?> = _speakingMessageId.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _teluguTtsSupported = MutableStateFlow(true)
    val teluguTtsSupported: StateFlow<Boolean> = _teluguTtsSupported.asStateFlow()

    init {
        initTextToSpeech()
    }

    private fun initTextToSpeech() {
        try {
            textToSpeech = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isTtsReady = true
                    val teAvailability = textToSpeech?.isLanguageAvailable(VisionLanguage.TELUGU.locale)
                        ?: TextToSpeech.LANG_NOT_SUPPORTED
                    _teluguTtsSupported.value = teAvailability >= TextToSpeech.LANG_AVAILABLE
                    textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _speakingMessageId.value = utteranceId
                        }

                        override fun onDone(utteranceId: String?) {
                            if (_speakingMessageId.value == utteranceId) {
                                _speakingMessageId.value = null
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (_speakingMessageId.value == utteranceId) {
                                _speakingMessageId.value = null
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            if (_speakingMessageId.value == utteranceId) {
                                _speakingMessageId.value = null
                            }
                        }
                    })
                } else {
                    Log.w(TAG, "TextToSpeech initialization failed with status=$status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "TextToSpeech init exception", e)
        }
    }

    fun isSpeechRecognitionAvailable(): Boolean {
        return SpeechRecognizer.isRecognitionAvailable(appContext)
    }

    fun startListening(
        language: VisionLanguage,
        onResult: (String) -> Unit
    ) {
        _voiceError.value = null
        if (!isSpeechRecognitionAvailable()) {
            _voiceError.value = if (language == VisionLanguage.TELUGU) {
                "ఈ పరికరంలో వాయిస్ గుర్తింపు అందుబాటులో లేదు. దయచేసి మీ ప్రశ్నను టైప్ చేయండి."
            } else {
                "Speech recognition service is not available on this device. Please type your question."
            }
            return
        }

        stopSpeaking()
        stopListening()

        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                    _partialTranscript.value = ""
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {}

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _isListening.value = false
                }

                override fun onError(error: Int) {
                    _isListening.value = false
                    _partialTranscript.value = ""
                    _voiceError.value = mapSpeechError(error, language)
                }

                override fun onResults(results: Bundle?) {
                    _isListening.value = false
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val transcript = matches?.firstOrNull()?.trim().orEmpty()
                    _partialTranscript.value = ""
                    if (transcript.isNotEmpty()) {
                        onResult(transcript)
                    } else {
                        _voiceError.value = if (language == VisionLanguage.TELUGU) {
                            "మాటలు స్పష్టంగా వినిపించలేదు. మళ్లీ ప్రయత్నించండి."
                        } else {
                            "Could not hear a question clearly. Please try again."
                        }
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        _partialTranscript.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.bcp47Tag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.bcp47Tag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            _isListening.value = true
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start speech recognizer", e)
            _isListening.value = false
            _voiceError.value = "Microphone listening failed: ${e.localizedMessage ?: "Unknown error"}"
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        } finally {
            speechRecognizer = null
            _isListening.value = false
            _partialTranscript.value = ""
        }
    }

    fun speak(
        messageId: String = UUID.randomUUID().toString(),
        text: String,
        language: VisionLanguage
    ) {
        _voiceError.value = null
        if (text.isBlank()) return

        if (_speakingMessageId.value == messageId) {
            stopSpeaking()
            return
        }

        val tts = textToSpeech
        if (tts == null || !isTtsReady) {
            _voiceError.value = "Text-to-speech engine is still initializing. Please try again."
            return
        }

        val targetLocale = language.locale
        val availability = tts.setLanguage(targetLocale)
        if (availability == TextToSpeech.LANG_MISSING_DATA || availability == TextToSpeech.LANG_NOT_SUPPORTED) {
            if (language == VisionLanguage.TELUGU) {
                _teluguTtsSupported.value = false
                _voiceError.value = "Telugu voice data is not installed on this device. Falling back to default speech voice."
                tts.setLanguage(VisionLanguage.ENGLISH.locale)
            } else {
                _voiceError.value = "Speech language is not supported on this device."
            }
        }

        val cleanText = text.replace("**", "").replace("*", "").replace("#", "")
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, messageId)
        }
        _speakingMessageId.value = messageId
        tts.speak(cleanText, TextToSpeech.QUEUE_FLUSH, params, messageId)
    }

    fun stopSpeaking() {
        try {
            textToSpeech?.stop()
        } catch (_: Exception) {
        } finally {
            _speakingMessageId.value = null
        }
    }

    fun clearError() {
        _voiceError.value = null
    }

    fun release() {
        stopListening()
        stopSpeaking()
        try {
            textToSpeech?.shutdown()
        } catch (_: Exception) {
        } finally {
            textToSpeech = null
        }
    }

    private fun mapSpeechError(errorCode: Int, language: VisionLanguage): String {
        val isTe = language == VisionLanguage.TELUGU
        return when (errorCode) {
            SpeechRecognizer.ERROR_AUDIO ->
                if (isTe) "ఆడియో రికార్డింగ్ లోపం జరిగింది." else "Audio recording error. Check microphone."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                if (isTe) "మైక్రోఫోన్ అనుమతి అవసరం." else "Microphone permission is required for voice questions."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                if (isTe) "వాయిస్ గుర్తింపుకు నెట్‌వర్క్ కనెక్షన్ అవసరం." else "Network error during voice recognition."
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                if (isTe) "మాటలు గుర్తించబడలేదు. దయచేసి మళ్లీ మాట్లాడండి." else "No speech detected. Tap the mic and speak clearly."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                if (isTe) "వాయిస్ అసిస్టెంట్ బిజీగా ఉంది. మళ్లీ ప్రయత్నించండి." else "Voice recognizer is busy. Please try again."
            else ->
                if (isTe) "వాయిస్ ప్రశ్నను అర్థం చేసుకోలేకపోయాము." else "Could not recognize speech (code $errorCode)."
        }
    }
}
