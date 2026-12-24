package com.example

import com.example.audio.InstrumentId
import com.example.audio.MusicTheory
import com.example.audio.YinPitchDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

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
    fun yinDetector_detectsGuitarLowE2AndConcertA4() {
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
