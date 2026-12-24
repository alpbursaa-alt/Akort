package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.DetectedPitch
import com.example.ui.TuningStatus
import com.example.ui.theme.AkortTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Prominent dual-notation readout pairing international note (e.g. A4) and Turkish solfege (e.g. La4)
 * simultaneously, plus exact frequency (Hz), signed cent offset, and directional tuning cue.
 */
@Composable
fun DualNoteDisplay(
    detectedPitch: DetectedPitch?,
    status: TuningStatus,
    isVocalMode: Boolean,
    isListening: Boolean,
    isMuted: Boolean,
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio
    val accentColor by animateColorAsState(
        targetValue = when {
            isMuted -> studio.textMuted
            status == TuningStatus.IN_TUNE -> studio.inTune
            status == TuningStatus.FLAT_SLIGHT || status == TuningStatus.SHARP_SLIGHT -> studio.nearTune
            status == TuningStatus.FLAT_HIGH || status == TuningStatus.SHARP_HIGH -> studio.offTune
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(200),
        label = "note_accent",
    )

    val note = detectedPitch?.note
    val hasPitch = note != null && status != TuningStatus.IDLE

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Dual notation hero row: International (A4) + Solfege (La4) side by side
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (hasPitch && note != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = note.internationalName,
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 68.sp),
                        color = if (status == TuningStatus.IN_TUNE) studio.inTune else MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = note.octave.toString(),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = accentColor,
                        modifier = Modifier.padding(bottom = 10.dp, start = 2.dp),
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                // Divider pill
                Box(
                    modifier = Modifier
                        .width(1.5.dp)
                        .height(44.dp)
                        .background(studio.borderStrong, CircleShape)
                )

                Spacer(modifier = Modifier.width(16.dp))

                // Turkish Solfege companion readout
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = studio.surfaceElevated,
                    modifier = Modifier.border(
                        width = 1.dp,
                        color = if (status == TuningStatus.IN_TUNE) studio.inTune.copy(alpha = 0.55f) else studio.borderStrong,
                        shape = RoundedCornerShape(16.dp),
                    ),
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = note.solfegeName,
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = note.octave.toString(),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = accentColor,
                            modifier = Modifier.padding(bottom = 3.dp, start = 2.dp),
                        )
                    }
                }
            } else {
                Text(
                    text = "--",
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 64.sp),
                    color = studio.textMuted,
                )
                Spacer(modifier = Modifier.width(16.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = studio.surfaceCard,
                    modifier = Modifier.border(1.dp, studio.borderSubtle, RoundedCornerShape(16.dp)),
                ) {
                    Text(
                        text = "---",
                        style = MaterialTheme.typography.headlineLarge,
                        color = studio.textMuted,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Exact Hz & signed cent offset bar
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = studio.surfaceCard,
                modifier = Modifier.border(1.dp, studio.borderSubtle, RoundedCornerShape(10.dp)),
            ) {
                Text(
                    text = if (hasPitch && detectedPitch != null) {
                        String.format(Locale.US, "%.1f Hz", detectedPitch.frequencyHz)
                    } else {
                        "---.- Hz"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (hasPitch) accentColor.copy(alpha = 0.14f) else studio.surfaceCard,
                modifier = Modifier.border(
                    1.dp,
                    if (hasPitch) accentColor.copy(alpha = 0.45f) else studio.borderSubtle,
                    RoundedCornerShape(10.dp),
                ),
            ) {
                val centsRounded = detectedPitch?.centsDeviation?.roundToInt() ?: 0
                val centsText = when {
                    !hasPitch -> "0 ¢"
                    centsRounded > 0 -> "+$centsRounded ¢"
                    else -> "$centsRounded ¢"
                }
                Text(
                    text = centsText,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (hasPitch) accentColor else studio.textMuted,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Directional coaching cue pill
        val cueIcon = when {
            isMuted -> Icons.Rounded.MicOff
            status == TuningStatus.IN_TUNE -> Icons.Rounded.CheckCircle
            status == TuningStatus.FLAT_HIGH || status == TuningStatus.FLAT_SLIGHT -> Icons.Rounded.ArrowUpward
            status == TuningStatus.SHARP_HIGH || status == TuningStatus.SHARP_SLIGHT -> Icons.Rounded.ArrowDownward
            else -> Icons.Rounded.GraphicEq
        }
        val cueText = when {
            isMuted -> stringResource(R.string.status_paused)
            !isListening -> stringResource(R.string.status_waiting_signal)
            status == TuningStatus.IN_TUNE -> stringResource(R.string.status_in_tune)
            status == TuningStatus.FLAT_SLIGHT -> stringResource(R.string.status_flat_slightly)
            status == TuningStatus.SHARP_SLIGHT -> stringResource(R.string.status_sharp_slightly)
            status == TuningStatus.FLAT_HIGH -> if (isVocalMode) {
                stringResource(R.string.status_flat_vocal)
            } else {
                stringResource(R.string.status_flat_instrument)
            }
            status == TuningStatus.SHARP_HIGH -> if (isVocalMode) {
                stringResource(R.string.status_sharp_vocal)
            } else {
                stringResource(R.string.status_sharp_instrument)
            }
            else -> stringResource(R.string.status_listening)
        }

        Surface(
            shape = CircleShape,
            color = if (hasPitch) accentColor.copy(alpha = 0.16f) else studio.surfaceCard,
            modifier = Modifier.border(
                width = 1.dp,
                color = if (hasPitch) accentColor.copy(alpha = 0.50f) else studio.borderSubtle,
                shape = CircleShape,
            ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
            ) {
                Icon(
                    imageVector = cueIcon,
                    contentDescription = null,
                    tint = if (hasPitch) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = cueText,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (hasPitch) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (hasPitch && detectedPitch != null && detectedPitch.isVibratoSnapped) {
            Spacer(modifier = Modifier.height(6.dp))
            val rawRounded = detectedPitch.rawCentsDeviation.roundToInt()
            val rawText = if (rawRounded > 0) "+$rawRounded ¢" else "$rawRounded ¢"
            Text(
                text = stringResource(R.string.vocal_snap_badge_format, rawText),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = studio.infoAccent,
            )
        }
    }
}

@Composable
fun SignalLevelBar(
    level: Float,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio
    val animatedLevel by animateFloatAsState(
        targetValue = if (isActive) level.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(90),
        label = "signal_level",
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.label_signal_level),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(CircleShape)
                .background(studio.surfaceElevated),
        ) {
            val barColor = when {
                animatedLevel > 0.85f -> studio.offTune
                animatedLevel > 0.55f -> studio.inTune
                animatedLevel > 0.15f -> studio.infoAccent
                else -> studio.textMuted
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedLevel)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(barColor),
            )
        }
    }
}
