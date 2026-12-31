package com.zyvex.vycode

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

private val party = listOf(Color(0xFFFF5A5F), Color(0xFFFFC83D), Color(0xFF34D17A), Color(0xFF3B9EFF), Color(0xFFFF6FB5))

// Hiasan gantung di bagian atas layar, berbeda tiap event, bergoyang pelan
@Composable
internal fun Garland(theme: Theme) {
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { while (true) withFrameNanos { time = it / 1e9f } }
    Canvas(Modifier.fillMaxSize()) {
        val d = density
        drawRect(Brush.verticalGradient(listOf(Color(theme.color).copy(alpha = .28f), Color.Transparent), 0f, 170f * d), size = Size(size.width, 170f * d))
        val spans = 4
        val span = size.width / spans
        val rope = Path().apply {
            moveTo(0f, 0f)
            repeat(spans) { quadraticTo(span * (it + .5f), 30f * d, span * (it + 1), 0f) }
        }
        drawPath(rope, Color.White.copy(alpha = .45f), style = Stroke(1.2f * d))
        repeat(spans * 4) { i ->
            val x = size.width * (i + .5f) / (spans * 4)
            val part = (x % span) / span
            val y = 4f * part * (1f - part) * 15f * d
            val swing = sin(time * 2f + i) * 1.8f * d
            val p = Offset(x + swing, y)
            when (theme.id) {
                "natal", "tahunbaru" -> {
                    val color = party[i % party.size]
                    val glow = .55f + .45f * sin(time * 3f + i * 1.7f)
                    drawCircle(color.copy(alpha = .25f * glow), 10f * d, p + Offset(0f, 7f * d))
                    drawOval(color.copy(alpha = .5f + .5f * glow), p + Offset(-3.5f * d, 1f * d), Size(7f * d, 11f * d))
                }
                "imlek", "ramadan" -> if (i % 2 == 0) {
                    val body = if (theme.id == "imlek") Color(0xFFE5322D) else Color(0xFFF5B942)
                    val top = p + Offset(0f, 8f * d)
                    drawLine(Color(0xFFFFD66B), p, top, 1.2f * d)
                    drawCircle(body.copy(alpha = .22f), 17f * d, top + Offset(0f, 11f * d))
                    drawOval(body, top + Offset(-10f * d, 3f * d), Size(20f * d, 17f * d))
                    drawRect(Color(0xFFFFD66B), top + Offset(-6f * d, 0f), Size(12f * d, 3.5f * d))
                    drawRect(Color(0xFFFFD66B), top + Offset(-6f * d, 19f * d), Size(12f * d, 3.5f * d))
                    drawLine(Color(0xFFFFD66B), top + Offset(0f, 22f * d), top + Offset(swing, 33f * d), 2.5f * d)
                }
                "idulfitri" -> if (i % 2 == 0) {
                    val c = p + Offset(0f, 18f * d)
                    drawLine(Color(0xFFFDE68A), p, c, 1.2f * d)
                    val diamond = Path().apply { moveTo(c.x, c.y - 9f * d); lineTo(c.x + 9f * d, c.y); lineTo(c.x, c.y + 9f * d); lineTo(c.x - 9f * d, c.y); close() }
                    drawPath(diamond, Color(0xFFFACC15))
                    drawLine(Color(0xFFA16207), c + Offset(-4.5f * d, -4.5f * d), c + Offset(4.5f * d, 4.5f * d), 1.2f * d)
                    drawLine(Color(0xFFA16207), c + Offset(4.5f * d, -4.5f * d), c + Offset(-4.5f * d, 4.5f * d), 1.2f * d)
                    drawLine(Color(0xFFFDE047), c + Offset(0f, 9f * d), c + Offset(swing * 2, 20f * d), 2.5f * d)
                }
                "merdeka" -> {
                    val flag = Path().apply { moveTo(p.x - 9f * d, p.y); lineTo(p.x + 9f * d, p.y); lineTo(p.x + swing, p.y + 19f * d); close() }
                    drawPath(flag, if (i % 2 == 0) Color(0xFFEF2B36) else Color.White)
                }
                else -> if (i % 2 == 0) {
                    val color = party[(i / 2) % party.size]
                    val c = p + Offset(swing * 2, 24f * d)
                    drawLine(Color.White.copy(alpha = .4f), p, c, 1f * d)
                    drawOval(color, c + Offset(-8f * d, 0f), Size(16f * d, 20f * d))
                    drawOval(Color.White.copy(alpha = .35f), c + Offset(-4f * d, 3f * d), Size(4f * d, 6f * d))
                }
            }
        }
    }
}

// Kartu ucapan besar di Beranda
@Composable
internal fun EventCard(theme: Theme, detail: String) {
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { while (true) withFrameNanos { time = it / 1e9f } }
    Box(Modifier.padding(16.dp, 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
        .background(Brush.linearGradient(listOf(Color(theme.color), Color(theme.color).copy(alpha = .35f))))) {
        Canvas(Modifier.matchParentSize()) {
            repeat(18) { i ->
                val x = size.width * ((i * 0.618f) % 1f)
                val y = size.height * ((i * 0.377f) % 1f)
                drawCircle(Color.White.copy(alpha = .12f + .18f * (1f + sin(time * 2f + i)) / 2f), (2f + i % 4) * density, Offset(x, y))
            }
            drawCircle(Color.White.copy(alpha = .12f), size.height * .75f, Offset(size.width - size.height * .4f, size.height * .5f))
        }
        Row(Modifier.padding(18.dp, 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(theme.greeting, 18, Color.White, true)
                T(detail.ifEmpty { theme.label.substringAfter(' ') }, 12, Color.White)
            }
            T(theme.label.substringBefore(' '), 40, Color.White)
        }
    }
}
