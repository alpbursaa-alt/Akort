package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.InstrumentId
import com.example.audio.MicSensitivity
import com.example.audio.MusicTheory
import com.example.audio.NeedleSmoothing
import com.example.audio.VocalSnapStrength
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.tunerDataStore: DataStore<Preferences> by preferencesDataStore(name = "akort_studyo_prefs")

data class TunerPreferences(
    val a4Hz: Int = MusicTheory.DEFAULT_A4_HZ,
    val toleranceCents: Int = 5,
    val sensitivity: MicSensitivity = MicSensitivity.MEDIUM,
    val smoothing: NeedleSmoothing = NeedleSmoothing.BALANCED,
    val instrumentId: InstrumentId = InstrumentId.CHROMATIC,
    val toneVolume: Float = 0.72f,
    val vocalSnapEnabled: Boolean = false,
    val vocalSnapStrength: VocalSnapStrength = VocalSnapStrength.BALANCED,
    val vocalSustainHoldEnabled: Boolean = true,
    val vocalSustainHoldSeconds: Int = 2,
    val usePerdeLabelsOnGraph: Boolean = true,
)

class TunerPreferencesRepository(private val context: Context) {
    private object Keys {
        val A4_HZ = intPreferencesKey("a4_hz")
        val TOLERANCE_CENTS = intPreferencesKey("tolerance_cents")
        val SENSITIVITY = stringPreferencesKey("sensitivity")
        val SMOOTHING = stringPreferencesKey("smoothing")
        val INSTRUMENT_ID = stringPreferencesKey("instrument_id")
        val TONE_VOLUME = floatPreferencesKey("tone_volume")
        val VOCAL_SNAP_ENABLED = booleanPreferencesKey("vocal_snap_enabled")
        val VOCAL_SNAP_STRENGTH = stringPreferencesKey("vocal_snap_strength")
        val VOCAL_SUSTAIN_HOLD_ENABLED = booleanPreferencesKey("vocal_sustain_hold_enabled")
        val VOCAL_SUSTAIN_HOLD_SECONDS = intPreferencesKey("vocal_sustain_hold_seconds")
        val USE_PERDE_LABELS_ON_GRAPH = booleanPreferencesKey("use_perde_labels_on_graph")
    }

    val preferences: Flow<TunerPreferences> = context.tunerDataStore.data.map { prefs ->
        TunerPreferences(
            a4Hz = (prefs[Keys.A4_HZ] ?: MusicTheory.DEFAULT_A4_HZ)
                .coerceIn(MusicTheory.MIN_A4_HZ, MusicTheory.MAX_A4_HZ),
            toleranceCents = prefs[Keys.TOLERANCE_CENTS] ?: 5,
            sensitivity = prefs[Keys.SENSITIVITY]
                ?.let { runCatching { MicSensitivity.valueOf(it) }.getOrNull() }
                ?: MicSensitivity.MEDIUM,
            smoothing = prefs[Keys.SMOOTHING]
                ?.let { runCatching { NeedleSmoothing.valueOf(it) }.getOrNull() }
                ?: NeedleSmoothing.BALANCED,
            instrumentId = prefs[Keys.INSTRUMENT_ID]
                ?.let { runCatching { InstrumentId.valueOf(it) }.getOrNull() }
                ?: InstrumentId.CHROMATIC,
            toneVolume = (prefs[Keys.TONE_VOLUME] ?: 0.72f).coerceIn(0f, 1f),
            vocalSnapEnabled = prefs[Keys.VOCAL_SNAP_ENABLED] ?: false,
            vocalSnapStrength = prefs[Keys.VOCAL_SNAP_STRENGTH]
                ?.let { runCatching { VocalSnapStrength.valueOf(it) }.getOrNull() }
                ?: VocalSnapStrength.BALANCED,
            vocalSustainHoldEnabled = prefs[Keys.VOCAL_SUSTAIN_HOLD_ENABLED] ?: true,
            vocalSustainHoldSeconds = (prefs[Keys.VOCAL_SUSTAIN_HOLD_SECONDS] ?: 2).coerceIn(1, 3),
            usePerdeLabelsOnGraph = prefs[Keys.USE_PERDE_LABELS_ON_GRAPH] ?: true,
        )
    }

    suspend fun setA4Hz(a4Hz: Int) {
        context.tunerDataStore.edit { it[Keys.A4_HZ] = a4Hz.coerceIn(MusicTheory.MIN_A4_HZ, MusicTheory.MAX_A4_HZ) }
    }

    suspend fun setToleranceCents(cents: Int) {
        context.tunerDataStore.edit { it[Keys.TOLERANCE_CENTS] = cents }
    }

    suspend fun setSensitivity(sensitivity: MicSensitivity) {
        context.tunerDataStore.edit { it[Keys.SENSITIVITY] = sensitivity.name }
    }

    suspend fun setSmoothing(smoothing: NeedleSmoothing) {
        context.tunerDataStore.edit { it[Keys.SMOOTHING] = smoothing.name }
    }

    suspend fun setInstrumentId(id: InstrumentId) {
        context.tunerDataStore.edit { it[Keys.INSTRUMENT_ID] = id.name }
    }

    suspend fun setToneVolume(volume: Float) {
        context.tunerDataStore.edit { it[Keys.TONE_VOLUME] = volume.coerceIn(0f, 1f) }
    }

    suspend fun setVocalSnapEnabled(enabled: Boolean) {
        context.tunerDataStore.edit { it[Keys.VOCAL_SNAP_ENABLED] = enabled }
    }

    suspend fun setVocalSnapStrength(strength: VocalSnapStrength) {
        context.tunerDataStore.edit { it[Keys.VOCAL_SNAP_STRENGTH] = strength.name }
    }

    suspend fun setVocalSustainHoldEnabled(enabled: Boolean) {
        context.tunerDataStore.edit { it[Keys.VOCAL_SUSTAIN_HOLD_ENABLED] = enabled }
    }

    suspend fun setVocalSustainHoldSeconds(seconds: Int) {
        context.tunerDataStore.edit { it[Keys.VOCAL_SUSTAIN_HOLD_SECONDS] = seconds.coerceIn(1, 3) }
    }

    suspend fun setUsePerdeLabelsOnGraph(enabled: Boolean) {
        context.tunerDataStore.edit { it[Keys.USE_PERDE_LABELS_ON_GRAPH] = enabled }
    }

    suspend fun resetDefaults() {
        context.tunerDataStore.edit { it.clear() }
    }
}
