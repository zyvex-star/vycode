package com.zyvex.vycode

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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

private val Red = Color(0xFFFF453A)
private val Blue = Color(0xFF0A84FF)
private val Green = Color(0xFF30D158)

private fun JSONArray.items() = (0 until length()).map { getJSONObject(it) }

// Kartu berkelompok ala Pengaturan iPhone
@Composable
private fun Group(title: String = "", footer: String = "", content: @Composable ColumnScope.() -> Unit) {
    if (title.isNotEmpty()) T(title.uppercase(), 12, Muted, m = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 6.dp))
    else Spacer(Modifier.height(14.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Muted.copy(alpha = .25f)), Arrangement.spacedBy(1.dp), content = content)
    if (footer.isNotEmpty()) T(footer, 12, Muted, m = Modifier.padding(start = 16.dp, top = 6.dp))
}

@Composable
private fun Cell(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().background(Panel).padding(16.dp, 12.dp), content = content)

@Composable
private fun ActionRow(label: String, color: Color = Blue, value: String = "", onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().background(Panel).tap(onClick).padding(16.dp, 13.dp), verticalAlignment = Alignment.CenterVertically) {
        T(label, 16, color, m = Modifier.weight(1f))
        if (value.isNotEmpty()) T(value, 14, Muted)
    }

@Composable
private fun Info(heading: String, sub: String, body: String = "") = Cell {
    T(heading, 16, bold = true)
    if (sub.isNotEmpty()) T(sub, 12, Muted)
    if (body.isNotEmpty()) T(body, 14, m = Modifier.padding(top = 4.dp))
}

@Composable
private fun Entry(value: String, hint: String, lines: Int = 1, change: (String) -> Unit) = Cell {
    Box {
        if (value.isEmpty()) T(hint, 15, Muted)
        androidx.compose.foundation.text.BasicTextField(value, change, Modifier.fillMaxWidth(), singleLine = lines == 1, maxLines = lines,
            textStyle = androidx.compose.ui.text.TextStyle(color = Fg), cursorBrush = androidx.compose.ui.graphics.SolidColor(Orange))
    }
}

@Composable
internal fun Admin(close: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var badge by remember { mutableStateOf("") }
    var level by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var kind by remember { mutableIntStateOf(0) }
    var popup by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf("") }
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()
    // path null berarti hanya memuat ulang
    fun run(path: String?, payload: JSONObject = JSONObject(), done: () -> Unit = {}) {
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    if (path != null) Api.call(ctx, path, payload)
                    JSONObject(Api.call(ctx, "/admin/data"))
                }
            }.onSuccess { data = it; done(); if (path != null) toast("Berhasil") }.onFailure { toast(it.message ?: "Gagal") }
        }
    }
    fun on(id: Any) = JSONObject().put("id", id)
    // Aksi berbahaya perlu diketuk dua kali
    @Composable
    fun Danger(label: String, path: String, id: Any) {
        val key = "$path$id"
        ActionRow(if (confirm == key) "Ketuk lagi untuk konfirmasi" else label, Red) {
            if (confirm != key) confirm = key else { confirm = ""; run(path, on(id)) }
        }
    }
    LaunchedEffect(Unit) { run(null) }

    Screen("Admin Panel", close) {
        Row(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Muted.copy(alpha = .22f)).padding(2.dp)) {
            listOf("Info", "Pesan", "User", "Lapor", "Klub").forEachIndexed { i, label ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (i == tab) Panel else Color.Transparent)
                    .tap { tab = i; confirm = "" }.padding(vertical = 7.dp), Alignment.Center) { T(label, 13, bold = i == tab) }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val d = data
            if (d == null) T("Memuat...", color = Muted, m = Modifier.padding(16.dp))
            else when (tab) {
                0 -> {
                    Group("Event", "Berlaku untuk semua pengguna.") {
                        Dropdown("Event aktif", listOf("Tidak ada") + eventThemes.map { it.label }, eventThemes.indexOfFirst { it.id == Event.name } + 1) { i ->
                            val next = if (i == 0) "" else eventThemes[i - 1].id
                            run("/admin/event", JSONObject().put("event", next)) { Event.save(ctx, next) }
                        }
                    }
                    Group("Pengumuman baru", "Dikirim sebagai notifikasi ke semua HP.") {
                        Entry(title, "Judul") { title = it.take(80) }
                        Entry(body, "Isi pengumuman", 6) { body = it.take(1000) }
                        Dropdown("Jenis", noticeLabels, kind) { kind = it }
                        Toggle("Tampilkan sebagai kartu", popup) { popup = !popup }
                        Entry(link, "Tautan tombol (opsional, https://)") { link = it.trim().take(200) }
                        ActionRow("Kirim ke semua", Orange) {
                            if (title.isBlank() || body.isBlank()) toast("Isi judul dan pengumuman")
                            else run("/admin/announce", JSONObject().put("title", title).put("body", body).put("type", noticeTypes[kind]).put("popup", popup).put("link", link)) { title = ""; body = ""; link = ""; popup = false; kind = 0; cardTick++ }
                        }
                    }
                    d.getJSONArray("announcements").items().forEach {
                        Group { Info(it.optString("title"), noticeLabels[noticeTypes.indexOf(it.optString("type", "info")).coerceAtLeast(0)] + if (it.optBoolean("popup")) " · kartu" else "", it.optString("body")); Danger("Hapus pengumuman", "/admin/announce/delete", it.get("id")) }
                    }
                }
                1 -> d.getJSONArray("messages").items().forEach {
                    val reports = it.optInt("reports")
                    val place = if (it.isNull("club")) "Diskusi umum" else it.optString("club")
                    Group {
                        Info(it.optString("name"), place + if (reports > 0) " · dilaporkan ${reports}x" else "", it.optString("body"))
                        Danger("Hapus pesan", "/admin/message/delete", it.get("id"))
                        Danger("Ban / buka ban pengirim", "/admin/ban", it.get("user_id"))
                    }
                }
                2 -> d.getJSONArray("users").items().forEach {
                    val id = it.get("id")
                    val verified = it.optBoolean("verified")
                    val owned = it.optJSONArray("badges")?.let { a -> (0 until a.length()).map { i -> a.getString(i) } } ?: emptyList()
                    var open by remember(id) { mutableStateOf(false) }
                    Group {
                        Row(Modifier.fillMaxWidth().background(Panel).tap { open = !open }.padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                T(it.optString("name"), 16, bold = true)
                                T((if (it.optBoolean("banned")) "Diban" else "Aktif") + " · ${it.optInt("warnings")} peringatan", 12, if (it.optBoolean("banned")) Red else Muted)
                            }
                            if (verified) Ic(Icons.Outlined.Verified, Blue, 18, Modifier.padding(end = 8.dp))
                            Ic(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ChevronRight, Muted, 20)
                        }
                        if (open) {
                            Toggle("Terverifikasi", verified) { run("/admin/verify", on(id)) }
                            listOf("Moderator", "Kontributor", "Penguji", "Donatur", "Perayaan").forEach { name ->
                                Toggle(name, name in owned) { run("/admin/badge", on(id).put("badge", name)) }
                            }
                            ActionRow("Kirim peringatan") { run("/admin/warn", on(id)) }
                            ActionRow("Hapus foto profil") { run("/admin/avatar/remove", on(id)) }
                            Danger(if (it.optBoolean("banned")) "Buka ban" else "Ban pengguna", "/admin/ban", id)
                        }
                    }
                }
                3 -> {
                    val tickets = d.getJSONArray("tickets").items()
                    if (tickets.isEmpty()) T("Tidak ada laporan.", color = Muted, m = Modifier.padding(16.dp))
                    tickets.forEach {
                        val about = if (it.isNull("target")) "" else "Tentang ${it.optString("target")}"
                        Group {
                            Info("Dari ${it.optString("name")}", about, it.optString("body"))
                            ActionRow("Tandai selesai", Green) { run("/admin/ticket/done", on(it.get("id"))) }
                            if (!it.isNull("target_id")) {
                                ActionRow("Peringatkan terlapor") { run("/admin/warn", on(it.optString("target_id"))) }
                                Danger("Ban / buka ban terlapor", "/admin/ban", it.optString("target_id"))
                            }
                        }
                    }
                }
                else -> {
                    Group("Hadiah redeem", "Nama badge di sini juga dipakai untuk memasang badge ke komunitas.") {
                        Entry(badge, "Nama badge, contoh: Klub Elit") { badge = it.take(30) }
                        Entry(level, "Level minimal (1-100)") { level = it.filter(Char::isDigit).take(3) }
                        ActionRow("Simpan hadiah", Orange) {
                            run("/admin/reward", JSONObject().put("badge", badge).put("level", level.toIntOrNull() ?: 0)) { level = "" }
                        }
                    }
                    d.getJSONArray("rewards").items().forEach {
                        Group { Info(it.optString("badge"), "Level ${it.optInt("level")}"); Danger("Hapus hadiah", "/admin/reward/delete", it.get("id")) }
                    }
                    d.getJSONArray("clubs").items().forEach { club ->
                        val id = club.get("id")
                        val now = club.optInt("level")
                        val marked = "Terverifikasi" in owned(club)
                        Group(club.optString("name")) {
                            Info("${club.optInt("members")} anggota · ${club.optInt("chats")} pesan", owned(club).joinToString(", ").ifEmpty { "Belum ada badge" })
                            Row(Modifier.fillMaxWidth().background(Panel).padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                T("Level $now" + if (club.isNull("level_override")) " (otomatis)" else "", 15, m = Modifier.weight(1f))
                                Row(Modifier.clip(RoundedCornerShape(9.dp)).background(Muted.copy(alpha = .25f))) {
                                    T("−", 20, m = Modifier.tap { if (now > 1) run("/admin/club/level", on(id).put("level", now - 1)) }.padding(18.dp, 2.dp))
                                    T("+", 20, m = Modifier.tap { if (now < 100) run("/admin/club/level", on(id).put("level", now + 1)) }.padding(18.dp, 2.dp))
                                }
                            }
                            if (!club.isNull("level_override")) ActionRow("Level otomatis") { run("/admin/club/level", on(id).put("level", 0)) }
                            Toggle("Terverifikasi", marked) { run("/admin/club/badge", on(id).put("badge", "Terverifikasi")) }
                            ActionRow("Pasang / cabut badge", value = badge.ifBlank { "isi nama di atas" }) {
                                if (badge.isNotBlank()) run("/admin/club/badge", on(id).put("badge", badge))
                            }
                            Danger(if (club.optBoolean("banned")) "Buka blokir klub" else "Blokir klub", "/admin/club/ban", id)
                        }
                    }
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}
