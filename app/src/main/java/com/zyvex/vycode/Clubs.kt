package com.zyvex.vycode

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun Clubs(close: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var clubs by remember { mutableStateOf(listOf<JSONObject>()) }
    var status by remember { mutableStateOf("Memuat...") }
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var about by remember { mutableStateOf("") }
    var chat by remember { mutableStateOf<JSONObject?>(null) }
    var sure by remember { mutableLongStateOf(0) }
    var rewards by remember { mutableStateOf(listOf<JSONObject>()) }
    var redeeming by remember { mutableLongStateOf(0) }
    // path null berarti hanya memuat ulang
    fun run(path: String?, body: JSONObject = JSONObject(), done: () -> Unit = {}) {
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    if (path != null) Api.call(ctx, path, body)
                    JSONArray(Api.call(ctx, "/clubs")).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
                }
            }.onSuccess { clubs = it; status = ""; done() }.onFailure {
                status = ""
                Toast.makeText(ctx, it.message ?: "Gagal", Toast.LENGTH_LONG).show()
            }
        }
    }
    LaunchedEffect(Unit) {
        run(null)
        rewards = withContext(Dispatchers.IO) {
            runCatching { JSONArray(Api.call(ctx, "/rewards")).let { a -> (0 until a.length()).map { a.getJSONObject(it) } } }.getOrDefault(emptyList())
        }
    }
    Screen("Komunitas", close) {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
            Pill(if (creating) "Batal" else "Buat komunitas", Modifier.fillMaxWidth(), !creating) { creating = !creating }
            if (creating) {
                Input(name, "Nama komunitas") { name = it.take(30) }
                Input(about, "Tentang komunitas", lines = 3) { about = it.take(150) }
                Pill("Buat", Modifier.fillMaxWidth()) {
                    run("/clubs/create", JSONObject().put("name", name).put("about", about)) { creating = false; name = ""; about = "" }
                }
            }
            if (status.isNotEmpty()) T(status, color = Muted)
            else if (clubs.isEmpty()) T("Belum ada komunitas. Buat yang pertama!", color = Muted)
            clubs.forEach { c ->
                val id = c.optLong("id")
                val joined = c.optBoolean("joined")
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(16.dp)) {
                    Row {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            T(c.optString("name"), 17, bold = true, m = Modifier.weight(1f, false))
                            if (c.optBoolean("verified")) Ic(Icons.Outlined.Verified, Color(0xFF3B9EFF), 18, Modifier.padding(start = 5.dp))
                        }
                        T("Lv ${c.optInt("level")}", 13, Orange, true, Modifier.clip(CircleShape).background(Orange.copy(alpha = .16f)).padding(10.dp, 3.dp))
                    }
                    if (c.optBoolean("banned")) T("Diblokir: hanya kamu yang melihatnya", 12, Color(0xFFFF6B6B), true)
                    ClubBadges(c)
                    if (c.optString("about").isNotEmpty()) T(c.optString("about"), 13)
                    T("${c.optInt("members")} anggota · ${c.optInt("points")}/${c.optInt("next")} poin", 12, Muted)
                    Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(5.dp).clip(CircleShape).background(Muted.copy(alpha = .3f))) {
                        Box(Modifier.fillMaxWidth(c.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(Orange))
                    }
                    Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(22.dp)) {
                        T("Buka obrolan", 14, Orange, m = Modifier.tap { chat = c })
                        if (!c.optBoolean("mine")) T(if (joined) "Keluar" else "Gabung", 14, if (joined) Muted else Orange, !joined, Modifier.tap {
                            run("/clubs/join", JSONObject().put("id", id))
                        })
                        if (c.optBoolean("mine")) T("Redeem", 14, Orange, true, Modifier.tap { redeeming = if (redeeming == id) 0 else id })
                        if (c.optBoolean("canDelete")) T(if (sure == id) "Yakin hapus?" else "Hapus", 14, Color(0xFFFF6B6B), m = Modifier.tap {
                            if (sure != id) sure = id else run("/clubs/delete", JSONObject().put("id", id))
                        })
                    }
                    if (redeeming == id) {
                        val owned = owned(c)
                        if (rewards.isEmpty()) T("Belum ada hadiah dari admin.", 12, Muted)
                        rewards.forEach { r ->
                            val badge = r.optString("badge")
                            val open = c.optInt("level") >= r.optInt("level") && badge !in owned
                            Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                                T("$badge · Lv ${r.optInt("level")}", 13, m = Modifier.weight(1f))
                                T(if (badge in owned) "✓ Dimiliki" else if (open) "Tukar" else "Terkunci", 13, if (open) Orange else Muted, open, Modifier.tap {
                                    if (open) run("/clubs/redeem", JSONObject().put("id", id).put("reward", r.optLong("id")))
                                })
                            }
                        }
                    }
                }
            }
        }
    }
    chat?.let { Chat(it) { chat = null; run(null) } }
}

internal fun owned(c: JSONObject): List<String> = c.optJSONArray("badges")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()

@Composable
private fun ClubBadges(c: JSONObject) {
    Column(Modifier.padding(vertical = 4.dp), Arrangement.spacedBy(4.dp)) {
        owned(c).chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach {
                    val color = when (it) { "Official" -> Color(0xFFFFCC33); "Terverifikasi" -> Color(0xFF3B9EFF); else -> Orange }
                    T("$it ✓", 12, color, true, Modifier.clip(CircleShape).background(color.copy(alpha = .16f)).padding(10.dp, 4.dp))
                }
            }
        }
    }
}
