package com.example

import com.example.audio.MakamId
import com.example.audio.MusicTheory
import com.example.audio.PitchHistoryPoint
import com.example.audio.TurkishMakamAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class TurkishMakamAnalyzerTest {

    @Test
    fun analyzer_waitsUntilMinimumDurationAndUniqueNotes() {
        val analyzer = TurkishMakamAnalyzer()
        val tooFewNotes = buildSequencePoints(listOf(69, 69, 70, 70, 69), stepSec = 0.25f)
        val est1 = analyzer.analyze(tooFewNotes, 440f, 30, 1.5f)
        assertFalse("Only 2 unique notes should stay in waiting state", est1.isReady)

        val tooShort = buildSequencePoints(listOf(69, 70, 73, 74), stepSec = 0.12f)
        val est2 = analyzer.analyze(tooShort, 440f, 30, 0.6f)
        assertFalse("Duration under minimum should stay in waiting state", est2.isReady)
    }

    @Test
    fun analyzer_recognizesHicazOnLaWithVibratoIgnored() {
        val analyzer = TurkishMakamAnalyzer()
        // A Hicaz (La karar = MIDI 69): La, Si♭, Do#, Re, Mi, Fa, Sol, La -> end on La karar
        val midiNotes = listOf(69, 70, 73, 74, 76, 77, 79, 81, 76, 74, 73, 70, 69, 69, 69)
        // Add ±28 cent vibrato while keeping snappedMidi locked
        val points = buildSequencePoints(
            midiNotes = midiNotes,
            stepSec = 0.16f,
            vibratoOffsetProvider = { idx -> if (idx % 2 == 0) 0.28f else -0.26f },
        )
        val lastSec = points.last().elapsedSec
        val est = analyzer.analyze(points, 440f, 30, lastSec)

        assertTrue("Expected ready estimation, got $est", est.isReady)
        assertEquals(MakamId.HICAZ, est.makam?.id)
        assertEquals(9, est.kararPitchClass) // A / La
        assertEquals(8, est.scaleNotes.size)
        assertEquals(8, est.scaleLabels.size)
        assertEquals("La", est.scaleLabels.first())
        assertEquals("Si♭", est.scaleLabels[1])
        assertEquals("Do#", est.scaleLabels[2])
        assertEquals("La", est.scaleLabels.last())
        assertTrue("Expected strong confidence, got ${est.confidencePercent}", est.confidencePercent >= 75)
    }

    @Test
    fun analyzer_recognizesTransposedRastAndNihavend() {
        // Rast on Sol (MIDI 55): G, A, B(-14¢ Segâh), C, D, E, F#(-14¢ Eviç), G
        val rastAnalyzer = TurkishMakamAnalyzer()
        val rastNotes = listOf(55, 57, 59, 60, 62, 62, 64, 66, 67, 62, 60, 59, 57, 55, 55)
        val rastPts = buildSequencePoints(
            midiNotes = rastNotes,
            stepSec = 0.16f,
            vibratoOffsetProvider = { idx ->
                val pc = rastNotes[idx % rastNotes.size] % 12
                if (pc == 11 || pc == 6) -0.14f else 0f
            },
        )
        val rastEst = rastAnalyzer.analyze(rastPts, 440f, 30, rastPts.last().elapsedSec)
        assertTrue(rastEst.isReady)
        assertEquals(MakamId.RAST, rastEst.makam?.id)
        assertEquals(7, rastEst.kararPitchClass) // Sol

        // Nihavend on Re (MIDI 62): D, E, F, G, A, Bb, C#, D
        val nihAnalyzer = TurkishMakamAnalyzer()
        val nihNotes = listOf(62, 64, 65, 67, 69, 69, 70, 73, 74, 73, 69, 65, 64, 62, 62)
        val nihPts = buildSequencePoints(nihNotes, stepSec = 0.16f)
        val nihEst = nihAnalyzer.analyze(nihPts, 440f, 30, nihPts.last().elapsedSec)
        assertTrue(nihEst.isReady)
        assertEquals(MakamId.NIHAVEND, nihEst.makam?.id)
        assertEquals(2, nihEst.kararPitchClass) // Re
    }

    @Test
    fun analyzer_distinguishesUssakFromBuselikUsingCommaAndGuclu() {
        // Uşşak on La (69): La, Si(koma flat -20¢), Do, Re (güçlü emphasized), Mi, Fa, Sol, La
        val ussakNotes = listOf(69, 71, 72, 74, 74, 74, 76, 77, 79, 74, 72, 71, 69, 69)
        val ussakPts = buildSequencePoints(
            midiNotes = ussakNotes,
            stepSec = 0.16f,
            vibratoOffsetProvider = { idx ->
                if (ussakNotes[idx % ussakNotes.size] == 71) -0.20f else 0f
            },
        )
        val ussakEst = TurkishMakamAnalyzer().analyze(ussakPts, 440f, 30, ussakPts.last().elapsedSec)
        assertTrue(ussakEst.isReady)
        assertEquals(MakamId.USSAK, ussakEst.makam?.id)
        assertEquals(9, ussakEst.kararPitchClass)

        // Bûselik on La (69): pure 12-TET Si (0¢) and Mi (güçlü emphasized)
        val buselikNotes = listOf(69, 71, 72, 74, 76, 76, 76, 77, 79, 76, 74, 72, 71, 69, 69)
        val buselikPts = buildSequencePoints(buselikNotes, stepSec = 0.16f)
        val buselikEst = TurkishMakamAnalyzer().analyze(buselikPts, 440f, 30, buselikPts.last().elapsedSec)
        assertTrue(buselikEst.isReady)
        assertEquals(MakamId.BUSELIK, buselikEst.makam?.id)
        assertEquals(9, buselikEst.kararPitchClass)
    }

    @Test
    fun analyzer_recognizesKurdiAndHuzzam() {
        // Kürdî on La (69): La, Si♭, Do, Re, Mi, Fa, Sol, La
        val kurdiNotes = listOf(69, 70, 72, 74, 74, 76, 77, 79, 74, 72, 70, 69, 69)
        val kurdiPts = buildSequencePoints(kurdiNotes, stepSec = 0.16f)
        val kurdiEst = TurkishMakamAnalyzer().analyze(kurdiPts, 440f, 30, kurdiPts.last().elapsedSec)
        assertTrue(kurdiEst.isReady)
        assertEquals(MakamId.KURDI, kurdiEst.makam?.id)
        assertEquals(9, kurdiEst.kararPitchClass)

        // Hüzzam on Si (59): Si, Do, Re (güçlü), Mi♭, Fa#, Sol, La, Si
        val huzzamNotes = listOf(59, 60, 62, 62, 63, 66, 67, 69, 66, 63, 62, 60, 59, 59)
        val huzzamPts = buildSequencePoints(huzzamNotes, stepSec = 0.16f)
        val huzzamEst = TurkishMakamAnalyzer().analyze(huzzamPts, 440f, 30, huzzamPts.last().elapsedSec)
        assertTrue(huzzamEst.isReady)
        assertEquals(MakamId.HUZZAM, huzzamEst.makam?.id)
        assertEquals(11, huzzamEst.kararPitchClass)
    }

    private fun buildSequencePoints(
        midiNotes: List<Int>,
        stepSec: Float,
        vibratoOffsetProvider: (Int) -> Float = { 0f },
    ): List<PitchHistoryPoint> {
        var elapsed = 0f
        return midiNotes.mapIndexed { idx, midi ->
            val offset = vibratoOffsetProvider(idx)
            val contMidi = midi + offset
            val freq = MusicTheory.frequencyFromMidi(midi, 440f)
            val pt = PitchHistoryPoint(
                timestampMs = (elapsed * 1000f).roundToInt().toLong(),
                elapsedSec = elapsed,
                continuousMidi = contMidi,
                frequencyHz = freq,
                centsDeviation = offset * 100f,
                isVoiced = true,
                snappedMidi = midi,
            )
            elapsed += stepSec
            pt
        }
    }
}
