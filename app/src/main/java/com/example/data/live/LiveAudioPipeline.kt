package com.example.data.live

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

private const val TAG = "LiveAudioPipeline"
private const val INPUT_SAMPLE_RATE = 16000
private const val OUTPUT_SAMPLE_RATE = 24000
private const val INPUT_CHUNK_BYTES = 1280 // 40ms at 16kHz 16-bit mono

class LiveAudioRecorder {

    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var recordJob: Job? = null

    @Volatile
    private var muted = false

    @Volatile
    private var paused = false

    fun setMuted(isMuted: Boolean) {
        muted = isMuted
    }

    fun setPaused(isPaused: Boolean) {
        paused = isPaused
    }

    @SuppressLint("MissingPermission")
    fun start(
        scope: CoroutineScope,
        onAudioChunk: suspend (ByteArray) -> Unit,
        onMicLevel: (Float) -> Unit,
        onError: (String) -> Unit
    ) {
        stop()

        val minBuf = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            onError("Microphone hardware format is not supported on this device.")
            return
        }
        val bufferSize = maxOf(minBuf * 2, INPUT_CHUNK_BYTES * 4)

        val record = createAudioRecord(bufferSize)
        if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
            record?.release()
            onError("Unable to initialize microphone audio capture.")
            return
        }

        audioRecord = record
        attachAudioEffects(record.audioSessionId)

        try {
            record.startRecording()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start AudioRecord", e)
            stop()
            onError("Failed to start microphone recording: ${e.localizedMessage ?: "Audio error"}")
            return
        }

        recordJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(INPUT_CHUNK_BYTES)
            while (isActive) {
                val bytesRead = try {
                    record.read(buffer, 0, buffer.size)
                } catch (e: Exception) {
                    Log.e(TAG, "AudioRecord read error", e)
                    break
                }

                if (bytesRead > 0) {
                    if (muted || paused) {
                        onMicLevel(0f)
                    } else {
                        val chunk = buffer.copyOf(bytesRead)
                        val level = computePcm16Rms(chunk)
                        onMicLevel(level)
                        onAudioChunk(chunk)
                    }
                } else if (bytesRead < 0) {
                    Log.w(TAG, "AudioRecord read returned error code $bytesRead")
                }
            }
            onMicLevel(0f)
        }
    }

    private fun createAudioRecord(bufferSize: Int): AudioRecord? {
        return try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            ).takeIf { it.state == AudioRecord.STATE_INITIALIZED }
                ?: AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    INPUT_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
        } catch (e: Exception) {
            Log.e(TAG, "AudioRecord creation failed", e)
            null
        }
    }

    private fun attachAudioEffects(audioSessionId: Int) {
        try {
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(audioSessionId)?.apply {
                    enabled = true
                }
            }
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(audioSessionId)?.apply {
                    enabled = true
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not attach AEC/NS audio effects", e)
        }
    }

    fun stop() {
        recordJob?.cancel()
        recordJob = null
        try {
            echoCanceler?.release()
        } catch (_: Exception) {
        } finally {
            echoCanceler = null
        }
        try {
            noiseSuppressor?.release()
        } catch (_: Exception) {
        } finally {
            noiseSuppressor = null
        }
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        try {
            audioRecord?.release()
        } catch (_: Exception) {
        } finally {
            audioRecord = null
        }
    }
}

class LiveAudioPlayer {

    private var audioTrack: AudioTrack? = null

    @Volatile
    private var paused = false

    fun start() {
        if (audioTrack != null) return
        val minBuf = AudioTrack.getMinBufferSize(
            OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(OUTPUT_SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            track.play()
            audioTrack = track
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create AudioTrack", e)
        }
    }

    fun writePcm24k(pcmBytes: ByteArray): Float {
        if (paused || pcmBytes.isEmpty()) return 0f
        val track = audioTrack ?: return 0f
        return try {
            track.write(pcmBytes, 0, pcmBytes.size, AudioTrack.WRITE_BLOCKING)
            computePcm16Rms(pcmBytes)
        } catch (e: Exception) {
            Log.e(TAG, "AudioTrack write error", e)
            0f
        }
    }

    fun interruptAndFlush() {
        val track = audioTrack ?: return
        try {
            track.pause()
            track.flush()
            if (!paused) {
                track.play()
            }
        } catch (e: Exception) {
            Log.w(TAG, "AudioTrack flush error", e)
        }
    }

    fun setPaused(isPaused: Boolean) {
        paused = isPaused
        val track = audioTrack ?: return
        try {
            if (isPaused) {
                track.pause()
            } else {
                track.play()
            }
        } catch (_: Exception) {
        }
    }

    fun stop() {
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
        } catch (_: Exception) {
        }
        try {
            audioTrack?.release()
        } catch (_: Exception) {
        } finally {
            audioTrack = null
        }
    }
}

internal fun computePcm16Rms(pcmBytes: ByteArray): Float {
    val sampleCount = pcmBytes.size / 2
    if (sampleCount == 0) return 0f
    var sumSquares = 0.0
    var i = 0
    while (i + 1 < pcmBytes.size) {
        val lo = pcmBytes[i].toInt() and 0xFF
        val hi = pcmBytes[i + 1].toInt()
        val sample = (hi shl 8) or lo
        val normalized = sample / 32768.0
        sumSquares += normalized * normalized
        i += 2
    }
    val rms = sqrt(sumSquares / sampleCount)
    return (rms * 3.2).toFloat().coerceIn(0f, 1f)
}
