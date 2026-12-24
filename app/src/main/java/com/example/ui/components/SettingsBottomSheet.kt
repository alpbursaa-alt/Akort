package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.MicSensitivity
import com.example.audio.MusicTheory
import com.example.audio.NeedleSmoothing
import com.example.audio.VocalSnapStrength
import com.example.data.TunerPreferences
import com.example.ui.theme.AkortTheme
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    preferences: TunerPreferences,
    onDismiss: () -> Unit,
    onA4Changed: (Int) -> Unit,
    onToleranceChanged: (Int) -> Unit,
    onSensitivityChanged: (MicSensitivity) -> Unit,
    onSmoothingChanged: (NeedleSmoothing) -> Unit,
    onToggleVocalSnap: () -> Unit,
    onVocalSnapStrengthChanged: (VocalSnapStrength) -> Unit,
    onResetDefaults: () -> Unit,
) {
    val studio = AkortTheme.studio
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = studio.surfaceCard,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("settings_bottom_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )

            // A4 Reference Calibration
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_a4_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.settings_a4_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(studio.surfaceElevated, RoundedCornerShape(16.dp))
                        .border(1.dp, studio.borderStrong, RoundedCornerShape(16.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = { onA4Changed(preferences.a4Hz - 1) },
                        enabled = preferences.a4Hz > MusicTheory.MIN_A4_HZ,
                        modifier = Modifier.testTag("a4_decrease_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = stringResource(R.string.cd_decrease_a4),
                        )
                    }

                    Text(
                        text = "${preferences.a4Hz} Hz",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = studio.inTune,
                    )

                    IconButton(
                        onClick = { onA4Changed(preferences.a4Hz + 1) },
                        enabled = preferences.a4Hz < MusicTheory.MAX_A4_HZ,
                        modifier = Modifier.testTag("a4_increase_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_increase_a4),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(432, 440, 442, 444).forEach { presetHz ->
                        StudioSettingChip(
                            label = "$presetHz Hz",
                            selected = preferences.a4Hz == presetHz,
                            onClick = { onA4Changed(presetHz) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("a4_preset_${presetHz}"),
                        )
                    }
                }
            }

            // Tolerance Cents
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_tolerance_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.settings_tolerance_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(3, 5, 10).forEach { cents ->
                        StudioSettingChip(
                            label = "±$cents ¢",
                            selected = preferences.toleranceCents == cents,
                            onClick = { onToleranceChanged(cents) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tolerance_${cents}"),
                        )
                    }
                }
            }

            // Mic Sensitivity
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_sensitivity_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        MicSensitivity.LOW to R.string.settings_sensitivity_low,
                        MicSensitivity.MEDIUM to R.string.settings_sensitivity_medium,
                        MicSensitivity.HIGH to R.string.settings_sensitivity_high,
                    ).forEach { (level, labelRes) ->
                        StudioSettingChip(
                            label = stringResource(labelRes),
                            selected = preferences.sensitivity == level,
                            onClick = { onSensitivityChanged(level) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sensitivity_${level.name.lowercase()}"),
                        )
                    }
                }
            }

            // Needle Smoothing
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_smoothing_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        NeedleSmoothing.FAST to R.string.settings_smoothing_fast,
                        NeedleSmoothing.BALANCED to R.string.settings_smoothing_balanced,
                        NeedleSmoothing.STEADY to R.string.settings_smoothing_steady,
                    ).forEach { (speed, labelRes) ->
                        StudioSettingChip(
                            label = stringResource(labelRes),
                            selected = preferences.smoothing == speed,
                            onClick = { onSmoothingChanged(speed) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("smoothing_${speed.name.lowercase()}"),
                        )
                    }
                }
            }

            // Vocal Note Snap (Vibrato Stabilization) add-on
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_vocal_snap_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.settings_vocal_snap_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = preferences.vocalSnapEnabled,
                        onCheckedChange = { onToggleVocalSnap() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = studio.surfaceDeep,
                            checkedTrackColor = studio.inTune,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            uncheckedTrackColor = studio.surfaceElevated,
                        ),
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .testTag("settings_vocal_snap_switch"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        VocalSnapStrength.SOFT to R.string.settings_vocal_snap_soft,
                        VocalSnapStrength.BALANCED to R.string.settings_vocal_snap_balanced,
                        VocalSnapStrength.STRONG to R.string.settings_vocal_snap_strong,
                    ).forEach { (strength, labelRes) ->
                        StudioSettingChip(
                            label = stringResource(labelRes),
                            selected = preferences.vocalSnapStrength == strength,
                            onClick = { onVocalSnapStrengthChanged(strength) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vocal_snap_strength_${strength.name.lowercase()}"),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            OutlinedButton(
                onClick = onResetDefaults,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("settings_reset_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Text(text = stringResource(R.string.settings_reset))
            }
        }
    }
}

@Composable
private fun StudioSettingChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
        },
        shape = RoundedCornerShape(12.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = studio.surfaceElevated,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = studio.inTuneDim,
            selectedLabelColor = studio.inTune,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = studio.borderStrong,
            selectedBorderColor = studio.inTune.copy(alpha = 0.65f),
        ),
        modifier = modifier.height(48.dp),
    )
}
