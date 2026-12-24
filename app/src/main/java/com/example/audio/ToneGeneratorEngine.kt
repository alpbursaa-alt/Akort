package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Low-latency warm harmonic PCM synthesizer backed by AudioTrack.
 * Subtle 2nd & 3rd overtones ensure low strings (guitar E2, baglama) remain clearly audible on phone speakers,
 * while smooth attack/release envelopes prevent audible popping/clicking.
 */
class ToneGeneratorEngine(
    private val sampleRate: Int = 44100,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null
    @Volatile
    private var targetVolume: Float = 0.7f
    @Volatile
    private var stopRequested: Boolean = false

    fun setVolume(volume: Float) {
        targetVolume = volume.coerceIn(0f, 1f)
    }

    fun play(
        frequencyHz: Float,
        continuous: Boolean,
        durationMs: Long = 2200L,
        onFinished: () -> Unit = {},
    ) {
        stopImmediate()
        stopRequested = false

        playJob = scope.launch {
            val chunkSamples = 2048
            val minBuffer = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            val bufferBytes = maxOf(minBuffer, chunkSamples * 2)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Throwable) {
                onFinished()
                return@launch
            }

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                onFinished()
                return@launch
            }

            val pcm = ShortArray(chunkSamples)
            val attackSamples = (sampleRate * 0.025f).toInt()
            val releaseSamples = (sampleRate * 0.045f).toInt()
            val totalPulseSamples = (sampleRate * (durationMs / 1000f)).toInt()
            var sampleIndex = 0
            var phase = 0.0
            val phaseInc = 2.0 * PI * frequencyHz / sampleRate
            var releaseRemaining = -1

            try {
                track.play()
                while (isActive) {
                    if ((stopRequested || (!continuous && sampleIndex >= totalPulseSamples)) && releaseRemaining < 0) {
                        releaseRemaining = releaseSamples
                    }

                    for (i in 0 until chunkSamples) {
                        val env = when {
                            releaseRemaining >= 0 -> {
                                val r = releaseRemaining.toFloat() / releaseSamples
                                releaseRemaining--
                                r.coerceIn(0f, 1f)
                            }
                            sampleIndex < attackSamples -> {
                                sampleIndex.toFloat() / attackSamples
                            }
                            !continuous && totalPulseSamples > releaseSamples -> {
                                val tailStart = totalPulseSamples - (sampleRate * 0.55f).toInt()
                                if (sampleIndex > tailStart) {
                                    val decay = 1f - (sampleIndex - tailStart).toFloat() / (totalPulseSamples - tailStart)
                                    decay.coerceIn(0f, 1f)
                                } else {
                                    1f
                                }
                            }
                            else -> 1f
                        }

                        // Warm tuning fork / plucked string harmonic blend
                        val fundamental = sin(phase) * 0.72
                        val secondHarmonic = sin(phase * 2.0) * 0.20
                        val thirdHarmonic = sin(phase * 3.0) * 0.08
                        val value = (fundamental + secondHarmonic + thirdHarmonic) * env * targetVolume

                        pcm[i] = (value * Short.MAX_VALUE * 0.85).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            .toShort()

                        phase += phaseInc
                        if (phase > 2.0 * PI) phase -= 2.0 * PI
                        sampleIndex++
                    }

                    track.write(pcm, 0, chunkSamples)

                    if (releaseRemaining < 0 && !continuous && sampleIndex >= totalPulseSamples) {
                        break
                    }
                    if (releaseRemaining < 0 && stopRequested) {
                        break
                    }
                    if (releaseRemaining == 0 || releaseRemaining < -1) {
                        break
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            } finally {
                try {
                    track.pause()
                    track.flush()
                    track.stop()
                } catch (_: Throwable) {
                }
                track.release()
                onFinished()
            }
        }
    }

    fun stop() {
        stopRequested = true
    }

    fun stopImmediate() {
        stopRequested = true
        playJob?.cancel()
        playJob = null
    }
}
