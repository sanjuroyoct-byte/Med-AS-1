package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalMedAsColors
import kotlin.math.roundToInt

data class SubjectBarDatum(
    val shortCode: String,
    val label: String,
    val percent: Int,
    val detailText: String
)

data class TrendPointDatum(
    val label: String,
    val percent: Int
)

data class DailyHoursBarDatum(
    val dayLabel: String,
    val hours: Float
)

@Composable
fun AcademicReadinessRing(
    percent: Int,
    centerLabel: String,
    ringSize: Dp = 92.dp,
    trackColor: Color = Color.White.copy(alpha = 0.16f),
    progressColor: Color = LocalMedAsColors.current.heroAccent,
    textColor: Color = Color.White,
    modifier: Modifier = Modifier
) {
    val clamped = percent.coerceIn(0, 100)
    val sweep = (clamped / 100f) * 360f

    Box(
        modifier = modifier.size(ringSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(ringSize)) {
            val strokePx = 9.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (sweep > 0f) {
                drawArc(
                    color = progressColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$clamped%",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = textColor.copy(alpha = 0.82f),
                maxLines = 1
            )
        }
    }
}

@Composable
fun SubjectPerformanceBarChart(
    items: List<SubjectBarDatum>,
    modifier: Modifier = Modifier
) {
    val ext = LocalMedAsColors.current
    if (items.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items.forEach { item ->
            val pct = item.percent.coerceIn(0, 100)
            val barColor = when {
                pct >= 75 -> ext.chartTeal
                pct >= 45 -> ext.chartNavy
                pct >= 20 -> ext.chartAmber
                else -> ext.chartCrimson
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(barColor)
                        )
                        Text(
                            text = "${item.shortCode} • ${item.label}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "$pct%  (${item.detailText})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LinearProgressIndicator(
                    progress = { (pct / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(MaterialTheme.shapes.extraSmall),
                    color = barColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }
    }
}

@Composable
fun ScoreTrendLineChart(
    points: List<TrendPointDatum>,
    modifier: Modifier = Modifier
) {
    val ext = LocalMedAsColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val lineColor = ext.chartTeal
    val pointCenterColor = MaterialTheme.colorScheme.surface

    if (points.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            // Horizontal reference lines (0%, 50%, 100%)
            listOf(0f, 0.5f, 1f).forEach { frac ->
                val y = h * (1f - frac)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val coords = points.mapIndexed { idx, pt ->
                val x = if (points.size == 1) w / 2f else (idx.toFloat() / (points.size - 1)) * w
                val y = h * (1f - (pt.percent.coerceIn(0, 100) / 100f))
                Offset(x, y)
            }

            if (coords.size >= 2) {
                val areaPath = Path().apply {
                    moveTo(coords.first().x, h)
                    coords.forEach { lineTo(it.x, it.y) }
                    lineTo(coords.last().x, h)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            lineColor.copy(alpha = 0.24f),
                            lineColor.copy(alpha = 0.02f)
                        )
                    )
                )

                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 1 until coords.size) {
                        lineTo(coords[i].x, coords[i].y)
                    }
                }
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            coords.forEach { pt ->
                drawCircle(color = lineColor, radius = 5.dp.toPx(), center = pt)
                drawCircle(color = pointCenterColor, radius = 2.5.dp.toPx(), center = pt)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEach { pt ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${pt.percent}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.chartTeal
                    )
                    Text(
                        text = pt.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun StudyHoursBarChart(
    days: List<DailyHoursBarDatum>,
    targetHours: Int,
    modifier: Modifier = Modifier
) {
    val ext = LocalMedAsColors.current
    if (days.isEmpty()) return
    val maxScaleHours = maxOf(targetHours.toFloat(), days.maxOf { it.hours }, 2f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val barColor = ext.chartNavy
        val metColor = ext.chartTeal
        val trackColor = MaterialTheme.colorScheme.surfaceVariant
        val targetLineColor = ext.chartAmber

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
        ) {
            val w = size.width
            val h = size.height
            val slotW = w / days.size.coerceAtLeast(1)
            val barW = (slotW * 0.48f).coerceAtMost(28.dp.toPx())

            // Target line
            val targetFrac = (targetHours / maxScaleHours).coerceIn(0f, 1f)
            val targetY = h * (1f - targetFrac)
            drawLine(
                color = targetLineColor.copy(alpha = 0.75f),
                start = Offset(0f, targetY),
                end = Offset(w, targetY),
                strokeWidth = 1.5.dp.toPx()
            )

            days.forEachIndexed { idx, day ->
                val left = idx * slotW + (slotW - barW) / 2f
                drawRect(
                    color = trackColor,
                    topLeft = Offset(left, 0f),
                    size = Size(barW, h)
                )
                val fillFrac = (day.hours / maxScaleHours).coerceIn(0f, 1f)
                val barH = h * fillFrac
                if (barH > 0f) {
                    drawRect(
                        color = if (day.hours >= targetHours) metColor else barColor,
                        topLeft = Offset(left, h - barH),
                        size = Size(barW, barH)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            days.forEach { day ->
                val rounded = ((day.hours * 10f).roundToInt() / 10f)
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${rounded}h",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (day.hours >= targetHours) ext.chartTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = day.dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
