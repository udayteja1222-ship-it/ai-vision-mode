package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vision_history")
data class VisionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMillis: Long = System.currentTimeMillis(),
    val thumbnailPath: String?,
    val focusMode: String,
    val languageCode: String,
    val title: String,
    val summaryExplanation: String,
    val sceneDescription: String,
    val howItWorks: String,
    val extractedText: String,
    val detectedObjectsJson: String,
    val observationsJson: String,
    val suggestedQuestionsJson: String,
    val isUnclearOrUncertain: Boolean,
    val uncertaintyReason: String,
    val confidenceLevel: String,
    val chatMessagesJson: String
)
