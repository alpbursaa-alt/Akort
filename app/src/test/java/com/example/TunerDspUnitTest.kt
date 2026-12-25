package com.example

import com.example.audio.AccuracyBand
import com.example.audio.InstrumentId
import com.example.audio.MusicTheory
import com.example.audio.PitchHistoryPoint
import com.example.audio.VocalNoteSnapper
import com.example.audio.VocalSessionTimeline
import com.example.audio.VocalSignalProcessor
import com.example.audio.VocalSnapStrength
import com.example.audio.YinPitchDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

class TunerDspUnitTest {

    @Test
    fun musicTheory_dualNotationAndFrequency() {
        val a4 = MusicTheory.noteInfoFromMidi(69, 440f)
        assertEquals("A4", a4.internationalFull)
        assertEquals("La4", a4.solfegeFull)
        assertEquals(440f, a4.frequencyHz, 0.01f)

        val c4 = MusicTheory.noteInfoFromMidi(60, 440f)
        assertEquals("C4", c4.internationalFull)
        assertEquals("Do4", c4.solfegeFull)
        assertEquals(261.63f, c4.frequencyHz, 0.05f)
    }

    @Test
    fun yinDetector_detectsGuitarLowE2AndConcertA4AndBaglama() {
        val sampleRate = 44100
        val bufferSize = 4096
        val detector = YinPitchDetector(sampleRate, bufferSize)

        val a4Samples = synthesizeHarmonicTone(440f, sampleRate, bufferSize)
        val a4Est = detector.detect(a4Samples, bufferSize, 55f, 1400f, 0.16f)
        assertTrue("Expected confident A4 detection, got $a4Est", abs(a4Est.frequencyHz - 440f) < 1.5f)

        val e2Samples = synthesizeHarmonicTone(82.41f, sampleRate, bufferSize)
        val e2Est = detector.detect(e2Samples, bufferSize, 55f, 1400f, 0.16f)
        assertTrue("Expected accurate low E2 detection, got $e2Est", abs(e2Est.frequencyHz - 82.41f) < 1.0f)

        val baglamaReSamples = synthesizeHarmonicTone(293.66f, sampleRate, bufferSize)
        val reEst = detector.detect(baglamaReSamples, bufferSize, 130f, 750f, 0.16f)
        val analyzed = MusicTheory.analyzeFrequency(
            frequencyHz = reEst.frequencyHz,
            confidence = reEst.confidence,
            rmsDb = reEst.rmsDb,
            a4Hz = 440f,
            preset = MusicTheory.presetById(InstrumentId.BAGLAMA_SHORT),
        )
        assertEquals("D4", analyzed.note.internationalFull)
        assertEquals("Re4", analyzed.note.solfegeFull)
        assertTrue("Cents should be near zero: ${analyzed.centsDeviation}", abs(analyzed.centsDeviation) < 5f)
    }

    @Test
    fun vocalPipeline_rejectsBreathAndWhiteNoise() {
        val sampleRate = 44100
        val bufferSize = 4096
        val processor = VocalSignalProcessor(sampleRate)
        val filtered = FloatArray(bufferSize)
        val random = Random(42)
        val whiteNoise = ShortArray(bufferSize) {
            ((random.nextFloat() * 2f - 1f) * 8000f).toInt().toShort()
        }

        val metrics = processor.preprocess(
            pcm16 = whiteNoise,
            length = bufferSize,
            outBuffer = filtered,
            baseGateDb = -52f,
            isVocalFocused = true,
        )
        assertTrue("High-ZCR white noise must be flagged as speech-like noise", metrics.isSpeechLikeNoise)

        val detector = YinPitchDetector(sampleRate, bufferSize)
        val estimate = detector.detectFromNormalized(
            samples = filtered,
            length = bufferSize,
            rmsDb = metrics.rmsDb,
            minFreqHz = 65f,
            maxFreqHz = 1150f,
            threshold = 0.16f,
            strictHarmonicity = true,
        )
        assertTrue("White noise must not produce a valid pitch, got $estimate", estimate.frequencyHz < 0f)
    }

    @Test
    fun vocalPipeline_preventsOctaveJumpOnStrongSecondHarmonicAndCoversVocalRange() {
        val sampleRate = 44100
        val bufferSize = 4096
        val processor = VocalSignalProcessor(sampleRate)
        val detector = YinPitchDetector(sampleRate, bufferSize)
        val filtered = FloatArray(bufferSize)

        // Male C3 (130.81 Hz) where 2nd harmonic (261.63 Hz) is STRONGER than fundamental
        val strongHarmonicVoice = ShortArray(bufferSize) { i ->
            val t = i.toDouble() / sampleRate
            val value = 0.40 * sin(2.0 * PI * 130.81 * t) +
                0.70 * sin(2.0 * PI * 261.62 * t) +
                0.25 * sin(2.0 * PI * 392.43 * t)
            (value * 14000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        val m1 = processor.preprocess(strongHarmonicVoice, bufferSize, filtered, -52f, isVocalFocused = true)
        assertFalse("Clean voiced signal should not be rejected as noise", m1.isSpeechLikeNoise)
        val e1 = detector.detectFromNormalized(filtered, bufferSize, m1.rmsDb, 65f, 1150f, 0.16f, previousFreqHz = -1f)
        assertTrue("Expected fundamental ~130.8 Hz without octave jump, got $e1", abs(e1.frequencyHz - 130.81f) < 2.0f)

        // Male baritone A2 (110 Hz)
        val baritone = synthesizeHarmonicTone(110f, sampleRate, bufferSize)
        val m2 = processor.preprocess(baritone, bufferSize, filtered, -52f, isVocalFocused = true)
        val e2 = detector.detectFromNormalized(filtered, bufferSize, m2.rmsDb, 65f, 1150f, 0.16f)
        assertTrue("Expected baritone A2 ~110 Hz, got $e2", abs(e2.frequencyHz - 110f) < 1.5f)

        // Female soprano D5 (587.33 Hz)
        val soprano = synthesizeHarmonicTone(587.33f, sampleRate, bufferSize)
        val m3 = processor.preprocess(soprano, bufferSize, filtered, -52f, isVocalFocused = true)
        val e3 = detector.detectFromNormalized(filtered, bufferSize, m3.rmsDb, 65f, 1150f, 0.16f)
        assertTrue("Expected soprano D5 ~587.33 Hz, got $e3", abs(e3.frequencyHz - 587.33f) < 3.0f)
    }

    @Test
    fun vocalSessionTimeline_groupsPerSecondBucketsAccurately() {
        val points = listOf(
            PitchHistoryPoint(1000L, 1.1f, 69.02f, 440.5f, 2f, true),
            PitchHistoryPoint(1200L, 1.3f, 69.00f, 440.0f, 0f, true),
            PitchHistoryPoint(1500L, 1.6f, 69.03f, 440.8f, 3f, true),
            PitchHistoryPoint(2100L, 2.2f, 60.12f, 263.4f, 12f, true),
            PitchHistoryPoint(2500L, 2.6f, 60.14f, 263.8f, 14f, true),
            PitchHistoryPoint(3000L, 3.0f, 60.14f, 0f, 0f, false),
        )
        val buckets = VocalSessionTimeline.buildSecondBuckets(points, 440f, 5f)
        assertEquals(2, buckets.size)

        // Newest second first (second 2 then second 1)
        val sec2 = buckets[0]
        assertEquals(2, sec2.secondIndex)
        assertEquals("C4", sec2.dominantNote.internationalFull)
        assertEquals("Do4", sec2.dominantNote.solfegeFull)
        assertEquals(AccuracyBand.NEAR, sec2.accuracyBand)

        val sec1 = buckets[1]
        assertEquals(1, sec1.secondIndex)
        assertEquals("A4", sec1.dominantNote.internationalFull)
        assertEquals("La4", sec1.dominantNote.solfegeFull)
        assertEquals(AccuracyBand.IN_TUNE, sec1.accuracyBand)
        assertEquals("01:05", VocalSessionTimeline.formatTimestamp(65))
    }

    @Test
    fun vocalNoteSnapper_balancedLocksAcrossVibratoSwings() {
        val snapper = VocalNoteSnapper()
        // Normal vibrato oscillating ±30 cents around A4 (MIDI 69)
        val vibratoSequence = listOf(69.00f, 69.28f, 68.70f, 69.30f, 68.72f, 69.05f)
        for (midi in vibratoSequence) {
            val result = snapper.process(midi, VocalSnapStrength.BALANCED)
            assertEquals("Expected lock on A4 (69) for $midi", 69, result.targetMidi)
            assertTrue("Expected snapped=true for $midi", result.isSnapped)
        }
        // Swing past 50¢ but within BALANCED hysteresis (50 + 18 = 68¢) stays locked on 69
        val wideSwing = snapper.process(69.62f, VocalSnapStrength.BALANCED)
        assertEquals(69, wideSwing.targetMidi)
        assertTrue(wideSwing.isSnapped)
    }

    @Test
    fun vocalNoteSnapper_transitionsCleanlyToNewNoteAndLargeJump() {
        val snapper = VocalNoteSnapper()
        // Lock onto A4 (69)
        val initial = snapper.process(69.0f, VocalSnapStrength.BALANCED)
        assertEquals(69, initial.targetMidi)
        assertTrue(initial.isSnapped)

        // Neighboring semitone move (A4 -> A#4 / 70) outside hysteresis (68¢) requires 2 hold frames
        val moveFrame1 = snapper.process(69.85f, VocalSnapStrength.BALANCED)
        assertEquals("First frame into neighbor should hold latch to avoid flutter", 69, moveFrame1.targetMidi)
        val moveFrame2 = snapper.process(69.92f, VocalSnapStrength.BALANCED)
        assertEquals("Second consecutive frame should switch to A#4 (70)", 70, moveFrame2.targetMidi)
        assertTrue(moveFrame2.isSnapped)

        // Large jump (> 125¢) from A#4 (70) to B4/C5 region switches immediately (e.g., A4 -> B4 = +200¢)
        val jump = snapper.process(72.02f, VocalSnapStrength.BALANCED)
        assertEquals("Large jump should switch immediately", 72, jump.targetMidi)
        assertTrue(jump.isSnapped)
    }

    @Test
    fun vocalNoteSnapper_softVsStrongThresholdDifferences() {
        val softSnapper = VocalNoteSnapper()
        val softOutOfWindow = softSnapper.process(69.30f, VocalSnapStrength.SOFT)
        assertFalse("SOFT (22¢ window) should not initially snap +30¢", softOutOfWindow.isSnapped)
        assertEquals(69, softOutOfWindow.targetMidi)

        val strongSnapper = VocalNoteSnapper()
        val strongInWindow = strongSnapper.process(69.30f, VocalSnapStrength.STRONG)
        assertTrue("STRONG (50¢ window) should immediately snap +30¢", strongInWindow.isSnapped)
        assertEquals(69, strongInWindow.targetMidi)

        // STRONG requires 3 hold frames to switch to neighbor outside 50+26=76¢ hysteresis
        val h1 = strongSnapper.process(69.90f, VocalSnapStrength.STRONG)
        val h2 = strongSnapper.process(69.92f, VocalSnapStrength.STRONG)
        val h3 = strongSnapper.process(69.95f, VocalSnapStrength.STRONG)
        assertEquals(69, h1.targetMidi)
        assertEquals(69, h2.targetMidi)
        assertEquals(70, h3.targetMidi)
        assertTrue(h3.isSnapped)
    }

    @Test
    fun vocalSessionTimeline_snapDisplayMarksInTuneWhilePreservingRawCents() {
        val points = listOf(
            PitchHistoryPoint(1000L, 1.1f, 69.25f, 446.4f, 25f, true, snappedMidi = 69),
            PitchHistoryPoint(1300L, 1.4f, 68.75f, 433.7f, -25f, true, snappedMidi = 69),
            PitchHistoryPoint(1600L, 1.7f, 69.16f, 444.1f, 16f, true, snappedMidi = 69),
        )
        val snappedBuckets = VocalSessionTimeline.buildSecondBuckets(
            points = points,
            a4Hz = 440f,
            toleranceCents = 5f,
            snapDisplayEnabled = true,
        )
        assertEquals(1, snappedBuckets.size)
        val bucket = snappedBuckets[0]
        assertEquals("A4", bucket.dominantNote.internationalFull)
        assertTrue(bucket.isSnapped)
        assertEquals(AccuracyBand.IN_TUNE, bucket.accuracyBand)
        // Average raw cents = (25 - 25 + 16) / 3 = 5.33¢ preserved for display
        assertEquals(5.33f, bucket.avgCentsDeviation, 0.1f)
    }

    @Test
    fun yinDetector_recoversFundamentalWhenFourthHarmonicDominates() {
        val sampleRate = 44100
        val bufferSize = 4096
        val processor = VocalSignalProcessor(sampleRate)
        val detector = YinPitchDetector(sampleRate, bufferSize)
        val filtered = FloatArray(bufferSize)

        // Male A2 (110 Hz) where the 4th harmonic (440 Hz, 2 octaves up!) is the loudest component
        val strongFourthHarmonicVoice = ShortArray(bufferSize) { i ->
            val t = i.toDouble() / sampleRate
            val value = 0.20 * sin(2.0 * PI * 110.0 * t) +
                0.35 * sin(2.0 * PI * 220.0 * t) +
                0.45 * sin(2.0 * PI * 330.0 * t) +
                0.90 * sin(2.0 * PI * 440.0 * t)
            (value * 11000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        val metrics = processor.preprocess(strongFourthHarmonicVoice, bufferSize, filtered, -52f, isVocalFocused = true)
        val estimate = detector.detectFromNormalized(
            samples = filtered,
            length = bufferSize,
            rmsDb = metrics.rmsDb,
            minFreqHz = 65f,
            maxFreqHz = 1150f,
            threshold = 0.16f,
        )
        assertTrue(
            "Expected fundamental A2 ~110 Hz instead of 2-octave-high 440 Hz, got $estimate",
            abs(estimate.frequencyHz - 110f) < 2.0f,
        )

        // With previous pitch already anchored near 110 Hz, continuity must keep it locked on A2
        val weakFundamentalVoice = ShortArray(bufferSize) { i ->
            val t = i.toDouble() / sampleRate
            val value = 0.18 * sin(2.0 * PI * 110.0 * t) +
                0.55 * sin(2.0 * PI * 220.0 * t) +
                0.85 * sin(2.0 * PI * 440.0 * t)
            (value * 11000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        val m2 = processor.preprocess(weakFundamentalVoice, bufferSize, filtered, -52f, isVocalFocused = true)
        val e2 = detector.detectFromNormalized(
            samples = filtered,
            length = bufferSize,
            rmsDb = m2.rmsDb,
            minFreqHz = 65f,
            maxFreqHz = 1150f,
            threshold = 0.16f,
            previousFreqHz = 110f,
        )
        assertTrue(
            "Expected continuity lock on A2 ~110 Hz, got $e2",
            abs(e2.frequencyHz - 110f) < 2.0f,
        )
    }

    @Test
    fun vocalNoteSnapper_rejectsShortTwoOctaveGlitchButFollowsSustainedLeap() {
        val snapper = VocalNoteSnapper()
        // Lock onto A3 (MIDI 57)
        val locked = snapper.process(57.02f, VocalSnapStrength.BALANCED)
        assertEquals(57, locked.targetMidi)
        assertTrue(locked.isSnapped)

        // 3 consecutive glitch frames 2 octaves higher (A5 = MIDI 81) must NOT flip the latch
        val g1 = snapper.process(81.0f, VocalSnapStrength.BALANCED)
        val g2 = snapper.process(81.0f, VocalSnapStrength.BALANCED)
        val g3 = snapper.process(81.0f, VocalSnapStrength.BALANCED)
        assertEquals("Frame 1 of 2-octave spike must be held at A3", 57, g1.targetMidi)
        assertEquals("Frame 2 of 2-octave spike must be held at A3", 57, g2.targetMidi)
        assertEquals("Frame 3 of 2-octave spike must be held at A3", 57, g3.targetMidi)

        // 4th consecutive frame confirms a genuine sustained leap to A5 (81)
        val confirmed = snapper.process(81.0f, VocalSnapStrength.BALANCED)
        assertEquals(81, confirmed.targetMidi)
        assertTrue(confirmed.isSnapped)

        // Moderate melodic leap (e.g. +3 semitones, A5 -> C6) still switches immediately
        val melodic = snapper.process(84.0f, VocalSnapStrength.BALANCED)
        assertEquals(84, melodic.targetMidi)
    }

    private fun synthesizeHarmonicTone(freqHz: Float, sampleRate: Int, length: Int): ShortArray {
        return ShortArray(length) { i ->
            val t = i.toDouble() / sampleRate
            val value = 0.72 * sin(2.0 * PI * freqHz * t) +
                0.20 * sin(2.0 * PI * freqHz * 2.0 * t) +
                0.08 * sin(2.0 * PI * freqHz * 3.0 * t)
            (value * 16000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }
}
