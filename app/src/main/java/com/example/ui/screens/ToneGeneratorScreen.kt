package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.MusicTheory
import com.example.audio.StringTarget
import com.example.ui.TunerUiState
import com.example.ui.theme.AkortTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun ToneGeneratorScreen(
    uiState: TunerUiState,
    onSelectOctave: (Int) -> Unit,
    onSetContinuous: (Boolean) -> Unit,
    onVolumeChanged: (Float) -> Unit,
    onPlayNote: (Int) -> Unit,
    onPlayStringTone: (StringTarget) -> Unit,
    onStopTone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio
    val a4Hz = uiState.preferences.a4Hz.toFloat()
    val isPlaying = uiState.playingMidi != null
    val preset = uiState.activePreset

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.tone_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.tone_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Active wave visualizer & stop banner
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = if (isPlaying) studio.infoAccentDim else studio.surfaceCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (isPlaying) studio.infoAccent.copy(alpha = 0.55f) else studio.borderSubtle,
                        RoundedCornerShape(22.dp),
                    ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    WaveBanner(
                        isPlaying = isPlaying,
                        modifier = Modifier
                            .size(width = 76.dp, height = 38.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPlaying) {
                                uiState.playingLabel ?: stringResource(R.string.tone_playing_label)
                            } else {
                                stringResource(R.string.tone_idle_label)
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isPlaying) studio.infoAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isPlaying && uiState.playingMidi != null) {
                            val hz = MusicTheory.frequencyFromMidi(uiState.playingMidi, a4Hz)
                            Text(
                                text = String.format(Locale.US, "%.2f Hz", hz),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (isPlaying) {
                        IconButton(
                            onClick = onStopTone,
                            modifier = Modifier.testTag("tone_stop_button"),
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

            // Playback mode toggle + Octave selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = uiState.isToneContinuous,
                    onClick = { onSetContinuous(true) },
                    label = {
                        Text(
                            text = stringResource(R.string.tone_mode_continuous),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = studio.surfaceCard,
                        selectedContainerColor = studio.inTuneDim,
                        selectedLabelColor = studio.inTune,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("tone_mode_continuous_chip"),
                )
                FilterChip(
                    selected = !uiState.isToneContinuous,
                    onClick = { onSetContinuous(false) },
                    label = {
                        Text(
                            text = stringResource(R.string.tone_mode_pulse),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = studio.surfaceCard,
                        selectedContainerColor = studio.inTuneDim,
                        selectedLabelColor = studio.inTune,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("tone_mode_pulse_chip"),
                )
            }

            // Octave selector strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (2..5).forEach { octave ->
                    val selected = uiState.toneOctave == octave
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectOctave(octave) },
                        label = {
                            Text(
                                text = stringResource(R.string.tone_octave_label, octave),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = studio.surfaceCard,
                            selectedContainerColor = studio.infoAccentDim,
                            selectedLabelColor = studio.infoAccent,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = studio.borderSubtle,
                            selectedBorderColor = studio.infoAccent.copy(alpha = 0.6f),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("octave_chip_$octave"),
                    )
                }
            }

            // 12-semitone chromatic dual-notation pad grid (4 rows x 3 columns)
            val baseMidi = (uiState.toneOctave + 1) * 12
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (0 until 12).chunked(3).forEach { rowOffsets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowOffsets.forEach { offset ->
                            val midi = baseMidi + offset
                            val info = MusicTheory.noteInfoFromMidi(midi, a4Hz)
                            val isSharp = info.internationalName.contains('#')
                            val padPlaying = uiState.playingMidi == midi

                            NotePadCard(
                                international = info.internationalFull,
                                solfege = info.solfegeFull,
                                freqHz = info.frequencyHz,
                                isSharp = isSharp,
                                isPlaying = padPlaying,
                                onClick = { onPlayNote(midi) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tone_pad_${midi}"),
                            )
                        }
                    }
                }
            }

            // Quick instrument string launcher if preset has strings
            if (preset.strings.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${stringResource(R.string.tone_quick_strings_title)} — ${stringResource(preset.nameRes)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        preset.strings.forEach { target ->
                            val info = target.noteInfo(a4Hz)
                            val active = uiState.playingMidi == target.midiNumber
                            FilterChip(
                                selected = active,
                                onClick = { onPlayStringTone(target) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (active) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        text = "${target.label} · ${info.internationalFull}/${info.solfegeName}",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = studio.surfaceCard,
                                    selectedContainerColor = studio.infoAccentDim,
                                    selectedLabelColor = studio.infoAccent,
                                    selectedLeadingIconColor = studio.infoAccent,
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("quick_string_${target.id}"),
                            )
                        }
                    }
                }
            }

            // Volume slider card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(studio.surfaceCard, RoundedCornerShape(16.dp))
                    .border(1.dp, studio.borderSubtle, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.tone_volume_label),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = uiState.preferences.toneVolume,
                    onValueChange = onVolumeChanged,
                    colors = SliderDefaults.colors(
                        thumbColor = studio.infoAccent,
                        activeTrackColor = studio.infoAccent,
                        inactiveTrackColor = studio.surfaceElevated,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tone_volume_slider"),
                )
                Text(
                    text = "${(uiState.preferences.toneVolume * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
}

@Composable
private fun NotePadCard(
    international: String,
    solfege: String,
    freqHz: Float,
    isSharp: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio
    val bg = when {
        isPlaying -> studio.infoAccentDim
        isSharp -> studio.surfaceDeep
        else -> studio.surfaceCard
    }
    val border = when {
        isPlaying -> studio.infoAccent
        isSharp -> studio.borderStrong
        else -> studio.borderSubtle
    }

    Column(
        modifier = modifier
            .height(84.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(if (isPlaying) 1.5.dp else 1.dp, border, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = international,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = if (isPlaying) studio.infoAccent else MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = solfege,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = if (isPlaying) studio.infoAccent.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = String.format(Locale.US, "%.1f Hz", freqHz),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = studio.textMuted,
        )
    }
}

@Composable
private fun WaveBanner(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio
    val phase by rememberInfiniteTransition(label = "wave_phase").animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_t",
    )

    Canvas(modifier = modifier) {
        val midY = size.height / 2f
        val amp = if (isPlaying) size.height * 0.36f else size.height * 0.04f
        val path = Path()
        val steps = 48
        for (i in 0..steps) {
            val frac = i / steps.toFloat()
            val x = size.width * frac
            val envelope = sin(frac * PI).toFloat()
            val y = midY + sin(frac * 4f * PI + if (isPlaying) phase else 0f).toFloat() * amp * envelope
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = if (isPlaying) studio.infoAccent else studio.textMuted,
            style = Stroke(width = 4.5f, cap = StrokeCap.Round),
        )
    }
}
