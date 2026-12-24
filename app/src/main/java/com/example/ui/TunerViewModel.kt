package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioInputEngine
import com.example.audio.DetectedPitch
import com.example.audio.InstrumentId
import com.example.audio.InstrumentPreset
import com.example.audio.MicSensitivity
import com.example.audio.MusicTheory
import com.example.audio.NeedleSmoothing
import com.example.audio.NoteInfo
import com.example.audio.StringTarget
import com.example.audio.ToneGeneratorEngine
import com.example.data.TunerPreferences
import com.example.data.TunerPreferencesRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class AppTab {
    TUNER,
    VOCAL_GRAPH,
    TONE,
}

data class PitchHistoryPoint(
    val timestampMs: Long,
    val continuousMidi: Float,
    val centsDeviation: Float,
    val isVoiced: Boolean,
)

enum class TuningStatus {
    IDLE,
    IN_TUNE,
    FLAT_SLIGHT,
    FLAT_HIGH,
    SHARP_SLIGHT,
    SHARP_HIGH,
}

data class TunerUiState(
    val currentTab: AppTab = AppTab.TUNER,
    val hasMicPermission: Boolean = false,
    val isListening: Boolean = false,
    val isMicMuted: Boolean = false,
    val micError: String? = null,
    val preferences: TunerPreferences = TunerPreferences(),
    val lockedStringId: String? = null,
    val detectedPitch: DetectedPitch? = null,
    val rmsDb: Float = -90f,
    val tuningStatus: TuningStatus = TuningStatus.IDLE,
    // Vocal pitch history
    val isGraphPaused: Boolean = false,
    val pitchHistory: List<PitchHistoryPoint> = emptyList(),
    val lowestNote: NoteInfo? = null,
    val highestNote: NoteInfo? = null,
    val lastDetectedNote: NoteInfo? = null,
    // Tone generator
    val toneOctave: Int = 4,
    val isToneContinuous: Boolean = true,
    val playingMidi: Int? = null,
    val playingLabel: String? = null,
    // Dialogs
    val showSettings: Boolean = false,
) {
    val activePreset: InstrumentPreset
        get() = MusicTheory.presetById(preferences.instrumentId)

    val lockedTarget: StringTarget?
        get() = lockedStringId?.let { id -> activePreset.strings.firstOrNull { it.id == id } }

    val signalNormalized: Float
        get() = ((rmsDb + 72f) / 60f).coerceIn(0f, 1f)
}

class TunerViewModel(application: Application) : AndroidViewModel(application) {
    private val preferencesRepo = TunerPreferencesRepository(application.applicationContext)
    private val audioEngine = AudioInputEngine()
    private val toneEngine = ToneGeneratorEngine()

    private val _uiState = MutableStateFlow(TunerUiState())
    val uiState: StateFlow<TunerUiState> = _uiState.asStateFlow()

    private var captureJob: Job? = null
    private var lastVoicedTimeMs: Long = 0L
    private var isAppInForeground: Boolean = false

    init {
        viewModelScope.launch {
            preferencesRepo.preferences.collect { prefs ->
                toneEngine.setVolume(prefs.toneVolume)
                _uiState.update { state ->
                    val presetChanged = state.preferences.instrumentId != prefs.instrumentId
                    val updatedLocked = if (presetChanged) null else state.lockedStringId
                    state.copy(
                        preferences = prefs,
                        lockedStringId = updatedLocked,
                    )
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(currentTab = tab) }
        if (tab == AppTab.TONE) {
            stopAudioCapture()
        } else {
            // Avoid speaker-to-mic feedback when returning to live tuning
            if (_uiState.value.playingMidi != null) {
                stopTone()
            }
            updateCaptureLifecycle()
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasMicPermission = granted, micError = if (granted) null else it.micError) }
        updateCaptureLifecycle()
    }

    fun onAppStart() {
        isAppInForeground = true
        updateCaptureLifecycle()
    }

    fun onAppStop() {
        isAppInForeground = false
        stopAudioCapture()
        stopTone()
    }

    fun toggleMicMute() {
        val willUnmute = _uiState.value.isMicMuted
        if (willUnmute && _uiState.value.playingMidi != null) {
            stopTone()
        }
        _uiState.update {
            it.copy(
                isMicMuted = !willUnmute,
                micError = if (willUnmute) null else it.micError,
            )
        }
        updateCaptureLifecycle()
    }

    fun selectInstrument(id: InstrumentId) {
        _uiState.update {
            it.copy(
                lockedStringId = null,
                detectedPitch = null,
                tuningStatus = TuningStatus.IDLE,
                preferences = it.preferences.copy(instrumentId = id),
            )
        }
        viewModelScope.launch {
            preferencesRepo.setInstrumentId(id)
        }
    }

    fun toggleLockString(stringId: String?) {
        _uiState.update { state ->
            val next = if (stringId == null || state.lockedStringId == stringId) null else stringId
            state.copy(lockedStringId = next)
        }
    }

    fun toggleGraphPause() {
        _uiState.update { it.copy(isGraphPaused = !it.isGraphPaused) }
    }

    fun clearGraphHistory() {
        _uiState.update {
            it.copy(
                pitchHistory = emptyList(),
                lowestNote = null,
                highestNote = null,
                lastDetectedNote = null,
            )
        }
    }

    fun setToneOctave(octave: Int) {
        _uiState.update { it.copy(toneOctave = octave.coerceIn(2, 5)) }
    }

    fun setToneContinuous(continuous: Boolean) {
        _uiState.update { it.copy(isToneContinuous = continuous) }
    }

    fun setToneVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        toneEngine.setVolume(clamped)
        _uiState.update { it.copy(preferences = it.preferences.copy(toneVolume = clamped)) }
        viewModelScope.launch {
            preferencesRepo.setToneVolume(clamped)
        }
    }

    fun playOrToggleNoteTone(midiNumber: Int, customLabel: String? = null) {
        val current = _uiState.value
        if (current.playingMidi == midiNumber && current.isToneContinuous) {
            stopTone()
            return
        }

        // Mute mic temporarily while playing a reference tone inside tuner screen to avoid feedback
        if (current.currentTab != AppTab.TONE && current.isListening) {
            stopAudioCapture()
        }

        val freq = MusicTheory.frequencyFromMidi(midiNumber, current.preferences.a4Hz.toFloat())
        val noteInfo = MusicTheory.noteInfoFromMidi(midiNumber, current.preferences.a4Hz.toFloat())
        val label = customLabel ?: "${noteInfo.internationalFull} • ${noteInfo.solfegeFull}"

        _uiState.update {
            it.copy(
                playingMidi = midiNumber,
                playingLabel = label,
            )
        }

        toneEngine.play(
            frequencyHz = freq,
            continuous = current.isToneContinuous,
            onFinished = {
                viewModelScope.launch {
                    _uiState.update { state ->
                        if (state.playingMidi == midiNumber) {
                            state.copy(playingMidi = null, playingLabel = null)
                        } else {
                            state
                        }
                    }
                    if (_uiState.value.playingMidi == null) {
                        updateCaptureLifecycle()
                    }
                }
            },
        )
    }

    fun playStringReferenceTone(target: StringTarget) {
        val a4 = _uiState.value.preferences.a4Hz.toFloat()
        val info = target.noteInfo(a4)
        playOrToggleNoteTone(
            midiNumber = target.midiNumber,
            customLabel = "${target.label} (${info.internationalFull} • ${info.solfegeFull})",
        )
    }

    fun stopTone() {
        toneEngine.stopImmediate()
        _uiState.update { it.copy(playingMidi = null, playingLabel = null) }
        updateCaptureLifecycle()
    }

    fun openSettings() {
        _uiState.update { it.copy(showSettings = true) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettings = false) }
    }

    fun updateA4Hz(a4Hz: Int) {
        val clamped = a4Hz.coerceIn(MusicTheory.MIN_A4_HZ, MusicTheory.MAX_A4_HZ)
        _uiState.update { it.copy(preferences = it.preferences.copy(a4Hz = clamped)) }
        viewModelScope.launch { preferencesRepo.setA4Hz(clamped) }
    }

    fun updateToleranceCents(cents: Int) {
        _uiState.update { it.copy(preferences = it.preferences.copy(toleranceCents = cents)) }
        viewModelScope.launch { preferencesRepo.setToleranceCents(cents) }
    }

    fun updateSensitivity(sensitivity: MicSensitivity) {
        _uiState.update { it.copy(preferences = it.preferences.copy(sensitivity = sensitivity)) }
        viewModelScope.launch { preferencesRepo.setSensitivity(sensitivity) }
    }

    fun updateSmoothing(smoothing: NeedleSmoothing) {
        _uiState.update { it.copy(preferences = it.preferences.copy(smoothing = smoothing)) }
        viewModelScope.launch { preferencesRepo.setSmoothing(smoothing) }
    }

    fun resetSettings() {
        val defaults = TunerPreferences()
        toneEngine.setVolume(defaults.toneVolume)
        _uiState.update { it.copy(preferences = defaults, lockedStringId = null) }
        viewModelScope.launch { preferencesRepo.resetDefaults() }
    }

    private fun updateCaptureLifecycle() {
        val state = _uiState.value
        val shouldCapture = isAppInForeground &&
            state.hasMicPermission &&
            !state.isMicMuted &&
            state.currentTab != AppTab.TONE &&
            state.playingMidi == null

        if (shouldCapture) {
            startAudioCapture()
        } else {
            stopAudioCapture()
        }
    }

    private fun startAudioCapture() {
        if (captureJob?.isActive == true) return
        _uiState.update { it.copy(isListening = true, micError = null) }

        captureJob = viewModelScope.launch {
            audioEngine.streamFrames(
                minFreqHzProvider = { _uiState.value.activePreset.minFreqHz },
                maxFreqHzProvider = { _uiState.value.activePreset.maxFreqHz },
                sensitivityProvider = { _uiState.value.preferences.sensitivity },
                smoothingProvider = { _uiState.value.preferences.smoothing },
                onFrame = { frame ->
                    processAudioFrame(frame.frequencyHz, frame.confidence, frame.rmsDb, frame.timestampMs)
                },
                onError = { message ->
                    _uiState.update {
                        it.copy(
                            isListening = false,
                            micError = message,
                        )
                    }
                },
            )
        }
    }

    private fun stopAudioCapture() {
        captureJob?.cancel()
        captureJob = null
        _uiState.update {
            it.copy(
                isListening = false,
                rmsDb = -90f,
            )
        }
    }

    private fun processAudioFrame(
        frequencyHz: Float,
        confidence: Float,
        rmsDb: Float,
        timestampMs: Long,
    ) {
        val state = _uiState.value
        val a4 = state.preferences.a4Hz.toFloat()
        val preset = state.activePreset
        val tolerance = state.preferences.toleranceCents.toFloat()

        if (frequencyHz > 0f) {
            lastVoicedTimeMs = timestampMs
            val detected = MusicTheory.analyzeFrequency(
                frequencyHz = frequencyHz,
                confidence = confidence,
                rmsDb = rmsDb,
                a4Hz = a4,
                preset = preset,
                lockedStringId = state.lockedStringId,
            )
            val status = classifyStatus(detected.centsDeviation, tolerance)

            _uiState.update { current ->
                val updatedHistory = if (!current.isGraphPaused) {
                    val next = current.pitchHistory + PitchHistoryPoint(
                        timestampMs = timestampMs,
                        continuousMidi = detected.continuousMidi,
                        centsDeviation = detected.centsDeviation.coerceIn(-50f, 50f),
                        isVoiced = true,
                    )
                    trimHistory(next, timestampMs)
                } else {
                    current.pitchHistory
                }

                val lowNote = if (!current.isGraphPaused) {
                    if (current.lowestNote == null || detected.note.midiNumber < current.lowestNote.midiNumber) {
                        detected.note
                    } else current.lowestNote
                } else current.lowestNote

                val highNote = if (!current.isGraphPaused) {
                    if (current.highestNote == null || detected.note.midiNumber > current.highestNote.midiNumber) {
                        detected.note
                    } else current.highestNote
                } else current.highestNote

                current.copy(
                    detectedPitch = detected,
                    rmsDb = rmsDb,
                    tuningStatus = status,
                    pitchHistory = updatedHistory,
                    lowestNote = lowNote,
                    highestNote = highNote,
                    lastDetectedNote = if (!current.isGraphPaused) detected.note else current.lastDetectedNote,
                )
            }
        } else {
            // Keep last note visible briefly for readability, fade back to idle after 1.6s silence
            val silentForMs = timestampMs - lastVoicedTimeMs
            val shouldClearStatus = silentForMs > 1600L

            _uiState.update { current ->
                val updatedHistory = if (!current.isGraphPaused && current.pitchHistory.isNotEmpty()) {
                    val lastPoint = current.pitchHistory.last()
                    val next = if (lastPoint.isVoiced) {
                        current.pitchHistory + PitchHistoryPoint(
                            timestampMs = timestampMs,
                            continuousMidi = lastPoint.continuousMidi,
                            centsDeviation = 0f,
                            isVoiced = false,
                        )
                    } else {
                        current.pitchHistory
                    }
                    trimHistory(next, timestampMs)
                } else {
                    current.pitchHistory
                }

                current.copy(
                    rmsDb = rmsDb,
                    tuningStatus = if (shouldClearStatus) TuningStatus.IDLE else current.tuningStatus,
                    pitchHistory = updatedHistory,
                )
            }
        }
    }

    private fun trimHistory(
        list: List<PitchHistoryPoint>,
        nowMs: Long,
        windowMs: Long = 10_500L,
    ): List<PitchHistoryPoint> {
        val cutoff = nowMs - windowMs
        return list.filter { it.timestampMs >= cutoff }.takeLast(320)
    }

    private fun classifyStatus(cents: Float, tolerance: Float): TuningStatus {
        val absCents = abs(cents)
        return when {
            absCents <= tolerance -> TuningStatus.IN_TUNE
            cents < 0f && absCents <= 18f -> TuningStatus.FLAT_SLIGHT
            cents < 0f -> TuningStatus.FLAT_HIGH
            absCents <= 18f -> TuningStatus.SHARP_SLIGHT
            else -> TuningStatus.SHARP_HIGH
        }
    }

    override fun onCleared() {
        captureJob?.cancel()
        toneEngine.stopImmediate()
        super.onCleared()
    }
}
