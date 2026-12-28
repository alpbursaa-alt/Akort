package com.example

import com.example.audio.MakamId
import com.example.audio.PitchHistoryPoint
import com.example.audio.TurkishMakams
import com.example.audio.TurkishPerdeSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TurkishPerdeSystemTest {

    private fun pointsForOffsets(
        baseMidi: Int,
        offsets: List<Int>,
        stepSec: Float = 0.1f,
    ): List<PitchHistoryPoint> {
        return offsets.mapIndexed { idx, offset ->
            val midi = baseMidi + offset
            PitchHistoryPoint(
                timestampMs = (idx * stepSec * 1000).toLong(),
                elapsedSec = idx * stepSec,
                continuousMidi = midi.toFloat(),
                frequencyHz = 220f,
                centsDeviation = 0f,
                isVoiced = true,
                snappedMidi = midi,
            )
        }
    }

    @Test
    fun `ussak perdes match traditional names anchored on dugah`() {
        val dugah = 57 // A3
        assertEquals("H. Aşîran", TurkishPerdeSystem.perdeNameForMidi(dugah - 5, dugah, MakamId.USSAK))
        assertEquals("Irak", TurkishPerdeSystem.perdeNameForMidi(dugah - 3, dugah, MakamId.USSAK))
        assertEquals("Rast", TurkishPerdeSystem.perdeNameForMidi(dugah - 2, dugah, MakamId.USSAK))
        assertEquals("Dügâh", TurkishPerdeSystem.perdeNameForMidi(dugah, dugah, MakamId.USSAK))
        assertEquals("Segâh", TurkishPerdeSystem.perdeNameForMidi(dugah + 2, dugah, MakamId.USSAK))
        assertEquals("Çargâh", TurkishPerdeSystem.perdeNameForMidi(dugah + 3, dugah, MakamId.USSAK))
        assertEquals("Nevâ", TurkishPerdeSystem.perdeNameForMidi(dugah + 5, dugah, MakamId.USSAK))
        assertEquals("Hüseynî", TurkishPerdeSystem.perdeNameForMidi(dugah + 7, dugah, MakamId.USSAK))
        assertEquals("Gerdaniye", TurkishPerdeSystem.perdeNameForMidi(dugah + 10, dugah, MakamId.USSAK))
    }

    @Test
    fun `hicaz and rast context spellings resolve accurately`() {
        val dugah = 57
        assertEquals("Kürdî", TurkishPerdeSystem.perdeNameForMidi(dugah + 1, dugah, MakamId.HICAZ))
        assertEquals("Hicaz", TurkishPerdeSystem.perdeNameForMidi(dugah + 4, dugah, MakamId.HICAZ))
        assertEquals("Bûselik", TurkishPerdeSystem.perdeNameForMidi(dugah + 2, dugah, MakamId.BUSELIK))

        val rast = 55
        assertEquals("Rast", TurkishPerdeSystem.perdeNameForMidi(rast, rast, MakamId.RAST))
        assertEquals("Dügâh", TurkishPerdeSystem.perdeNameForMidi(rast + 2, rast, MakamId.RAST))
        assertEquals("Nevâ", TurkishPerdeSystem.perdeNameForMidi(rast + 7, rast, MakamId.RAST))

        val segah = 59
        assertEquals("Segâh", TurkishPerdeSystem.perdeNameForMidi(segah, segah, MakamId.HUZZAM))
        assertEquals("Hisar", TurkishPerdeSystem.perdeNameForMidi(segah + 4, segah, MakamId.HUZZAM))
    }

    @Test
    fun `seyir recognizes karar guclu emphasis ascent and descent`() {
        val ussak = TurkishMakams.CORE.first { it.id == MakamId.USSAK }
        val dugah = 57

        val kararPts = pointsForOffsets(dugah, listOf(2, 3, 2, 0, 0, 0, 0, 0))
        assertEquals(
            "Dügâh'ta karar",
            TurkishPerdeSystem.computeSeyirDescription(kararPts, dugah, ussak),
        )

        val gucluPts = pointsForOffsets(dugah, listOf(0, 2, 3, 5, 5, 5, 5, 5))
        assertEquals(
            "Dügâh perdesinde · Nevâ vurgusu",
            TurkishPerdeSystem.computeSeyirDescription(gucluPts, dugah, ussak),
        )

        val ascendPts = pointsForOffsets(dugah, listOf(5, 5, 7, 7, 8, 7, 5, 7))
        val ascendText = TurkishPerdeSystem.computeSeyirDescription(ascendPts, dugah, ussak)
        assertTrue("Expected ascent phrase, got: $ascendText", ascendText.contains("çıkış"))

        val descendLowPts = pointsForOffsets(dugah, listOf(2, 0, 0, -2, -2, -2, -2, 0))
        val descendText = TurkishPerdeSystem.computeSeyirDescription(descendLowPts, dugah, ussak)
        assertTrue("Expected descent to Rast, got: $descendText", descendText.contains("Rast'a iniş"))

        val midCenterPts = pointsForOffsets(dugah, listOf(2, 3, 3, 3, 3, 2, 3, 3))
        assertEquals(
            "Çargâh merkezli seyir",
            TurkishPerdeSystem.computeSeyirDescription(midCenterPts, dugah, ussak),
        )
    }

    @Test
    fun `octave wrapping adds tiz and kaba prefixes beyond central map`() {
        val dugah = 57
        val veryHigh = TurkishPerdeSystem.perdeNameForMidi(dugah + 24, dugah, MakamId.USSAK)
        val veryLow = TurkishPerdeSystem.perdeNameForMidi(dugah - 17, dugah, MakamId.USSAK)
        assertTrue("Expected T. prefix for high note, got: $veryHigh", veryHigh.startsWith("T."))
        assertTrue("Expected K. prefix for low note, got: $veryLow", veryLow.startsWith("K."))
    }
}
