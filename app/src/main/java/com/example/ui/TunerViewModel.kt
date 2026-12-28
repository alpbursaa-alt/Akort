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
import com.example.audio.PitchHistoryPoint
import com.example.audio.SecondNoteBucket
import com.example.audio.StringTarget
import com.example.audio.ToneGeneratorEngine
import com.example.audio.MakamEstimation
import com.example.audio.TurkishMakamAnalyzer
import com.example.audio.VocalNoteSnapper
import com.example.audio.VocalSessionTimeline
import com.example.audio.VocalSnapStrength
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
    // Vocal pitch session history & timeline inspection
    val isGraphPaused: Boolean = false,
    val graphWindowSeconds: Int = 30,
    val sessionElapsedSec: Float = 0f,
    val selectedTimestampSec: Float? = null,
    val pitchHistory: List<PitchHistoryPoint> = emptyList(),
    val secondBuckets: List<SecondNoteBucket> = emptyList(),
    val lowestNote: NoteInfo? = null,
    val highestNote: NoteInfo? = null,
    val lastDetectedNote: NoteInfo? = null,
    val makamEstimation: MakamEstimation = MakamEstimation(),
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

    val inspectedPoint: PitchHistoryPoint?
        get() {
            val targetSec = selectedTimestampSec ?: return null
            val voiced = pitchHistory.filter { it.isVoiced }
            if (voiced.isEmpty()) return null
            return voiced.minByOrNull { abs(it.elapsedSec - targetSec) }
        }
}

class TunerViewModel(application: Application) : AndroidViewModel(application) {
    private val preferencesRepo = TunerPreferencesRepository(application.applicationContext)
    private val audioEngine = AudioInputEngine()
    private val toneEngine = ToneGeneratorEngine()
    private val vocalSnapper = VocalNoteSnapper()
    private val makamAnalyzer = TurkishMakamAnalyzer()

    private val _uiState = MutableStateFlow(TunerUiState())
    val uiState: StateFlow<TunerUiState> = _uiState.asStateFlow()

    private var captureJob: Job? = null
    private var lastVoicedTimeMs: Long = 0L
    private var sessionOriginMs: Long = 0L
    private var isAppInForeground: Boolean = false
    private var lastBucketRecomputeMs: Long = 0L
    private var lastMakamRecomputeMs: Long = 0L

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
                        secondBuckets = VocalSessionTimeline.buildSecondBuckets(
                            points = state.pitchHistory,
                            a4Hz = prefs.a4Hz.toFloat(),
                            toleranceCents = prefs.toleranceCents.toFloat(),
                            snapDisplayEnabled = prefs.vocalSnapEnabled,
                        ),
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
        if (!willUnmute) vocalSnapper.reset()
        _uiState.update {
            it.copy(
                isMicMuted = !willUnmute,
                micError = if (willUnmute) null else it.micError,
            )
        }
        updateCaptureLifecycle()
    }

    fun selectInstrument(id: InstrumentId) {
        vocalSnapper.reset()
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

    fun toggleVocalSnap() {
        val nextEnabled = !_uiState.value.preferences.vocalSnapEnabled
        vocalSnapper.reset()
        _uiState.update { state ->
            val updatedPrefs = state.preferences.copy(vocalSnapEnabled = nextEnabled)
            state.copy(
                preferences = updatedPrefs,
                secondBuckets = VocalSessionTimeline.buildSecondBuckets(
                    points = state.pitchHistory,
                    a4Hz = updatedPrefs.a4Hz.toFloat(),
                    toleranceCents = updatedPrefs.toleranceCents.toFloat(),
                    snapDisplayEnabled = nextEnabled,
                ),
            )
        }
        viewModelScope.launch {
            preferencesRepo.setVocalSnapEnabled(nextEnabled)
        }
    }

    fun updateVocalSnapStrength(strength: VocalSnapStrength) {
        vocalSnapper.reset()
        _uiState.update {
            it.copy(preferences = it.preferences.copy(vocalSnapStrength = strength))
        }
        viewModelScope.launch {
            preferencesRepo.setVocalSnapStrength(strength)
        }
    }

    fun toggleVocalSustainHold() {
        val nextEnabled = !_uiState.value.preferences.vocalSustainHoldEnabled
        _uiState.update {
            it.copy(preferences = it.preferences.copy(vocalSustainHoldEnabled = nextEnabled))
        }
        viewModelScope.launch {
            preferencesRepo.setVocalSustainHoldEnabled(nextEnabled)
        }
    }

    fun setVocalSustainHoldSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(1, 3)
        _uiState.update {
            it.copy(preferences = it.preferences.copy(vocalSustainHoldSeconds = clamped))
        }
        viewModelScope.launch {
            preferencesRepo.setVocalSustainHoldSeconds(clamped)
        }
    }

    fun toggleGraphPerdeLabels() {
        val nextEnabled = !_uiState.value.preferences.usePerdeLabelsOnGraph
        _uiState.update {
            it.copy(preferences = it.preferences.copy(usePerdeLabelsOnGraph = nextEnabled))
        }
        viewModelScope.launch {
            preferencesRepo.setUsePerdeLabelsOnGraph(nextEnabled)
        }
    }

    fun toggleGraphPause() {
        _uiState.update { it.copy(isGraphPaused = !it.isGraphPaused) }
    }

    fun setGraphWindowSeconds(seconds: Int) {
        val clamped = when {
            seconds <= 10 -> 10
            seconds <= 30 -> 30
            else -> 60
        }
        makamAnalyzer.reset()
        _uiState.update { state ->
            state.copy(
                graphWindowSeconds = clamped,
                makamEstimation = makamAnalyzer.analyze(
                    points = state.pitchHistory,
                    a4Hz = state.preferences.a4Hz.toFloat(),
                    windowSeconds = clamped,
                    sessionElapsedSec = state.sessionElapsedSec,
                ),
            )
        }
    }

    fun selectInspectTime(elapsedSec: Float) {
        _uiState.update { state ->
            val visibleStart = (state.sessionElapsedSec - state.graphWindowSeconds).coerceAtLeast(0f)
            val nextWindow = if (elapsedSec < visibleStart) {
                val needed = state.sessionElapsedSec - elapsedSec + 1f
                if (needed <= 30f) 30 else 60
            } else {
                state.graphWindowSeconds
            }
            val nextMakam = if (nextWindow != state.graphWindowSeconds) {
                makamAnalyzer.reset()
                makamAnalyzer.analyze(
                    points = state.pitchHistory,
                    a4Hz = state.preferences.a4Hz.toFloat(),
                    windowSeconds = nextWindow,
                    sessionElapsedSec = state.sessionElapsedSec,
                )
            } else {
                state.makamEstimation
            }
            state.copy(
                selectedTimestampSec = elapsedSec,
                graphWindowSeconds = nextWindow,
                makamEstimation = nextMakam,
            )
        }
    }

    fun clearInspection() {
        _uiState.update { it.copy(selectedTimestampSec = null) }
    }

    fun clearGraphHistory() {
        sessionOriginMs = 0L
        lastBucketRecomputeMs = 0L
        lastMakamRecomputeMs = 0L
        vocalSnapper.reset()
        makamAnalyzer.reset()
        _uiState.update {
            it.copy(
                sessionElapsedSec = 0f,
                selectedTimestampSec = null,
                pitchHistory = emptyList(),
                secondBuckets = emptyList(),
                lowestNote = null,
                highestNote = null,
                lastDetectedNote = null,
                makamEstimation = MakamEstimation(),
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
        _uiState.update { state ->
            state.copy(
                preferences = state.preferences.copy(a4Hz = clamped),
                makamEstimation = makamAnalyzer.analyze(
                    points = state.pitchHistory,
                    a4Hz = clamped.toFloat(),
                    windowSeconds = state.graphWindowSeconds,
                    sessionElapsedSec = state.sessionElapsedSec,
                ),
            )
        }
        viewModelScope.launch { preferencesRepo.setA4Hz(clamped) }
    }

    fun updateToleranceCents(cents: Int) {
        _uiState.update { state ->
            val updatedPrefs = state.preferences.copy(toleranceCents = cents)
            state.copy(
                preferences = updatedPrefs,
                secondBuckets = VocalSessionTimeline.buildSecondBuckets(
                    points = state.pitchHistory,
                    a4Hz = updatedPrefs.a4Hz.toFloat(),
                    toleranceCents = cents.toFloat(),
                    snapDisplayEnabled = updatedPrefs.vocalSnapEnabled,
                ),
            )
        }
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
        vocalSnapper.reset()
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
                minFreqHzProvider = {
                    val s = _uiState.value
                    if (s.currentTab == AppTab.VOCAL_GRAPH) 65f else s.activePreset.minFreqHz
                },
                maxFreqHzProvider = {
                    val s = _uiState.value
                    if (s.currentTab == AppTab.VOCAL_GRAPH) 1150f else s.activePreset.maxFreqHz
                },
                isVocalFocusedProvider = {
                    val s = _uiState.value
                    s.currentTab == AppTab.VOCAL_GRAPH || s.activePreset.isVocalMode
                },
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
        vocalSnapper.reset()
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
        val isVocalContext = state.activePreset.isVocalMode || state.currentTab == AppTab.VOCAL_GRAPH
        val snapActive = state.preferences.vocalSnapEnabled && isVocalContext

        if (frequencyHz > 0f && sessionOriginMs == 0L && !state.isGraphPaused) {
            sessionOriginMs = timestampMs
        }
        val elapsedSec = if (sessionOriginMs > 0L) {
            ((timestampMs - sessionOriginMs) / 1000f).coerceAtLeast(0f)
        } else {
            0f
        }

        if (frequencyHz > 0f) {
            lastVoicedTimeMs = timestampMs
            val rawDetected = MusicTheory.analyzeFrequency(
                frequencyHz = frequencyHz,
                confidence = confidence,
                rmsDb = rmsDb,
                a4Hz = a4,
                preset = preset,
                lockedStringId = state.lockedStringId,
            )

            // Always compute vocal snap candidate inside vocal context so toggling ON/OFF reveals history immediately
            val snapResult = if (isVocalContext) {
                vocalSnapper.process(rawDetected.continuousMidi, state.preferences.vocalSnapStrength)
            } else {
                null
            }

            val detected = if (snapActive && snapResult != null && snapResult.isSnapped) {
                val snappedNote = MusicTheory.noteInfoFromMidi(snapResult.targetMidi, a4)
                val rawFromSnapped = ((rawDetected.continuousMidi - snapResult.targetMidi) * 100f)
                    .coerceIn(-75f, 75f)
                rawDetected.copy(
                    note = snappedNote,
                    centsDeviation = 0f,
                    rawCentsDeviation = rawFromSnapped,
                    isVibratoSnapped = true,
                )
            } else {
                rawDetected
            }

            val status = if (detected.isVibratoSnapped) {
                TuningStatus.IN_TUNE
            } else {
                classifyStatus(detected.centsDeviation, tolerance)
            }

            val shouldRecomputeBuckets = (timestampMs - lastBucketRecomputeMs) >= 220L
            if (shouldRecomputeBuckets) {
                lastBucketRecomputeMs = timestampMs
            }
            val shouldRecomputeMakam = (timestampMs - lastMakamRecomputeMs) >= 400L
            if (shouldRecomputeMakam) {
                lastMakamRecomputeMs = timestampMs
            }

            _uiState.update { current ->
                val updatedHistory = if (!current.isGraphPaused) {
                    val next = current.pitchHistory + PitchHistoryPoint(
                        timestampMs = timestampMs,
                        elapsedSec = elapsedSec,
                        continuousMidi = rawDetected.continuousMidi,
                        frequencyHz = rawDetected.frequencyHz,
                        centsDeviation = rawDetected.centsDeviation.coerceIn(-50f, 50f),
                        isVoiced = true,
                        snappedMidi = if (snapResult?.isSnapped == true) snapResult.targetMidi else null,
                    )
                    VocalSessionTimeline.trimAndCap(next, elapsedSec)
                } else {
                    current.pitchHistory
                }

                val updatedBuckets = if (!current.isGraphPaused && shouldRecomputeBuckets) {
                    VocalSessionTimeline.buildSecondBuckets(
                        points = updatedHistory,
                        a4Hz = a4,
                        toleranceCents = tolerance,
                        snapDisplayEnabled = current.preferences.vocalSnapEnabled,
                    )
                } else {
                    current.secondBuckets
                }

                val updatedMakam = if (!current.isGraphPaused && shouldRecomputeMakam) {
                    makamAnalyzer.analyze(
                        points = updatedHistory,
                        a4Hz = a4,
                        windowSeconds = current.graphWindowSeconds,
                        sessionElapsedSec = elapsedSec,
                    )
                } else {
                    current.makamEstimation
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
                    sessionElapsedSec = if (!current.isGraphPaused && sessionOriginMs > 0L) elapsedSec else current.sessionElapsedSec,
                    pitchHistory = updatedHistory,
                    secondBuckets = updatedBuckets,
                    lowestNote = lowNote,
                    highestNote = highNote,
                    lastDetectedNote = if (!current.isGraphPaused) detected.note else current.lastDetectedNote,
                    makamEstimation = updatedMakam,
                )
            }
        } else {
            val silentForMs = timestampMs - lastVoicedTimeMs
            val shouldClearStatus = silentForMs > 1600L
            if (silentForMs > 450L) {
                vocalSnapper.reset()
            }

            _uiState.update { current ->
                val updatedHistory = if (!current.isGraphPaused && current.pitchHistory.isNotEmpty()) {
                    val lastPoint = current.pitchHistory.last()
                    val next = if (lastPoint.isVoiced) {
                        current.pitchHistory + PitchHistoryPoint(
                            timestampMs = timestampMs,
                            elapsedSec = elapsedSec,
                            continuousMidi = lastPoint.continuousMidi,
                            frequencyHz = 0f,
                            centsDeviation = 0f,
                            isVoiced = false,
                            snappedMidi = null,
                        )
                    } else {
                        current.pitchHistory
                    }
                    VocalSessionTimeline.trimAndCap(next, elapsedSec)
                } else {
                    current.pitchHistory
                }

                current.copy(
                    rmsDb = rmsDb,
                    sessionElapsedSec = if (!current.isGraphPaused && sessionOriginMs > 0L) elapsedSec else current.sessionElapsedSec,
                    tuningStatus = if (shouldClearStatus) TuningStatus.IDLE else current.tuningStatus,
                    pitchHistory = updatedHistory,
                )
            }
        }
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
