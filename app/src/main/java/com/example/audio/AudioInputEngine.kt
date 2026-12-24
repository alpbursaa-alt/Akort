package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class AudioFrame(
    val frequencyHz: Float,
    val confidence: Float,
    val rmsDb: Float,
    val timestampMs: Long,
)

enum class MicSensitivity(val rmsDbGate: Float, val yinThreshold: Float) {
    LOW(rmsDbGate = -44f, yinThreshold = 0.12f),
    MEDIUM(rmsDbGate = -52f, yinThreshold = 0.16f),
    HIGH(rmsDbGate = -60f, yinThreshold = 0.21f),
}

enum class NeedleSmoothing(val alpha: Float, val medianWindow: Int) {
    FAST(alpha = 0.55f, medianWindow = 3),
    BALANCED(alpha = 0.34f, medianWindow = 5),
    STEADY(alpha = 0.20f, medianWindow = 7),
}

/**
 * Low-latency AudioRecord capture pipeline running on Dispatchers.Default.
 * Includes median spike rejection and exponential smoothing for rock-solid needle stability.
 */
class AudioInputEngine(
    private val sampleRate: Int = 44100,
    private val windowSize: Int = 4096,
) {
    @SuppressLint("MissingPermission")
    suspend fun streamFrames(
        minFreqHzProvider: () -> Float,
        maxFreqHzProvider: () -> Float,
        sensitivityProvider: () -> MicSensitivity,
        smoothingProvider: () -> NeedleSmoothing,
        onFrame: (AudioFrame) -> Unit,
        onError: (String) -> Unit,
    ) = withContext(Dispatchers.Default) {
        val minBufSize = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBufSize == AudioRecord.ERROR || minBufSize == AudioRecord.ERROR_BAD_VALUE) {
            onError("Ses donanımı başlatılamadı.")
            return@withContext
        }

        val hopSize = 1024
        val audioRecord = createAudioRecord(maxOf(minBufSize, windowSize * 2))
        if (audioRecord == null || audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord?.release()
            onError("Mikrofon açılamadı.")
            return@withContext
        }

        val detector = YinPitchDetector(sampleRate, windowSize)
        val hopBuffer = ShortArray(hopSize)
        val ringBuffer = ShortArray(windowSize)
        var ringFilled = 0

        val recentFreqs = ArrayDeque<Float>(8)
        var smoothedFreq = -1f
        var missedFrames = 0

        try {
            audioRecord.startRecording()
            while (currentCoroutineContext().isActive) {
                val read = audioRecord.read(hopBuffer, 0, hopSize)
                if (read <= 0) continue

                // Slide ring buffer forward with new hop samples
                if (read >= windowSize) {
                    System.arraycopy(hopBuffer, read - windowSize, ringBuffer, 0, windowSize)
                    ringFilled = windowSize
                } else {
                    val shift = windowSize - read
                    System.arraycopy(ringBuffer, read, ringBuffer, 0, shift)
                    System.arraycopy(hopBuffer, 0, ringBuffer, shift, read)
                    ringFilled = minOf(windowSize, ringFilled + read)
                }

                if (ringFilled < windowSize / 2) continue

                val sensitivity = sensitivityProvider()
                val smoothing = smoothingProvider()
                val raw = detector.detect(
                    pcm16 = ringBuffer,
                    length = windowSize,
                    minFreqHz = minFreqHzProvider(),
                    maxFreqHz = maxFreqHzProvider(),
                    threshold = sensitivity.yinThreshold,
                )

                val now = System.currentTimeMillis()
                val hasValidSignal = raw.frequencyHz > 0f && raw.rmsDb >= sensitivity.rmsDbGate

                if (hasValidSignal) {
                    missedFrames = 0
                    recentFreqs.addLast(raw.frequencyHz)
                    while (recentFreqs.size > smoothing.medianWindow) {
                        recentFreqs.removeFirst()
                    }
                    val median = computeMedian(recentFreqs)

                    // Snap immediately on large pitch jump (e.g. switching strings or singing a new note)
                    smoothedFreq = if (smoothedFreq <= 0f || abs(median - smoothedFreq) / smoothedFreq > 0.035f) {
                        median
                    } else {
                        smoothedFreq + smoothing.alpha * (median - smoothedFreq)
                    }

                    onFrame(
                        AudioFrame(
                            frequencyHz = smoothedFreq,
                            confidence = raw.confidence,
                            rmsDb = raw.rmsDb,
                            timestampMs = now,
                        )
                    )
                } else {
                    missedFrames++
                    if (missedFrames >= 5) {
                        recentFreqs.clear()
                        smoothedFreq = -1f
                    }
                    onFrame(
                        AudioFrame(
                            frequencyHz = -1f,
                            confidence = 0f,
                            rmsDb = raw.rmsDb,
                            timestampMs = now,
                        )
                    )
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            onError(t.message ?: "Mikrofon okuma hatası.")
        } finally {
            try {
                if (audioRecord.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    audioRecord.stop()
                }
            } catch (_: Throwable) {
            }
            audioRecord.release()
        }
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(bufferBytes: Int): AudioRecord? {
        val sources = listOf(
            MediaRecorder.AudioSource.UNPROCESSED,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
        )
        for (source in sources) {
            try {
                val record = AudioRecord(
                    source,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes,
                )
                if (record.state == AudioRecord.STATE_INITIALIZED) {
                    return record
                }
                record.release()
            } catch (_: Throwable) {
                // Try next audio source
            }
        }
        return null
    }

    private fun computeMedian(values: Collection<Float>): Float {
        if (values.isEmpty()) return -1f
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2f
        } else {
            sorted[mid]
        }
    }
}
