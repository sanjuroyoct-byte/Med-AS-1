package com.example.ui.spotters

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.data.spotters.SpotterPlateType

@Composable
fun SpotterPlateCanvas(
    plateType: SpotterPlateType,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp),
        shape = MaterialTheme.shapes.medium,
        color = Color(0xFF0A1424),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(210.dp)) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f

            when (plateType) {
                SpotterPlateType.ECG_ANTERIOR_STEMI -> {
                    // ECG pink grid
                    drawEcgGrid(w, h)
                    val trace = Path().apply {
                        val baseY = cy + 16f
                        moveTo(0f, baseY)
                        var x = 16f
                        repeat(3) {
                            lineTo(x, baseY)
                            // P wave
                            quadraticTo(x + 12f, baseY - 14f, x + 24f, baseY)
                            lineTo(x + 32f, baseY)
                            // Pathological Q wave + tall R + convex Tombstone ST elevation
                            lineTo(x + 37f, baseY + 28f)
                            lineTo(x + 48f, baseY - 72f)
                            lineTo(x + 58f, baseY - 46f)
                            quadraticTo(x + 76f, baseY - 56f, x + 98f, baseY)
                            x += 120f
                        }
                        lineTo(w, baseY)
                    }
                    drawPath(trace, color = Color(0xFF1E293B), style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                }

                SpotterPlateType.ECG_ATRIAL_FIBRILLATION -> {
                    drawEcgGrid(w, h)
                    val rrOffsets = listOf(0f, 68f, 165f, 224f, 340f, 412f)
                    val trace = Path()
                    val baseY = cy + 18f
                    trace.moveTo(0f, baseY)
                    var lastX = 0f
                    rrOffsets.forEach { rx ->
                        val start = rx + 24f
                        if (start < w - 20f) {
                            var fx = lastX + 8f
                            var up = true
                            while (fx < start - 6f) {
                                trace.lineTo(fx, baseY + if (up) -4f else 4f)
                                up = !up
                                fx += 8f
                            }
                            trace.lineTo(start, baseY + 8f)
                            trace.lineTo(start + 7f, baseY - 68f)
                            trace.lineTo(start + 14f, baseY + 14f)
                            trace.lineTo(start + 22f, baseY)
                            lastX = start + 22f
                        }
                    }
                    trace.lineTo(w, baseY)
                    drawPath(trace, color = Color(0xFF1E293B), style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                }

                SpotterPlateType.CXR_TENSION_PNEUMOTHORAX -> {
                    drawRect(Color(0xFF070D17))
                    // Thoracic cage outline
                    drawRoundRect(
                        color = Color(0xFF334155),
                        topLeft = Offset(cx - 115f, 22f),
                        size = Size(230f, h - 44f),
                        cornerRadius = CornerRadius(58f, 58f),
                        style = Stroke(width = 3f)
                    )
                    // Hyperlucent right chest (left on viewer screen)
                    drawOval(
                        color = Color(0xFF020617),
                        topLeft = Offset(cx - 102f, 32f),
                        size = Size(92f, h - 62f)
                    )
                    // Collapsed right lung stump
                    drawOval(
                        color = Color(0xFF64748B),
                        topLeft = Offset(cx - 38f, cy - 26f),
                        size = Size(28f, 52f)
                    )
                    // Left lung markings (pushed leftward)
                    drawOval(
                        color = Color(0xFF475569),
                        topLeft = Offset(cx + 16f, 36f),
                        size = Size(78f, h - 76f)
                    )
                    // Shifted trachea to viewer's right (patient left)
                    drawLine(
                        color = Color(0xFFCBD5E1),
                        start = Offset(cx, 12f),
                        end = Offset(cx + 22f, cy - 28f),
                        strokeWidth = 7f,
                        cap = StrokeCap.Round
                    )
                }

                SpotterPlateType.CT_EXTRADURAL_HEMATOMA -> {
                    drawSkullCtBase(cx, cy)
                    // Biconvex lentiform hyperdensity on right temporal region
                    val edh = Path().apply {
                        moveTo(cx + 58f, cy - 48f)
                        quadraticTo(cx + 92f, cy, cx + 58f, cy + 48f)
                        quadraticTo(cx + 30f, cy, cx + 58f, cy - 48f)
                        close()
                    }
                    drawPath(edh, color = Color(0xFFF8FAFC))
                }

                SpotterPlateType.CT_SUBDURAL_HEMATOMA -> {
                    drawSkullCtBase(cx, cy)
                    // Crescentic hematoma spreading widely across hemisphere
                    val sdh = Path().apply {
                        moveTo(cx - 6f, cy - 72f)
                        quadraticTo(cx - 88f, cy - 40f, cx - 72f, cy + 46f)
                        quadraticTo(cx - 46f, cy + 68f, cx - 10f, cy + 72f)
                        quadraticTo(cx - 58f, cy + 12f, cx - 6f, cy - 72f)
                        close()
                    }
                    drawPath(sdh, color = Color(0xFFF1F5F9))
                }

                SpotterPlateType.OPHTHAL_KF_RING -> {
                    drawRect(Color(0xFF0F172A))
                    // Sclera & Golden-Brown KF ring + iris + pupil
                    drawCircle(color = Color(0xFFE2E8F0), radius = 84f, center = Offset(cx, cy))
                    drawCircle(color = Color(0xFFB45309), radius = 64f, center = Offset(cx, cy), style = Stroke(width = 8f))
                    drawCircle(color = Color(0xFF1E3A8A), radius = 56f, center = Offset(cx, cy))
                    drawCircle(color = Color(0xFF020617), radius = 22f, center = Offset(cx, cy))
                }

                SpotterPlateType.OPHTHAL_CHERRY_RED_SPOT -> {
                    drawRect(Color(0xFF1E1B18))
                    // Pale ischemic retina
                    drawCircle(color = Color(0xFFE5DDD0), radius = 82f, center = Offset(cx, cy))
                    // Optic disc + attenuated vessels
                    drawCircle(color = Color(0xFFFEF3C7), radius = 18f, center = Offset(cx - 46f, cy))
                    drawLine(color = Color(0xFF991B1B), start = Offset(cx - 46f, cy), end = Offset(cx + 50f, cy - 42f), strokeWidth = 2f)
                    drawLine(color = Color(0xFF991B1B), start = Offset(cx - 46f, cy), end = Offset(cx + 52f, cy + 38f), strokeWidth = 2f)
                    // Bright Cherry-Red Spot at fovea
                    drawCircle(color = Color(0xFFDC2626), radius = 14f, center = Offset(cx + 18f, cy))
                }

                SpotterPlateType.ENT_ACUTE_OTITIS_MEDIA -> {
                    drawRect(Color(0xFF090D16))
                    // Ear canal + inflamed bulging erythematous TM
                    drawCircle(color = Color(0xFFDC2626), radius = 76f, center = Offset(cx, cy))
                    drawCircle(color = Color(0xFFEF4444), radius = 58f, center = Offset(cx + 8f, cy + 4f))
                    drawCircle(color = Color(0xFFFCA5A5).copy(alpha = 0.55f), radius = 26f, center = Offset(cx + 16f, cy + 12f))
                    // Faint obliterated malleus shadow
                    drawLine(color = Color(0xFF991B1B), start = Offset(cx - 10f, cy - 44f), end = Offset(cx, cy), strokeWidth = 4f)
                }

                SpotterPlateType.PATH_AUER_RODS -> {
                    drawRect(Color(0xFFF8F0FA))
                    // RBC background
                    drawCircle(color = Color(0xFFFCA5A5), radius = 20f, center = Offset(cx - 95f, cy - 35f))
                    drawCircle(color = Color(0xFFFCA5A5), radius = 20f, center = Offset(cx + 92f, cy + 32f))
                    // Large Myeloblast
                    drawCircle(color = Color(0xFFD8B4FE), radius = 64f, center = Offset(cx, cy))
                    drawCircle(color = Color(0xFF6B21A8), radius = 38f, center = Offset(cx - 8f, cy - 6f))
                    // Needle-like red-purple Auer rods
                    drawLine(color = Color(0xFFBE123C), start = Offset(cx + 22f, cy - 22f), end = Offset(cx + 46f, cy + 6f), strokeWidth = 4f, cap = StrokeCap.Round)
                    drawLine(color = Color(0xFFBE123C), start = Offset(cx + 14f, cy + 18f), end = Offset(cx + 42f, cy + 28f), strokeWidth = 4f, cap = StrokeCap.Round)
                }

                SpotterPlateType.PATH_REED_STERNBERG -> {
                    drawRect(Color(0xFFFDF2F8))
                    // Background small lymphocytes
                    drawCircle(color = Color(0xFF6D28D9), radius = 14f, center = Offset(cx - 88f, cy - 44f))
                    drawCircle(color = Color(0xFF6D28D9), radius = 14f, center = Offset(cx + 86f, cy - 36f))
                    drawCircle(color = Color(0xFF6D28D9), radius = 14f, center = Offset(cx + 82f, cy + 48f))
                    // Giant Reed-Sternberg cell
                    drawCircle(color = Color(0xFFE9D5FF), radius = 66f, center = Offset(cx, cy))
                    // Mirror-image Owl-Eye nuclei + eosinophilic nucleoli
                    drawCircle(color = Color(0xFF581C87), radius = 22f, center = Offset(cx - 20f, cy), style = Stroke(width = 4f))
                    drawCircle(color = Color(0xFF581C87), radius = 22f, center = Offset(cx + 20f, cy), style = Stroke(width = 4f))
                    drawCircle(color = Color(0xFFBE123C), radius = 8f, center = Offset(cx - 20f, cy))
                    drawCircle(color = Color(0xFFBE123C), radius = 8f, center = Offset(cx + 20f, cy))
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawEcgGrid(w: Float, h: Float) {
    drawRect(Color(0xFFFFF5F5))
    val step = 22f
    var x = 0f
    while (x < w) {
        drawLine(Color(0xFFFECACA), start = Offset(x, 0f), end = Offset(x, h), strokeWidth = 1f)
        x += step
    }
    var y = 0f
    while (y < h) {
        drawLine(Color(0xFFFECACA), start = Offset(0f, y), end = Offset(w, y), strokeWidth = 1f)
        y += step
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSkullCtBase(cx: Float, cy: Float) {
    drawRect(Color(0xFF020617))
    drawOval(
        color = Color(0xFFE2E8F0),
        topLeft = Offset(cx - 86f, cy - 82f),
        size = Size(172f, 164f),
        style = Stroke(width = 7f)
    )
    drawOval(
        color = Color(0xFF475569),
        topLeft = Offset(cx - 78f, cy - 74f),
        size = Size(156f, 148f)
    )
    // Midline falx
    drawLine(
        color = Color(0xFF94A3B8),
        start = Offset(cx, cy - 72f),
        end = Offset(cx, cy + 72f),
        strokeWidth = 2f
    )
}
