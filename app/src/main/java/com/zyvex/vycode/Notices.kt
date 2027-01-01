package com.zyvex.vycode

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

// Jenis pengumuman: nama tampilan, warna, ikon
internal val noticeTypes = listOf("info", "success", "warning", "danger")
internal val noticeLabels = listOf("Info (biru)", "Kabar baik (hijau)", "Peringatan (kuning)", "Penting (merah)")
internal fun noticeColor(type: String) = Color(when (type) { "success" -> 0xFF30D158; "warning" -> 0xFFFFD60A; "danger" -> 0xFFFF453A; else -> 0xFF0A84FF })
internal fun noticeIcon(type: String) = when (type) {
    "success" -> Icons.Outlined.CheckCircle
    "warning" -> Icons.Outlined.WarningAmber
    "danger" -> Icons.Outlined.ErrorOutline
    else -> Icons.Outlined.Info
}

@Composable
internal fun NoticeItem(n: JSONObject) {
    val type = n.optString("type", "info")
    val color = noticeColor(type)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel).background(color.copy(alpha = .14f)).padding(14.dp)) {
        Ic(noticeIcon(type), color, 22, Modifier.padding(end = 12.dp))
        Column {
            T(n.optString("title"), bold = true)
            T(n.optString("body"), 13)
        }
    }
}

// Dinaikkan saat ada pengumuman baru supaya kartu langsung diperiksa
internal var cardTick by mutableIntStateOf(0)

// Kartu buatan admin, muncul sekali untuk tiap HP
@Composable
fun AdminCard() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("vycode", 0) }
    var card by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(cardTick) {
        while (true) {
            if (card == null) card = withContext(Dispatchers.IO) {
                runCatching {
                    val list = JSONArray(Api.call(ctx.applicationContext, "/announcements"))
                    (0 until list.length()).map { list.getJSONObject(it) }
                        .firstOrNull { it.optBoolean("popup") && it.optLong("id") > prefs.getLong("cardSeen", 0) }
                }.getOrNull()
            }
            delay(30000)
        }
    }
    val n = card ?: return
    fun close() { prefs.edit().putLong("cardSeen", n.optLong("id")).apply(); card = null }
    val type = n.optString("type", "info")
    val link = n.optString("link")
    val later: @Composable () -> Unit = { T("Tutup", color = Muted, m = Modifier.tap { close() }.padding(14.dp)) }
    val dismiss = if (link.startsWith("https://")) later else null
    AlertDialog(onDismissRequest = { close() },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(noticeColor(type).copy(alpha = .18f)), Alignment.Center) { Ic(noticeIcon(type), noticeColor(type), 30) }
                T(n.optString("title"), 18, bold = true, center = true, m = Modifier.padding(top = 10.dp))
            }
        },
        text = { Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) { T(n.optString("body"), 14, center = true) } },
        dismissButton = dismiss,
        confirmButton = {
            T(if (link.startsWith("https://")) "Buka" else "Mengerti", color = Orange, bold = true, m = Modifier.tap {
                if (link.startsWith("https://")) runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                close()
            }.padding(14.dp))
        })
}
