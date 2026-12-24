package com.example.ui.components

import android.graphics.Paint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.res.ResourcesCompat
import androidx.compose.ui.platform.LocalContext
import com.example.R
import com.example.ui.TuningStatus
import com.example.ui.theme.AkortTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hardware-inspired semicircular analog arc gauge with finely graduated cent ticks,
 * reactive emerald target zone glow, and spring-damped tapered needle.
 */
@Composable
fun AnalogArcGauge(
    centsDeviation: Float,
    toleranceCents: Int,
    status: TuningStatus,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val studio = AkortTheme.studio
    val primaryText = MaterialTheme.colorScheme.onBackground
    val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant
    val context = LocalContext.current

    val clampedCents = centsDeviation.coerceIn(-50f, 50f)
    val animatedCents by animateFloatAsState(
        targetValue = if (isActive) clampedCents else 0f,
        animationSpec = spring(
            dampingRatio = 0.68f,
            stiffness = if (isActive) 280f else Spring.StiffnessVeryLow,
        ),
        label = "needle_cents",
    )

    val idlePulse by rememberInfiniteTransition(label = "idle_pulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "idle_alpha",
    )

    val accentColor by animateColorAsState(
        targetValue = when (status) {
            TuningStatus.IN_TUNE -> studio.inTune
            TuningStatus.FLAT_SLIGHT, TuningStatus.SHARP_SLIGHT -> studio.nearTune
            TuningStatus.FLAT_HIGH, TuningStatus.SHARP_HIGH -> studio.offTune
            TuningStatus.IDLE -> studio.infoAccent
        },
        animationSpec = tween(220),
        label = "gauge_accent",
    )

    val gaugeDesc = stringResource(R.string.cd_tuner_gauge, clampedCents.roundToInt())
    val monoTypeface = remember(context) {
        runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.48f)
            .semantics { contentDescription = gaugeDesc },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h * 0.87f
            val outerRadius = minOf(w * 0.44f, h * 0.78f)
            val tickOuter = outerRadius * 0.96f
            val sweepTotal = 140f // -70 deg (left) to +70 deg (right)
            val startAngle = 270f - sweepTotal / 2f

            // Ambient radial studio halo behind gauge
            val glowAlpha = when {
                status == TuningStatus.IN_TUNE && isActive -> 0.28f
                isActive && status != TuningStatus.IDLE -> 0.14f
                else -> 0.06f * idlePulse
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = glowAlpha),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy - outerRadius * 0.35f),
                    radius = outerRadius * 1.15f,
                ),
                radius = outerRadius * 1.15f,
                center = Offset(cx, cy - outerRadius * 0.35f),
            )

            // Recessed bezel arc track
            drawArc(
                color = studio.surfaceElevated,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = Offset(cx - outerRadius, cy - outerRadius),
                size = Size(outerRadius * 2f, outerRadius * 2f),
                style = Stroke(width = 16f, cap = StrokeCap.Round),
            )

            // Flat/Sharp subtle warning arc segments
            val tolSweep = (toleranceCents.coerceIn(2, 12) / 50f) * (sweepTotal / 2f) * 2f
            drawArc(
                color = studio.nearTune.copy(alpha = 0.22f),
                startAngle = startAngle,
                sweepAngle = (sweepTotal - tolSweep) / 2f,
                useCenter = false,
                topLeft = Offset(cx - outerRadius, cy - outerRadius),
                size = Size(outerRadius * 2f, outerRadius * 2f),
                style = Stroke(width = 6f, cap = StrokeCap.Butt),
            )
            drawArc(
                color = studio.nearTune.copy(alpha = 0.22f),
                startAngle = 270f + tolSweep / 2f,
                sweepAngle = (sweepTotal - tolSweep) / 2f,
                useCenter = false,
                topLeft = Offset(cx - outerRadius, cy - outerRadius),
                size = Size(outerRadius * 2f, outerRadius * 2f),
                style = Stroke(width = 6f, cap = StrokeCap.Butt),
            )

            // Highlighted center in-tune target zone
            drawArc(
                color = if (status == TuningStatus.IN_TUNE && isActive) {
                    studio.inTune
                } else {
                    studio.inTune.copy(alpha = 0.55f)
                },
                startAngle = 270f - tolSweep / 2f,
                sweepAngle = tolSweep,
                useCenter = false,
                topLeft = Offset(cx - outerRadius, cy - outerRadius),
                size = Size(outerRadius * 2f, outerRadius * 2f),
                style = Stroke(
                    width = if (status == TuningStatus.IN_TUNE && isActive) 18f else 12f,
                    cap = StrokeCap.Round,
                ),
            )

            // Subtle inner guide ring
            val innerArcRadius = outerRadius * 0.72f
            drawArc(
                color = studio.borderSubtle,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = Offset(cx - innerArcRadius, cy - innerArcRadius),
                size = Size(innerArcRadius * 2f, innerArcRadius * 2f),
                style = Stroke(width = 2.5f, cap = StrokeCap.Round),
            )

            // Graduated tick marks (-50 to +50 every 2 cents)
            val labelPaint = Paint().apply {
                isAntiAlias = true
                textAlign = Paint.Align.CENTER
                textSize = (outerRadius * 0.095f).coerceIn(22f, 36f)
                color = secondaryText.toArgb()
                if (monoTypeface != null) typeface = monoTypeface
            }

            for (cent in -50..50 step 2) {
                val frac = cent / 50f
                val angleDeg = 270f + frac * (sweepTotal / 2f)
                val angleRad = angleDeg * (PI / 180.0)

                val isCenter = cent == 0
                val isMajor = cent % 25 == 0
                val isMedium = cent % 10 == 0

                val tickLen = when {
                    isCenter -> outerRadius * 0.17f
                    isMajor -> outerRadius * 0.135f
                    isMedium -> outerRadius * 0.09f
                    else -> outerRadius * 0.052f
                }
                val strokeW = when {
                    isCenter -> 6f
                    isMajor -> 4f
                    isMedium -> 2.8f
                    else -> 1.8f
                }

                val rOut = tickOuter - outerRadius * 0.06f
                val rIn = rOut - tickLen

                val startPt = Offset(
                    x = cx + (rOut * cos(angleRad)).toFloat(),
                    y = cy + (rOut * sin(angleRad)).toFloat(),
                )
                val endPt = Offset(
                    x = cx + (rIn * cos(angleRad)).toFloat(),
                    y = cy + (rIn * sin(angleRad)).toFloat(),
                )

                val tickColor = when {
                    isCenter -> if (status == TuningStatus.IN_TUNE && isActive) studio.inTune else primaryText
                    kotlin.math.abs(cent) <= toleranceCents -> studio.inTune.copy(alpha = 0.78f)
                    isMajor -> primaryText.copy(alpha = 0.85f)
                    isMedium -> secondaryText.copy(alpha = 0.7f)
                    else -> studio.textMuted.copy(alpha = 0.45f)
                }

                drawLine(
                    color = tickColor,
                    start = startPt,
                    end = endPt,
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                )

                // Draw numeric tick labels at -50, -25, 0, +25, +50
                if (isMajor) {
                    val labelRadius = rIn - outerRadius * 0.115f
                    val lx = cx + (labelRadius * cos(angleRad)).toFloat()
                    val ly = cy + (labelRadius * sin(angleRad)).toFloat() + labelPaint.textSize * 0.35f
                    val labelText = when {
                        cent == 0 -> "0"
                        cent > 0 -> "+$cent"
                        else -> "$cent"
                    }
                    labelPaint.color = if (isCenter && status == TuningStatus.IN_TUNE && isActive) {
                        studio.inTune.toArgb()
                    } else if (isCenter) {
                        primaryText.toArgb()
                    } else {
                        secondaryText.toArgb()
                    }
                    drawContext.canvas.nativeCanvas.drawText(labelText, lx, ly, labelPaint)
                }
            }

            // Center flat/sharp micro symbols on outer flanks (♭ and ♯)
            val symbolPaint = Paint().apply {
                isAntiAlias = true
                textAlign = Paint.Align.CENTER
                textSize = (outerRadius * 0.145f).coerceIn(30f, 52f)
                color = secondaryText.copy(alpha = 0.65f).toArgb()
            }
            val flatRad = (270f - sweepTotal / 2f - 6f) * (PI / 180.0)
            val sharpRad = (270f + sweepTotal / 2f + 6f) * (PI / 180.0)
            drawContext.canvas.nativeCanvas.drawText(
                "♭",
                cx + ((outerRadius * 1.04f) * cos(flatRad)).toFloat(),
                cy + ((outerRadius * 1.04f) * sin(flatRad)).toFloat(),
                symbolPaint,
            )
            drawContext.canvas.nativeCanvas.drawText(
                "♯",
                cx + ((outerRadius * 1.04f) * cos(sharpRad)).toFloat(),
                cy + ((outerRadius * 1.04f) * sin(sharpRad)).toFloat(),
                symbolPaint,
            )

            // Tapered analog needle rotated around pivot (cx, cy)
            val needleAngle = (animatedCents / 50f) * (sweepTotal / 2f)
            val needleTipY = cy - (outerRadius * 0.91f)
            val needleTailY = cy + (outerRadius * 0.08f)
            val needleColor = when {
                !isActive || status == TuningStatus.IDLE -> secondaryText.copy(alpha = 0.55f)
                else -> accentColor
            }

            rotate(degrees = needleAngle, pivot = Offset(cx, cy)) {
                // Soft glow shaft when active
                if (isActive && status != TuningStatus.IDLE) {
                    drawLine(
                        color = accentColor.copy(alpha = 0.30f),
                        start = Offset(cx, cy),
                        end = Offset(cx, needleTipY),
                        strokeWidth = 14f,
                        cap = StrokeCap.Round,
                    )
                }

                // Tapered machined needle path
                val needlePath = Path().apply {
                    moveTo(cx, needleTipY)
                    lineTo(cx + 6.5f, cy)
                    lineTo(cx + 3f, needleTailY)
                    lineTo(cx - 3f, needleTailY)
                    lineTo(cx - 6.5f, cy)
                    close()
                }
                drawPath(path = needlePath, color = needleColor)

                // Crisp specular highlight line along needle center
                drawLine(
                    color = Color.White.copy(alpha = if (isActive) 0.55f else 0.18f),
                    start = Offset(cx, cy - outerRadius * 0.1f),
                    end = Offset(cx, needleTipY + 6f),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round,
                )
            }

            // Machined metallic pivot cap
            drawCircle(
                color = studio.borderStrong,
                radius = outerRadius * 0.095f,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = studio.surfaceCard,
                radius = outerRadius * 0.072f,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = if (isActive && status != TuningStatus.IDLE) accentColor else studio.textMuted,
                radius = outerRadius * 0.032f,
                center = Offset(cx, cy),
            )
        }
    }
}
