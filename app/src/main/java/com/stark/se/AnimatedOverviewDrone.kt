package com.stark.se

import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.nativeCanvas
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
fun AnimatedOverviewDrone(motors: Int, selectedMotor: Int, speed: Float) {
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(selectedMotor, speed) {
        if (speed > 0f) {
            var last = withFrameNanos { it }
            while (true) withFrameNanos { now ->
                angle = (angle + (now - last) / 1_000_000_000f * speed * 12f) % 360f
                last = now
            }
        }
    }
    val accent = MaterialTheme.colorScheme.primary
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(210.dp)) {
            val r = size.minDimension * .29f
            val c = center
            drawCircle(accent.copy(alpha = .10f), r * 1.65f, center, style = Stroke(1.dp.toPx()))
            val count = if (motors == 6) 6 else 4
            val points = List(count) { i ->
                val a = i * 2 * PI / count - if (count == 4) 3 * PI / 4 else 2 * PI / 3
                c + Offset((cos(a) * r).toFloat(), (sin(a) * r).toFloat())
            }
            points.forEach { p -> drawLine(Color(0xFF6686A6), c, p, r * .16f, StrokeCap.Round) }
            points.forEachIndexed { i, p ->
                drawCircle(Color(0xFF243449), r * .33f, p)
                drawCircle(accent.copy(alpha = .35f), r * .33f, p, style = Stroke(1.dp.toPx()))
                rotate(if (i + 1 == selectedMotor && speed > 0f) angle else 0f, pivot = p) {
                    drawLine(accent, p - Offset(r * .27f, 0f), p + Offset(r * .27f, 0f), r * .065f, StrokeCap.Round)
                }
                drawCircle(Color(0xFFABC5DE), r * .075f, p)
                if (i + 1 == selectedMotor) drawCircle(accent, r * .36f, p, style = Stroke(2.dp.toPx()))
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.WHITE; textSize = 11.dp.toPx(); textAlign = android.graphics.Paint.Align.CENTER
                }
                drawContext.canvas.nativeCanvas.drawText("M%02d".format(i + 1), p.x, p.y + r * .51f, paint)
            }
            drawOval(Color(0xFF334C65), c - Offset(r * .27f, r * .39f), Size(r * .54f, r * .78f))
            drawCircle(accent, r * .09f, c - Offset(0f, r * .20f))
        }
        Text("Simulation · M%02d · %d%%".format(selectedMotor, speed.toInt()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
