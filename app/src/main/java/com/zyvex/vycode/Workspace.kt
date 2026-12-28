package com.zyvex.vycode

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.net.URL

@Composable
fun Explorer(root: File, active: File?, open: (File) -> Unit) {
    val expanded = remember(root) { mutableStateListOf<String>() }
    var target by remember(root) { mutableStateOf(root) }
    var version by remember { mutableIntStateOf(0) }
    var folder by remember { mutableStateOf<Boolean?>(null) }
    var name by remember { mutableStateOf("") }
    fun tree(d: File, depth: Int): List<Pair<File, Int>> = d.listFiles().orEmpty().filter { Options.hidden || !it.name.startsWith(".") }
        .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        .flatMap { listOf(it to depth) + if (it.isDirectory && it.path in expanded) tree(it, depth + 1) else emptyList() }
    val nodes = remember(root, version, expanded.toList()) { tree(root, 0) }
    Column(Modifier.width(190.dp).fillMaxHeight().background(Panel)) {
        Row(Modifier.padding(10.dp), Arrangement.spacedBy(14.dp)) {
            T("+ File", 12, Orange, m = Modifier.tap { name = ""; folder = false })
            T("+ Folder", 12, Orange, m = Modifier.tap { name = ""; folder = true })
            T("↻", 14, Orange, m = Modifier.tap { version++ })
        }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            nodes.forEach { (f, depth) ->
                val opened = f.path in expanded
                Row(Modifier.fillMaxWidth().background(if (f == active || f == target) Bg else Panel).tap {
                    if (!f.isDirectory) { target = f.parentFile!!; open(f) }
                    else if (opened) { expanded.remove(f.path); target = f.parentFile!! }
                    else { expanded.add(f.path); target = f }
                }.padding(start = (8 + depth * 12).dp, top = 7.dp, bottom = 7.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    T(if (!f.isDirectory) "" else if (opened) "▾" else "▸", 12, Muted, m = Modifier.width(14.dp))
                    if (f.isDirectory) Ic(Icons.Outlined.Folder, Orange, 16) else FileLogo(f, 16)
                    T(f.name, 12, m = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
    folder?.let { isFolder ->
        var error by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { folder = null }, containerColor = Panel,
            title = { T("${if (isFolder) "Folder" else "File"} baru di ${target.name}", 16, bold = true) },
            text = {
                Column {
                    OutlinedTextField(name, { name = it }, singleLine = true, textStyle = TextStyle(color = Fg))
                    if (error.isNotEmpty()) T(error, 12, Orange)
                }
            },
            confirmButton = {
                T("Buat", color = Orange, bold = true, m = Modifier.tap {
                    val n = name.trim()
                    val f = File(target, n)
                    if (n.isEmpty() || "/" in n || n == "." || n == "..") error = "Nama tidak valid"
                    else if (f.exists()) error = "Nama sudah dipakai"
                    else if (!runCatching { if (isFolder) f.mkdir() else f.createNewFile() }.getOrDefault(false)) error = "Gagal membuat"
                    else {
                        if (!isFolder && f.extension.lowercase() in listOf("html", "htm")) f.writeText(htmlTemplate)
                        if (target != root && target.path !in expanded) expanded.add(target.path)
                        folder = null; version++
                        if (!isFolder) open(f)
                    }
                }.padding(12.dp))
            },
            dismissButton = { T("Batal", color = Muted, m = Modifier.tap { folder = null }.padding(12.dp)) })
    }
}

// Isi popup diambil dari pengumuman.json di repo, jadi bisa diubah tanpa build ulang
@Composable
fun Notice() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("vycode", 0) }
    var notice by remember { mutableStateOf<JSONObject?>(null) }
    val version = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }
    LaunchedEffect(Unit) {
        // Setelah ganti versi, tampilkan catatan yang ikut di dalam APK
        if (prefs.getString("seenVersion", "") != version) {
            notice = runCatching {
                JSONObject(ctx.assets.open("whatsnew.json").bufferedReader().use { it.readText() })
                    .put("id", version).put("judul", "Vycode $version").put("bawaan", true)
            }.getOrNull()
            if (notice != null) return@LaunchedEffect
        }
        val json = withContext(Dispatchers.IO) {
            runCatching {
                val c = URL("https://raw.githubusercontent.com/zyvex-star/vycode/main/pengumuman.json").openConnection()
                c.connectTimeout = 5000
                c.readTimeout = 5000
                JSONObject(c.getInputStream().bufferedReader().use { it.readText() })
            }.getOrNull()
        }
        if (json != null && json.optString("id") != prefs.getString("notice", "") && json.optString("id") != version) notice = json
    }
    val n = notice ?: return
    fun close() {
        prefs.edit().putString(if (n.optBoolean("bawaan")) "seenVersion" else "notice", n.optString("id")).apply()
        notice = null
    }
    AlertDialog(onDismissRequest = { close() }, containerColor = Panel, confirmButton = {},
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(n.optString("judul"), 17, bold = true, m = Modifier.weight(1f))
                T("✕", 18, Muted, m = Modifier.tap { close() }.padding(8.dp))
            }
        },
        text = {
            Column {
                Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState())) {
                    T(n.optString("isi"), 13, Muted)
                    listOf("Ditambahkan" to "tambah", "Diperbaiki" to "perbaiki").forEach { (heading, field) ->
                        n.optJSONArray(field)?.let { items ->
                            T(heading, 14, Orange, true, Modifier.padding(top = 14.dp, bottom = 4.dp))
                            for (i in 0 until items.length()) T("•  ${items.optString(i)}", 13)
                        }
                    }
                }
                val link = n.optString("link")
                if (link.startsWith("https://")) Pill("Buka", Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                }
            }
        })
}
