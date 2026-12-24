package com.example.audio

import androidx.annotation.StringRes
import com.example.R
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Dual-notation musical note descriptor pairing international letter notation (e.g. "A4")
 * with Turkish solfege notation (e.g. "La4").
 */
data class NoteInfo(
    val midiNumber: Int,
    val internationalName: String,
    val solfegeName: String,
    val octave: Int,
    val frequencyHz: Float,
) {
    val internationalFull: String get() = "$internationalName$octave"
    val solfegeFull: String get() = "$solfegeName$octave"
    val pitchClass: Int get() = ((midiNumber % 12) + 12) % 12
}

data class StringTarget(
    val id: String,
    val label: String,
    val midiNumber: Int,
    val displayOrder: Int,
) {
    fun noteInfo(a4Hz: Float): NoteInfo = MusicTheory.noteInfoFromMidi(midiNumber, a4Hz)
}

enum class InstrumentId {
    CHROMATIC,
    VOCAL,
    GUITAR,
    BAGLAMA_SHORT,
    BAGLAMA_LONG,
    VIOLIN,
    UKULELE,
}

data class InstrumentPreset(
    val id: InstrumentId,
    @StringRes val nameRes: Int,
    @StringRes val descriptionRes: Int,
    val strings: List<StringTarget>,
    val minFreqHz: Float,
    val maxFreqHz: Float,
    val isVocalMode: Boolean = false,
)

data class DetectedPitch(
    val frequencyHz: Float,
    val continuousMidi: Float,
    val note: NoteInfo,
    val centsDeviation: Float,
    val confidence: Float,
    val rmsDb: Float,
    val matchedString: StringTarget? = null,
    val rawCentsDeviation: Float = centsDeviation,
    val isVibratoSnapped: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
)

object MusicTheory {
    val INTERNATIONAL_NAMES = listOf(
        "C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"
    )

    val SOLFEGE_NAMES = listOf(
        "Do", "Do#", "Re", "Re#", "Mi", "Fa", "Fa#", "Sol", "Sol#", "La", "La#", "Si"
    )

    const val DEFAULT_A4_HZ = 440
    const val MIN_A4_HZ = 432
    const val MAX_A4_HZ = 448

    val PRESETS: List<InstrumentPreset> = listOf(
        InstrumentPreset(
            id = InstrumentId.CHROMATIC,
            nameRes = R.string.inst_chromatic,
            descriptionRes = R.string.inst_desc_chromatic,
            strings = emptyList(),
            minFreqHz = 55f,
            maxFreqHz = 1400f,
        ),
        InstrumentPreset(
            id = InstrumentId.VOCAL,
            nameRes = R.string.inst_vocal,
            descriptionRes = R.string.inst_desc_vocal,
            strings = emptyList(),
            minFreqHz = 65f,
            maxFreqHz = 1150f,
            isVocalMode = true,
        ),
        InstrumentPreset(
            id = InstrumentId.GUITAR,
            nameRes = R.string.inst_guitar,
            descriptionRes = R.string.inst_desc_guitar,
            strings = listOf(
                StringTarget("g_e2", "6. Tel", 40, 1), // E2
                StringTarget("g_a2", "5. Tel", 45, 2), // A2
                StringTarget("g_d3", "4. Tel", 50, 3), // D3
                StringTarget("g_g3", "3. Tel", 55, 4), // G3
                StringTarget("g_b3", "2. Tel", 59, 5), // B3
                StringTarget("g_e4", "1. Tel", 64, 6), // E4
            ),
            minFreqHz = 65f,
            maxFreqHz = 700f,
        ),
        InstrumentPreset(
            id = InstrumentId.BAGLAMA_SHORT,
            nameRes = R.string.inst_baglama_short,
            descriptionRes = R.string.inst_desc_baglama_short,
            strings = listOf(
                StringTarget("bs_d4", "Alt", 62, 1),  // Re4 (D4)
                StringTarget("bs_g3", "Orta", 55, 2), // Sol3 (G3)
                StringTarget("bs_a3", "Üst", 57, 3),  // La3 (A3)
            ),
            minFreqHz = 130f,
            maxFreqHz = 750f,
        ),
        InstrumentPreset(
            id = InstrumentId.BAGLAMA_LONG,
            nameRes = R.string.inst_baglama_long,
            descriptionRes = R.string.inst_desc_baglama_long,
            strings = listOf(
                StringTarget("bl_a3", "Alt", 57, 1),  // La3 (A3)
                StringTarget("bl_d3", "Orta", 50, 2), // Re3 (D3)
                StringTarget("bl_g3", "Üst", 55, 3),  // Sol3 (G3)
            ),
            minFreqHz = 110f,
            maxFreqHz = 650f,
        ),
        InstrumentPreset(
            id = InstrumentId.VIOLIN,
            nameRes = R.string.inst_violin,
            descriptionRes = R.string.inst_desc_violin,
            strings = listOf(
                StringTarget("v_g3", "4. Tel", 55, 1), // G3
                StringTarget("v_d4", "3. Tel", 62, 2), // D4
                StringTarget("v_a4", "2. Tel", 69, 3), // A4
                StringTarget("v_e5", "1. Tel", 76, 4), // E5
            ),
            minFreqHz = 150f,
            maxFreqHz = 1400f,
        ),
        InstrumentPreset(
            id = InstrumentId.UKULELE,
            nameRes = R.string.inst_ukulele,
            descriptionRes = R.string.inst_desc_ukulele,
            strings = listOf(
                StringTarget("u_g4", "4. Tel", 67, 1), // G4
                StringTarget("u_c4", "3. Tel", 60, 2), // C4
                StringTarget("u_e4", "2. Tel", 64, 3), // E4
                StringTarget("u_a4", "1. Tel", 69, 4), // A4
            ),
            minFreqHz = 200f,
            maxFreqHz = 1000f,
        ),
    )

    fun presetById(id: InstrumentId): InstrumentPreset =
        PRESETS.firstOrNull { it.id == id } ?: PRESETS.first()

    fun frequencyFromMidi(midiNumber: Int, a4Hz: Float = DEFAULT_A4_HZ.toFloat()): Float =
        (a4Hz * 2.0.pow((midiNumber - 69) / 12.0)).toFloat()

    fun continuousMidiFromFrequency(frequencyHz: Float, a4Hz: Float = DEFAULT_A4_HZ.toFloat()): Float =
        (69.0 + 12.0 * log2((frequencyHz / a4Hz).toDouble())).toFloat()

    fun noteInfoFromMidi(midiNumber: Int, a4Hz: Float = DEFAULT_A4_HZ.toFloat()): NoteInfo {
        val pitchClass = ((midiNumber % 12) + 12) % 12
        val octave = (midiNumber / 12) - 1
        return NoteInfo(
            midiNumber = midiNumber,
            internationalName = INTERNATIONAL_NAMES[pitchClass],
            solfegeName = SOLFEGE_NAMES[pitchClass],
            octave = octave,
            frequencyHz = frequencyFromMidi(midiNumber, a4Hz),
        )
    }

    fun analyzeFrequency(
        frequencyHz: Float,
        confidence: Float,
        rmsDb: Float,
        a4Hz: Float,
        preset: InstrumentPreset,
        lockedStringId: String? = null,
    ): DetectedPitch {
        val contMidi = continuousMidiFromFrequency(frequencyHz, a4Hz)
        val lockedTarget = if (lockedStringId != null) {
            preset.strings.firstOrNull { it.id == lockedStringId }
        } else {
            null
        }

        val nearestTarget = when {
            lockedTarget != null -> lockedTarget
            preset.strings.isNotEmpty() -> preset.strings.minByOrNull { abs(contMidi - it.midiNumber) }
            else -> null
        }

        val targetMidi = nearestTarget?.midiNumber ?: contMidi.roundToInt()
        val noteInfo = noteInfoFromMidi(targetMidi, a4Hz)
        val rawCents = (contMidi - targetMidi) * 100f
        val clampedCents = rawCents.coerceIn(-50f, 50f)

        return DetectedPitch(
            frequencyHz = frequencyHz,
            continuousMidi = contMidi,
            note = noteInfo,
            centsDeviation = if (lockedTarget != null || preset.strings.isNotEmpty()) rawCents else clampedCents,
            confidence = confidence,
            rmsDb = rmsDb,
            matchedString = nearestTarget,
        )
    }
}
