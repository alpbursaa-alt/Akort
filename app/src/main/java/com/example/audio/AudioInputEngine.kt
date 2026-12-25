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
 * Integrates:
 * - VocalSignalProcessor (DC block, Biquad band-pass, ZCR breath rejection, adaptive noise floor)
 * - Enhanced multi-candidate YinPitchDetector with octave continuity tracking
 * - Vibrato-friendly adaptive EMA + median smoothing
 */
class AudioInputEngine(
    private val sampleRate: Int = 44100,
    private val windowSize: Int = 4096,
) {
    @SuppressLint("MissingPermission")
    suspend fun streamFrames(
        minFreqHzProvider: () -> Float,
        maxFreqHzProvider: () -> Float,
        isVocalFocusedProvider: () -> Boolean,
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

        val signalProcessor = VocalSignalProcessor(sampleRate)
        val detector = YinPitchDetector(sampleRate, windowSize)
        val hopBuffer = ShortArray(hopSize)
        val ringBuffer = ShortArray(windowSize)
        val filteredBuffer = FloatArray(windowSize)
        var ringFilled = 0

        val recentFreqs = ArrayDeque<Float>(8)
        val pendingJumpFreqs = ArrayDeque<Float>(6)
        var smoothedFreq = -1f
        var missedFrames = 0
        var consecutiveValid = 0

        try {
            audioRecord.startRecording()
            while (currentCoroutineContext().isActive) {
                val read = audioRecord.read(hopBuffer, 0, hopSize)
                if (read <= 0) continue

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
                val isVocalFocused = isVocalFocusedProvider()

                val metrics = signalProcessor.preprocess(
                    pcm16 = ringBuffer,
                    length = windowSize,
                    outBuffer = filteredBuffer,
                    baseGateDb = sensitivity.rmsDbGate,
                    isVocalFocused = isVocalFocused,
                )

                val now = System.currentTimeMillis()
                val passVad = metrics.isAboveDynamicGate && !metrics.isSpeechLikeNoise

                val raw = if (passVad) {
                    detector.detectFromNormalized(
                        samples = filteredBuffer,
                        length = windowSize,
                        rmsDb = metrics.rmsDb,
                        minFreqHz = minFreqHzProvider(),
                        maxFreqHz = maxFreqHzProvider(),
                        threshold = sensitivity.yinThreshold,
                        previousFreqHz = smoothedFreq,
                        strictHarmonicity = isVocalFocused,
                    )
                } else {
                    RawPitchEstimate(-1f, 0f, metrics.rmsDb)
                }

                if (raw.frequencyHz > 0f) {
                    missedFrames = 0
                    consecutiveValid++

                    val rawFreq = raw.frequencyHz
                    val ratioToSmoothed = if (smoothedFreq > 0f) rawFreq / smoothedFreq else 1f
                    // Treat jumps of ~9.5 semitones or more (including 1- and 2-octave harmonic flips)
                    // as needing consistent multi-frame confirmation before touching recentFreqs/smoothedFreq.
                    val isLargeVocalJump = isVocalFocused &&
                        smoothedFreq > 0f &&
                        (ratioToSmoothed > 1.75f || ratioToSmoothed < 0.57f)

                    if (isLargeVocalJump) {
                        val matchesPending = pendingJumpFreqs.isEmpty() ||
                            (abs(rawFreq - pendingJumpFreqs.last()) / pendingJumpFreqs.last()) < 0.12f
                        if (matchesPending) {
                            pendingJumpFreqs.addLast(rawFreq)
                        } else {
                            pendingJumpFreqs.clear()
                            pendingJumpFreqs.addLast(rawFreq)
                        }

                        if (pendingJumpFreqs.size >= 4) {
                            // Genuine sustained vocal leap — commit cleanly
                            val leapMedian = computeMedian(pendingJumpFreqs)
                            pendingJumpFreqs.clear()
                            recentFreqs.clear()
                            recentFreqs.addLast(leapMedian)
                            smoothedFreq = leapMedian
                            onFrame(
                                AudioFrame(
                                    frequencyHz = smoothedFreq,
                                    confidence = raw.confidence,
                                    rmsDb = metrics.rmsDb,
                                    timestampMs = now,
                                )
                            )
                        } else {
                            // Hold back unconfirmed octave/multi-octave glitch without polluting median
                            onFrame(
                                AudioFrame(
                                    frequencyHz = -1f,
                                    confidence = 0f,
                                    rmsDb = metrics.rmsDb,
                                    timestampMs = now,
                                )
                            )
                        }
                        continue
                    } else {
                        pendingJumpFreqs.clear()
                    }

                    // Require 3 consistent voiced frames in vocal mode before locking from silence
                    val minOnsetFrames = if (isVocalFocused) 3 else 1
                    val onsetConsistent = if (smoothedFreq <= 0f && isVocalFocused && recentFreqs.isNotEmpty()) {
                        (abs(rawFreq - recentFreqs.last()) / recentFreqs.last()) < 0.14f
                    } else {
                        true
                    }
                    if (!onsetConsistent) {
                        recentFreqs.clear()
                        consecutiveValid = 1
                    }

                    val readyToEmit = smoothedFreq > 0f || consecutiveValid >= minOnsetFrames
                    recentFreqs.addLast(rawFreq)
                    while (recentFreqs.size > smoothing.medianWindow) {
                        recentFreqs.removeFirst()
                    }
                    val median = computeMedian(recentFreqs)

                    val relDiff = if (smoothedFreq > 0f) abs(median - smoothedFreq) / smoothedFreq else 1f
                    if (readyToEmit) {
                        smoothedFreq = when {
                            smoothedFreq <= 0f || relDiff > 0.04f -> median
                            // Vibrato-friendly faster alpha when voice moves moderately (1-4%)
                            isVocalFocused && relDiff > 0.012f -> {
                                smoothedFreq + maxOf(smoothing.alpha, 0.42f) * (median - smoothedFreq)
                            }
                            else -> smoothedFreq + smoothing.alpha * (median - smoothedFreq)
                        }

                        onFrame(
                            AudioFrame(
                                frequencyHz = smoothedFreq,
                                confidence = raw.confidence,
                                rmsDb = metrics.rmsDb,
                                timestampMs = now,
                            )
                        )
                    } else {
                        onFrame(
                            AudioFrame(
                                frequencyHz = -1f,
                                confidence = 0f,
                                rmsDb = metrics.rmsDb,
                                timestampMs = now,
                            )
                        )
                    }
                } else {
                    missedFrames++
                    consecutiveValid = 0
                    pendingJumpFreqs.clear()
                    val releaseThreshold = if (isVocalFocused) 5 else 5
                    if (missedFrames >= releaseThreshold) {
                        recentFreqs.clear()
                        smoothedFreq = -1f
                    }
                    onFrame(
                        AudioFrame(
                            frequencyHz = -1f,
                            confidence = 0f,
                            rmsDb = metrics.rmsDb,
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
