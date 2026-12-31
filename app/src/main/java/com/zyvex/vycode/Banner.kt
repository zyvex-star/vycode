package com.zyvex.vycode

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

// Banner pengumuman ala iOS: turun dengan pegas, lalu terbang melengkung ke lonceng
@Composable
internal fun NewsBanner(item: JSONObject, target: IntOffset, arrived: () -> Unit) {
    val drop = remember { Animatable(0f) }
    val fly = remember { Animatable(0f) }
    var go by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        drop.animateTo(1f, spring(dampingRatio = .72f, stiffness = 320f))
        delay(4000)
        go = true
    }
    LaunchedEffect(go) {
        if (go) {
            fly.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
            arrived()
        }
    }
    val density = LocalDensity.current
    val top = with(density) { 40.dp.toPx() }
    val arc = with(density) { 130.dp.toPx() }
    val width = (LocalConfiguration.current.screenWidthDp - 24).dp
    val d = drop.value
    val t = fly.value
    val position = object : PopupPositionProvider {
        override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
            val startX = (windowSize.width - popupContentSize.width) / 2f
            val startY = mix(-popupContentSize.height.toFloat(), top, d)
            val endX = target.x - popupContentSize.width / 2f
            val endY = target.y - popupContentSize.height / 2f
            return IntOffset(mix(startX, endX, t).roundToInt(), (mix(startY, endY, t) + sin(t * PI).toFloat() * arc).roundToInt())
        }
    }
    Popup(popupPositionProvider = position, properties = PopupProperties(clippingEnabled = false)) {
        Row(Modifier.width(width).graphicsLayer {
            scaleX = mix(1f, .06f, t)
            scaleY = mix(1f, .06f, t)
            alpha = if (t < .8f) 1f else (1f - t) * 5f
        }.padding(6.dp).shadow(14.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(Panel).tap { go = true }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(noticeColor(item.optString("type", "info"))), Alignment.Center) {
                Ic(noticeIcon(item.optString("type", "info")), androidx.compose.ui.graphics.Color.Black, 22)
            }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Row {
                    T("VYCODE", 11, Muted, m = Modifier.weight(1f))
                    T("sekarang", 11, Muted)
                }
                EmojiText(item.optString("title"), Modifier, Fg, 14, androidx.compose.ui.text.font.FontWeight.Bold, androidx.compose.ui.text.font.FontFamily.SansSerif, androidx.compose.ui.text.style.TextAlign.Start, 1)
                EmojiText(item.optString("body"), Modifier, Fg, 13, androidx.compose.ui.text.font.FontWeight.Normal, androidx.compose.ui.text.font.FontFamily.SansSerif, androidx.compose.ui.text.style.TextAlign.Start, 2)
            }
        }
    }
}
