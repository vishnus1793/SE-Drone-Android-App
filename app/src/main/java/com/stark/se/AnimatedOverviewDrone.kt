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
fun AnimatedOverviewDrone(motors: Int, selectedMotor: Int, speeds: FloatArray) {
    val angles = remember { mutableStateListOf(0f,0f,0f,0f,0f,0f) }
    LaunchedEffect(speeds, motors) {
        if (speeds.take(motors).any { it > 0f }) {
            var last = withFrameNanos { it }
            while (true) withFrameNanos { now ->
                for (i in 0 until motors) if (speeds[i] > 0f) {
                    angles[i] = (angles[i] + (now-last)/1_000_000_000f * speeds[i]*12f) % 360f
                }
                last = now
            }
        }
    }
    val accent = MaterialTheme.colorScheme.primary
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(260.dp)) {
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
                rotate(angles[i], pivot = p) {
                    repeat(3) { blade ->
                        rotate(blade * 120f, pivot = p) {
                            drawLine(Color(0xFFB9D5EC), p - Offset(0f,r*.10f), p - Offset(0f,r*.25f), r*.075f, StrokeCap.Round)
                        }
                    }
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
        Text("Simulation · M%02d · %d%%".format(selectedMotor, speeds[selectedMotor-1].toInt()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
