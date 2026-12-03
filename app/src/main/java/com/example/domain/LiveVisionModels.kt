package com.example.domain

import java.util.UUID

enum class LiveSessionStatus {
    IDLE,
    CONNECTING,
    LISTENING,
    THINKING,
    SPEAKING,
    PAUSED,
    RECONNECTING,
    ERROR
}

enum class LiveCameraStatus {
    INACTIVE,
    STREAMING,
    PAUSED,
    UNAVAILABLE
}

data class LiveTranscriptEntry(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val isPartial: Boolean = false
)

data class LiveVisionUiState(
    val isActive: Boolean = false,
    val status: LiveSessionStatus = LiveSessionStatus.IDLE,
    val cameraStatus: LiveCameraStatus = LiveCameraStatus.INACTIVE,
    val isMuted: Boolean = false,
    val isPaused: Boolean = false,
    val isVideoStreamingEnabled: Boolean = true,
    val micLevel: Float = 0f,
    val aiAudioLevel: Float = 0f,
    val transcripts: List<LiveTranscriptEntry> = emptyList(),
    val errorMessage: String? = null,
    val statusNotice: String? = null
)
