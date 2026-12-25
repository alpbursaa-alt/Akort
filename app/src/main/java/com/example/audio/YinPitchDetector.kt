package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sqrt

data class RawPitchEstimate(
    val frequencyHz: Float,
    val confidence: Float,
    val rmsDb: Float,
)

/**
 * Enhanced pure-Kotlin YIN pitch detector tailored for both human voice and musical instruments:
 * - Supports pre-filtered float buffers (from VocalSignalProcessor) or raw PCM16 buffers
 * - Collects multiple local minima candidates in CMNDF (not just the first dip)
 * - Performs harmonic / octave-error rejection & continuity scoring against previous pitch
 * - Uses parabolic interpolation for sub-cent frequency accuracy
 */
class YinPitchDetector(
    private val sampleRate: Int,
    private val bufferSize: Int,
) {
    private val halfBuffer = bufferSize / 2
    private val floatBuffer = FloatArray(bufferSize)
    private val diffBuffer = FloatArray(halfBuffer)
    private val hannWindow = FloatArray(bufferSize) { i ->
        if (bufferSize <= 1) 1f else (0.5 * (1.0 - cos(2.0 * PI * i / (bufferSize - 1)))).toFloat()
    }

    private data class LagCandidate(
        val tau: Int,
        val cmndf: Float,
        val frequencyHz: Float,
    )

    fun detect(
        pcm16: ShortArray,
        length: Int,
        minFreqHz: Float,
        maxFreqHz: Float,
        threshold: Float = 0.14f,
        previousFreqHz: Float = -1f,
    ): RawPitchEstimate {
        val count = minOf(length, bufferSize)
        if (count < halfBuffer) {
            return RawPitchEstimate(-1f, 0f, -90f)
        }

        var sumSq = 0.0
        var mean = 0f
        for (i in 0 until count) {
            val sample = pcm16[i] / 32768f
            floatBuffer[i] = sample
            mean += sample
        }
        mean /= count
        for (i in 0 until count) {
            val centered = floatBuffer[i] - mean
            floatBuffer[i] = centered
            sumSq += centered * centered
        }
        val rms = sqrt(sumSq / count).toFloat()
        val rmsDb = if (rms > 1e-6f) (20f * log10(rms)) else -90f

        if (rms < 0.004f) {
            return RawPitchEstimate(-1f, 0f, rmsDb)
        }

        return detectFromNormalized(
            samples = floatBuffer,
            length = count,
            rmsDb = rmsDb,
            minFreqHz = minFreqHz,
            maxFreqHz = maxFreqHz,
            threshold = threshold,
            previousFreqHz = previousFreqHz,
            strictHarmonicity = false,
        )
    }

    /**
     * Detects pitch from already DC-removed and band-pass-filtered normalized audio samples.
     */
    fun detectFromNormalized(
        samples: FloatArray,
        length: Int,
        rmsDb: Float,
        minFreqHz: Float,
        maxFreqHz: Float,
        threshold: Float = 0.16f,
        previousFreqHz: Float = -1f,
        strictHarmonicity: Boolean = true,
    ): RawPitchEstimate {
        val count = minOf(length, bufferSize, samples.size)
        if (count < halfBuffer) {
            return RawPitchEstimate(-1f, 0f, rmsDb)
        }

        val maxTau = minOf((sampleRate / minFreqHz).toInt(), halfBuffer - 1)
        val minTau = maxOf((sampleRate / maxFreqHz).toInt(), 2)
        if (minTau >= maxTau) {
            return RawPitchEstimate(-1f, 0f, rmsDb)
        }

        // Step 1: Difference function (squared difference over halfBuffer window)
        diffBuffer[0] = 0f
        for (tau in 1..maxTau) {
            var sum = 0f
            var i = 0
            while (i < halfBuffer) {
                val delta = samples[i] - samples[i + tau]
                sum += delta * delta
                i++
            }
            diffBuffer[tau] = sum
        }

        // Step 2: Cumulative Mean Normalized Difference Function (CMNDF)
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

        // Step 3: Collect all significant local minima candidates inside allowed lag range
        val candidates = ArrayList<LagCandidate>(12)
        var tau = minTau + 1
        val maxSearch = maxTau - 1
        while (tau <= maxSearch) {
            val v = diffBuffer[tau]
            if (v <= diffBuffer[tau - 1] && v < diffBuffer[tau + 1] && v < 0.38f) {
                val refinedTau = parabolicInterpolation(diffBuffer, tau, minTau, maxTau)
                if (refinedTau > 0f) {
                    val freq = sampleRate / refinedTau
                    if (freq in minFreqHz..maxFreqHz) {
                        candidates.add(LagCandidate(tau, v, freq))
                    }
                }
            }
            tau++
        }

        if (candidates.isEmpty()) {
            // Fallback to single global minimum if periodic enough
            var bestTau = minTau
            var bestVal = diffBuffer[minTau]
            for (t in (minTau + 1)..maxTau) {
                if (diffBuffer[t] < bestVal) {
                    bestVal = diffBuffer[t]
                    bestTau = t
                }
            }
            val limit = if (strictHarmonicity) 0.28f else 0.34f
            if (bestVal >= limit) {
                return RawPitchEstimate(-1f, (1f - bestVal).coerceIn(0f, 1f), rmsDb)
            }
            val refined = parabolicInterpolation(diffBuffer, bestTau, minTau, maxTau)
            val freq = if (refined > 0f) sampleRate / refined else -1f
            val confidence = (1f - bestVal).coerceIn(0f, 1f)
            return if (freq in minFreqHz..maxFreqHz && confidence >= (if (strictHarmonicity) 0.72f else 0.60f)) {
                RawPitchEstimate(freq, confidence, rmsDb)
            } else {
                RawPitchEstimate(-1f, confidence, rmsDb)
            }
        }

        // Step 4: Intelligent candidate selection favoring true fundamental & avoiding 1- or 2-octave jumps
        val chosen = selectBestCandidate(
            samples = samples,
            length = count,
            candidates = candidates,
            threshold = threshold,
            previousFreqHz = previousFreqHz,
        )

        val confidence = (1f - chosen.cmndf).coerceIn(0f, 1f)
        val minConfidence = if (strictHarmonicity) 0.68f else 0.56f
        if (confidence < minConfidence) {
            return RawPitchEstimate(-1f, confidence, rmsDb)
        }

        // Refine exact lag for chosen candidate
        val betterTau = parabolicInterpolation(diffBuffer, chosen.tau, minTau, maxTau)
        val freq = if (betterTau > 0f) sampleRate / betterTau else chosen.frequencyHz

        return if (freq in minFreqHz..maxFreqHz) {
            RawPitchEstimate(freq, confidence, rmsDb)
        } else {
            RawPitchEstimate(-1f, confidence, rmsDb)
        }
    }

    /**
     * Prevents 1-octave and 2-octave-up errors when the 2nd, 3rd, or 4th harmonic is stronger than
     * the fundamental (very common in human voice), using Hann-windowed Goertzel odd-partial
     * verification plus multi-octave continuity scoring against the previous detected pitch.
     */
    private fun selectBestCandidate(
        samples: FloatArray,
        length: Int,
        candidates: List<LagCandidate>,
        threshold: Float,
        previousFreqHz: Float,
    ): LagCandidate {
        // Primary anchor: first candidate below threshold, or global best minimum
        val firstGood = candidates.firstOrNull { it.cmndf < threshold }
            ?: candidates.minByOrNull { it.cmndf }!!

        var best = firstGood
        val bestPower = goertzelPower(samples, length, best.frequencyHz).coerceAtLeast(1e-9)

        // Check longer lags in descending harmonic order (4x = 2 octaves down, 3x = twelfth, 2x = 1 octave down)
        // so locking onto a strong 4th harmonic drops cleanly all the way to the true fundamental.
        val harmonicChecks = listOf(
            4 to (3.76f..4.24f),
            3 to (2.82f..3.18f),
            2 to (1.88f..2.12f),
        )
        for ((mult, ratioRange) in harmonicChecks) {
            val subCand = candidates
                .filter { cand ->
                    val ratio = cand.tau.toFloat() / best.tau.toFloat()
                    ratio in ratioRange && cand.cmndf < 0.28f
                }
                .minByOrNull { it.cmndf }
                ?: continue

            val subStrictlyMorePeriodic = subCand.cmndf < best.cmndf - 0.015f
            val subPartialEnergy = subHarmonicOddEnergy(samples, length, subCand.frequencyHz, mult)
            val hasRealLowerHarmonicSeries = (subPartialEnergy / bestPower) >= 0.045

            if (subStrictlyMorePeriodic || hasRealLowerHarmonicSeries) {
                best = subCand
                break
            }
        }

        // Also run a secondary 2x check after stepping down once (e.g. 4x -> 2x -> 1x)
        val extraLower = candidates
            .filter { cand ->
                val ratio = cand.tau.toFloat() / best.tau.toFloat()
                ratio in 1.88f..2.12f && cand.cmndf < 0.28f
            }
            .minByOrNull { it.cmndf }
        if (extraLower != null) {
            val curPower = goertzelPower(samples, length, best.frequencyHz).coerceAtLeast(1e-9)
            val extraPartial = subHarmonicOddEnergy(samples, length, extraLower.frequencyHz, 2)
            if (extraLower.cmndf < best.cmndf - 0.015f || (extraPartial / curPower) >= 0.045) {
                best = extraLower
            }
        }

        // Rescue octave-up errors when the very first dip below threshold was noticeably noisier than
        // a much cleaner fundamental candidate elsewhere in the CMNDF curve.
        if (firstGood.cmndf > 0.04f) {
            val cleanest = candidates.minByOrNull { it.cmndf }
            if (cleanest != null && cleanest.cmndf < best.cmndf * 0.55f) {
                best = cleanest
            }
        }

        // Multi-octave & harmonic anti-jump continuity against recent stable pitch
        if (previousFreqHz > 0f) {
            val r = best.frequencyHz / previousFreqHz
            val isHarmonicJump = (r in 1.85f..2.15f) ||
                (r in 0.46f..0.54f) ||
                (r in 2.80f..3.20f) ||
                (r in 0.31f..0.36f) ||
                (r in 3.70f..4.35f) ||
                (r in 0.23f..0.27f)
            if (isHarmonicJump) {
                val continuous = candidates.minByOrNull { abs(it.frequencyHz - previousFreqHz) }
                if (continuous != null) {
                    val closeness = abs(continuous.frequencyHz - previousFreqHz) / previousFreqHz
                    if (closeness < 0.12f && continuous.cmndf <= (best.cmndf + 0.09f).coerceAtMost(0.28f)) {
                        best = continuous
                    }
                }
            }
        }

        return best
    }

    /**
     * Measures energy at partials of [subFreqHz] that are NOT integer multiples of (mult * subFreqHz).
     * A real tone at (mult * subFreqHz) has near-zero energy at these frequencies; a lower fundamental
     * whose upper harmonic happened to lock YIN has substantial energy here.
     */
    private fun subHarmonicOddEnergy(
        samples: FloatArray,
        length: Int,
        subFreqHz: Float,
        mult: Int,
    ): Double {
        val nyquistLimit = sampleRate * 0.45f
        val partials = when (mult) {
            4 -> intArrayOf(1, 2, 3, 5)
            3 -> intArrayOf(1, 2, 4)
            else -> intArrayOf(1, 3)
        }
        var total = 0.0
        for (p in partials) {
            val f = subFreqHz * p
            if (f > 20f && f < nyquistLimit) {
                total += goertzelPower(samples, length, f)
            }
        }
        return total
    }

    private fun goertzelPower(samples: FloatArray, length: Int, targetFreqHz: Float): Double {
        val n = minOf(length, hannWindow.size)
        if (n <= 4) return 0.0
        val omega = 2.0 * PI * targetFreqHz / sampleRate
        val coeff = 2.0 * cos(omega)
        var s1 = 0.0
        var s2 = 0.0
        for (i in 0 until n) {
            val windowed = samples[i] * hannWindow[i]
            val s0 = windowed + coeff * s1 - s2
            s2 = s1
            s1 = s0
        }
        val power = s1 * s1 + s2 * s2 - coeff * s1 * s2
        return if (power > 0.0) power else 0.0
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
