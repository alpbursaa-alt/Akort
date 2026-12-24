package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.InstrumentId
import com.example.audio.MicSensitivity
import com.example.audio.MusicTheory
import com.example.audio.NeedleSmoothing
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
)

class TunerPreferencesRepository(private val context: Context) {
    private object Keys {
        val A4_HZ = intPreferencesKey("a4_hz")
        val TOLERANCE_CENTS = intPreferencesKey("tolerance_cents")
        val SENSITIVITY = stringPreferencesKey("sensitivity")
        val SMOOTHING = stringPreferencesKey("smoothing")
        val INSTRUMENT_ID = stringPreferencesKey("instrument_id")
        val TONE_VOLUME = floatPreferencesKey("tone_volume")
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

    suspend fun resetDefaults() {
        context.tunerDataStore.edit { it.clear() }
    }
}
