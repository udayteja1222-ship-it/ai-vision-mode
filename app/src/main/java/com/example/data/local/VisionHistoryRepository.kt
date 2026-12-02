package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import com.example.data.ai.VisionJsonParser
import com.example.data.media.ImageUtils
import com.example.domain.SavedVisionRecord
import com.example.domain.VisionAnalysisResult
import com.example.domain.VisionChatMessage
import com.example.domain.VisionFocusMode
import com.example.domain.VisionLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface VisionHistoryStore {
    val historyRecords: Flow<List<SavedVisionRecord>>
    suspend fun saveRecord(
        bitmap: Bitmap,
        focusMode: VisionFocusMode,
        language: VisionLanguage,
        result: VisionAnalysisResult,
        chatMessages: List<VisionChatMessage>
    ): Long

    suspend fun updateRecordChat(recordId: Long, chatMessages: List<VisionChatMessage>)
    suspend fun deleteRecord(record: SavedVisionRecord)
    suspend fun clearAllHistory()
}

class VisionHistoryRepository(
    private val context: Context,
    private val dao: VisionHistoryDao
) : VisionHistoryStore {

    override val historyRecords: Flow<List<SavedVisionRecord>> =
        dao.getAllHistory().map { entities ->
            entities.map { entity -> entity.toDomain() }
        }

    override suspend fun saveRecord(
        bitmap: Bitmap,
        focusMode: VisionFocusMode,
        language: VisionLanguage,
        result: VisionAnalysisResult,
        chatMessages: List<VisionChatMessage>
    ): Long {
        val thumbnailPath = ImageUtils.saveConsentThumbnail(context, bitmap)
        val entity = VisionHistoryEntity(
            thumbnailPath = thumbnailPath,
            focusMode = focusMode.name,
            languageCode = language.shortCode,
            title = result.title,
            summaryExplanation = result.summaryExplanation,
            sceneDescription = result.sceneDescription,
            howItWorks = result.howItWorks,
            extractedText = result.extractedText,
            detectedObjectsJson = VisionJsonParser.serializeDetectedObjects(result.detectedObjects),
            observationsJson = VisionJsonParser.serializeStringList(result.observations),
            suggestedQuestionsJson = VisionJsonParser.serializeStringList(result.suggestedQuestions),
            isUnclearOrUncertain = result.isUnclearOrUncertain,
            uncertaintyReason = result.uncertaintyReason,
            confidenceLevel = result.confidenceLevel,
            chatMessagesJson = VisionJsonParser.serializeChatMessages(chatMessages)
        )
        return dao.insertHistory(entity)
    }

    override suspend fun updateRecordChat(recordId: Long, chatMessages: List<VisionChatMessage>) {
        dao.updateChatMessages(recordId, VisionJsonParser.serializeChatMessages(chatMessages))
    }

    override suspend fun deleteRecord(record: SavedVisionRecord) {
        ImageUtils.deleteThumbnailFile(record.thumbnailPath)
        dao.deleteById(record.id)
    }

    override suspend fun clearAllHistory() {
        ImageUtils.clearAllThumbnails(context)
        dao.clearAll()
    }

    private fun VisionHistoryEntity.toDomain(): SavedVisionRecord {
        val mode = VisionFocusMode.entries.firstOrNull { it.name == focusMode } ?: VisionFocusMode.AUTO_SCAN
        return SavedVisionRecord(
            id = id,
            timestampMillis = timestampMillis,
            thumbnailPath = thumbnailPath,
            focusMode = mode,
            language = VisionLanguage.fromCode(languageCode),
            result = VisionAnalysisResult(
                title = title,
                detectedObjects = VisionJsonParser.deserializeDetectedObjects(detectedObjectsJson),
                summaryExplanation = summaryExplanation,
                sceneDescription = sceneDescription,
                howItWorks = howItWorks,
                extractedText = extractedText,
                observations = VisionJsonParser.deserializeStringList(observationsJson),
                isUnclearOrUncertain = isUnclearOrUncertain,
                uncertaintyReason = uncertaintyReason,
                confidenceLevel = confidenceLevel,
                suggestedQuestions = VisionJsonParser.deserializeStringList(suggestedQuestionsJson)
            ),
            chatMessages = VisionJsonParser.deserializeChatMessages(chatMessagesJson)
        )
    }
}
