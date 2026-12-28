package com.example.audio

import kotlin.math.roundToInt

/**
 * Traditional Turkish music (Arel-Ezgi-Uzdilek) perde naming & live seyir description system.
 * Anchors perde names dynamically to the singer's active karar note so the Y-axis and floating
 * playhead pill stay accurate regardless of vocal register or transposition.
 */
object TurkishPerdeSystem {

    /**
     * Semitone offset from Dügâh (0) -> traditional Turkish perde label.
     * Covers roughly 2.5 octaves (Yegâh up to Tiz Hüseynî) for vocal range tracking.
     */
    private val BASE_PERDES_BY_OFFSET: Map<Int, String> = mapOf(
        -12 to "K. Dügâh",
        -10 to "K. Rast",
        -9 to "K. Irak",
        -8 to "K. A. Aşîran",
        -7 to "Yegâh",
        -6 to "K. Hisar",
        -5 to "H. Aşîran",
        -4 to "A. Aşîran",
        -3 to "Irak",
        -2 to "Rast",
        -1 to "Zirgüle",
        0 to "Dügâh",
        1 to "Kürdî",
        2 to "Segâh",
        3 to "Çargâh",
        4 to "Hicaz",
        5 to "Nevâ",
        6 to "Hisar",
        7 to "Hüseynî",
        8 to "Acem",
        9 to "Eviç",
        10 to "Gerdaniye",
        11 to "Şehnaz",
        12 to "Muhayyer",
        13 to "Sünbüle",
        14 to "T. Segâh",
        15 to "T. Çargâh",
        16 to "T. Hicaz",
        17 to "T. Nevâ",
        19 to "T. Hüseynî",
    )

    /**
     * Returns the traditional perde anchor offset relative to Dügâh (0) for a given makam:
     * - Rast / Nihavend sit on Rast (-2)
     * - Hüzzam / Segâh sit on Segâh (+2)
     * - Dügâh-based makams (Uşşak, Hicaz, Kürdî, Bûselik, Hüseynî, Sabâ) sit on Dügâh (0)
     */
    fun kararAnchorOffsetFromDugah(makamId: MakamId): Int = when (makamId) {
        MakamId.RAST,
        MakamId.NIHAVEND,
        MakamId.HICAZKAR,
        MakamId.SUZNAK,
        MakamId.NIKRIZ,
        MakamId.NEVESER,
        -> -2
        MakamId.ACEMASIRAN -> -4
        MakamId.HUZZAM, MakamId.SEGAH -> 2
        else -> 0
    }

    /**
     * Returns the Turkish perde name for [midi] relative to the active [baseKararMidi] and [makamId].
     */
    fun perdeNameForMidi(
        midi: Int,
        baseKararMidi: Int,
        makamId: MakamId?,
    ): String {
        val anchorOffset = if (makamId != null) kararAnchorOffsetFromDugah(makamId) else 0
        val semitonesFromKarar = midi - baseKararMidi
        // Normalize into a comfortable central octave range relative to Dügâh when far away
        val offsetFromDugah = semitonesFromKarar + anchorOffset

        // Context-sensitive spellings for authentic Turkish makam flavor
        if (makamId == MakamId.BUSELIK || makamId == MakamId.NIHAVEND) {
            val mod = ((semitonesFromKarar % 12) + 12) % 12
            if (makamId == MakamId.BUSELIK && mod == 2 && offsetFromDugah in 1..3) return "Bûselik"
            if (makamId == MakamId.NIHAVEND && mod == 2 && offsetFromDugah in -1..1) return "Bûselik"
            if (makamId == MakamId.NIHAVEND && mod == 11 && offsetFromDugah in 8..10) return "Irak"
        }
        if (makamId == MakamId.HICAZ && semitonesFromKarar == 1) return "Kürdî"
        if (makamId == MakamId.HICAZ && semitonesFromKarar == 4) return "Hicaz"
        if (makamId == MakamId.USSAK && semitonesFromKarar == 2) return "Segâh"
        if (makamId == MakamId.KURDI && semitonesFromKarar == 1) return "Kürdî"
        if (makamId == MakamId.SABA && semitonesFromKarar == 4) return "Hicaz"
        if (makamId == MakamId.HUZZAM && semitonesFromKarar == 4) return "Hisar"

        BASE_PERDES_BY_OFFSET[offsetFromDugah]?.let { return it }

        // Wrap into central octave (-5..12) with "T." (tiz) / "K." (kaba) prefix when singing beyond 2 octaves
        var wrapped = offsetFromDugah
        var octaves = 0
        while (wrapped > 12) {
            wrapped -= 12
            octaves++
        }
        while (wrapped < -5) {
            wrapped += 12
            octaves--
        }
        val baseName = BASE_PERDES_BY_OFFSET[wrapped] ?: MusicTheory.noteInfoFromMidi(midi, 440f).solfegeName
        return when {
            octaves > 0 && !baseName.startsWith("T.") -> "T. $baseName"
            octaves < 0 && !baseName.startsWith("K.") -> "K. $baseName"
            else -> baseName
        }
    }

    /**
     * Generates a concise, authentic Turkish *seyir* phrase describing where the voice is
     * currently moving within the active makam (e.g. "Dügâh perdesinde · Nevâ vurgusu").
     */
    fun computeSeyirDescription(
        points: List<PitchHistoryPoint>,
        baseKararMidi: Int,
        makam: TurkishMakamDefinition,
        windowSec: Float = 2.6f,
    ): String {
        val kararName = perdeNameForMidi(baseKararMidi, baseKararMidi, makam.id)
        val gucluMidi = baseKararMidi + makam.gucluOffset
        val gucluName = perdeNameForMidi(gucluMidi, baseKararMidi, makam.id)

        val voiced = points.filter { it.isVoiced && it.frequencyHz > 0f }
        if (voiced.isEmpty()) return "$kararName perdesinde"

        val endSec = voiced.last().elapsedSec
        val startSec = (endSec - windowSec).coerceAtLeast(0f)
        val recent = voiced.filter { it.elapsedSec >= startSec }
        if (recent.isEmpty()) return "$kararName perdesinde"

        val weights = HashMap<Int, Float>()
        var total = 0f
        for (pt in recent) {
            val m = pt.snappedMidi ?: pt.continuousMidi.roundToInt()
            weights[m] = (weights[m] ?: 0f) + 1f
            total += 1f
        }
        val dominantMidi = weights.maxByOrNull { it.value }?.key ?: baseKararMidi
        val dominantOffset = dominantMidi - baseKararMidi
        val dominantShare = ((weights[dominantMidi] ?: 0f) / total.coerceAtLeast(1f))
        val lastMidi = recent.last().let { it.snappedMidi ?: it.continuousMidi.roundToInt() }
        val lastOffset = lastMidi - baseKararMidi
        val minOffset = recent.minOf { (it.snappedMidi ?: it.continuousMidi.roundToInt()) - baseKararMidi }
        val maxOffset = recent.maxOf { (it.snappedMidi ?: it.continuousMidi.roundToInt()) - baseKararMidi }

        val dominantName = perdeNameForMidi(dominantMidi, baseKararMidi, makam.id)
        val peakName = perdeNameForMidi(baseKararMidi + maxOffset, baseKararMidi, makam.id)
        val lowName = perdeNameForMidi(baseKararMidi + minOffset, baseKararMidi, makam.id)

        return when {
            // Phrase settled clearly on karar
            lastOffset in listOf(0, 12) && dominantOffset in listOf(0, 12) && dominantShare >= 0.45f -> {
                "${withLocative(kararName)} karar"
            }
            // Ascending into the upper çeşni region above güçlü
            maxOffset >= makam.splitSemitoneOffset + 2 && dominantOffset >= makam.splitSemitoneOffset -> {
                "$gucluName perdesinde · ${withDative(peakName)} çıkış"
            }
            // Descending below karar (e.g. Uşşak dropping to Rast)
            minOffset <= -2 && dominantOffset <= 0 -> {
                "$kararName perdesinde · ${withDative(lowName)} iniş"
            }
            // Strong emphasis on güçlü degree
            dominantOffset == makam.gucluOffset || dominantOffset == makam.gucluOffset + 12 -> {
                "$kararName perdesinde · $gucluName vurgusu"
            }
            // Descending from upper region toward karar
            recent.size >= 4 && lastOffset < dominantOffset && dominantOffset >= makam.splitSemitoneOffset - 1 -> {
                "${withAblative(dominantName)} iniş"
            }
            // Dwelling on a characteristic middle degree (e.g. Çargâh merkezli seyir)
            dominantOffset in 1 until makam.splitSemitoneOffset && dominantShare >= 0.38f -> {
                "$dominantName merkezli seyir"
            }
            else -> "$kararName perdesinde"
        }
    }

    private val backVowels = setOf('a', 'ı', 'o', 'u', 'â', 'î' /* note: î handled via override */, 'û')
    private val voicelessEndings = setOf('f', 's', 't', 'k', 'ç', 'ş', 'h', 'p')
    private val allVowels = setOf('a', 'e', 'ı', 'i', 'o', 'ö', 'u', 'ü', 'â', 'î', 'û')

    private fun isBackVowel(word: String): Boolean {
        val lower = word.lowercase()
        for (i in lower.length - 1 downTo 0) {
            val c = lower[i]
            if (c in allVowels) {
                return c == 'a' || c == 'ı' || c == 'o' || c == 'u' || c == 'â' || c == 'û'
            }
        }
        return true
    }

    private fun endsWithVowel(word: String): Boolean {
        val last = word.lowercase().lastOrNull() ?: return false
        return last in allVowels
    }

    private fun endsWithVoiceless(word: String): Boolean {
        val last = word.lowercase().lastOrNull() ?: return false
        return last in voicelessEndings
    }

    private fun withLocative(name: String): String {
        val cons = if (endsWithVoiceless(name)) "t" else "d"
        val vowel = if (isBackVowel(name)) "a" else "e"
        return "$name'$cons$vowel"
    }

    private fun withAblative(name: String): String {
        val cons = if (endsWithVoiceless(name)) "t" else "d"
        val vowel = if (isBackVowel(name)) "a" else "e"
        return "$name'${cons}${vowel}n"
    }

    private fun withDative(name: String): String {
        val buffer = if (endsWithVowel(name)) "y" else ""
        val vowel = if (isBackVowel(name)) "a" else "e"
        return "$name'$buffer$vowel"
    }
}
