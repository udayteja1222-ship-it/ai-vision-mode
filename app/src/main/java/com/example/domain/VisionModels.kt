package com.example.domain

import java.util.Locale
import java.util.UUID

enum class VisionLanguage(
    val bcp47Tag: String,
    val displayName: String,
    val shortCode: String,
    val locale: Locale
) {
    ENGLISH(
        bcp47Tag = "en-US",
        displayName = "English",
        shortCode = "EN",
        locale = Locale.US
    ),
    TELUGU(
        bcp47Tag = "te-IN",
        displayName = "తెలుగు",
        shortCode = "TE",
        locale = Locale.Builder().setLanguage("te").setRegion("IN").build()
    );

    companion object {
        fun fromCode(code: String?): VisionLanguage {
            return entries.firstOrNull {
                it.shortCode.equals(code, ignoreCase = true) ||
                    it.bcp47Tag.equals(code, ignoreCase = true)
            } ?: ENGLISH
        }
    }
}

enum class VisionFocusMode(
    val label: String,
    val labelTe: String,
    val instructionHint: String
) {
    AUTO_SCAN(
        label = "Smart Scan",
        labelTe = "స్మార్ట్ స్కాన్",
        instructionHint = "Identify objects, plants, animals, products, text, and surroundings comprehensively."
    ),
    READ_TEXT(
        label = "Read Text",
        labelTe = "టెక్స్ట్ చదవండి",
        instructionHint = "Prioritize extracting and explaining all visible text from books, documents, labels, and signboards."
    ),
    EXPLAIN_HOW(
        label = "How It Works",
        labelTe = "ఇది ఎలా పనిచేస్తుంది",
        instructionHint = "Focus on explaining how the main object or mechanism works, its parts, and practical purpose."
    ),
    SCENE_GUIDE(
        label = "Scene Guide",
        labelTe = "దృశ్య వివరణ",
        instructionHint = "Describe the overall environment, spatial layout, lighting, and contextual surroundings clearly."
    )
}

data class DetectedObjectInfo(
    val name: String,
    val category: String,
    val confidence: String,
    val description: String
)

data class VisionAnalysisResult(
    val title: String,
    val detectedObjects: List<DetectedObjectInfo>,
    val summaryExplanation: String,
    val sceneDescription: String,
    val howItWorks: String,
    val extractedText: String,
    val observations: List<String>,
    val isUnclearOrUncertain: Boolean,
    val uncertaintyReason: String,
    val confidenceLevel: String,
    val suggestedQuestions: List<String> = emptyList()
)

data class VisionChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val language: VisionLanguage = VisionLanguage.ENGLISH,
    val isError: Boolean = false,
    val isStreaming: Boolean = false
)

sealed interface AnalysisUiState {
    data object Idle : AnalysisUiState
    data class Analyzing(val statusText: String) : AnalysisUiState
    data class Success(val result: VisionAnalysisResult) : AnalysisUiState
    data class Error(
        val message: String,
        val isNetworkError: Boolean = false
    ) : AnalysisUiState
}

enum class ConsentState {
    UNDECIDED,
    GRANTED,
    DECLINED
}

enum class VisionScreen {
    CAMERA,
    RESULTS,
    HISTORY
}

data class SavedVisionRecord(
    val id: Long,
    val timestampMillis: Long,
    val thumbnailPath: String?,
    val focusMode: VisionFocusMode,
    val language: VisionLanguage,
    val result: VisionAnalysisResult,
    val chatMessages: List<VisionChatMessage>
)
