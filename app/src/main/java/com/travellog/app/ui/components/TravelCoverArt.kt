package com.travellog.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke

enum class GenericTravelScene {
    FLIGHT,
    ROADTRIP,
    BEACH,
    BALLOONS,
    CAMP,
    SAIL
}

fun sceneForTrip(tripId: Long, offset: Int = 0): GenericTravelScene {
    val entries = GenericTravelScene.entries
    val idx = ((tripId + offset).mod(entries.size) + entries.size).mod(entries.size)
    return entries[idx]
}

@Composable
fun GenericTravelCoverArt(
    scene: GenericTravelScene,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (scene) {
            GenericTravelScene.FLIGHT -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF3A1C71), Color(0xFFD76D77), Color(0xFFFFAF7B))
                    )
                )
                drawCircle(Color(0xFFFFD27A).copy(alpha = 0.28f), radius = w * 0.20f, center = Offset(w * 0.65f, h * 0.56f))
                drawCircle(Color(0xFFFFE29A), radius = w * 0.11f, center = Offset(w * 0.65f, h * 0.56f))
                drawOval(Color(0xFFFFF1E6).copy(alpha = 0.85f), topLeft = Offset(-w * 0.1f, h * 0.66f), size = Size(w * 0.65f, h * 0.22f))
                drawOval(Color(0xFFFFE8D6).copy(alpha = 0.92f), topLeft = Offset(w * 0.3f, h * 0.70f), size = Size(w * 0.78f, h * 0.24f))
                drawRect(Color(0xFFFFE8D6), topLeft = Offset(0f, h * 0.82f), size = Size(w, h * 0.18f))
                val wing = Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, h * 0.74f)
                    lineTo(w * 0.76f, h * 0.49f)
                    lineTo(w * 0.81f, h * 0.52f)
                    lineTo(w * 0.24f, h)
                    close()
                }
                drawPath(wing, Color(0xFF26242E))
                drawLine(Color(0xFFFFB38A).copy(alpha = 0.7f), Offset(0f, h * 0.78f), Offset(w * 0.76f, h * 0.50f), strokeWidth = 3f)
            }

            GenericTravelScene.ROADTRIP -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFFF43F5E), Color(0xFFFB923C), Color(0xFFFDE68A))
                    )
                )
                drawCircle(Color(0xFFFFF7D6), radius = w * 0.11f, center = Offset(w * 0.5f, h * 0.52f))
                val m1 = Path().apply {
                    moveTo(0f, h * 0.62f); lineTo(w * 0.24f, h * 0.36f); lineTo(w * 0.48f, h * 0.62f); close()
                }
                val m2 = Path().apply {
                    moveTo(w * 0.52f, h * 0.62f); lineTo(w * 0.78f, h * 0.32f); lineTo(w, h * 0.58f); lineTo(w, h * 0.62f); close()
                }
                drawPath(m1, Color(0xFF6D28D9).copy(alpha = 0.65f))
                drawPath(m2, Color(0xFF4C1D95).copy(alpha = 0.8f))
                drawRect(Color(0xFF7C2D12), topLeft = Offset(0f, h * 0.61f), size = Size(w, h * 0.39f))
                val road = Path().apply {
                    moveTo(w * 0.32f, h); lineTo(w * 0.68f, h); lineTo(w * 0.52f, h * 0.61f); lineTo(w * 0.48f, h * 0.61f); close()
                }
                drawPath(road, Color(0xFF1F2937))
                drawLine(
                    color = Color(0xFFFDE68A),
                    start = Offset(w * 0.5f, h * 0.63f),
                    end = Offset(w * 0.5f, h),
                    strokeWidth = 4f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                )
            }

            GenericTravelScene.BEACH -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF0EA5E9), Color(0xFFBAE6FD))
                    )
                )
                drawCircle(Color(0xFFFEF08A), radius = w * 0.09f, center = Offset(w * 0.78f, h * 0.24f))
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFF06B6D4), Color(0xFF2DD4BF))),
                    topLeft = Offset(0f, h * 0.54f),
                    size = Size(w, h * 0.26f)
                )
                val sand = Path().apply {
                    moveTo(0f, h * 0.78f)
                    quadraticTo(w * 0.5f, h * 0.68f, w, h * 0.80f)
                    lineTo(w, h); lineTo(0f, h); close()
                }
                drawPath(sand, Color(0xFFFCD9A0))
                val trunk = Path().apply {
                    moveTo(w * 0.22f, h * 0.96f)
                    quadraticTo(w * 0.19f, h * 0.68f, w * 0.28f, h * 0.44f)
                }
                drawPath(trunk, Color(0xFF7C4A2D), style = Stroke(width = 8f, cap = StrokeCap.Round))
                drawOval(Color(0xFF16A34A), topLeft = Offset(w * 0.12f, h * 0.36f), size = Size(w * 0.18f, h * 0.10f))
                drawOval(Color(0xFF15803D), topLeft = Offset(w * 0.26f, h * 0.34f), size = Size(w * 0.18f, h * 0.10f))
                val umbrella = Path().apply {
                    moveTo(w * 0.68f, h * 0.75f); lineTo(w * 0.78f, h * 0.62f); lineTo(w * 0.88f, h * 0.75f); close()
                }
                drawPath(umbrella, Color(0xFFE11D48))
                drawLine(Color(0xFF78350F), Offset(w * 0.78f, h * 0.75f), Offset(w * 0.78f, h * 0.88f), strokeWidth = 3f)
            }

            GenericTravelScene.BALLOONS -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF60A5FA), Color(0xFFFBCFE8), Color(0xFFFED7AA))
                    )
                )
                val hills = Path().apply {
                    moveTo(0f, h * 0.76f)
                    quadraticTo(w * 0.35f, h * 0.62f, w * 0.7f, h * 0.74f)
                    lineTo(w, h * 0.68f); lineTo(w, h); lineTo(0f, h); close()
                }
                drawPath(hills, Color(0xFF65A30D))
                // Main red & gold balloon
                drawOval(Color(0xFFEF4444), topLeft = Offset(w * 0.22f, h * 0.18f), size = Size(w * 0.20f, h * 0.28f))
                drawOval(Color(0xFFFDE047), topLeft = Offset(w * 0.28f, h * 0.18f), size = Size(w * 0.08f, h * 0.28f))
                drawRect(Color(0xFF78350F), topLeft = Offset(w * 0.30f, h * 0.49f), size = Size(w * 0.04f, h * 0.04f))
                // Violet balloon
                drawOval(Color(0xFF8B5CF6), topLeft = Offset(w * 0.60f, h * 0.12f), size = Size(w * 0.14f, h * 0.20f))
                drawOval(Color(0xFFF0ABFC), topLeft = Offset(w * 0.64f, h * 0.12f), size = Size(w * 0.06f, h * 0.20f))
                // Teal balloon
                drawOval(Color(0xFF10B981), topLeft = Offset(w * 0.78f, h * 0.40f), size = Size(w * 0.10f, h * 0.14f))
            }

            GenericTravelScene.CAMP -> {
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFF0F172A), Color(0xFF4338CA)))
                )
                drawCircle(Color(0xFFFEF3C7), radius = w * 0.07f, center = Offset(w * 0.76f, h * 0.20f))
                listOf(0.15f to 0.16f, 0.34f to 0.26f, 0.50f to 0.12f, 0.60f to 0.32f, 0.88f to 0.42f).forEach { (sx, sy) ->
                    drawCircle(Color.White, radius = 2.2f, center = Offset(w * sx, h * sy))
                }
                drawRect(Color(0xFF0B1020), topLeft = Offset(0f, h * 0.70f), size = Size(w, h * 0.30f))
                val tent = Path().apply {
                    moveTo(w * 0.20f, h * 0.85f); lineTo(w * 0.42f, h * 0.54f); lineTo(w * 0.64f, h * 0.85f); close()
                }
                drawPath(tent, Color(0xFFF97316))
                drawCircle(Color(0xFFFBBF24).copy(alpha = 0.28f), radius = w * 0.12f, center = Offset(w * 0.78f, h * 0.80f))
                val flame = Path().apply {
                    moveTo(w * 0.73f, h * 0.85f); lineTo(w * 0.78f, h * 0.72f); lineTo(w * 0.83f, h * 0.85f); close()
                }
                drawPath(flame, Color(0xFFFBBF24))
            }

            GenericTravelScene.SAIL -> {
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFF2563EB), Color(0xFFFBCFE8)))
                )
                drawCircle(Color(0xFFFEF08A), radius = w * 0.09f, center = Offset(w * 0.75f, h * 0.28f))
                drawRect(Color(0xFF0284C7), topLeft = Offset(0f, h * 0.65f), size = Size(w, h * 0.35f))
                val sail1 = Path().apply {
                    moveTo(w * 0.49f, h * 0.25f); lineTo(w * 0.49f, h * 0.62f); lineTo(w * 0.28f, h * 0.62f); close()
                }
                val sail2 = Path().apply {
                    moveTo(w * 0.52f, h * 0.32f); lineTo(w * 0.52f, h * 0.62f); lineTo(w * 0.70f, h * 0.62f); close()
                }
                drawPath(sail1, Color.White)
                drawPath(sail2, Color(0xFFFF5A4E))
                drawRoundRect(Color(0xFF1F2937), topLeft = Offset(w * 0.30f, h * 0.64f), size = Size(w * 0.42f, h * 0.08f), cornerRadius = CornerRadius(8f, 8f))
            }
        }
    }
}
