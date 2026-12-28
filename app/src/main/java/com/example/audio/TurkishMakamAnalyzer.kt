package com.example.audio

import androidx.annotation.StringRes
import com.example.R
import kotlin.math.abs
import kotlin.math.roundToInt

enum class MakamId {
    RAST,
    HICAZ,
    USSAK,
    KURDI,
    NIHAVEND,
    BUSELIK,
    HUSEYNI,
    SABA,
    HUZZAM,
    SEGAH,
    HICAZKAR,
    SUZNAK,
    KARCIGAR,
    NIKRIZ,
    NEVESER,
    ACEMASIRAN,
}

data class MakamCesni(
    @StringRes val nameRes: Int,
    /** Inclusive start index into the 8-note scale (0..7). */
    val startIndex: Int,
    /** Inclusive end index into the 8-note scale (0..7). */
    val endIndexInclusive: Int,
)

data class TurkishMakamDefinition(
    val id: MakamId,
    @StringRes val nameRes: Int,
    /** Seven unique pitch-class semitone offsets from karar (0). Octave (+12) is appended for the 8-note scale. */
    val intervals: IntArray,
    /** Passing/descending alterations tolerated without heavy penalty. */
    val secondaryIntervals: Set<Int> = emptySet(),
    /** Semitone offset of the traditional güçlü (dominant) degree from karar. */
    val gucluOffset: Int,
    /** Optional yeden (leading tone) below karar (typically 10 or 11). */
    val yedenInterval: Int? = 11,
    /** Gentle raw-cent offset expectations relative to 12-TET to help disambiguate koma-sensitive makams. */
    val commaBiases: Map<Int, Float> = emptyMap(),
    /** Authentic lower çeşni (dörtlü or beşli) anchored at karar. */
    val lowerCesni: MakamCesni,
    /** Authentic upper çeşni (beşli or dörtlü) joining at the shared pivot degree. */
    val upperCesni: MakamCesni,
    /** Shared pivot index in the 8-note scale where lower & upper çeşni meet. */
    val pivotIndex: Int,
    /** Semitone offset from karar used to shade lower vs upper çeşni regions on the pitch chart. */
    val splitSemitoneOffset: Int,
)

data class MakamAlternative(
    val makam: TurkishMakamDefinition,
    val kararPitchClass: Int,
    val kararLabel: String,
    val confidencePercent: Int,
)

data class MakamEstimation(
    val isReady: Boolean = false,
    val makam: TurkishMakamDefinition? = null,
    val kararPitchClass: Int = -1,
    val kararNote: NoteInfo? = null,
    val gucluNote: NoteInfo? = null,
    val gucluPitchClass: Int = -1,
    /** 8-note scale from karar through upper octave karar. */
    val scaleNotes: List<NoteInfo> = emptyList(),
    /** User-friendly Turkish solfege labels aligned with [scaleNotes] (length 8). */
    val scaleLabels: List<String> = emptyList(),
    /** Flags indicating which of the 8 scale degrees were sung inside the active window. */
    val heardDegreeFlags: List<Boolean> = emptyList(),
    val lowerCesni: MakamCesni? = null,
    val upperCesni: MakamCesni? = null,
    val pivotIndex: Int = -1,
    val splitSemitoneOffset: Int = 7,
    val makamPitchClasses: Set<Int> = emptySet(),
    val confidencePercent: Int = 0,
    val alternative: MakamAlternative? = null,
    val uniqueNotesHeard: Int = 0,
    val voicedDurationSec: Float = 0f,
    val seyirText: String = "",
)

object TurkishMakams {
    val CORE: List<TurkishMakamDefinition> = listOf(
        TurkishMakamDefinition(
            id = MakamId.RAST,
            nameRes = R.string.makam_rast,
            intervals = intArrayOf(0, 2, 4, 5, 7, 9, 11),
            secondaryIntervals = setOf(10),
            gucluOffset = 7,
            yedenInterval = 11,
            commaBiases = mapOf(4 to -14f, 11 to -14f),
            lowerCesni = MakamCesni(R.string.cesni_rast_5, 0, 4),
            upperCesni = MakamCesni(R.string.cesni_rast_4, 4, 7),
            pivotIndex = 4,
            splitSemitoneOffset = 7,
        ),
        TurkishMakamDefinition(
            id = MakamId.HICAZ,
            nameRes = R.string.makam_hicaz,
            intervals = intArrayOf(0, 1, 4, 5, 7, 9, 10),
            secondaryIntervals = setOf(11, 8),
            gucluOffset = 5,
            yedenInterval = 10,
            commaBiases = mapOf(1 to 10f, 4 to -12f),
            lowerCesni = MakamCesni(R.string.cesni_hicaz_4, 0, 3),
            upperCesni = MakamCesni(R.string.cesni_rast_5, 3, 7),
            pivotIndex = 3,
            splitSemitoneOffset = 5,
        ),
        TurkishMakamDefinition(
            id = MakamId.USSAK,
            nameRes = R.string.makam_ussak,
            intervals = intArrayOf(0, 2, 3, 5, 7, 8, 10),
            secondaryIntervals = setOf(9),
            gucluOffset = 5,
            yedenInterval = 10,
            // Characteristic Segâh koma-flat 2nd degree separates Uşşak from pure 12-TET Bûselik
            commaBiases = mapOf(2 to -18f),
            lowerCesni = MakamCesni(R.string.cesni_ussak_4, 0, 3),
            upperCesni = MakamCesni(R.string.cesni_buselik_5, 3, 7),
            pivotIndex = 3,
            splitSemitoneOffset = 5,
        ),
        TurkishMakamDefinition(
            id = MakamId.KURDI,
            nameRes = R.string.makam_kurdi,
            intervals = intArrayOf(0, 1, 3, 5, 7, 8, 10),
            secondaryIntervals = emptySet(),
            gucluOffset = 5,
            yedenInterval = 10,
            commaBiases = mapOf(1 to -8f),
            lowerCesni = MakamCesni(R.string.cesni_kurdi_4, 0, 3),
            upperCesni = MakamCesni(R.string.cesni_buselik_5, 3, 7),
            pivotIndex = 3,
            splitSemitoneOffset = 5,
        ),
        TurkishMakamDefinition(
            id = MakamId.NIHAVEND,
            nameRes = R.string.makam_nihavend,
            intervals = intArrayOf(0, 2, 3, 5, 7, 8, 11),
            secondaryIntervals = setOf(10),
            gucluOffset = 7,
            yedenInterval = 11,
            commaBiases = mapOf(2 to 0f, 11 to 0f),
            lowerCesni = MakamCesni(R.string.cesni_buselik_5, 0, 4),
            upperCesni = MakamCesni(R.string.cesni_hicaz_4, 4, 7),
            pivotIndex = 4,
            splitSemitoneOffset = 7,
        ),
        TurkishMakamDefinition(
            id = MakamId.BUSELIK,
            nameRes = R.string.makam_buselik,
            intervals = intArrayOf(0, 2, 3, 5, 7, 8, 10),
            secondaryIntervals = setOf(9, 11),
            gucluOffset = 7,
            yedenInterval = 11,
            commaBiases = mapOf(2 to 0f),
            lowerCesni = MakamCesni(R.string.cesni_buselik_5, 0, 4),
            upperCesni = MakamCesni(R.string.cesni_kurdi_4, 4, 7),
            pivotIndex = 4,
            splitSemitoneOffset = 7,
        ),
        TurkishMakamDefinition(
            id = MakamId.HUSEYNI,
            nameRes = R.string.makam_huseyni,
            intervals = intArrayOf(0, 2, 3, 5, 7, 9, 10),
            secondaryIntervals = setOf(8),
            gucluOffset = 7,
            yedenInterval = 10,
            commaBiases = mapOf(2 to -16f),
            lowerCesni = MakamCesni(R.string.cesni_huseyni_5, 0, 4),
            upperCesni = MakamCesni(R.string.cesni_ussak_4, 4, 7),
            pivotIndex = 4,
            splitSemitoneOffset = 7,
        ),
        TurkishMakamDefinition(
            id = MakamId.SABA,
            nameRes = R.string.makam_saba,
            intervals = intArrayOf(0, 2, 3, 4, 7, 8, 10),
            secondaryIntervals = setOf(9),
            gucluOffset = 3,
            yedenInterval = 10,
            commaBiases = mapOf(2 to -16f),
            // Sabâ uniquely overlaps at the 3rd degree Çargâh (+3)
            lowerCesni = MakamCesni(R.string.cesni_saba_4, 0, 3),
            upperCesni = MakamCesni(R.string.cesni_hicaz_5, 2, 7),
            pivotIndex = 2,
            splitSemitoneOffset = 3,
        ),
        TurkishMakamDefinition(
            id = MakamId.HUZZAM,
            nameRes = R.string.makam_huzzam,
            intervals = intArrayOf(0, 1, 3, 4, 7, 8, 10),
            secondaryIntervals = setOf(11),
            gucluOffset = 3,
            yedenInterval = 10,
            commaBiases = mapOf(1 to 12f),
            lowerCesni = MakamCesni(R.string.cesni_huzzam_5, 0, 4),
            upperCesni = MakamCesni(R.string.cesni_hicaz_4, 4, 7),
            pivotIndex = 4,
            splitSemitoneOffset = 7,
        ),
        TurkishMakamDefinition(
            id = MakamId.SEGAH,
            nameRes = R.string.makam_segah,
            intervals = intArrayOf(0, 1, 3, 5, 7, 8, 10),
            secondaryIntervals = emptySet(),
            gucluOffset = 3,
            yedenInterval = 10,
            commaBiases = mapOf(1 to 12f),
            lowerCesni = MakamCesni(R.string.cesni_segah_4, 0, 3),
            upperCesni = MakamCesni(R.string.cesni_buselik_5, 3, 7),
            pivotIndex = 3,
            splitSemitoneOffset = 5,
        ),
        TurkishMakamDefinition(
            id = MakamId.HICAZKAR,
            nameRes = R.string.makam_hicazkar,
            intervals = intArrayOf(0, 1, 4, 5, 7, 8, 11),
            secondaryIntervals = setOf(9, 10),
            gucluOffset = 7,
            yedenInterval = 11,
            commaBiases = mapOf(1 to 10f, 4 to -12f, 8 to 8f, 11 to -10f),
            lowerCesni = MakamCesni(R.string.cesni_hicaz_5, 0, 4),
            upperCesni = MakamCesni(R.string.cesni_hicaz_4, 4, 7),
            pivotIndex = 4,
            splitSemitoneOffset = 7,
        ),
        TurkishMakamDefinition(
            id = MakamId.SUZNAK,
            nameRes = R.string.makam_suznak,
            intervals = intArrayOf(0, 2, 4, 5, 7, 8, 11),
            secondaryIntervals = setOf(9, 10),
            gucluOffset = 7,
            yedenInterval = 11,
            commaBiases = mapOf(4 to -14f, 8 to 8f, 11 to -10f),
            lowerCesni = MakamCesni(R.string.cesni_rast_5, 0, 4),
            upperCesni = MakamCesni(R.string.cesni_hicaz_4, 4, 7),
            pivotIndex = 4,
            splitSemitoneOffset = 7,
        ),
        TurkishMakamDefinition(
            id = MakamId.KARCIGAR,
            nameRes = R.string.makam_karcigar,
            intervals = intArrayOf(0, 2, 3, 5, 6, 9, 10),
            secondaryIntervals = setOf(8),
            gucluOffset = 5,
            yedenInterval = 10,
            commaBiases = mapOf(2 to -18f, 6 to 8f, 9 to -12f),
            lowerCesni = MakamCesni(R.string.cesni_ussak_4, 0, 3),
            upperCesni = MakamCesni(R.string.cesni_hicaz_5, 3, 7),
            pivotIndex = 3,
            splitSemitoneOffset = 5,
        ),
        TurkishMakamDefinition(
            id = MakamId.NIKRIZ,
            nameRes = R.string.makam_nikriz,
            intervals = intArrayOf(0, 2, 3, 6, 7, 9, 11),
            secondaryIntervals = setOf(10),
            gucluOffset = 7,
            yedenInterval = 11,
            commaBiases = mapOf(3 to 8f, 6 to -10f, 11 to -14f),
            lowerCesni = MakamCesni(R.string.cesni_nikriz_5, 0, 4),
            upperCesni = MakamCesni(R.string.cesni_rast_4, 4, 7),
            pivotIndex = 4,
            splitSemitoneOffset = 7,
        ),
        TurkishMakamDefinition(
            id = MakamId.NEVESER,
            nameRes = R.string.makam_neveser,
            intervals = intArrayOf(0, 2, 3, 6, 7, 8, 11),
            secondaryIntervals = setOf(10),
            gucluOffset = 7,
            yedenInterval = 11,
            commaBiases = mapOf(3 to 8f, 6 to -10f, 8 to 8f, 11 to -10f),
            lowerCesni = MakamCesni(R.string.cesni_nikriz_5, 0, 4),
            upperCesni = MakamCesni(R.string.cesni_hicaz_4, 4, 7),
            pivotIndex = 4,
            splitSemitoneOffset = 7,
        ),
        TurkishMakamDefinition(
            id = MakamId.ACEMASIRAN,
            nameRes = R.string.makam_acemasiran,
            intervals = intArrayOf(0, 2, 4, 5, 7, 9, 11),
            secondaryIntervals = setOf(10),
            gucluOffset = 7,
            yedenInterval = 11,
            // Pure 12-TET 3rd & 7th separate Acemaşîran from koma-flat Segâh/Eviç in Rast
            commaBiases = mapOf(4 to 0f, 11 to 0f),
            lowerCesni = MakamCesni(R.string.cesni_cargah_5, 0, 4),
            upperCesni = MakamCesni(R.string.cesni_cargah_4, 4, 7),
            pivotIndex = 4,
            splitSemitoneOffset = 7,
        ),
    )

    private val FLAT_SOLFEGE = listOf(
        "Do", "Re♭", "Re", "Mi♭", "Mi", "Fa", "Sol♭", "Sol", "La♭", "La", "Si♭", "Si"
    )

    private val SHARP_SOLFEGE = listOf(
        "Do", "Do#", "Re", "Re#", "Mi", "Fa", "Fa#", "Sol", "Sol#", "La", "La#", "Si"
    )

    fun turkishLabelForPitchClass(pitchClass: Int, makam: TurkishMakamDefinition? = null, intervalFromKarar: Int = -1): String {
        val pc = ((pitchClass % 12) + 12) % 12
        val useFlats = when {
            makam?.id == MakamId.ACEMASIRAN && intervalFromKarar == 5 -> true
            makam?.id == MakamId.HICAZ && intervalFromKarar == 1 -> true
            makam?.id == MakamId.HICAZ && intervalFromKarar == 4 -> false
            makam?.id == MakamId.HICAZKAR && intervalFromKarar in setOf(1, 8) -> true
            makam?.id == MakamId.HICAZKAR && intervalFromKarar in setOf(4, 11) -> false
            makam?.id == MakamId.SUZNAK && intervalFromKarar == 8 -> true
            makam?.id == MakamId.SUZNAK && intervalFromKarar == 11 -> false
            makam?.id == MakamId.KARCIGAR && intervalFromKarar in setOf(3, 6) -> true
            makam?.id == MakamId.KARCIGAR && intervalFromKarar == 9 -> false
            makam?.id == MakamId.NIKRIZ && intervalFromKarar == 3 -> true
            makam?.id == MakamId.NIKRIZ && intervalFromKarar in setOf(6, 11) -> false
            makam?.id == MakamId.NEVESER && intervalFromKarar in setOf(3, 8) -> true
            makam?.id == MakamId.NEVESER && intervalFromKarar in setOf(6, 11) -> false
            makam?.id == MakamId.SABA && intervalFromKarar == 4 -> true
            makam?.id == MakamId.HUZZAM && intervalFromKarar == 4 -> true
            makam?.id == MakamId.HUZZAM && intervalFromKarar == 7 -> false
            intervalFromKarar in setOf(1, 3, 8, 10) -> true
            makam?.id in setOf(MakamId.USSAK, MakamId.KURDI, MakamId.NIHAVEND, MakamId.BUSELIK, MakamId.SEGAH) -> true
            else -> false
        }
        return if (useFlats) FLAT_SOLFEGE[pc] else SHARP_SOLFEGE[pc]
    }
}

/**
 * Automatic, vibrato-stabilized Turkish makam recognizer operating purely on device.
 * Uses snapped pitch classes to ignore vibrato flutter while softly reading raw cents
 * for koma-sensitive makam disambiguation (e.g. Uşşak vs Bûselik).
 */
class TurkishMakamAnalyzer {
    private var activeWinner: CandidateKey? = null
    private var pendingChallenger: CandidateKey? = null
    private var pendingStreak: Int = 0

    private data class CandidateKey(val makamId: MakamId, val kararPc: Int)

    private data class ScoredCandidate(
        val makam: TurkishMakamDefinition,
        val kararPc: Int,
        val score: Float,
        val confidencePercent: Int,
        val inScaleWeight: Float,
    )

    fun reset() {
        activeWinner = null
        pendingChallenger = null
        pendingStreak = 0
    }

    fun analyze(
        points: List<PitchHistoryPoint>,
        a4Hz: Float,
        windowSeconds: Int,
        sessionElapsedSec: Float,
    ): MakamEstimation {
        if (points.isEmpty()) return MakamEstimation()

        val latestSec = maxOf(sessionElapsedSec, points.lastOrNull()?.elapsedSec ?: 0f)
        val startSec = (latestSec - windowSeconds).coerceAtLeast(0f)
        val windowPoints = points.filter { it.elapsedSec in startSec..latestSec }

        val durationWeight = FloatArray(12)
        val cadenceWeight = FloatArray(12)
        val centsSum = FloatArray(12)
        val centsWeight = FloatArray(12)
        val midiPerPc = Array(12) { mutableListOf<Int>() }

        var totalDuration = 0f
        var lastVoicedPc = -1
        var firstVoicedPc = -1
        var lastVoicedSec = -1f
        var prevVoicedSec = -1f
        var lowestVoicedMidi = Int.MAX_VALUE

        for (i in windowPoints.indices) {
            val pt = windowPoints[i]
            if (!pt.isVoiced || pt.frequencyHz <= 0f) {
                // Phrase ending right before silence strongly hints at karar
                if (lastVoicedPc >= 0 && lastVoicedSec >= 0f && (pt.elapsedSec - lastVoicedSec) <= 0.8f) {
                    cadenceWeight[lastVoicedPc] += 1.6f
                    lastVoicedSec = -1f
                }
                continue
            }

            val midi = pt.snappedMidi ?: pt.continuousMidi.roundToInt()
            val pc = ((midi % 12) + 12) % 12
            val dt = if (prevVoicedSec >= 0f) {
                (pt.elapsedSec - prevVoicedSec).coerceIn(0.025f, 0.20f)
            } else {
                0.08f
            }

            // Detect new phrase after silence
            if (lastVoicedSec >= 0f && (pt.elapsedSec - lastVoicedSec) > 0.40f && lastVoicedPc >= 0) {
                cadenceWeight[lastVoicedPc] += 1.4f
            }

            durationWeight[pc] += dt
            totalDuration += dt
            val rawOffset = ((pt.continuousMidi - midi) * 100f).coerceIn(-45f, 45f)
            centsSum[pc] += rawOffset * dt
            centsWeight[pc] += dt
            midiPerPc[pc].add(midi)

            if (firstVoicedPc < 0) firstVoicedPc = pc
            lastVoicedPc = pc
            lastVoicedSec = pt.elapsedSec
            prevVoicedSec = pt.elapsedSec
            if (midi < lowestVoicedMidi) lowestVoicedMidi = midi
        }

        // Most recent sustained note gets cadence credit
        if (lastVoicedPc >= 0) {
            cadenceWeight[lastVoicedPc] += 1.8f
        }

        val uniqueCount = durationWeight.count { it > 0.04f }
        if (totalDuration < MIN_VOICED_SECONDS || uniqueCount < MIN_UNIQUE_NOTES) {
            return MakamEstimation(
                isReady = false,
                uniqueNotesHeard = uniqueCount,
                voicedDurationSec = totalDuration,
            )
        }

        val normWeight = FloatArray(12) { durationWeight[it] / totalDuration }
        val maxNoteWeight = normWeight.maxOrNull()?.coerceAtLeast(0.01f) ?: 1f
        val totalCadence = cadenceWeight.sum().coerceAtLeast(0.01f)
        val normCadence = FloatArray(12) { cadenceWeight[it] / totalCadence }
        val meanCents = FloatArray(12) { pc ->
            if (centsWeight[pc] > 0.05f) centsSum[pc] / centsWeight[pc] else Float.NaN
        }

        // Most common low-register pitch class acts as a gentle karar tie-breaker
        val lowRegionCutoff = if (lowestVoicedMidi < Int.MAX_VALUE) lowestVoicedMidi + 4 else Int.MIN_VALUE

        val candidates = ArrayList<ScoredCandidate>(TurkishMakams.CORE.size * 12)
        for (makam in TurkishMakams.CORE) {
            val primarySet = makam.intervals
            for (kararPc in 0 until 12) {
                var inScale = 0f
                var covered = 0
                for (interval in primarySet) {
                    val pc = (kararPc + interval) % 12
                    val w = normWeight[pc]
                    inScale += w
                    if (durationWeight[pc] > 0.04f) covered++
                }

                var secondary = 0f
                for (interval in makam.secondaryIntervals) {
                    val pc = (kararPc + interval) % 12
                    secondary += normWeight[pc]
                }

                val outOfScale = (1f - inScale - secondary).coerceAtLeast(0f)
                val coverage = covered / 7f

                val kararDur = (normWeight[kararPc] / maxNoteWeight).coerceIn(0f, 1f)
                val kararCad = normCadence[kararPc]
                val endBonus = if (lastVoicedPc == kararPc) 0.30f else 0f
                val startBonus = if (firstVoicedPc == kararPc) 0.12f else 0f
                val medianMidi = midiPerPc[kararPc].let { list ->
                    if (list.isEmpty()) Int.MAX_VALUE else list.sorted()[list.size / 2]
                }
                val lowBonus = if (medianMidi <= lowRegionCutoff && durationWeight[kararPc] > 0.08f) 0.14f else 0f
                val kararScore = (0.36f * kararDur + 0.42f * kararCad + endBonus + startBonus + lowBonus).coerceIn(0f, 1f)

                val gucluPc = (kararPc + makam.gucluOffset) % 12
                val gucluScore = (normWeight[gucluPc] / maxNoteWeight).coerceIn(0f, 1f)

                val yedenBonus = makam.yedenInterval?.let { yeden ->
                    val yPc = (kararPc + yeden) % 12
                    if (durationWeight[yPc] > 0.04f && durationWeight[kararPc] > 0.04f) 0.025f else 0f
                } ?: 0f

                val distinctiveBonus = computeDistinctiveBonus(makam, kararPc, durationWeight)
                val commaBonus = computeCommaBiasScore(makam, kararPc, meanCents)

                val score = 0.56f * inScale +
                    0.15f * secondary -
                    0.54f * outOfScale +
                    0.24f * kararScore +
                    0.12f * gucluScore +
                    0.09f * coverage +
                    yedenBonus +
                    distinctiveBonus +
                    commaBonus

                val rawConf = (
                    0.52f * inScale +
                        0.12f * secondary +
                        0.22f * coverage +
                        0.24f * kararScore -
                        0.40f * outOfScale
                    ).coerceIn(0f, 1f)
                val confidencePct = (rawConf * 100f).roundToInt().coerceIn(20, 99)

                candidates.add(
                    ScoredCandidate(
                        makam = makam,
                        kararPc = kararPc,
                        score = score,
                        confidencePercent = confidencePct,
                        inScaleWeight = inScale,
                    ),
                )
            }
        }

        candidates.sortByDescending { it.score }
        val top = candidates.first()

        // Apply hysteresis so borderline passing notes do not constantly flip the makam display
        val chosen = applyHysteresis(candidates, top)

        val alt = candidates.firstOrNull {
            it.makam.id != chosen.makam.id && it.confidencePercent >= 40
        }?.let { cand ->
            MakamAlternative(
                makam = cand.makam,
                kararPitchClass = cand.kararPc,
                kararLabel = TurkishMakams.turkishLabelForPitchClass(cand.kararPc, cand.makam, 0),
                confidencePercent = cand.confidencePercent,
            )
        }

        // Anchor the 8-note scale near the singer's actual register for the karar pitch class
        val kararMidis = midiPerPc[chosen.kararPc]
        val baseKararMidi = if (kararMidis.isNotEmpty()) {
            kararMidis.minOrNull() ?: (60 + chosen.kararPc)
        } else {
            val referenceMidi = if (lowestVoicedMidi < Int.MAX_VALUE) lowestVoicedMidi else 57
            var m = referenceMidi
            while (((m % 12) + 12) % 12 != chosen.kararPc) m++
            m
        }

        val scaleNotes = buildList {
            for (interval in chosen.makam.intervals) {
                add(MusicTheory.noteInfoFromMidi(baseKararMidi + interval, a4Hz))
            }
            // 8th degree: upper octave of karar
            add(MusicTheory.noteInfoFromMidi(baseKararMidi + 12, a4Hz))
        }

        val scaleLabels = buildList {
            for (interval in chosen.makam.intervals) {
                val pc = (chosen.kararPc + interval) % 12
                add(TurkishMakams.turkishLabelForPitchClass(pc, chosen.makam, interval))
            }
            add(TurkishMakams.turkishLabelForPitchClass(chosen.kararPc, chosen.makam, 0))
        }

        val heardFlags = buildList {
            for (interval in chosen.makam.intervals) {
                val pc = (chosen.kararPc + interval) % 12
                add(durationWeight[pc] > 0.04f)
            }
            add(durationWeight[chosen.kararPc] > 0.04f)
        }

        val gucluIndex = chosen.makam.intervals.indexOf(chosen.makam.gucluOffset).coerceAtLeast(0)
        val gucluPc = (chosen.kararPc + chosen.makam.gucluOffset) % 12

        val seyirText = TurkishPerdeSystem.computeSeyirDescription(
            points = windowPoints,
            baseKararMidi = baseKararMidi,
            makam = chosen.makam,
        )

        return MakamEstimation(
            isReady = true,
            makam = chosen.makam,
            kararPitchClass = chosen.kararPc,
            kararNote = scaleNotes.first(),
            gucluNote = scaleNotes[gucluIndex],
            gucluPitchClass = gucluPc,
            scaleNotes = scaleNotes,
            scaleLabels = scaleLabels,
            heardDegreeFlags = heardFlags,
            lowerCesni = chosen.makam.lowerCesni,
            upperCesni = chosen.makam.upperCesni,
            pivotIndex = chosen.makam.pivotIndex,
            splitSemitoneOffset = chosen.makam.splitSemitoneOffset,
            makamPitchClasses = chosen.makam.intervals.map { (chosen.kararPc + it) % 12 }.toSet(),
            confidencePercent = chosen.confidencePercent,
            alternative = alt,
            uniqueNotesHeard = uniqueCount,
            voicedDurationSec = totalDuration,
            seyirText = seyirText,
        )
    }

    private fun applyHysteresis(
        candidates: List<ScoredCandidate>,
        top: ScoredCandidate,
    ): ScoredCandidate {
        val currentKey = activeWinner
        if (currentKey == null) {
            activeWinner = CandidateKey(top.makam.id, top.kararPc)
            pendingChallenger = null
            pendingStreak = 0
            return top
        }

        val currentCandidate = candidates.firstOrNull {
            it.makam.id == currentKey.makamId && it.kararPc == currentKey.kararPc
        } ?: run {
            activeWinner = CandidateKey(top.makam.id, top.kararPc)
            return top
        }

        val topKey = CandidateKey(top.makam.id, top.kararPc)
        if (topKey == currentKey) {
            pendingChallenger = null
            pendingStreak = 0
            return currentCandidate
        }

        val margin = top.score - currentCandidate.score
        val collapsed = currentCandidate.inScaleWeight < 0.45f
        if (collapsed || margin >= SWITCH_MARGIN_IMMEDIATE) {
            activeWinner = topKey
            pendingChallenger = null
            pendingStreak = 0
            return top
        }

        if (margin >= SWITCH_MARGIN) {
            if (pendingChallenger == topKey) {
                pendingStreak++
            } else {
                pendingChallenger = topKey
                pendingStreak = 1
            }
            if (pendingStreak >= SWITCH_STREAK_REQUIRED) {
                activeWinner = topKey
                pendingChallenger = null
                pendingStreak = 0
                return top
            }
        } else {
            pendingChallenger = null
            pendingStreak = 0
        }

        return currentCandidate
    }

    private fun computeDistinctiveBonus(
        makam: TurkishMakamDefinition,
        kararPc: Int,
        weights: FloatArray,
    ): Float {
        fun heard(interval: Int): Boolean = weights[(kararPc + interval) % 12] > 0.04f
        return when (makam.id) {
            MakamId.HICAZ -> if (heard(1) && heard(4)) 0.055f else 0f
            MakamId.HICAZKAR -> if (heard(1) && heard(4) && heard(8) && heard(11)) 0.068f else 0f
            MakamId.SUZNAK -> if (heard(4) && heard(8) && heard(11)) 0.062f else 0f
            MakamId.KARCIGAR -> if (heard(3) && heard(6) && heard(9)) 0.065f else 0f
            MakamId.NIKRIZ -> if (heard(3) && heard(6) && heard(9) && !heard(8)) 0.062f else 0f
            MakamId.NEVESER -> if (heard(3) && heard(6) && heard(8) && heard(11)) 0.068f else 0f
            MakamId.SABA -> if (heard(3) && heard(4) && !heard(5)) 0.055f else 0f
            MakamId.HUZZAM -> if (heard(1) && heard(3) && heard(4) && heard(7)) 0.06f else 0f
            MakamId.NIHAVEND -> if (heard(3) && heard(11)) 0.04f else 0f
            MakamId.HUSEYNI -> if (heard(3) && heard(9)) 0.035f else 0f
            MakamId.RAST -> if (heard(4) && heard(11) && !heard(8)) 0.035f else 0f
            MakamId.ACEMASIRAN -> if (heard(4) && heard(11) && !heard(8)) 0.042f else 0f
            else -> 0f
        }
    }

    private fun computeCommaBiasScore(
        makam: TurkishMakamDefinition,
        kararPc: Int,
        meanCents: FloatArray,
    ): Float {
        if (makam.commaBiases.isEmpty()) return 0f
        var acc = 0f
        var count = 0
        for ((interval, targetCents) in makam.commaBiases) {
            val observed = meanCents[(kararPc + interval) % 12]
            if (observed.isNaN()) continue
            val error = abs(observed - targetCents)
            // +1 when right on expected koma bias, smoothly decays to -0.5 when far away
            val match = (1f - (error / 20f)).coerceIn(-0.5f, 1f)
            acc += match
            count++
        }
        return if (count > 0) (acc / count) * 0.045f else 0f
    }

    companion object {
        const val MIN_VOICED_SECONDS = 1.4f
        const val MIN_UNIQUE_NOTES = 3
        private const val SWITCH_MARGIN = 0.055f
        private const val SWITCH_MARGIN_IMMEDIATE = 0.16f
        private const val SWITCH_STREAK_REQUIRED = 2
    }
}
