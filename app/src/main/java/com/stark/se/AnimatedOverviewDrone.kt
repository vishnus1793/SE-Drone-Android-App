package com.stark.se

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.*

@Composable
fun AnimatedOverviewDrone(motors: Int) {
    val transition = rememberInfiniteTransition(label = "overview")
    val spin = transition.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "rotors")
    val hover = transition.animateFloat(-1f, 1f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "hover")
    val accent = MaterialTheme.colorScheme.primary
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(210.dp)) {
            val r = size.minDimension * .29f
            val c = center + Offset(0f, hover.value * 5.dp.toPx())
            drawCircle(accent.copy(alpha = .10f), r * 1.65f, center, style = Stroke(1.dp.toPx()))
            val count = if (motors == 6) 6 else 4
            val points = List(count) { i ->
                val a = i * 2 * PI / count + PI / 4
                c + Offset((cos(a) * r).toFloat(), (sin(a) * r).toFloat())
            }
            points.forEach { p -> drawLine(Color(0xFF6686A6), c, p, r * .16f, StrokeCap.Round) }
            points.forEachIndexed { i, p ->
                drawCircle(Color(0xFF243449), r * .33f, p)
                drawCircle(accent.copy(alpha = .35f), r * .33f, p, style = Stroke(1.dp.toPx()))
                rotate(spin.value * (if (i % 2 == 0) 1 else -1) + i * 45f, pivot = p) {
                    drawLine(accent, p - Offset(r * .27f, 0f), p + Offset(r * .27f, 0f), r * .065f, StrokeCap.Round)
                }
                drawCircle(Color(0xFFABC5DE), r * .075f, p)
            }
            drawOval(Color(0xFF334C65), c - Offset(r * .27f, r * .39f), Size(r * .54f, r * .78f))
            drawCircle(accent, r * .09f, c - Offset(0f, r * .20f))
        }
        Text("Airframe preview · illustrative", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
