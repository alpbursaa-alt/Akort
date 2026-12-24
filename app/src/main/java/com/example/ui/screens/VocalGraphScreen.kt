package com.example.ui.screens

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.audio.MusicTheory
import com.example.audio.NoteInfo
import com.example.ui.PitchHistoryPoint
import com.example.ui.TunerUiState
import com.example.ui.TuningStatus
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
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header row with title + live dual note pill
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
                        text = stringResource(R.string.graph_range_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val currentNote = uiState.detectedPitch?.note
                val showLive = currentNote != null && uiState.tuningStatus != TuningStatus.IDLE
                val liveColor = when (uiState.tuningStatus) {
                    TuningStatus.IN_TUNE -> studio.inTune
                    TuningStatus.FLAT_SLIGHT, TuningStatus.SHARP_SLIGHT -> studio.nearTune
                    TuningStatus.FLAT_HIGH, TuningStatus.SHARP_HIGH -> studio.offTune
                    TuningStatus.IDLE -> studio.textMuted
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (showLive) liveColor.copy(alpha = 0.16f) else studio.surfaceCard,
                    modifier = Modifier.border(
                        1.dp,
                        if (showLive) liveColor.copy(alpha = 0.55f) else studio.borderSubtle,
                        RoundedCornerShape(14.dp),
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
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
                        Text(
                            text = if (showLive && uiState.detectedPitch != null) {
                                String.format(Locale.US, "%.1f Hz", uiState.detectedPitch.frequencyHz)
                            } else {
                                "---.- Hz"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (!uiState.hasMicPermission) {
                MicrophonePermissionCard(
                    showSettingsFallback = showSettingsFallback,
                    onRequestPermission = onRequestPermission,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier.padding(top = 16.dp),
                )
            } else {
                // Live scrolling pitch graph card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(studio.surfaceCard, RoundedCornerShape(24.dp))
                        .border(1.dp, studio.borderStrong, RoundedCornerShape(24.dp))
                        .padding(12.dp),
                ) {
                    if (uiState.pitchHistory.none { it.isVoiced }) {
                        EmptyGraphState(modifier = Modifier.align(Alignment.Center))
                    } else {
                        LivePitchCanvas(
                            points = uiState.pitchHistory,
                            toleranceCents = uiState.preferences.toleranceCents,
                            a4Hz = uiState.preferences.a4Hz.toFloat(),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Subtle accuracy legend pill in top-right corner
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .background(studio.surfaceDeep.copy(alpha = 0.85f), CircleShape)
                            .border(1.dp, studio.borderSubtle, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LegendDot(color = studio.inTune, label = stringResource(R.string.graph_legend_in_tune))
                        LegendDot(color = studio.nearTune, label = stringResource(R.string.graph_legend_near))
                        LegendDot(color = studio.offTune, label = stringResource(R.string.graph_legend_off))
                    }
                }

                // Session summary stats (Lowest, Highest, Last note)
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

                // Graph controls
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
                            .height(50.dp)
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
                            .height(50.dp)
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
        }
    }
}

@Composable
private fun LivePitchCanvas(
    points: List<PitchHistoryPoint>,
    toleranceCents: Int,
    a4Hz: Float,
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio
    val context = LocalContext.current
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val monoTypeface = remember(context) {
        runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull()
    }

    val voiced = remember(points) { points.filter { it.isVoiced } }
    if (voiced.isEmpty()) return

    val minMidiRaw = voiced.minOf { it.continuousMidi }
    val maxMidiRaw = voiced.maxOf { it.continuousMidi }
    val centerMidi = (minMidiRaw + maxMidiRaw) / 2f
    val span = maxOf(10f, (maxMidiRaw - minMidiRaw) + 4f)
    val minMidi = floor(centerMidi - span / 2f)
    val maxMidi = ceil(centerMidi + span / 2f)
    val midiRange = maxOf(1f, maxMidi - minMidi)

    val latestTs = points.last().timestampMs
    val windowMs = 10_000f
    val startTs = latestTs - windowMs

    Canvas(modifier = modifier) {
        val leftPad = 128f
        val topPad = 48f
        val bottomPad = 24f
        val chartW = (size.width - leftPad - 12f).coerceAtLeast(10f)
        val chartH = (size.height - topPad - bottomPad).coerceAtLeast(10f)

        val labelPaint = Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.RIGHT
            textSize = 26f
            color = textColor.toArgb()
            if (monoTypeface != null) typeface = monoTypeface
        }

        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 10f), 0f)
        val labelStep = if (midiRange > 18f) 2 else 1

        // Horizontal semitone staff lines with dual notation labels
        var midi = minMidi.roundToInt()
        while (midi <= maxMidi.roundToInt()) {
            val y = topPad + chartH * (1f - (midi - minMidi) / midiRange)
            val isOctaveC = ((midi % 12) + 12) % 12 == 0
            drawLine(
                color = if (isOctaveC) studio.borderStrong else studio.borderSubtle,
                start = Offset(leftPad, y),
                end = Offset(size.width, y),
                strokeWidth = if (isOctaveC) 2.5f else 1.2f,
                pathEffect = if (isOctaveC) null else dashEffect,
            )

            if (midi % labelStep == 0 || isOctaveC) {
                val info = MusicTheory.noteInfoFromMidi(midi, a4Hz)
                labelPaint.color = if (isOctaveC) studio.infoAccent.toArgb() else textColor.toArgb()
                drawContext.canvas.nativeCanvas.drawText(
                    "${info.internationalFull}/${info.solfegeName}",
                    leftPad - 14f,
                    y + 9f,
                    labelPaint,
                )
            }
            midi++
        }

        // Subtle vertical time grid every 2.5s
        for (i in 0..4) {
            val x = leftPad + chartW * (i / 4f)
            drawLine(
                color = studio.borderSubtle.copy(alpha = 0.6f),
                start = Offset(x, topPad),
                end = Offset(x, topPad + chartH),
                strokeWidth = 1f,
            )
        }

        // Draw continuous pitch trace colored by accuracy
        var prevOffset: Offset? = null
        var prevVoiced = false
        var lastVoicedOffset: Offset? = null
        var lastColor = studio.inTune

        points.forEach { pt ->
            val xFrac = ((pt.timestampMs - startTs) / windowMs).coerceIn(0f, 1f)
            val yFrac = ((pt.continuousMidi - minMidi) / midiRange).coerceIn(0f, 1f)
            val cur = Offset(leftPad + chartW * xFrac, topPad + chartH * (1f - yFrac))

            val absCents = abs(pt.centsDeviation)
            val segColor = when {
                absCents <= toleranceCents -> studio.inTune
                absCents <= 18f -> studio.nearTune
                else -> studio.offTune
            }

            if (pt.isVoiced && prevVoiced && prevOffset != null) {
                val jumpSemitones = abs(cur.y - prevOffset.y) / (chartH / midiRange)
                if (jumpSemitones < 8f) {
                    drawLine(
                        color = segColor.copy(alpha = 0.25f),
                        start = prevOffset,
                        end = cur,
                        strokeWidth = 14f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = segColor,
                        start = prevOffset,
                        end = cur,
                        strokeWidth = 5.5f,
                        cap = StrokeCap.Round,
                    )
                }
            }

            if (pt.isVoiced) {
                lastVoicedOffset = cur
                lastColor = segColor
            }
            prevOffset = cur
            prevVoiced = pt.isVoiced
        }

        // Highlight latest active point
        lastVoicedOffset?.let { tip ->
            drawCircle(
                color = lastColor.copy(alpha = 0.28f),
                radius = 18f,
                center = tip,
            )
            drawCircle(
                color = lastColor,
                radius = 8f,
                center = tip,
            )
            drawCircle(
                color = Color.White,
                radius = 3.2f,
                center = tip,
            )
        }
    }
}

@Composable
private fun EmptyGraphState(modifier: Modifier = Modifier) {
    val studio = AkortTheme.studio
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(studio.infoAccentDim, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = studio.infoAccent,
                modifier = Modifier.size(30.dp),
            )
        }
        Text(
            text = stringResource(R.string.graph_empty_title),
            style = MaterialTheme.typography.titleLarge,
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
                .size(8.dp)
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
            .padding(horizontal = 12.dp, vertical = 10.dp),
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
