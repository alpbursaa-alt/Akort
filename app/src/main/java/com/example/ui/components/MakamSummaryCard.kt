package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.MakamCesni
import com.example.audio.MakamEstimation
import com.example.audio.TurkishMakams
import com.example.ui.theme.AkortTheme
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun MakamSummaryCard(
    estimation: MakamEstimation,
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio
    val borderColor = if (estimation.isReady && estimation.confidencePercent >= 70) {
        studio.inTune.copy(alpha = 0.45f)
    } else if (estimation.isReady) {
        studio.infoAccent.copy(alpha = 0.4f)
    } else {
        studio.borderSubtle
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = studio.surfaceCard,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .testTag("makam_summary_card"),
    ) {
        AnimatedContent(
            targetState = estimation.isReady,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "makam_card_content",
        ) { isReady ->
            if (!isReady || estimation.makam == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(studio.infoAccentDim, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = studio.infoAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.makam_card_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(
                                R.string.makam_waiting_hint,
                                estimation.uniqueNotesHeard.coerceIn(0, 3),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = studio.textMuted,
                        )
                    }
                }
            } else {
                val makam = estimation.makam
                val makamName = stringResource(makam.nameRes)
                val kararLabel = estimation.scaleLabels.firstOrNull()
                    ?: TurkishMakams.turkishLabelForPitchClass(estimation.kararPitchClass, makam, 0)
                val gucluIndex = makam.intervals.indexOf(makam.gucluOffset).coerceAtLeast(0)
                val gucluLabel = estimation.scaleLabels.getOrNull(gucluIndex) ?: ""
                val badgeColor = if (estimation.confidencePercent >= 70) studio.inTune else studio.infoAccent
                val lowerCesni = estimation.lowerCesni ?: makam.lowerCesni
                val upperCesni = estimation.upperCesni ?: makam.upperCesni
                val pivotIdx = if (estimation.pivotIndex >= 0) estimation.pivotIndex else makam.pivotIndex

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    // Header: Makam name + confidence badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .background(badgeColor.copy(alpha = 0.16f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.makam_cinsi_badge),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = androidx.compose.ui.unit.TextUnit(1.1f, androidx.compose.ui.unit.TextUnitType.Sp),
                                    ),
                                    color = badgeColor.copy(alpha = 0.85f),
                                    modifier = Modifier.testTag("makam_cinsi_badge"),
                                )
                                Text(
                                    text = stringResource(R.string.makam_name_suffix, makamName),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.testTag("makam_name_text"),
                                )
                                if (estimation.seyirText.isNotEmpty()) {
                                    Text(
                                        text = estimation.seyirText,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = studio.nearTune,
                                        modifier = Modifier.testTag("makam_seyir_text"),
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.makam_karar_badge, kararLabel),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = studio.inTune,
                                    )
                                    if (gucluLabel.isNotEmpty()) {
                                        Text(
                                            text = "·  " + stringResource(R.string.makam_guclu_badge, gucluLabel),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = studio.nearTune,
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = badgeColor.copy(alpha = 0.16f),
                            modifier = Modifier.border(1.dp, badgeColor.copy(alpha = 0.5f), CircleShape),
                        ) {
                            Text(
                                text = stringResource(R.string.makam_confidence_format, estimation.confidencePercent),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = badgeColor,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                    .testTag("makam_confidence_badge"),
                            )
                        }
                    }

                    // Legend strip paired with 8-note çeşni structure
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.makam_scale_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = studio.textMuted,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MakamLegendDot(color = studio.inTune, label = stringResource(R.string.makam_legend_karar))
                                MakamLegendDot(color = studio.nearTune, label = stringResource(R.string.makam_legend_guclu))
                                MakamLegendDot(color = studio.infoAccent, label = stringResource(R.string.makam_legend_scale))
                            }
                        }

                        // Authentic 4'lü + 5'li (or 5'li + 4'lü) çeşni blocks joined on the shared pivot note
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            CesniGroupCard(
                                roleLabel = stringResource(R.string.makam_cesni_lower_role),
                                cesni = lowerCesni,
                                accentColor = studio.inTune,
                                scaleLabels = estimation.scaleLabels,
                                heardFlags = estimation.heardDegreeFlags,
                                gucluIndex = gucluIndex,
                                pivotIndex = pivotIdx,
                                modifier = Modifier.testTag("makam_lower_cesni_card"),
                            )

                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .background(studio.surfaceElevated, CircleShape)
                                    .border(1.dp, studio.nearTune.copy(alpha = 0.45f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = studio.nearTune,
                                    modifier = Modifier.size(14.dp),
                                )
                            }

                            CesniGroupCard(
                                roleLabel = stringResource(R.string.makam_cesni_upper_role),
                                cesni = upperCesni,
                                accentColor = studio.infoAccent,
                                scaleLabels = estimation.scaleLabels,
                                heardFlags = estimation.heardDegreeFlags,
                                gucluIndex = gucluIndex,
                                pivotIndex = pivotIdx,
                                modifier = Modifier.testTag("makam_upper_cesni_card"),
                            )
                        }
                    }

                    // Alternative close makam hint
                    estimation.alternative?.let { alt ->
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = stringResource(
                                R.string.makam_alternative_format,
                                alt.kararLabel,
                                stringResource(alt.makam.nameRes),
                                alt.confidencePercent,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = studio.textMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CesniGroupCard(
    roleLabel: String,
    cesni: MakamCesni,
    accentColor: Color,
    scaleLabels: List<String>,
    heardFlags: List<Boolean>,
    gucluIndex: Int,
    pivotIndex: Int,
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio
    val start = cesni.startIndex.coerceIn(0, (scaleLabels.size - 1).coerceAtLeast(0))
    val end = cesni.endIndexInclusive.coerceIn(start, (scaleLabels.size - 1).coerceAtLeast(start))

    Column(
        modifier = modifier
            .background(accentColor.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .border(1.dp, accentColor.copy(alpha = 0.34f), RoundedCornerShape(12.dp))
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(accentColor, CircleShape),
            )
            Text(
                text = "$roleLabel · ${stringResource(cesni.nameRes)}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = accentColor,
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (idx in start..end) {
                val label = scaleLabels.getOrNull(idx) ?: continue
                val isKarar = idx == 0 || idx == scaleLabels.lastIndex
                val isGuclu = idx == gucluIndex
                val isPivot = idx == pivotIndex
                val heard = heardFlags.getOrElse(idx) { false }

                val chipBg = when {
                    isPivot || isGuclu -> studio.nearTune.copy(alpha = 0.20f)
                    isKarar -> studio.inTuneDim
                    heard -> studio.infoAccentDim
                    else -> studio.surfaceElevated.copy(alpha = 0.52f)
                }
                val chipBorder = when {
                    isPivot -> studio.nearTune.copy(alpha = 0.85f)
                    isGuclu -> studio.nearTune.copy(alpha = 0.65f)
                    isKarar -> studio.inTune.copy(alpha = 0.72f)
                    heard -> studio.infoAccent.copy(alpha = 0.52f)
                    else -> studio.borderSubtle
                }
                val textColor = when {
                    isPivot || isGuclu -> studio.nearTune
                    isKarar -> studio.inTune
                    heard -> MaterialTheme.colorScheme.onBackground
                    else -> studio.textMuted
                }

                Box(
                    modifier = Modifier
                        .background(chipBg, RoundedCornerShape(7.dp))
                        .border(if (isPivot) 1.4.dp else 1.dp, chipBorder, RoundedCornerShape(7.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = if (isKarar || isGuclu || isPivot || heard) FontWeight.Bold else FontWeight.Normal,
                        ),
                        color = textColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun MakamLegendDot(
    color: Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(color, CircleShape),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
