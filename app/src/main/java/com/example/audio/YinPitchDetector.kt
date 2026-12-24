package com.example.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

data class RawPitchEstimate(
    val frequencyHz: Float,
    val confidence: Float,
    val rmsDb: Float,
)

/**
 * Pure Kotlin implementation of the YIN pitch detection algorithm (de Cheveigné & Kawahara, 2002)
 * using Cumulative Mean Normalized Difference Function (CMNDF) and parabolic interpolation.
 * Excels at both monophonic musical instruments and human voice without octave jumping.
 */
class YinPitchDetector(
    private val sampleRate: Int,
    private val bufferSize: Int,
) {
    private val halfBuffer = bufferSize / 2
    private val floatBuffer = FloatArray(bufferSize)
    private val diffBuffer = FloatArray(halfBuffer)

    fun detect(
        pcm16: ShortArray,
        length: Int,
        minFreqHz: Float,
        maxFreqHz: Float,
        threshold: Float = 0.14f,
    ): RawPitchEstimate {
        val count = minOf(length, bufferSize)
        if (count < halfBuffer) {
            return RawPitchEstimate(-1f, 0f, -90f)
        }

        // Convert PCM 16-bit samples to normalized float [-1, 1] and compute RMS
        var sumSq = 0.0
        for (i in 0 until count) {
            val sample = pcm16[i] / 32768f
            floatBuffer[i] = sample
            sumSq += sample * sample
        }
        val rms = sqrt(sumSq / count).toFloat()
        val rmsDb = if (rms > 1e-6f) (20f * log10(rms)) else -90f

        if (rms < 0.004f) {
            return RawPitchEstimate(-1f, 0f, rmsDb)
        }

        // Remove DC offset for clean vocal/mic estimation
        var mean = 0f
        for (i in 0 until count) mean += floatBuffer[i]
        mean /= count
        for (i in 0 until count) floatBuffer[i] -= mean

        val maxTau = minOf((sampleRate / minFreqHz).toInt(), halfBuffer - 1)
        val minTau = maxOf((sampleRate / maxFreqHz).toInt(), 2)
        if (minTau >= maxTau) {
            return RawPitchEstimate(-1f, 0f, rmsDb)
        }

        // Step 1: Difference function
        diffBuffer[0] = 0f
        for (tau in 1..maxTau) {
            var sum = 0f
            var i = 0
            while (i < halfBuffer) {
                val delta = floatBuffer[i] - floatBuffer[i + tau]
                sum += delta * delta
                i++
            }
            diffBuffer[tau] = sum
        }

        // Step 2: Cumulative mean normalized difference function (CMNDF)
        var runningSum = 0f
        diffBuffer[0] = 1f
        for (tau in 1..maxTau) {
            runningSum += diffBuffer[tau]
            diffBuffer[tau] = if (runningSum > 1e-9f) {
                diffBuffer[tau] * tau / runningSum
            } else {
                1f
            }
        }

        // Step 3: Absolute threshold search for first dip below threshold
        var tauEstimate = -1
        var tau = minTau
        while (tau <= maxTau) {
            if (diffBuffer[tau] < threshold) {
                while (tau + 1 <= maxTau && diffBuffer[tau + 1] < diffBuffer[tau]) {
                    tau++
                }
                tauEstimate = tau
                break
            }
            tau++
        }

        // Fallback: global minimum inside allowed frequency range if slightly breathy
        if (tauEstimate == -1) {
            var bestTau = minTau
            var bestVal = diffBuffer[minTau]
            for (t in (minTau + 1)..maxTau) {
                if (diffBuffer[t] < bestVal) {
                    bestVal = diffBuffer[t]
                    bestTau = t
                }
            }
            if (bestVal < 0.35f) {
                tauEstimate = bestTau
            } else {
                return RawPitchEstimate(-1f, (1f - bestVal).coerceIn(0f, 1f), rmsDb)
            }
        }

        val confidence = (1f - diffBuffer[tauEstimate]).coerceIn(0f, 1f)

        // Step 4: Parabolic interpolation around tauEstimate for sub-cent accuracy
        val betterTau = parabolicInterpolation(diffBuffer, tauEstimate, minTau, maxTau)
        if (betterTau <= 0f) {
            return RawPitchEstimate(-1f, 0f, rmsDb)
        }

        val freq = sampleRate / betterTau
        return if (freq in minFreqHz..maxFreqHz && confidence > 0.55f) {
            RawPitchEstimate(freq, confidence, rmsDb)
        } else {
            RawPitchEstimate(-1f, confidence, rmsDb)
        }
    }

    private fun parabolicInterpolation(array: FloatArray, tau: Int, minTau: Int, maxTau: Int): Float {
        if (tau <= minTau || tau >= maxTau) return tau.toFloat()
        val s0 = array[tau - 1]
        val s1 = array[tau]
        val s2 = array[tau + 1]
        val denominator = 2f * (2f * s1 - s2 - s0)
        if (abs(denominator) < 1e-6f) return tau.toFloat()
        val shift = (s2 - s0) / denominator
        return (tau + shift.coerceIn(-1f, 1f))
    }
}
