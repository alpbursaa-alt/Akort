package com.example.ui.screens

import android.graphics.Paint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.audio.AccuracyBand
import com.example.audio.DominantHoldPoint
import com.example.audio.DominantNoteHoldTracker
import com.example.audio.MakamEstimation
import com.example.audio.MusicTheory
import com.example.audio.NoteInfo
import com.example.audio.PitchHistoryPoint
import com.example.audio.SecondNoteBucket
import com.example.audio.TurkishPerdeSystem
import com.example.audio.VocalSessionTimeline
import com.example.ui.TunerUiState
import com.example.ui.TuningStatus
import com.example.ui.components.MakamSummaryCard
import com.example.ui.components.MicrophonePermissionCard
import com.example.ui.theme.AkortTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
fun VocalGraphScreen(
    uiState: TunerUiState,
    showSettingsFallback: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onTogglePause: () -> Unit,
    onClearHistory: () -> Unit,
    onSelectWindowSeconds: (Int) -> Unit,
    onSelectInspectTime: (Float) -> Unit,
    onClearInspection: () -> Unit,
    onToggleVocalSnap: () -> Unit,
    onToggleSustainHold: () -> Unit,
    onSelectSustainHoldSeconds: (Int) -> Unit,
    onTogglePerdeLabels: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio
    val a4Hz = uiState.preferences.a4Hz.toFloat()
    val snapEnabled = uiState.preferences.vocalSnapEnabled
    val sustainHoldEnabled = uiState.preferences.vocalSustainHoldEnabled
    val sustainHoldSeconds = uiState.preferences.vocalSustainHoldSeconds
    val usePerdeLabels = uiState.preferences.usePerdeLabelsOnGraph
    val dominantHoldSeries = remember(
        uiState.pitchHistory,
        sustainHoldEnabled,
        sustainHoldSeconds,
        uiState.sessionElapsedSec,
        a4Hz,
    ) {
        if (sustainHoldEnabled) {
            DominantNoteHoldTracker.computeSeries(
                points = uiState.pitchHistory,
                holdSeconds = sustainHoldSeconds,
                sessionElapsedSec = uiState.sessionElapsedSec,
                a4Hz = a4Hz,
            )
        } else {
            null
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (!uiState.hasMicPermission) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp, vertical = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.graph_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(16.dp))
                MicrophonePermissionCard(
                    showSettingsFallback = showSettingsFallback,
                    onRequestPermission = onRequestPermission,
                    onOpenSettings = onOpenSettings,
                )
            }
        } else {
            val inspected = uiState.inspectedPoint
            val selectedSecondIdx = inspected?.elapsedSec?.toInt()

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 740.dp)
                    .testTag("vocal_graph_scroll_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Header with live dual note & session clock
                item(key = "header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.graph_title),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = stringResource(
                                    R.string.graph_session_time,
                                    VocalSessionTimeline.formatTimestamp(uiState.sessionElapsedSec.toInt()),
                                ) + " · " + stringResource(R.string.graph_range_hint, uiState.graphWindowSeconds),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        val holdSummary = if (sustainHoldEnabled) dominantHoldSeries?.latestSummary else null
                        val currentNote = holdSummary?.note ?: uiState.detectedPitch?.note
                        val showLive = if (sustainHoldEnabled) {
                            holdSummary != null
                        } else {
                            currentNote != null && uiState.tuningStatus != TuningStatus.IDLE
                        }
                        val liveColor = when {
                            sustainHoldEnabled && holdSummary != null -> studio.inTune
                            uiState.tuningStatus == TuningStatus.IN_TUNE -> studio.inTune
                            uiState.tuningStatus == TuningStatus.FLAT_SLIGHT || uiState.tuningStatus == TuningStatus.SHARP_SLIGHT -> studio.nearTune
                            uiState.tuningStatus == TuningStatus.FLAT_HIGH || uiState.tuningStatus == TuningStatus.SHARP_HIGH -> studio.offTune
                            else -> studio.textMuted
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (showLive) liveColor.copy(alpha = 0.16f) else studio.surfaceCard,
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (showLive) liveColor.copy(alpha = 0.55f) else studio.borderSubtle,
                                    RoundedCornerShape(14.dp),
                                )
                                .testTag("graph_live_note_badge"),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                horizontalAlignment = Alignment.End,
                            ) {
                                Text(
                                    text = if (showLive && currentNote != null) {
                                        "${currentNote.internationalFull} • ${currentNote.solfegeFull}"
                                    } else {
                                        "-- • ---"
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (showLive) liveColor else studio.textMuted,
                                )
                                val badgeSubtitle = when {
                                    sustainHoldEnabled && holdSummary != null -> stringResource(
                                        R.string.sustain_hold_badge_format,
                                        holdSummary.holdSeconds,
                                        holdSummary.sharePercent,
                                        holdSummary.avgFrequencyHz,
                                    )
                                    showLive && uiState.detectedPitch != null -> {
                                        if (uiState.detectedPitch.isVibratoSnapped) {
                                            val rawR = uiState.detectedPitch.rawCentsDeviation.roundToInt()
                                            val sign = if (rawR > 0) "+" else ""
                                            String.format(Locale.US, "%.1f Hz  0¢ (%s%d)", uiState.detectedPitch.frequencyHz, sign, rawR)
                                        } else {
                                            val centsR = uiState.detectedPitch.centsDeviation.roundToInt()
                                            val sign = if (centsR > 0) "+" else ""
                                            String.format(Locale.US, "%.1f Hz  %s%d¢", uiState.detectedPitch.frequencyHz, sign, centsR)
                                        }
                                    }
                                    else -> "---.- Hz"
                                }
                                Text(
                                    text = badgeSubtitle,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Rolling window selector (10s / 30s / 60s)
                item(key = "window_selector") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(
                            10 to R.string.graph_window_10s,
                            30 to R.string.graph_window_30s,
                            60 to R.string.graph_window_60s,
                        ).forEach { (secs, labelRes) ->
                            val selected = uiState.graphWindowSeconds == secs
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectWindowSeconds(secs) },
                                label = {
                                    Text(
                                        text = stringResource(labelRes),
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                    )
                                },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = studio.surfaceCard,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                    .testTag("graph_window_${secs}s"),
                            )
                        }
                    }
                }

                // Quick optional Vocal Note Snap (Vibrato Stabilization) toggle
                item(key = "vocal_snap_toggle") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        FilterChip(
                            selected = snapEnabled,
                            onClick = onToggleVocalSnap,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.AutoFixHigh,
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
                                selected = snapEnabled,
                                borderColor = studio.borderStrong,
                                selectedBorderColor = studio.inTune.copy(alpha = 0.65f),
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("graph_vocal_snap_toggle"),
                        )

                        if (snapEnabled) {
                            val strengthRes = when (uiState.preferences.vocalSnapStrength) {
                                com.example.audio.VocalSnapStrength.SOFT -> R.string.settings_vocal_snap_soft
                                com.example.audio.VocalSnapStrength.BALANCED -> R.string.settings_vocal_snap_balanced
                                com.example.audio.VocalSnapStrength.STRONG -> R.string.settings_vocal_snap_strong
                            }
                            Surface(
                                shape = CircleShape,
                                color = studio.surfaceCard,
                                modifier = Modifier.border(1.dp, studio.borderSubtle, CircleShape),
                            ) {
                                Text(
                                    text = stringResource(strengthRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = studio.inTune,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                // Quick trailing dominant sustained-note toggle + 1/2/3s duration chips (Vocal Graph only)
                item(key = "sustain_hold_controls") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = sustainHoldEnabled,
                            onClick = onToggleSustainHold,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.sustain_hold_chip_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                            },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = studio.surfaceCard,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = studio.infoAccentDim,
                                selectedLabelColor = studio.infoAccent,
                                selectedLeadingIconColor = studio.infoAccent,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = sustainHoldEnabled,
                                borderColor = studio.borderStrong,
                                selectedBorderColor = studio.infoAccent.copy(alpha = 0.65f),
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("graph_sustain_hold_toggle"),
                        )

                        if (sustainHoldEnabled) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                DominantNoteHoldTracker.SUPPORTED_SECONDS.forEach { sec ->
                                    val selected = sustainHoldSeconds == sec
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectSustainHoldSeconds(sec) },
                                        label = {
                                            Text(
                                                text = stringResource(R.string.sustain_hold_sec_format, sec),
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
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
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selected,
                                            borderColor = studio.borderSubtle,
                                            selectedBorderColor = studio.inTune.copy(alpha = 0.65f),
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("graph_sustain_hold_${sec}s"),
                                    )
                                }
                            }
                        }
                    }
                }

                // Interactive inspected moment callout card
                item(key = "inspect_banner") {
                    AnimatedVisibility(
                        visible = inspected != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        inspected?.let { pt ->
                            val displayMidi = if (snapEnabled && pt.snappedMidi != null) {
                                pt.snappedMidi
                            } else {
                                pt.continuousMidi.roundToInt()
                            }
                            val noteInfo = MusicTheory.noteInfoFromMidi(displayMidi, a4Hz)
                            val centsR = pt.centsDeviation.roundToInt()
                            val centsText = if (centsR > 0) "+$centsR ¢" else "$centsR ¢"
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = studio.infoAccentDim,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, studio.infoAccent.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                                    .testTag("graph_inspect_card"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${stringResource(R.string.graph_inspect_label)} · ${VocalSessionTimeline.formatTimestampDecimal(pt.elapsedSec)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = studio.infoAccent,
                                        )
                                        val holdAtInspected = if (sustainHoldEnabled) {
                                            dominantHoldSeries?.points
                                                ?.minByOrNull { abs(it.elapsedSec - pt.elapsedSec) }
                                                ?.takeIf { it.hasData }
                                        } else {
                                            null
                                        }
                                        val detailLine = when {
                                            holdAtInspected != null -> {
                                                val holdInfo = MusicTheory.noteInfoFromMidi(holdAtInspected.dominantMidi, a4Hz)
                                                stringResource(
                                                    R.string.sustain_hold_inspect_format,
                                                    sustainHoldSeconds,
                                                    holdInfo.internationalFull,
                                                    holdInfo.solfegeFull,
                                                )
                                            }
                                            snapEnabled && pt.snappedMidi != null -> {
                                                "${noteInfo.internationalFull} • ${noteInfo.solfegeFull}   ${stringResource(R.string.vocal_snap_badge_format, centsText)}"
                                            }
                                            else -> {
                                                "${noteInfo.internationalFull} • ${noteInfo.solfegeFull}   ${String.format(Locale.US, "%.1f Hz", pt.frequencyHz)}   $centsText"
                                            }
                                        }
                                        Text(
                                            text = detailLine,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                    }
                                    TextButton(
                                        onClick = onClearInspection,
                                        modifier = Modifier.testTag("graph_return_live_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text(
                                            text = stringResource(R.string.graph_return_live),
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (inspected == null && uiState.pitchHistory.any { it.isVoiced }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TouchApp,
                                contentDescription = null,
                                tint = studio.textMuted,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = stringResource(R.string.graph_inspect_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = studio.textMuted,
                            )
                        }
                    }
                }

                // Automatic Turkish makam summary card
                item(key = "makam_summary") {
                    MakamSummaryCard(estimation = uiState.makamEstimation)
                }

                // Compact Perde / Nota Y-axis mode switch directly tied to the pitch chart
                item(key = "axis_mode_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (usePerdeLabels && uiState.makamEstimation.isReady) {
                                "${stringResource(R.string.graph_axis_perde)} · Hz"
                            } else {
                                "${stringResource(R.string.graph_axis_note)} · Solfej"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                            ),
                            color = studio.textMuted,
                            modifier = Modifier.padding(start = 4.dp),
                        )

                        FilterChip(
                            selected = usePerdeLabels,
                            onClick = onTogglePerdeLabels,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = {
                                Text(
                                    text = if (usePerdeLabels) {
                                        stringResource(R.string.graph_axis_perde)
                                    } else {
                                        stringResource(R.string.graph_axis_note)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                            },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = studio.surfaceCard,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = studio.nearTune.copy(alpha = 0.16f),
                                selectedLabelColor = studio.nearTune,
                                selectedLeadingIconColor = studio.nearTune,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = usePerdeLabels,
                                borderColor = studio.borderSubtle,
                                selectedBorderColor = studio.nearTune.copy(alpha = 0.6f),
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("graph_perde_labels_toggle"),
                        )
                    }
                }

                // Interactive Time-Note Canvas Chart
                item(key = "canvas_card") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(276.dp)
                            .background(studio.surfaceCard, RoundedCornerShape(22.dp))
                            .border(
                                width = 1.dp,
                                color = if (inspected != null) studio.infoAccent.copy(alpha = 0.45f) else studio.borderStrong,
                                shape = RoundedCornerShape(22.dp),
                            )
                            .padding(10.dp),
                    ) {
                        if (uiState.pitchHistory.none { it.isVoiced }) {
                            EmptyGraphState(modifier = Modifier.align(Alignment.Center))
                        } else {
                            LiveTimeNoteCanvas(
                                points = uiState.pitchHistory,
                                windowSeconds = uiState.graphWindowSeconds,
                                sessionElapsedSec = uiState.sessionElapsedSec,
                                inspectedPoint = inspected,
                                toleranceCents = uiState.preferences.toleranceCents,
                                snapDisplayEnabled = snapEnabled,
                                sustainHoldEnabled = sustainHoldEnabled,
                                sustainHoldSeconds = sustainHoldSeconds,
                                dominantHoldPoints = dominantHoldSeries?.points.orEmpty(),
                                makamEstimation = uiState.makamEstimation,
                                usePerdeLabels = usePerdeLabels,
                                a4Hz = a4Hz,
                                onScrubSec = onSelectInspectTime,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("vocal_time_note_canvas"),
                            )
                        }

                        // Legend pill switches smoothly for Sustain Hold / Vocal Note Snap / Standard mode
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .background(studio.surfaceDeep.copy(alpha = 0.88f), CircleShape)
                                .border(1.dp, studio.borderSubtle, CircleShape)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            when {
                                sustainHoldEnabled -> {
                                    LegendDot(color = studio.inTune, label = stringResource(R.string.sustain_hold_legend))
                                    LegendDot(color = studio.infoAccent.copy(alpha = 0.55f), label = stringResource(R.string.vocal_snap_raw_legend))
                                }
                                snapEnabled -> {
                                    LegendDot(color = studio.inTune, label = stringResource(R.string.vocal_snap_snapped_legend))
                                    LegendDot(color = studio.infoAccent.copy(alpha = 0.55f), label = stringResource(R.string.vocal_snap_raw_legend))
                                }
                                else -> {
                                    LegendDot(color = studio.inTune, label = stringResource(R.string.graph_legend_in_tune))
                                    LegendDot(color = studio.nearTune, label = stringResource(R.string.graph_legend_near))
                                    LegendDot(color = studio.offTune, label = stringResource(R.string.graph_legend_off))
                                }
                            }
                        }
                    }
                }

                // Session summary stats
                item(key = "stats_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        NoteStatCard(
                            title = stringResource(R.string.graph_stat_lowest),
                            note = uiState.lowestNote,
                            modifier = Modifier.weight(1f),
                        )
                        NoteStatCard(
                            title = stringResource(R.string.graph_stat_highest),
                            note = uiState.highestNote,
                            modifier = Modifier.weight(1f),
                        )
                        NoteStatCard(
                            title = stringResource(R.string.graph_stat_last),
                            note = uiState.lastDetectedNote,
                            highlight = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Pause / Clear controls
                item(key = "controls") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = onTogglePause,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (uiState.isGraphPaused) studio.inTune else studio.surfaceElevated,
                                contentColor = if (uiState.isGraphPaused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("graph_pause_button"),
                        ) {
                            Icon(
                                imageVector = if (uiState.isGraphPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = if (uiState.isGraphPaused) {
                                    stringResource(R.string.action_resume)
                                } else {
                                    stringResource(R.string.action_pause)
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }

                        OutlinedButton(
                            onClick = onClearHistory,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("graph_clear_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = stringResource(R.string.action_clear),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }

                // Per-second timeline list header
                item(key = "timeline_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = studio.infoAccent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.graph_timeline_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }

                if (uiState.secondBuckets.isEmpty()) {
                    item(key = "timeline_empty") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = studio.surfaceCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, studio.borderSubtle, RoundedCornerShape(16.dp)),
                        ) {
                            Text(
                                text = stringResource(R.string.graph_timeline_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = studio.textMuted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(18.dp),
                            )
                        }
                    }
                } else {
                    items(uiState.secondBuckets, key = { it.secondIndex }) { bucket ->
                        SecondBucketRow(
                            bucket = bucket,
                            isSelected = selectedSecondIdx == bucket.secondIndex,
                            onClick = { onSelectInspectTime(bucket.secondIndex + 0.5f) },
                            modifier = Modifier.testTag("timeline_second_${bucket.secondIndex}"),
                        )
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun LiveTimeNoteCanvas(
    points: List<PitchHistoryPoint>,
    windowSeconds: Int,
    sessionElapsedSec: Float,
    inspectedPoint: PitchHistoryPoint?,
    toleranceCents: Int,
    snapDisplayEnabled: Boolean,
    sustainHoldEnabled: Boolean,
    sustainHoldSeconds: Int,
    dominantHoldPoints: List<DominantHoldPoint>,
    makamEstimation: MakamEstimation,
    usePerdeLabels: Boolean,
    a4Hz: Float,
    onScrubSec: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio
    val context = LocalContext.current
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val monoTypeface = remember(context) {
        runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull()
    }

    val latestSec = maxOf(sessionElapsedSec, points.lastOrNull()?.elapsedSec ?: 0f)
    val endSec = maxOf(latestSec, windowSeconds.toFloat().coerceAtMost(maxOf(10f, latestSec)))
    val startSec = (endSec - windowSeconds).coerceAtLeast(0f)
    val visibleSpanSec = maxOf(1f, endSec - startSec)

    val visiblePoints = remember(points, startSec, endSec) {
        points.filter { it.elapsedSec in startSec..endSec }
    }
    val visibleVoiced = remember(visiblePoints) {
        visiblePoints.filter { it.isVoiced }
    }

    val minMidiRaw = visibleVoiced.minOfOrNull { it.continuousMidi } ?: 55f
    val maxMidiRaw = visibleVoiced.maxOfOrNull { it.continuousMidi } ?: 67f
    val centerMidi = (minMidiRaw + maxMidiRaw) / 2f
    val span = maxOf(10f, (maxMidiRaw - minMidiRaw) + 4f)
    val minMidi = floor(centerMidi - span / 2f)
    val maxMidi = ceil(centerMidi + span / 2f)
    val midiRange = maxOf(1f, maxMidi - minMidi)

    val currentStartSec by rememberUpdatedState(startSec)
    val currentVisibleSpan by rememberUpdatedState(visibleSpanSec)
    val currentOnScrub by rememberUpdatedState(onScrubSec)

    val makamReady = makamEstimation.isReady
    val usePerdeMode = usePerdeLabels && makamReady && makamEstimation.kararNote != null
    val baseKararMidi = makamEstimation.kararNote?.midiNumber ?: 57
    val activeMakamId = makamEstimation.makam?.id

    val leftPad = if (usePerdeMode) 168f else 122f
    val rightPad = if (usePerdeMode && inspectedPoint == null) 118f else 16f
    val topPad = 42f
    val bottomPad = 42f

    Canvas(
        modifier = modifier
            .pointerInput(usePerdeMode, inspectedPoint == null) {
                detectTapGestures { offset ->
                    val chartW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                    val xFrac = ((offset.x - leftPad) / chartW).coerceIn(0f, 1f)
                    currentOnScrub(currentStartSec + xFrac * currentVisibleSpan)
                }
            }
            .pointerInput(usePerdeMode, inspectedPoint == null) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val chartW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                    val xFrac = ((change.position.x - leftPad) / chartW).coerceIn(0f, 1f)
                    currentOnScrub(currentStartSec + xFrac * currentVisibleSpan)
                }
            },
    ) {
        val chartW = (size.width - leftPad - rightPad).coerceAtLeast(10f)
        val chartH = (size.height - topPad - bottomPad).coerceAtLeast(10f)

        val noteLabelPaint = Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.RIGHT
            textSize = if (usePerdeMode) 20f else 24f
            color = textColor.toArgb()
            if (monoTypeface != null) typeface = monoTypeface
        }
        val timeLabelPaint = Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            textSize = 22f
            color = textColor.copy(alpha = 0.85f).toArgb()
            if (monoTypeface != null) typeface = monoTypeface
        }

        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 10f), 0f)
        val gucluDashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
        val labelStep = if (midiRange > 16f) 2 else 1

        // Subtle background region shading for lower (alt) and upper (üst) çeşni bands per octave
        if (makamReady && makamEstimation.kararPitchClass >= 0) {
            val kararPc = makamEstimation.kararPitchClass
            val splitOffset = makamEstimation.splitSemitoneOffset.coerceIn(1, 11)
            val baseOctaveStart = (floor(minMidi / 12f).toInt() - 1) * 12 + kararPc
            var octaveKarar = baseOctaveStart
            while (octaveKarar <= maxMidi.roundToInt() + 12) {
                val pivotMidi = octaveKarar + splitOffset
                val nextKarar = octaveKarar + 12

                fun drawMidiBand(fromMidi: Float, toMidi: Float, color: Color) {
                    val clampedLow = fromMidi.coerceIn(minMidi, maxMidi)
                    val clampedHigh = toMidi.coerceIn(minMidi, maxMidi)
                    if (clampedHigh <= clampedLow) return
                    val yTop = topPad + chartH * (1f - (clampedHigh - minMidi) / midiRange)
                    val yBottom = topPad + chartH * (1f - (clampedLow - minMidi) / midiRange)
                    drawRect(
                        color = color,
                        topLeft = Offset(leftPad, yTop),
                        size = Size(chartW, (yBottom - yTop).coerceAtLeast(0f)),
                    )
                }

                // Alt çeşni band (karar -> pivot) warm emerald/amber highlight inspired by makam seyir charts
                val lowerAlpha = if (usePerdeMode) 0.105f else 0.055f
                val upperAlpha = if (usePerdeMode) 0.065f else 0.055f
                drawMidiBand(octaveKarar.toFloat(), pivotMidi.toFloat(), studio.inTune.copy(alpha = lowerAlpha))
                drawMidiBand(pivotMidi.toFloat(), nextKarar.toFloat(), studio.infoAccent.copy(alpha = upperAlpha))

                // If pivot pitch differs from güçlü pitch (e.g. Hüzzam / Segâh), draw a subtle divider
                val pivotPc = ((pivotMidi % 12) + 12) % 12
                if (pivotPc != makamEstimation.gucluPitchClass && pivotMidi.toFloat() in minMidi..maxMidi) {
                    val py = topPad + chartH * (1f - (pivotMidi - minMidi) / midiRange)
                    drawLine(
                        color = studio.nearTune.copy(alpha = 0.34f),
                        start = Offset(leftPad, py),
                        end = Offset(size.width - rightPad, py),
                        strokeWidth = 1.4f,
                        pathEffect = dashEffect,
                    )
                }

                octaveKarar += 12
            }
        }

        // Horizontal semitone grid lines with Turkish makam degree highlights & Perde+Hz labels
        var midi = minMidi.roundToInt()
        while (midi <= maxMidi.roundToInt()) {
            val y = topPad + chartH * (1f - (midi - minMidi) / midiRange)
            val pitchClass = ((midi % 12) + 12) % 12
            val isOctaveC = pitchClass == 0
            val isKarar = makamReady && pitchClass == makamEstimation.kararPitchClass
            val isGuclu = makamReady && pitchClass == makamEstimation.gucluPitchClass
            val isMakamDegree = makamReady && pitchClass in makamEstimation.makamPitchClasses

            val lineColor = when {
                isKarar -> studio.inTune.copy(alpha = 0.78f)
                isGuclu -> studio.nearTune.copy(alpha = 0.64f)
                isMakamDegree -> studio.infoAccent.copy(alpha = if (usePerdeMode) 0.36f else 0.30f)
                makamReady -> studio.borderSubtle.copy(alpha = if (usePerdeMode) 0.24f else 0.38f)
                isOctaveC -> studio.borderStrong
                else -> studio.borderSubtle
            }
            val lineWidth = when {
                isKarar -> 2.8f
                isGuclu -> 2.2f
                isMakamDegree -> if (usePerdeMode) 1.6f else 1.5f
                isOctaveC && !makamReady -> 2.2f
                else -> 1.0f
            }
            val effect = when {
                isKarar -> null
                isGuclu -> if (usePerdeMode) null else gucluDashEffect
                isMakamDegree -> if (usePerdeMode) null else dashEffect
                isOctaveC && !makamReady -> null
                else -> dashEffect
            }

            drawLine(
                color = lineColor,
                start = Offset(leftPad, y),
                end = Offset(size.width - rightPad, y),
                strokeWidth = lineWidth,
                pathEffect = effect,
            )

            val shouldLabel = if (usePerdeMode) {
                isKarar || isGuclu || (isMakamDegree && (midiRange <= 19f || midi % 2 == 0)) || (midiRange <= 12f && midi % 2 == 0)
            } else {
                midi % labelStep == 0 || isOctaveC || isKarar || isGuclu
            }
            if (shouldLabel) {
                noteLabelPaint.color = when {
                    isKarar -> studio.inTune.toArgb()
                    isGuclu -> studio.nearTune.toArgb()
                    isMakamDegree -> if (usePerdeMode) Color.White.copy(alpha = 0.88f).toArgb() else studio.infoAccent.copy(alpha = 0.88f).toArgb()
                    makamReady -> textColor.copy(alpha = 0.42f).toArgb()
                    isOctaveC -> studio.infoAccent.toArgb()
                    else -> textColor.toArgb()
                }
                noteLabelPaint.isFakeBoldText = usePerdeMode && (isKarar || isGuclu || isMakamDegree)
                val axisText = if (usePerdeMode) {
                    val perdeName = TurkishPerdeSystem.perdeNameForMidi(midi, baseKararMidi, activeMakamId)
                    val freqHz = MusicTheory.frequencyFromMidi(midi, a4Hz).roundToInt()
                    "$perdeName $freqHz"
                } else {
                    val info = MusicTheory.noteInfoFromMidi(midi, a4Hz)
                    "${info.internationalFull}/${info.solfegeName}"
                }
                drawContext.canvas.nativeCanvas.drawText(
                    axisText,
                    leftPad - 10f,
                    y + 7f,
                    noteLabelPaint,
                )
            }
            midi++
        }

        // Vertical time grid lines
        val tickCount = if (windowSeconds <= 10) 5 else 6
        for (i in 0..tickCount) {
            val frac = i / tickCount.toFloat()
            val x = leftPad + chartW * frac
            val secAtTick = startSec + frac * visibleSpanSec
            drawLine(
                color = studio.borderSubtle.copy(alpha = 0.65f),
                start = Offset(x, topPad),
                end = Offset(x, topPad + chartH),
                strokeWidth = 1.2f,
            )
            drawContext.canvas.nativeCanvas.drawText(
                VocalSessionTimeline.formatTimestamp(secAtTick.roundToInt()),
                x,
                size.height - 8f,
                timeLabelPaint,
            )
        }

        // Subtle trailing lookback window indicator on the right edge when Sustain Hold is active
        if (sustainHoldEnabled) {
            val holdStartSec = (endSec - sustainHoldSeconds).coerceIn(startSec, endSec)
            val xStartFrac = ((holdStartSec - startSec) / visibleSpanSec).coerceIn(0f, 1f)
            val xHoldStart = leftPad + chartW * xStartFrac
            drawRect(
                color = studio.infoAccent.copy(alpha = 0.08f),
                topLeft = Offset(xHoldStart, topPad),
                size = Size((leftPad + chartW - xHoldStart).coerceAtLeast(0f), chartH),
            )
            drawLine(
                color = studio.infoAccent.copy(alpha = 0.48f),
                start = Offset(xHoldStart, topPad),
                end = Offset(xHoldStart, topPad + chartH),
                strokeWidth = 1.8f,
                pathEffect = dashEffect,
            )
        }

        // Layer 1: Raw vocal pitch curve (faint translucent background trace when Sustain Hold or Snap is ON, primary when both OFF)
        val rawIsBackground = sustainHoldEnabled || snapDisplayEnabled
        var prevRaw: Offset? = null
        var prevVoiced = false
        var prevSec = -1f
        var lastTipOffset: Offset? = null
        var lastTipMidi: Float? = null
        var lastTipColor = studio.inTune

        visiblePoints.forEach { pt ->
            val xFrac = ((pt.elapsedSec - startSec) / visibleSpanSec).coerceIn(0f, 1f)
            val rawYFrac = ((pt.continuousMidi - minMidi) / midiRange).coerceIn(0f, 1f)
            val curRaw = Offset(leftPad + chartW * xFrac, topPad + chartH * (1f - rawYFrac))
            val timeGapOk = prevSec < 0f || (pt.elapsedSec - prevSec) < 0.65f

            if (pt.isVoiced && prevVoiced && prevRaw != null && timeGapOk) {
                val jumpSemitones = abs(curRaw.y - prevRaw.y) / (chartH / midiRange)
                if (jumpSemitones < 8f) {
                    if (rawIsBackground) {
                        // Subtle translucent raw voice trace behind steady foreground line
                        drawLine(
                            color = studio.infoAccent.copy(alpha = if (sustainHoldEnabled) 0.28f else 0.34f),
                            start = prevRaw,
                            end = curRaw,
                            strokeWidth = 2.6f,
                            cap = StrokeCap.Round,
                        )
                    } else {
                        val absCents = abs(pt.centsDeviation)
                        val segColor = when {
                            absCents <= toleranceCents -> studio.inTune
                            absCents <= 18f -> studio.nearTune
                            else -> studio.offTune
                        }
                        drawLine(
                            color = segColor.copy(alpha = 0.24f),
                            start = prevRaw,
                            end = curRaw,
                            strokeWidth = 13f,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = segColor,
                            start = prevRaw,
                            end = curRaw,
                            strokeWidth = 5f,
                            cap = StrokeCap.Round,
                        )
                        lastTipColor = segColor
                    }
                }
            }

            if (pt.isVoiced && !rawIsBackground) {
                lastTipOffset = curRaw
                lastTipMidi = pt.continuousMidi
            }
            prevRaw = curRaw
            prevVoiced = pt.isVoiced
            prevSec = pt.elapsedSec
        }

        // Layer 2: Dominant Sustained-Note Plateau (takes priority when ON) OR Vibrato-Snapped Step Line
        if (sustainHoldEnabled) {
            val visibleHold = dominantHoldPoints.filter { it.elapsedSec in startSec..endSec }
            var prevHold: Offset? = null
            var prevHoldValid = false
            var prevHoldSec = -1f

            visibleHold.forEach { hp ->
                if (!hp.hasData) {
                    prevHoldValid = false
                    prevHold = null
                    return@forEach
                }
                val xFrac = ((hp.elapsedSec - startSec) / visibleSpanSec).coerceIn(0f, 1f)
                val yFrac = ((hp.dominantMidi.toFloat() - minMidi) / midiRange).coerceIn(0f, 1f)
                val curHold = Offset(leftPad + chartW * xFrac, topPad + chartH * (1f - yFrac))
                val timeGapOk = prevHoldSec < 0f || (hp.elapsedSec - prevHoldSec) < 0.85f

                if (prevHoldValid && prevHold != null && timeGapOk) {
                    val stepJump = abs(curHold.y - prevHold.y) / (chartH / midiRange)
                    val lineColor = studio.inTune
                    if (stepJump < 16f) {
                        // Crisp horizontal plateau step transitioning vertically on dominant-note change
                        val corner = Offset(curHold.x, prevHold.y)
                        drawLine(
                            color = lineColor.copy(alpha = 0.25f),
                            start = prevHold,
                            end = corner,
                            strokeWidth = 15f,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = lineColor,
                            start = prevHold,
                            end = corner,
                            strokeWidth = 6f,
                            cap = StrokeCap.Round,
                        )
                        if (abs(curHold.y - prevHold.y) > 1f) {
                            drawLine(
                                color = lineColor.copy(alpha = 0.72f),
                                start = corner,
                                end = curHold,
                                strokeWidth = 3.2f,
                                cap = StrokeCap.Round,
                            )
                        }
                        lastTipColor = lineColor
                    }
                }

                lastTipOffset = curHold
                lastTipMidi = hp.dominantMidi.toFloat()
                prevHold = curHold
                prevHoldValid = true
                prevHoldSec = hp.elapsedSec
            }
        } else if (snapDisplayEnabled) {
            var prevSnap: Offset? = null
            var prevSnapVoiced = false
            var prevSnapSec = -1f

            visiblePoints.forEach { pt ->
                val xFrac = ((pt.elapsedSec - startSec) / visibleSpanSec).coerceIn(0f, 1f)
                val targetMidi = pt.snappedMidi?.toFloat() ?: pt.continuousMidi
                val snapYFrac = ((targetMidi - minMidi) / midiRange).coerceIn(0f, 1f)
                val curSnap = Offset(leftPad + chartW * xFrac, topPad + chartH * (1f - snapYFrac))
                val timeGapOk = prevSnapSec < 0f || (pt.elapsedSec - prevSnapSec) < 0.65f

                if (pt.isVoiced && prevSnapVoiced && prevSnap != null && timeGapOk) {
                    val jumpSemitones = abs(curSnap.y - prevSnap.y) / (chartH / midiRange)
                    if (jumpSemitones < 8f) {
                        val isLocked = pt.snappedMidi != null
                        val lineColor = if (isLocked) studio.inTune else studio.nearTune
                        drawLine(
                            color = lineColor.copy(alpha = 0.26f),
                            start = prevSnap,
                            end = curSnap,
                            strokeWidth = 14f,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = lineColor,
                            start = prevSnap,
                            end = curSnap,
                            strokeWidth = 5.5f,
                            cap = StrokeCap.Round,
                        )
                        lastTipColor = lineColor
                    }
                }

                if (pt.isVoiced) {
                    lastTipOffset = curSnap
                    lastTipMidi = targetMidi
                }
                prevSnap = curSnap
                prevSnapVoiced = pt.isVoiced
                prevSnapSec = pt.elapsedSec
            }
        }

        // Live vertical playhead & floating current-perde pill badge (inspired by makam seyir charts)
        if (inspectedPoint == null) {
            lastTipOffset?.let { tip ->
                val playheadX = leftPad + chartW
                if (usePerdeMode) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.34f),
                        start = Offset(playheadX, topPad),
                        end = Offset(playheadX, topPad + chartH),
                        strokeWidth = 2.0f,
                    )
                    if (tip.x < playheadX - 4f) {
                        drawLine(
                            color = lastTipColor.copy(alpha = 0.50f),
                            start = tip,
                            end = Offset(playheadX, tip.y),
                            strokeWidth = 1.6f,
                            pathEffect = dashEffect,
                        )
                    }
                }

                drawCircle(color = lastTipColor.copy(alpha = 0.28f), radius = 16f, center = tip)
                drawCircle(color = lastTipColor, radius = 7.5f, center = tip)
                drawCircle(color = Color.White, radius = 3f, center = tip)

                val tipMidi = lastTipMidi
                if (usePerdeMode && tipMidi != null) {
                    val activeMidiInt = tipMidi.roundToInt()
                    val activePc = ((activeMidiInt % 12) + 12) % 12
                    val pillText = TurkishPerdeSystem.perdeNameForMidi(activeMidiInt, baseKararMidi, activeMakamId)
                    val pillBgColor = when {
                        activePc == makamEstimation.kararPitchClass -> studio.inTune
                        activePc == makamEstimation.gucluPitchClass -> studio.nearTune
                        else -> lastTipColor
                    }
                    val pillPaint = Paint().apply {
                        isAntiAlias = true
                        textAlign = Paint.Align.CENTER
                        textSize = 21f
                        isFakeBoldText = true
                        color = studio.surfaceDeep.toArgb()
                        if (monoTypeface != null) typeface = monoTypeface
                    }
                    val pillHeight = 36f
                    val pillWidth = (pillPaint.measureText(pillText) + 22f).coerceAtLeast(64f)
                    val rawLeft = playheadX + 8f
                    val pillLeft = rawLeft.coerceAtMost((size.width - pillWidth - 2f).coerceAtLeast(0f))
                    val pillCenterY = tip.y.coerceIn(topPad + pillHeight / 2f, topPad + chartH - pillHeight / 2f)
                    val pillTop = pillCenterY - pillHeight / 2f

                    drawRoundRect(
                        color = pillBgColor.copy(alpha = 0.26f),
                        topLeft = Offset(pillLeft - 2f, pillTop - 2f),
                        size = Size(pillWidth + 4f, pillHeight + 4f),
                        cornerRadius = CornerRadius(pillHeight / 2f + 2f, pillHeight / 2f + 2f),
                    )
                    drawRoundRect(
                        color = pillBgColor,
                        topLeft = Offset(pillLeft, pillTop),
                        size = Size(pillWidth, pillHeight),
                        cornerRadius = CornerRadius(pillHeight / 2f, pillHeight / 2f),
                    )
                    val fontMetrics = pillPaint.fontMetrics
                    val baseline = pillCenterY - (fontMetrics.ascent + fontMetrics.descent) / 2f
                    drawContext.canvas.nativeCanvas.drawText(
                        pillText,
                        pillLeft + pillWidth / 2f,
                        baseline,
                        pillPaint,
                    )
                }
            }
        }

        // Crosshair focus node when inspecting
        inspectedPoint?.let { pt ->
            val xFrac = ((pt.elapsedSec - startSec) / visibleSpanSec).coerceIn(0f, 1f)
            val holdAtPoint = if (sustainHoldEnabled) {
                dominantHoldPoints
                    .minByOrNull { abs(it.elapsedSec - pt.elapsedSec) }
                    ?.takeIf { it.hasData }
            } else {
                null
            }
            val focusMidi = when {
                holdAtPoint != null -> holdAtPoint.dominantMidi.toFloat()
                snapDisplayEnabled && pt.snappedMidi != null -> pt.snappedMidi.toFloat()
                else -> pt.continuousMidi
            }
            val yFrac = ((focusMidi - minMidi) / midiRange).coerceIn(0f, 1f)
            val cx = leftPad + chartW * xFrac
            val cy = topPad + chartH * (1f - yFrac)

            drawLine(
                color = studio.infoAccent.copy(alpha = 0.85f),
                start = Offset(cx, topPad),
                end = Offset(cx, topPad + chartH),
                strokeWidth = 2.6f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f),
            )
            drawCircle(color = studio.infoAccent.copy(alpha = 0.28f), radius = 20f, center = Offset(cx, cy))
            drawCircle(color = studio.infoAccent, radius = 8.5f, center = Offset(cx, cy))
            drawCircle(color = Color.White, radius = 3.5f, center = Offset(cx, cy))
        }
    }
}

@Composable
private fun SecondBucketRow(
    bucket: SecondNoteBucket,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio
    val accuracyColor = when (bucket.accuracyBand) {
        AccuracyBand.IN_TUNE -> studio.inTune
        AccuracyBand.NEAR -> studio.nearTune
        AccuracyBand.OFF -> studio.offTune
    }
    val accuracyText = when (bucket.accuracyBand) {
        AccuracyBand.IN_TUNE -> stringResource(R.string.graph_accuracy_in_tune)
        AccuracyBand.NEAR -> stringResource(R.string.graph_accuracy_near)
        AccuracyBand.OFF -> stringResource(R.string.graph_accuracy_off)
    }
    val centsRounded = bucket.avgCentsDeviation.roundToInt()
    val centsText = if (centsRounded > 0) "+$centsRounded ¢" else "$centsRounded ¢"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) studio.infoAccentDim else studio.surfaceCard)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) studio.infoAccent else studio.borderSubtle,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isSelected) studio.infoAccent.copy(alpha = 0.22f) else studio.surfaceElevated,
            ) {
                Text(
                    text = VocalSessionTimeline.formatTimestamp(bucket.secondIndex),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = if (isSelected) studio.infoAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                )
            }

            Column {
                Text(
                    text = "${bucket.dominantNote.internationalFull} • ${bucket.dominantNote.solfegeFull}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                val sub = if (bucket.isSnapped) {
                    "${String.format(Locale.US, "%.1f Hz", bucket.avgFrequencyHz)}   ${stringResource(R.string.vocal_snap_badge_format, centsText)}"
                } else {
                    "${String.format(Locale.US, "%.1f Hz", bucket.avgFrequencyHz)}   $centsText"
                }
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = accuracyColor.copy(alpha = 0.16f),
            modifier = Modifier.border(1.dp, accuracyColor.copy(alpha = 0.45f), CircleShape),
        ) {
            Text(
                text = accuracyText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = accuracyColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun EmptyGraphState(modifier: Modifier = Modifier) {
    val studio = AkortTheme.studio
    Column(
        modifier = modifier.padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(studio.infoAccentDim, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = studio.infoAccent,
                modifier = Modifier.size(26.dp),
            )
        }
        Text(
            text = stringResource(R.string.graph_empty_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.graph_empty_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(color, CircleShape),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NoteStatCard(
    title: String,
    note: NoteInfo?,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
) {
    val studio = AkortTheme.studio
    Column(
        modifier = modifier
            .background(studio.surfaceCard, RoundedCornerShape(16.dp))
            .border(
                1.dp,
                if (highlight && note != null) studio.inTune.copy(alpha = 0.45f) else studio.borderSubtle,
                RoundedCornerShape(16.dp),
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = studio.textMuted,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = note?.internationalFull ?: "--",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = if (highlight && note != null) studio.inTune else MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = note?.solfegeFull ?: "---",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
