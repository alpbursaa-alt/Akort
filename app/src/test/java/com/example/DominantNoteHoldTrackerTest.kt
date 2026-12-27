package com.example

import com.example.audio.DominantNoteHoldTracker
import com.example.audio.MusicTheory
import com.example.audio.PitchHistoryPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class DominantNoteHoldTrackerTest {

    @Test
    fun tracker_ignoresBriefOrnamentAndHoldsDominantNote() {
        // 1.0s on A4 (69), 0.2s passing ornament on B4 (71), 0.8s back on A4 (69)
        val midis = List(10) { 69 } + List(2) { 71 } + List(8) { 69 }
        val points = buildPoints(midis, stepSec = 0.1f)
        val series = DominantNoteHoldTracker.computeSeries(
            points = points,
            holdSeconds = 2,
            sessionElapsedSec = points.last().elapsedSec,
            a4Hz = 440f,
        )

        val summary = series.latestSummary
        assertNotNull(summary)
        assertEquals(69, summary!!.note.midiNumber)
        assertEquals(2, summary.holdSeconds)
        assertTrue("Dominant share should be >= 85%, got ${summary.sharePercent}", summary.sharePercent >= 85)
        // Ensure zero points in the output ever jumped to the brief B4 (71) ornament
        assertTrue(
            "Brief 0.2s ornament must never take over the dominant plateau",
            series.points.all { !it.hasData || it.dominantMidi == 69 },
        )
    }

    @Test
    fun tracker_switchesCleanlyAfterSustainedNewNoteAndRespectsWindowDuration() {
        // 2.0s on A4 (69), then 1.3s on D5 (74)
        val midis = List(20) { 69 } + List(13) { 74 }
        val points = buildPoints(midis, stepSec = 0.1f)
        val lastSec = points.last().elapsedSec

        // With 1s window: last 1s is 100% D5 (74)
        val series1s = DominantNoteHoldTracker.computeSeries(points, 1, lastSec, 440f)
        assertEquals(74, series1s.latestSummary!!.note.midiNumber)
        assertEquals(100, series1s.latestSummary!!.sharePercent)

        // With 2s window: D5 has 1.3s vs A4 0.7s -> cleanly switched to D5 (74)
        val series2s = DominantNoteHoldTracker.computeSeries(points, 2, lastSec, 440f)
        assertEquals(74, series2s.latestSummary!!.note.midiNumber)
        assertTrue(series2s.latestSummary!!.sharePercent in 60..70)

        // With 3s window: A4 still has 1.7s vs D5 1.3s -> stays anchored on A4 (69)
        val series3s = DominantNoteHoldTracker.computeSeries(points, 3, lastSec, 440f)
        assertEquals(69, series3s.latestSummary!!.note.midiNumber)
    }

    @Test
    fun tracker_hysteresisPreventsFlipOnNearTie() {
        // 1.0s on C4 (60), then 1.05s on E4 (64) — inside 2s window E4 is only ~5% ahead (< 12% margin)
        val midis = List(10) { 60 } + List(10) { 64 }
        val points = buildPoints(midis, stepSec = 0.1f)
        val series = DominantNoteHoldTracker.computeSeries(
            points = points,
            holdSeconds = 2,
            sessionElapsedSec = points.last().elapsedSec,
            a4Hz = 440f,
        )
        assertEquals(
            "Near 50/50 split must stay on C4 due to hysteresis margin",
            60,
            series.latestSummary!!.note.midiNumber,
        )
    }

    @Test
    fun tracker_clearsSummaryAfterFullWindowOfSilence() {
        val points = buildPoints(List(10) { 69 }, stepSec = 0.1f)
        // Session clock moved 3.5s past the last voiced note (outside 2s window)
        val series = DominantNoteHoldTracker.computeSeries(
            points = points,
            holdSeconds = 2,
            sessionElapsedSec = points.last().elapsedSec + 3.5f,
            a4Hz = 440f,
        )
        assertNull(series.latestSummary)
    }

    private fun buildPoints(midis: List<Int>, stepSec: Float): List<PitchHistoryPoint> {
        var t = 0f
        return midis.map { midi ->
            val pt = PitchHistoryPoint(
                timestampMs = (t * 1000f).roundToInt().toLong(),
                elapsedSec = t,
                continuousMidi = midi.toFloat(),
                frequencyHz = MusicTheory.frequencyFromMidi(midi, 440f),
                centsDeviation = 0f,
                isVoiced = true,
                snappedMidi = midi,
            )
            t += stepSec
            pt
        }
    }
}
