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

    @Test
    fun analyzer_recognizesExtendedFiveMakams() {
        // Hicazkâr on Sol (55): G, Ab, B, C, D(güçlü), Eb, F#, G
        val hicazkarNotes = listOf(55, 56, 59, 60, 62, 62, 62, 63, 66, 67, 63, 62, 60, 59, 56, 55, 55)
        val hicazkarPts = buildSequencePoints(hicazkarNotes, stepSec = 0.16f)
        val hicazkarEst = TurkishMakamAnalyzer().analyze(hicazkarPts, 440f, 30, hicazkarPts.last().elapsedSec)
        assertTrue(hicazkarEst.isReady)
        assertEquals(MakamId.HICAZKAR, hicazkarEst.makam?.id)
        assertEquals(7, hicazkarEst.kararPitchClass)

        // Sûznâk on Sol (55): G, A, B, C, D(güçlü), Eb, F#, G
        val suznakNotes = listOf(55, 57, 59, 60, 62, 62, 62, 63, 66, 67, 63, 62, 60, 59, 57, 55, 55)
        val suznakPts = buildSequencePoints(suznakNotes, stepSec = 0.16f)
        val suznakEst = TurkishMakamAnalyzer().analyze(suznakPts, 440f, 30, suznakPts.last().elapsedSec)
        assertTrue(suznakEst.isReady)
        assertEquals(MakamId.SUZNAK, suznakEst.makam?.id)
        assertEquals(7, suznakEst.kararPitchClass)

        // Karcığar on La (69): A, B(-18¢), C, D(güçlü), Eb, F#, G, A
        val karcigarNotes = listOf(69, 71, 72, 74, 74, 74, 75, 78, 79, 81, 75, 74, 72, 71, 69, 69)
        val karcigarPts = buildSequencePoints(
            midiNotes = karcigarNotes,
            stepSec = 0.16f,
            vibratoOffsetProvider = { idx ->
                val pc = karcigarNotes[idx % karcigarNotes.size] % 12
                if (pc == 11) -0.18f else 0f
            },
        )
        val karcigarEst = TurkishMakamAnalyzer().analyze(karcigarPts, 440f, 30, karcigarPts.last().elapsedSec)
        assertTrue(karcigarEst.isReady)
        assertEquals(MakamId.KARCIGAR, karcigarEst.makam?.id)
        assertEquals(9, karcigarEst.kararPitchClass)

        // Nikrîz on Sol (55): G, A, Bb, C#, D(güçlü), E, F#, G
        val nikrizNotes = listOf(55, 57, 58, 61, 62, 62, 62, 64, 66, 67, 64, 62, 61, 58, 57, 55, 55)
        val nikrizPts = buildSequencePoints(nikrizNotes, stepSec = 0.16f)
        val nikrizEst = TurkishMakamAnalyzer().analyze(nikrizPts, 440f, 30, nikrizPts.last().elapsedSec)
        assertTrue(nikrizEst.isReady)
        assertEquals(MakamId.NIKRIZ, nikrizEst.makam?.id)
        assertEquals(7, nikrizEst.kararPitchClass)

        // Neveser on Sol (55): G, A, Bb, C#, D(güçlü), Eb, F#, G
        val neveserNotes = listOf(55, 57, 58, 61, 62, 62, 62, 63, 66, 67, 63, 62, 61, 58, 57, 55, 55)
        val neveserPts = buildSequencePoints(neveserNotes, stepSec = 0.16f)
        val neveserEst = TurkishMakamAnalyzer().analyze(neveserPts, 440f, 30, neveserPts.last().elapsedSec)
        assertTrue(neveserEst.isReady)
        assertEquals(MakamId.NEVESER, neveserEst.makam?.id)
        assertEquals(7, neveserEst.kararPitchClass)

        // Acemaşîran on Fa (53): pure 12-TET F, G, A, Bb, C(güçlü), D, E, F
        val acemNotes = listOf(53, 55, 57, 58, 60, 60, 60, 62, 64, 65, 62, 60, 58, 57, 55, 53, 53)
        val acemPts = buildSequencePoints(acemNotes, stepSec = 0.16f)
        val acemEst = TurkishMakamAnalyzer().analyze(acemPts, 440f, 30, acemPts.last().elapsedSec)
        assertTrue(acemEst.isReady)
        assertEquals(MakamId.ACEMASIRAN, acemEst.makam?.id)
        assertEquals(5, acemEst.kararPitchClass) // Fa
        assertEquals("Si♭", acemEst.scaleLabels[3])
    }

    @Test
    fun allMakams_haveValidOverlappingCesniSegmentsCoveringEightNotes() {
        assertEquals("Expected 16 core Turkish makams", 16, com.example.audio.TurkishMakams.CORE.size)
        for (makam in com.example.audio.TurkishMakams.CORE) {
            assertEquals("Lower çeşni must start at karar (0) for ${makam.id}", 0, makam.lowerCesni.startIndex)
            assertEquals("Upper çeşni must end at octave (7) for ${makam.id}", 7, makam.upperCesni.endIndexInclusive)
            assertTrue(
                "Lower and upper çeşni must share/overlap pivot for ${makam.id}",
                makam.upperCesni.startIndex <= makam.lowerCesni.endIndexInclusive,
            )
            assertTrue(
                "Pivot index must lie inside both segments for ${makam.id}",
                makam.pivotIndex in makam.lowerCesni.startIndex..makam.lowerCesni.endIndexInclusive &&
                    makam.pivotIndex in makam.upperCesni.startIndex..makam.upperCesni.endIndexInclusive,
            )
            assertEquals(
                "Split semitone offset must match pivot degree offset for ${makam.id}",
                makam.intervals[makam.pivotIndex],
                makam.splitSemitoneOffset,
            )
            val covered = (makam.lowerCesni.startIndex..makam.lowerCesni.endIndexInclusive).toSet() +
                (makam.upperCesni.startIndex..makam.upperCesni.endIndexInclusive).toSet()
            assertEquals("All 8 degrees (0..7) must be covered for ${makam.id}", (0..7).toSet(), covered)
        }

        // Verify Hicaz (4'lü + 5'li) and Rast (5'li + 4'lü) exact shapes
        val hicaz = com.example.audio.TurkishMakams.CORE.first { it.id == MakamId.HICAZ }
        assertEquals(3, hicaz.lowerCesni.endIndexInclusive)
        assertEquals(3, hicaz.upperCesni.startIndex)
        assertEquals(5, hicaz.splitSemitoneOffset)

        val rast = com.example.audio.TurkishMakams.CORE.first { it.id == MakamId.RAST }
        assertEquals(4, rast.lowerCesni.endIndexInclusive)
        assertEquals(4, rast.upperCesni.startIndex)
        assertEquals(7, rast.splitSemitoneOffset)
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
