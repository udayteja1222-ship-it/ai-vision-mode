package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.media.ImageUtils
import com.example.domain.DetectedObjectInfo
import com.example.domain.VisionAnalysisResult
import com.example.domain.VisionChatMessage
import com.example.domain.VisionFocusMode
import com.example.domain.VisionLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "GeminiVisionService"
private const val MODEL_NAME = "gemini-3.8-flash"
private const val AI_TIMEOUT_MS = 60_000L

interface VisionAiService {
    suspend fun analyzeImage(
        bitmap: Bitmap,
        focusMode: VisionFocusMode,
        language: VisionLanguage
    ): VisionAnalysisResult

    fun askAboutImageStream(
        bitmap: Bitmap,
        initialAnalysis: VisionAnalysisResult,
        history: List<VisionChatMessage>,
        question: String,
        language: VisionLanguage
    ): Flow<String>
}

class FirebaseGeminiVisionService : VisionAiService {

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short 2-5 word title for the main subject"),
            "detectedObjects" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Name of the detected object, plant, animal, product, or document"),
                        "category" to Schema.string(description = "Category such as Object, Plant, Animal, Product, Document, Signboard, Person, or Scene"),
                        "confidence" to Schema.string(description = "High, Moderate, or Low"),
                        "description" to Schema.string(description = "Brief 1-sentence visual detail")
                    )
                ),
                description = "List of clearly visible objects, plants, animals, or products"
            ),
            "summaryExplanation" to Schema.string(description = "Clear, helpful 2-4 sentence explanation of what is shown"),
            "sceneDescription" to Schema.string(description = "Description of the overall scene, environment, and surroundings"),
            "howItWorks" to Schema.string(description = "Explanation of how the primary object/device/mechanism works, or empty string if not applicable"),
            "extractedText" to Schema.string(description = "Exact text read from books, documents, labels, or signboards, or empty string if none visible"),
            "observations" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 practical, interesting, or helpful observations about the image"
            ),
            "isUnclearOrUncertain" to Schema.boolean(description = "True if the image is blurry, too dark, obstructed, or identification is uncertain"),
            "uncertaintyReason" to Schema.string(description = "Explanation of why the image is unclear or identification is uncertain, or empty string if clear"),
            "confidenceLevel" to Schema.enumeration(
                values = listOf("High", "Moderate", "Unclear"),
                description = "Overall identification certainty"
            ),
            "suggestedQuestions" to Schema.array(
                items = Schema.string(),
                description = "3 concise follow-up questions the user might want to ask about this image"
            )
        )
    )

    private val structuredModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.25f
                responseMimeType = "application/json"
                responseSchema = analysisSchema
            },
            systemInstruction = content {
                text(
                    "You are LifeOS AI Vision Mode, an intelligent, honest visual reality assistant powered by Google Gemini. " +
                        "Analyze the provided image carefully. Identify objects, plants, animals, and products; read visible text from books, " +
                        "documents, labels, and signboards; describe scenes and surroundings; and explain how mechanisms or objects work. " +
                        "CRITICAL HONESTY RULE: Never guess or fabricate details. If the image is blurry, dark, cropped, or ambiguous, " +
                        "set isUnclearOrUncertain to true, confidenceLevel to 'Unclear' (or 'Moderate' if partly identifiable), and clearly explain " +
                        "the uncertainty in uncertaintyReason and summaryExplanation."
                )
            }
        )
    }

    private val chatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.4f
            },
            systemInstruction = content {
                text(
                    "You are LifeOS AI Vision Mode answering follow-up questions about an image the user captured or uploaded. " +
                        "Ground every answer strictly in what is visible in the image and accurate real-world knowledge about it. " +
                        "If a detail is too blurry, cut off, or cannot be determined from the image, state that clearly rather than guessing. " +
                        "Always reply in the exact language requested by the prompt (English or Telugu)."
                )
            }
        )
    }

    override suspend fun analyzeImage(
        bitmap: Bitmap,
        focusMode: VisionFocusMode,
        language: VisionLanguage
    ): VisionAnalysisResult {
        val safeBitmap = ImageUtils.ensureUnderPayloadLimit(bitmap)
        val languageInstruction = if (language == VisionLanguage.TELUGU) {
            "Respond with all natural-language text values (title, object names/descriptions, summaryExplanation, sceneDescription, howItWorks, observations, uncertaintyReason, suggestedQuestions) written in natural, clear Telugu script (తెలుగు). Keep extractedText in its original visible script (plus Telugu translation in parentheses if helpful). Keep confidenceLevel strictly one of: High, Moderate, Unclear."
        } else {
            "Respond in clear, natural English."
        }

        val prompt = """
            Analyze this image for LifeOS AI Vision Mode.
            Focus mode: ${focusMode.label} — ${focusMode.instructionHint}
            Language requirement: $languageInstruction
            Return valid JSON matching the configured schema.
        """.trimIndent()

        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                structuredModel.generateContent(
                    content {
                        image(safeBitmap)
                        text(prompt)
                    }
                )
            }
            val rawJson = response.text
                ?: throw IllegalStateException("Gemini returned an empty analysis response.")
            VisionJsonParser.parseAnalysisResult(rawJson)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image analysis failed", e)
            throw e
        }
    }

    override fun askAboutImageStream(
        bitmap: Bitmap,
        initialAnalysis: VisionAnalysisResult,
        history: List<VisionChatMessage>,
        question: String,
        language: VisionLanguage
    ): Flow<String> = flow {
        val safeBitmap = ImageUtils.ensureUnderPayloadLimit(bitmap)
        val languageInstruction = if (language == VisionLanguage.TELUGU) {
            "Answer in clear, natural Telugu (తెలుగు)."
        } else {
            "Answer in clear, concise English."
        }

        val recentHistoryText = history
            .filter { !it.isError && it.text.isNotBlank() }
            .takeLast(6)
            .joinToString("\n") { msg ->
                val speaker = if (msg.isUser) "User" else "Assistant"
                "$speaker: ${msg.text}"
            }

        val contextPrompt = buildString {
            appendLine("Initial visual summary: ${initialAnalysis.summaryExplanation}")
            if (initialAnalysis.extractedText.isNotBlank()) {
                appendLine("Visible text detected: ${initialAnalysis.extractedText}")
            }
            if (recentHistoryText.isNotBlank()) {
                appendLine("\nPrevious conversation:")
                appendLine(recentHistoryText)
            }
            appendLine("\nUser question: $question")
            appendLine("\nInstruction: $languageInstruction If the requested detail is not clearly visible in the image, state that honestly.")
        }

        try {
            val accumulated = StringBuilder()
            withTimeout(AI_TIMEOUT_MS) {
                chatModel.generateContentStream(
                    content {
                        image(safeBitmap)
                        text(contextPrompt)
                    }
                ).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("Gemini returned an empty reply.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Follow-up question failed", e)
            throw e
        }
    }
}

object VisionJsonParser {

    fun parseAnalysisResult(rawJson: String): VisionAnalysisResult {
        val json = JSONObject(rawJson)

        val objectsArray = json.optJSONArray("detectedObjects") ?: JSONArray()
        val detectedObjects = buildList {
            for (i in 0 until objectsArray.length()) {
                val obj = objectsArray.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                if (name.isNotEmpty()) {
                    add(
                        DetectedObjectInfo(
                            name = name,
                            category = obj.optString("category", "Object").trim().ifEmpty { "Object" },
                            confidence = obj.optString("confidence", "Moderate").trim().ifEmpty { "Moderate" },
                            description = obj.optString("description").trim()
                        )
                    )
                }
            }
        }

        val observationsArray = json.optJSONArray("observations") ?: JSONArray()
        val observations = buildList {
            for (i in 0 until observationsArray.length()) {
                val item = observationsArray.optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }

        val suggestionsArray = json.optJSONArray("suggestedQuestions") ?: JSONArray()
        val suggestedQuestions = buildList {
            for (i in 0 until suggestionsArray.length()) {
                val item = suggestionsArray.optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }

        val confidenceLevel = json.optString("confidenceLevel", "Moderate").trim().ifEmpty { "Moderate" }
        val isUnclear = json.optBoolean("isUnclearOrUncertain", false) ||
            confidenceLevel.equals("Unclear", ignoreCase = true)

        return VisionAnalysisResult(
            title = json.optString("title", "Visual Scan").trim().ifEmpty { "Visual Scan" },
            detectedObjects = detectedObjects,
            summaryExplanation = json.optString("summaryExplanation").trim(),
            sceneDescription = json.optString("sceneDescription").trim(),
            howItWorks = json.optString("howItWorks").trim(),
            extractedText = json.optString("extractedText").trim(),
            observations = observations,
            isUnclearOrUncertain = isUnclear,
            uncertaintyReason = json.optString("uncertaintyReason").trim(),
            confidenceLevel = confidenceLevel,
            suggestedQuestions = suggestedQuestions
        )
    }

    fun serializeDetectedObjects(objects: List<DetectedObjectInfo>): String {
        val array = JSONArray()
        objects.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("name", item.name)
                    put("category", item.category)
                    put("confidence", item.confidence)
                    put("description", item.description)
                }
            )
        }
        return array.toString()
    }

    fun deserializeDetectedObjects(raw: String): List<DetectedObjectInfo> {
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(
                        DetectedObjectInfo(
                            name = obj.optString("name"),
                            category = obj.optString("category", "Object"),
                            confidence = obj.optString("confidence", "Moderate"),
                            description = obj.optString("description")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun serializeStringList(list: List<String>): String {
        val array = JSONArray()
        list.forEach { array.put(it) }
        return array.toString()
    }

    fun deserializeStringList(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val value = array.optString(i).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun serializeChatMessages(messages: List<VisionChatMessage>): String {
        val array = JSONArray()
        messages.filter { !it.isStreaming }.forEach { msg ->
            array.put(
                JSONObject().apply {
                    put("id", msg.id)
                    put("isUser", msg.isUser)
                    put("text", msg.text)
                    put("language", msg.language.shortCode)
                    put("isError", msg.isError)
                }
            )
        }
        return array.toString()
    }

    fun deserializeChatMessages(raw: String): List<VisionChatMessage> {
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(
                        VisionChatMessage(
                            id = obj.optString("id").ifEmpty { java.util.UUID.randomUUID().toString() },
                            isUser = obj.optBoolean("isUser"),
                            text = obj.optString("text"),
                            language = VisionLanguage.fromCode(obj.optString("language")),
                            isError = obj.optBoolean("isError", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
