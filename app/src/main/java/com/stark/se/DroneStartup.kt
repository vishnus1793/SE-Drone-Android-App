package com.stark.se

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.*

@Composable
fun DroneStartup(onFinished: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(2200, easing = LinearEasing))
        finish()
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF10151E))) {
        Image(painter = painterResource(R.drawable.ic_stark), contentDescription = "SE logo", modifier = Modifier.align(Alignment.Center).size(104.dp))
        Canvas(Modifier.fillMaxSize()) {
            val t = progress.value
            val r = size.minDimension * .075f
            val margin = r * 2.5f
            val p = if (t < .5f) Offset(-margin + (size.width + 2 * margin) * t * 2, size.height * .35f)
                else Offset(size.width * .68f, -margin + (size.height + 2 * margin) * (t - .5f) * 2)
            val blue = Color(0xFF83B9FF)
            translate(p.x, p.y) {
                rotate(if (t < .5f) 90f else 180f, pivot = Offset.Zero) {
                    for (i in 0..3) {
                        val a = PI / 4 + i * PI / 2
                        val motor = Offset((cos(a) * r).toFloat(), (sin(a) * r).toFloat())
                        drawLine(Color(0xFF6686A6), Offset.Zero, motor, r * .22f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        drawCircle(blue.copy(alpha = .35f), r * .48f, motor, style = Stroke(r * .035f))
                        rotate(t * 3600f + i * 45f, pivot = motor) {
                            drawLine(blue, motor - Offset(r * .43f, 0f), motor + Offset(r * .43f, 0f), r * .10f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        }
                        drawCircle(Color(0xFFABC5DE), r * .13f, motor)
                    }
                    drawOval(Color(0xFF243449), Offset(-r * .33f, -r * .48f), Size(r * .66f, r * .96f))
                    drawCircle(blue, r * .15f, Offset(0f, -r * .23f))
                }
            }
        }
    }
}
