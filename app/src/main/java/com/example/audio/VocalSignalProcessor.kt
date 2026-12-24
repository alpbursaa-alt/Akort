package com.example.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin Biquad filter (Transposed Direct Form II) for clean, stable audio preprocessing.
 */
class BiquadFilter(
    private var b0: Double = 1.0,
    private var b1: Double = 0.0,
    private var b2: Double = 0.0,
    private var a1: Double = 0.0,
    private var a2: Double = 0.0,
) {
    private var z1 = 0.0
    private var z2 = 0.0

    fun process(input: Float): Float {
        val x = input.toDouble()
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y.toFloat()
    }

    fun reset() {
        z1 = 0.0
        z2 = 0.0
    }

    companion object {
        fun highPass(sampleRate: Int, cutoffHz: Double, q: Double = 0.7071): BiquadFilter {
            val omega = 2.0 * PI * cutoffHz / sampleRate
            val sinW = sin(omega)
            val cosW = cos(omega)
            val alpha = sinW / (2.0 * q)
            val a0 = 1.0 + alpha
            return BiquadFilter(
                b0 = ((1.0 + cosW) / 2.0) / a0,
                b1 = (-(1.0 + cosW)) / a0,
                b2 = ((1.0 + cosW) / 2.0) / a0,
                a1 = (-2.0 * cosW) / a0,
                a2 = (1.0 - alpha) / a0,
            )
        }

        fun lowPass(sampleRate: Int, cutoffHz: Double, q: Double = 0.7071): BiquadFilter {
            val omega = 2.0 * PI * cutoffHz / sampleRate
            val sinW = sin(omega)
            val cosW = cos(omega)
            val alpha = sinW / (2.0 * q)
            val a0 = 1.0 + alpha
            return BiquadFilter(
                b0 = ((1.0 - cosW) / 2.0) / a0,
                b1 = (1.0 - cosW) / a0,
                b2 = ((1.0 - cosW) / 2.0) / a0,
                a1 = (-2.0 * cosW) / a0,
                a2 = (1.0 - alpha) / a0,
            )
        }
    }
}

data class SignalMetrics(
    val rms: Float,
    val rmsDb: Float,
    val zeroCrossingRate: Float,
    val isSpeechLikeNoise: Boolean,
    val isAboveDynamicGate: Boolean,
)

/**
 * Preprocessing chain optimized for human voice & acoustic instruments:
 * - DC offset removal
 * - 2nd-order Butterworth band-pass filtering (high-pass kills rumble, low-pass kills hiss/sibilance)
 * - Zero-Crossing Rate (ZCR) check to reject breath, wind, and unvoiced consonants ("s", "f", "sh")
 * - Adaptive ambient noise floor tracking
 */
class VocalSignalProcessor(
    private val sampleRate: Int,
) {
    private var highPass = BiquadFilter.highPass(sampleRate, 70.0)
    private var lowPass = BiquadFilter.lowPass(sampleRate, 1250.0)
    private var activeVocalBand = true

    // Adaptive ambient noise floor in dBFS
    private var noiseFloorDb = -66f
    private var initializedNoiseFloor = false

    fun configureBand(isVocalFocused: Boolean) {
        if (activeVocalBand == isVocalFocused) return
        activeVocalBand = isVocalFocused
        if (isVocalFocused) {
            highPass = BiquadFilter.highPass(sampleRate, 70.0)
            lowPass = BiquadFilter.lowPass(sampleRate, 1250.0)
        } else {
            highPass = BiquadFilter.highPass(sampleRate, 48.0)
            lowPass = BiquadFilter.lowPass(sampleRate, 1650.0)
        }
    }

    fun reset() {
        highPass.reset()
        lowPass.reset()
        noiseFloorDb = -66f
        initializedNoiseFloor = false
    }

    /**
     * Converts raw PCM 16-bit samples into DC-removed, band-passed normalized floats
     * and computes VAD / noise floor metrics.
     */
    fun preprocess(
        pcm16: ShortArray,
        length: Int,
        outBuffer: FloatArray,
        baseGateDb: Float,
        isVocalFocused: Boolean,
    ): SignalMetrics {
        configureBand(isVocalFocused)
        val count = minOf(length, outBuffer.size)
        if (count == 0) {
            return SignalMetrics(0f, -90f, 0f, isSpeechLikeNoise = true, isAboveDynamicGate = false)
        }

        // Compute raw DC mean and ZCR (on raw samples so sibilance / breath "s/sh/f" is visible!)
        var rawMean = 0f
        var rawZeroCrossings = 0
        var prevRaw = pcm16[0] / 32768f
        rawMean += prevRaw
        for (i in 1 until count) {
            val s = pcm16[i] / 32768f
            rawMean += s
            if ((prevRaw >= 0f && s < 0f) || (prevRaw < 0f && s >= 0f)) {
                rawZeroCrossings++
            }
            prevRaw = s
        }
        rawMean /= count
        val rawZcr = rawZeroCrossings.toFloat() / count

        // Run DC removal + band-pass filter fresh on the window for zero state leakage across overlapping hops
        highPass.reset()
        lowPass.reset()
        var sumSq = 0.0
        for (i in 0 until count) {
            val centered = (pcm16[i] / 32768f) - rawMean
            val filtered = lowPass.process(highPass.process(centered))
            outBuffer[i] = filtered
            sumSq += filtered * filtered
        }

        val rms = sqrt(sumSq / count).toFloat()
        val rmsDb = if (rms > 1e-6f) (20f * log10(rms)) else -90f

        // Update adaptive noise floor slowly during quieter frames
        if (!initializedNoiseFloor) {
            noiseFloorDb = rmsDb.coerceIn(-78f, -45f)
            initializedNoiseFloor = true
        } else if (rmsDb < noiseFloorDb + 5f) {
            noiseFloorDb += 0.08f * (rmsDb.coerceIn(-82f, -38f) - noiseFloorDb)
        } else if (rmsDb < noiseFloorDb + 12f) {
            // Very slow upward drift if room ambience rises steadily
            noiseFloorDb += 0.008f * (rmsDb - noiseFloorDb)
        }

        // Dynamic gate sits slightly above tracked room noise floor, bounded by user sensitivity
        val dynamicGateDb = maxOf(baseGateDb, noiseFloorDb + if (isVocalFocused) 9f else 7f)
            .coerceAtMost(-22f)

        // High raw zero-crossing rate indicates unvoiced fricatives (s, ş, f, h) or breathy hiss
        val maxAllowedZcr = if (isVocalFocused) 0.16f else 0.24f
        val isBreathOrSibilance = rawZcr > maxAllowedZcr

        return SignalMetrics(
            rms = rms,
            rmsDb = rmsDb,
            zeroCrossingRate = rawZcr,
            isSpeechLikeNoise = isBreathOrSibilance,
            isAboveDynamicGate = rmsDb >= dynamicGateDb && rms >= 0.0045f,
        )
    }
}
