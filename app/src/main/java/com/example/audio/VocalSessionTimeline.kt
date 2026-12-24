package com.example.audio

import kotlin.math.abs

enum class AccuracyBand {
    IN_TUNE,
    NEAR,
    OFF,
}

data class PitchHistoryPoint(
    val timestampMs: Long,
    val elapsedSec: Float,
    val continuousMidi: Float,
    val frequencyHz: Float,
    val centsDeviation: Float,
    val isVoiced: Boolean,
    val snappedMidi: Int? = null,
)

data class SecondNoteBucket(
    val secondIndex: Int,
    val dominantNote: NoteInfo,
    val avgFrequencyHz: Float,
    val avgCentsDeviation: Float,
    val sampleCount: Int,
    val accuracyBand: AccuracyBand,
    val isSnapped: Boolean = false,
)

object VocalSessionTimeline {
    const val MAX_HISTORY_SECONDS = 60f
    const val MAX_POINTS = 720

    /**
     * Groups voiced pitch samples inside a rolling 60-second session window into
     * 1-second buckets summarizing the dominant note, average Hz, and accuracy band.
     */
    fun buildSecondBuckets(
        points: List<PitchHistoryPoint>,
        a4Hz: Float,
        toleranceCents: Float,
        snapDisplayEnabled: Boolean = false,
    ): List<SecondNoteBucket> {
        val voiced = points.filter { it.isVoiced && it.frequencyHz > 0f }
        if (voiced.isEmpty()) return emptyList()

        return voiced
            .groupBy { it.elapsedSec.toInt().coerceAtLeast(0) }
            .entries
            .sortedByDescending { it.key }
            .map { (secondIdx, samples) ->
                val dominantMidi = samples
                    .groupingBy { pt ->
                        if (snapDisplayEnabled && pt.snappedMidi != null) {
                            pt.snappedMidi
                        } else {
                            kotlin.math.round(pt.continuousMidi).toInt()
                        }
                    }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
                    ?: kotlin.math.round(samples.last().continuousMidi).toInt()

                val dominantSamples = samples.filter { pt ->
                    val m = if (snapDisplayEnabled && pt.snappedMidi != null) {
                        pt.snappedMidi
                    } else {
                        kotlin.math.round(pt.continuousMidi).toInt()
                    }
                    m == dominantMidi
                }.ifEmpty { samples }

                val avgFreq = dominantSamples.map { it.frequencyHz }.average().toFloat()
                val avgCents = dominantSamples.map { it.centsDeviation }.average().toFloat()
                val hasSnapped = snapDisplayEnabled && dominantSamples.any { it.snappedMidi != null }
                val band = when {
                    hasSnapped || abs(avgCents) <= toleranceCents -> AccuracyBand.IN_TUNE
                    abs(avgCents) <= 18f -> AccuracyBand.NEAR
                    else -> AccuracyBand.OFF
                }

                SecondNoteBucket(
                    secondIndex = secondIdx,
                    dominantNote = MusicTheory.noteInfoFromMidi(dominantMidi, a4Hz),
                    avgFrequencyHz = avgFreq,
                    avgCentsDeviation = avgCents,
                    sampleCount = samples.size,
                    accuracyBand = band,
                    isSnapped = hasSnapped,
                )
            }
    }

    /**
     * Keeps only the latest rolling window (default 60s) and caps point density
     * so Canvas rendering stays smooth at 60 FPS even during long sessions.
     */
    fun trimAndCap(
        points: List<PitchHistoryPoint>,
        nowElapsedSec: Float,
        windowSec: Float = MAX_HISTORY_SECONDS,
        maxPoints: Int = MAX_POINTS,
    ): List<PitchHistoryPoint> {
        val cutoff = (nowElapsedSec - windowSec).coerceAtLeast(0f)
        val filtered = points.filter { it.elapsedSec >= cutoff }
        if (filtered.size <= maxPoints) return filtered

        // Uniform decimation preserving first & latest samples
        val step = filtered.size.toFloat() / maxPoints
        return List(maxPoints) { idx ->
            val srcIdx = if (idx == maxPoints - 1) {
                filtered.lastIndex
            } else {
                (idx * step).toInt().coerceIn(0, filtered.lastIndex)
            }
            filtered[srcIdx]
        }
    }

    fun formatTimestamp(seconds: Int): String {
        val clamped = seconds.coerceAtLeast(0)
        val mins = clamped / 60
        val secs = clamped % 60
        return "%02d:%02d".format(mins, secs)
    }

    fun formatTimestampDecimal(seconds: Float): String {
        val clamped = seconds.coerceAtLeast(0f)
        val totalTenths = (clamped * 10f).toInt()
        val mins = totalTenths / 600
        val secs = (totalTenths % 600) / 10
        val tenths = totalTenths % 10
        return "%02d:%02d.%d".format(mins, secs, tenths)
    }
}
