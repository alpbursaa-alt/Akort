package com.example.audio

import kotlin.math.roundToInt

data class DominantHoldPoint(
    val elapsedSec: Float,
    val dominantMidi: Int,
    val sharePercent: Int,
    val hasData: Boolean,
)

data class DominantHoldSummary(
    val note: NoteInfo,
    val avgFrequencyHz: Float,
    val avgCentsDeviation: Float,
    val sharePercent: Int,
    val holdSeconds: Int,
)

data class DominantHoldSeries(
    val points: List<DominantHoldPoint> = emptyList(),
    val latestSummary: DominantHoldSummary? = null,
)

/**
 * Computes the longest-held (dominant) note over a trailing [holdSeconds] rolling window
 * using an O(n) two-pointer duration histogram with light hysteresis so brief ornaments
 * and micro pitch swings do not cause the displayed note to flutter.
 */
object DominantNoteHoldTracker {
    const val DEFAULT_HOLD_SECONDS = 2
    const val SWITCH_MARGIN_RATIO = 0.12f
    val SUPPORTED_SECONDS = listOf(1, 2, 3)

    fun computeSeries(
        points: List<PitchHistoryPoint>,
        holdSeconds: Int,
        sessionElapsedSec: Float,
        a4Hz: Float,
    ): DominantHoldSeries {
        if (points.isEmpty()) return DominantHoldSeries()
        val windowSec = holdSeconds.coerceIn(1, 3).toFloat()

        // Precompute duration weight (dt) for each voiced sample
        val dts = FloatArray(points.size)
        val midis = IntArray(points.size) { -1 }
        var prevVoicedSec = -1f
        for (i in points.indices) {
            val pt = points[i]
            if (pt.isVoiced && pt.frequencyHz > 0f) {
                val dt = if (prevVoicedSec >= 0f) {
                    val raw = pt.elapsedSec - prevVoicedSec
                    if (raw > 0.45f) 0.08f else raw.coerceIn(0.025f, 0.20f)
                } else {
                    0.08f
                }
                dts[i] = dt
                midis[i] = pt.snappedMidi ?: pt.continuousMidi.roundToInt()
                prevVoicedSec = pt.elapsedSec
            }
        }

        val weights = HashMap<Int, Float>()
        var totalWeight = 0f
        var left = 0
        var heldMidi: Int? = null
        val output = ArrayList<DominantHoldPoint>(points.size)

        for (i in points.indices) {
            val t = points[i].elapsedSec

            // Add right sample
            val rightMidi = midis[i]
            if (rightMidi >= 0) {
                val w = dts[i]
                weights[rightMidi] = (weights[rightMidi] ?: 0f) + w
                totalWeight += w
            }

            // Expire left samples outside [t - windowSec .. t]
            while (left <= i && (t - points[left].elapsedSec) > windowSec) {
                val leftMidi = midis[left]
                if (leftMidi >= 0) {
                    val w = dts[left]
                    val remaining = (weights[leftMidi] ?: 0f) - w
                    if (remaining <= 0.0005f) {
                        weights.remove(leftMidi)
                    } else {
                        weights[leftMidi] = remaining
                    }
                    totalWeight = (totalWeight - w).coerceAtLeast(0f)
                }
                left++
            }

            if (totalWeight <= 0.005f || weights.isEmpty()) {
                heldMidi = null
                output.add(DominantHoldPoint(t, -1, 0, hasData = false))
                continue
            }

            // Identify longest-held note inside the trailing window
            var bestMidi = -1
            var bestWeight = -1f
            for ((m, w) in weights) {
                if (w > bestWeight) {
                    bestWeight = w
                    bestMidi = m
                }
            }

            val currentHeld = heldMidi
            val currentHeldWeight = if (currentHeld != null) weights[currentHeld] ?: 0f else 0f
            val shouldSwitch = currentHeld == null ||
                currentHeldWeight <= 0.0005f ||
                (bestMidi != currentHeld && bestWeight >= currentHeldWeight + totalWeight * SWITCH_MARGIN_RATIO)

            if (shouldSwitch) {
                heldMidi = bestMidi
            }

            val finalMidi = heldMidi ?: bestMidi
            val finalWeight = weights[finalMidi] ?: bestWeight
            val sharePct = ((finalWeight / totalWeight) * 100f).roundToInt().coerceIn(1, 100)

            output.add(
                DominantHoldPoint(
                    elapsedSec = t,
                    dominantMidi = finalMidi,
                    sharePercent = sharePct,
                    hasData = true,
                ),
            )
        }

        // Build drift-free summary for the latest trailing window [endSec - windowSec .. endSec]
        val endSec = maxOf(sessionElapsedSec, points.last().elapsedSec)
        val startSec = (endSec - windowSec).coerceAtLeast(0f)
        val tailWeights = HashMap<Int, Float>()
        var tailTotal = 0f
        for (i in points.indices.reversed()) {
            val pt = points[i]
            if (pt.elapsedSec < startSec) break
            if (pt.elapsedSec <= endSec && midis[i] >= 0) {
                val m = midis[i]
                tailWeights[m] = (tailWeights[m] ?: 0f) + dts[i]
                tailTotal += dts[i]
            }
        }

        val summary = if (tailTotal > 0.01f && tailWeights.isNotEmpty()) {
            val topTailEntry = tailWeights.maxByOrNull { it.value }!!
            val latestHeldMidi = output.lastOrNull { it.hasData }?.dominantMidi
            val winnerMidi = if (
                latestHeldMidi != null &&
                latestHeldMidi in tailWeights &&
                topTailEntry.value < (tailWeights[latestHeldMidi] ?: 0f) + tailTotal * SWITCH_MARGIN_RATIO
            ) {
                latestHeldMidi
            } else {
                topTailEntry.key
            }
            val winnerWeight = tailWeights[winnerMidi] ?: topTailEntry.value
            val sharePct = ((winnerWeight / tailTotal) * 100f).roundToInt().coerceIn(1, 100)

            var freqSum = 0.0
            var centsSum = 0.0
            var count = 0
            for (i in points.indices.reversed()) {
                val pt = points[i]
                if (pt.elapsedSec < startSec) break
                if (pt.elapsedSec <= endSec && midis[i] == winnerMidi) {
                    freqSum += pt.frequencyHz
                    centsSum += pt.centsDeviation
                    count++
                }
            }
            val noteInfo = MusicTheory.noteInfoFromMidi(winnerMidi, a4Hz)
            val avgFreq = if (count > 0) (freqSum / count).toFloat() else noteInfo.frequencyHz
            val avgCents = if (count > 0) (centsSum / count).toFloat() else 0f

            DominantHoldSummary(
                note = noteInfo,
                avgFrequencyHz = avgFreq,
                avgCentsDeviation = avgCents,
                sharePercent = sharePct,
                holdSeconds = holdSeconds.coerceIn(1, 3),
            )
        } else {
            null
        }

        return DominantHoldSeries(points = output, latestSummary = summary)
    }
}
