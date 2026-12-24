package com.example.audio

import kotlin.math.abs
import kotlin.math.roundToInt

enum class VocalSnapStrength(
    val snapWindowCents: Float,
    val hysteresisCents: Float,
    val holdFramesToSwitch: Int,
) {
    SOFT(snapWindowCents = 22f, hysteresisCents = 12f, holdFramesToSwitch = 2),
    BALANCED(snapWindowCents = 38f, hysteresisCents = 18f, holdFramesToSwitch = 2),
    STRONG(snapWindowCents = 50f, hysteresisCents = 26f, holdFramesToSwitch = 3),
}

data class VocalSnapResult(
    val targetMidi: Int,
    val isSnapped: Boolean,
)

/**
 * Hysteresis-backed note snapper that stabilizes vocal vibrato onto the nearest semitone
 * while transitioning cleanly when the singer genuinely moves to another note.
 */
class VocalNoteSnapper {
    private var latchedMidi: Int? = null
    private var pendingMidi: Int? = null
    private var pendingCount: Int = 0

    fun reset() {
        latchedMidi = null
        pendingMidi = null
        pendingCount = 0
    }

    fun process(
        continuousMidi: Float,
        strength: VocalSnapStrength,
    ): VocalSnapResult {
        val nearestMidi = continuousMidi.roundToInt()
        val rawCentsFromNearest = abs((continuousMidi - nearestMidi) * 100f)

        val currentLatch = latchedMidi
        if (currentLatch == null) {
            return if (rawCentsFromNearest <= strength.snapWindowCents) {
                latchedMidi = nearestMidi
                pendingMidi = null
                pendingCount = 0
                VocalSnapResult(targetMidi = nearestMidi, isSnapped = true)
            } else {
                VocalSnapResult(targetMidi = nearestMidi, isSnapped = false)
            }
        }

        val centsFromLatch = abs((continuousMidi - currentLatch) * 100f)
        val stayLimitCents = 50f + strength.hysteresisCents

        // Stay locked on the current note through vibrato swings within hysteresis band
        if (centsFromLatch <= stayLimitCents) {
            pendingMidi = null
            pendingCount = 0
            return VocalSnapResult(targetMidi = currentLatch, isSnapped = true)
        }

        // Large jump (> 1.25 semitones) switches immediately without waiting for hold frames
        if (centsFromLatch > 125f) {
            latchedMidi = nearestMidi
            pendingMidi = null
            pendingCount = 0
            return VocalSnapResult(
                targetMidi = nearestMidi,
                isSnapped = rawCentsFromNearest <= strength.snapWindowCents,
            )
        }

        // Moderate move into neighboring semitone: require brief hold confirmation to avoid flutter
        if (pendingMidi == nearestMidi) {
            pendingCount++
        } else {
            pendingMidi = nearestMidi
            pendingCount = 1
        }

        return if (pendingCount >= strength.holdFramesToSwitch) {
            latchedMidi = nearestMidi
            pendingMidi = null
            pendingCount = 0
            VocalSnapResult(
                targetMidi = nearestMidi,
                isSnapped = true,
            )
        } else {
            VocalSnapResult(targetMidi = currentLatch, isSnapped = true)
        }
    }
}
