package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.InstrumentId
import com.example.audio.MusicTheory
import com.example.audio.StringTarget
import com.example.ui.TunerUiState
import com.example.ui.TuningStatus
import com.example.ui.components.AnalogArcGauge
import com.example.ui.components.DualNoteDisplay
import com.example.ui.components.MicrophonePermissionCard
import com.example.ui.components.SignalLevelBar
import com.example.ui.theme.AkortTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

@Composable
fun TunerScreen(
    uiState: TunerUiState,
    showSettingsFallback: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectInstrument: (InstrumentId) -> Unit,
    onToggleLockString: (String?) -> Unit,
    onPlayStringTone: (StringTarget) -> Unit,
    onStopTone: () -> Unit,
    onToggleMicMute: () -> Unit,
    onToggleVocalSnap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio
    val preset = uiState.activePreset
    val a4Hz = uiState.preferences.a4Hz.toFloat()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Instrument preset strip
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(MusicTheory.PRESETS, key = { it.id.name }) { item ->
                    val isSelected = item.id == preset.id
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectInstrument(item.id) },
                        leadingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = if (item.isVocalMode) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else null,
                        label = {
                            Text(
                                text = stringResource(item.nameRes),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                maxLines = 1,
                            )
                        },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = studio.surfaceCard,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = studio.inTuneDim,
                            selectedLabelColor = studio.inTune,
                            selectedLeadingIconColor = studio.inTune,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = studio.borderSubtle,
                            selectedBorderColor = studio.inTune.copy(alpha = 0.6f),
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("instrument_chip_${item.id.name.lowercase()}"),
                    )
                }
            }

            // Subtitle describing selected preset
            Text(
                text = stringResource(preset.descriptionRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )

            // Main content area: permission card or active tuner deck
            if (!uiState.hasMicPermission) {
                MicrophonePermissionCard(
                    showSettingsFallback = showSettingsFallback,
                    onRequestPermission = onRequestPermission,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                )
            } else {
                Spacer(modifier = Modifier.height(6.dp))

                // Active tuner centerpiece card with analog gauge + dual notation readout
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .background(studio.surfaceCard, RoundedCornerShape(28.dp))
                        .border(
                            width = 1.dp,
                            color = if (uiState.tuningStatus == TuningStatus.IN_TUNE && uiState.isListening) {
                                studio.inTune.copy(alpha = 0.55f)
                            } else {
                                studio.borderSubtle
                            },
                            shape = RoundedCornerShape(28.dp),
                        )
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AnalogArcGauge(
                        centsDeviation = uiState.detectedPitch?.centsDeviation ?: 0f,
                        toleranceCents = uiState.preferences.toleranceCents,
                        status = uiState.tuningStatus,
                        isActive = uiState.isListening && uiState.detectedPitch != null && uiState.tuningStatus != TuningStatus.IDLE,
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    DualNoteDisplay(
                        detectedPitch = uiState.detectedPitch,
                        status = uiState.tuningStatus,
                        isVocalMode = preset.isVocalMode,
                        isListening = uiState.isListening,
                        isMuted = uiState.isMicMuted,
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    SignalLevelBar(
                        level = uiState.signalNormalized,
                        isActive = uiState.isListening && !uiState.isMicMuted,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }

                // Quick optional Vibrato Note Snap toggle when in Vocal mode
                if (preset.isVocalMode) {
                    Spacer(modifier = Modifier.height(10.dp))
                    FilterChip(
                        selected = uiState.preferences.vocalSnapEnabled,
                        onClick = onToggleVocalSnap,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = {
                            Text(
                                text = stringResource(R.string.vocal_snap_chip_label),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = studio.surfaceCard,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = studio.inTuneDim,
                            selectedLabelColor = studio.inTune,
                            selectedLeadingIconColor = studio.inTune,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = uiState.preferences.vocalSnapEnabled,
                            borderColor = studio.borderStrong,
                            selectedBorderColor = studio.inTune.copy(alpha = 0.65f),
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("tuner_vocal_snap_toggle"),
                    )
                }

                // Mic error notice if any
                AnimatedVisibility(visible = uiState.micError != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = studio.offTuneDim,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .border(1.dp, studio.offTune.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_mic_error),
                            style = MaterialTheme.typography.bodyMedium,
                            color = studio.offTune,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }

                // Active reference tone banner if playing from a string tap
                AnimatedVisibility(
                    visible = uiState.playingMidi != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = studio.infoAccentDim,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .border(1.dp, studio.infoAccent.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = null,
                                    tint = studio.infoAccent,
                                )
                                Text(
                                    text = "${stringResource(R.string.tone_playing_label)}: ${uiState.playingLabel ?: ""}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = studio.infoAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = onStopTone,
                                modifier = Modifier.testTag("stop_inline_tone_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = stringResource(R.string.action_stop_tone),
                                    tint = studio.infoAccent,
                                )
                            }
                        }
                    }
                }

                // Target string pills (only for stringed instrument presets)
                if (preset.strings.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.label_target_note),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilterChip(
                            selected = uiState.lockedStringId == null,
                            onClick = { onToggleLockString(null) },
                            label = {
                                Text(
                                    text = stringResource(R.string.action_auto),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = studio.surfaceCard,
                                selectedContainerColor = studio.infoAccentDim,
                                selectedLabelColor = studio.infoAccent,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("auto_string_chip"),
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        preset.strings.forEach { target ->
                            val isLocked = uiState.lockedStringId == target.id
                            val isMatched = uiState.lockedStringId == null &&
                                uiState.detectedPitch?.matchedString?.id == target.id &&
                                uiState.tuningStatus != TuningStatus.IDLE
                            val isPlaying = uiState.playingMidi == target.midiNumber
                            val info = target.noteInfo(a4Hz)

                            StringTargetCard(
                                target = target,
                                international = info.internationalFull,
                                solfege = info.solfegeFull,
                                freqHz = info.frequencyHz,
                                isSelected = isLocked || isMatched,
                                isLocked = isLocked,
                                isPlayingTone = isPlaying,
                                onSelect = { onToggleLockString(target.id) },
                                onPlayTone = { onPlayStringTone(target) },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Primary Mic Listen / Pause button
                val buttonBg by animateColorAsState(
                    targetValue = if (uiState.isMicMuted) studio.surfaceElevated else studio.inTune,
                    label = "mic_btn_bg",
                )
                val buttonFg by animateColorAsState(
                    targetValue = if (uiState.isMicMuted) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onPrimary,
                    label = "mic_btn_fg",
                )

                Button(
                    onClick = onToggleMicMute,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = buttonBg,
                        contentColor = buttonFg,
                    ),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("toggle_mic_button"),
                    contentPadding = PaddingValues(horizontal = 28.dp),
                ) {
                    Icon(
                        imageVector = if (uiState.isMicMuted) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        contentDescription = stringResource(R.string.cd_toggle_microphone),
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.size(10.dp))
                    Text(
                        text = if (uiState.isMicMuted) {
                            stringResource(R.string.action_listen)
                        } else {
                            stringResource(R.string.action_mute)
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
    }
}

@Composable
private fun StringTargetCard(
    target: StringTarget,
    international: String,
    solfege: String,
    freqHz: Float,
    isSelected: Boolean,
    isLocked: Boolean,
    isPlayingTone: Boolean,
    onSelect: () -> Unit,
    onPlayTone: () -> Unit,
) {
    val studio = AkortTheme.studio
    val borderColor = when {
        isPlayingTone -> studio.infoAccent
        isLocked -> studio.inTune
        isSelected -> studio.inTune.copy(alpha = 0.65f)
        else -> studio.borderStrong
    }
    val bgColor = when {
        isPlayingTone -> studio.infoAccentDim
        isLocked -> studio.inTuneDim
        isSelected -> studio.surfaceElevated
        else -> studio.surfaceCard
    }

    Column(
        modifier = Modifier
            .widthIn(min = 96.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .border(1.2.dp, borderColor, RoundedCornerShape(18.dp))
            .clickable(onClick = onSelect)
            .padding(top = 10.dp, bottom = 4.dp, start = 10.dp, end = 10.dp)
            .testTag("string_card_${target.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = target.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected || isPlayingTone) MaterialTheme.colorScheme.onBackground else studio.textMuted,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = international,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = if (isLocked) studio.inTune else MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = solfege,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = if (isLocked) studio.inTune.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = String.format(Locale.US, "%.1f Hz", freqHz),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = studio.textMuted,
        )

        IconButton(
            onClick = onPlayTone,
            modifier = Modifier.testTag("play_string_tone_${target.id}"),
        ) {
            Icon(
                imageVector = if (isPlayingTone) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = stringResource(R.string.cd_play_string_tone, "$international / $solfege"),
                tint = if (isPlayingTone) studio.infoAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
