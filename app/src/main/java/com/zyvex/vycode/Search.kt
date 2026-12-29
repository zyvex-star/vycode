package com.zyvex.vycode

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.File

private fun textFiles(root: File) = root.walkTopDown()
    .onEnter { it.name !in listOf("node_modules", ".git", "build", ".gradle") }
    .filter { it.isFile && it.length() < 500_000 }.take(2000)
    .mapNotNull { f -> runCatching { f.readText() }.getOrNull()?.takeIf { '\u0000' !in it }?.let { f to it } }

// Cari dan ganti di seluruh folder yang sedang dibuka
@Composable
fun ProjectSearch(folder: File, open: (File) -> Unit, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var find by remember { mutableStateOf("") }
    var replace by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf(listOf<Triple<File, Int, String>>()) }
    var status by remember { mutableStateOf("") }
    var sure by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun search() {
        if (find.isEmpty() || busy) return
        busy = true; status = "Mencari..."
        scope.launch {
            hits = withContext(Dispatchers.IO) {
                textFiles(folder).flatMap { (f, text) ->
                    text.lineSequence().mapIndexedNotNull { i, line -> if (line.contains(find, true)) Triple(f, i + 1, line.trim().take(120)) else null }
                }.take(200).toList()
            }
            busy = false
            status = if (hits.isEmpty()) "Tidak ditemukan" else "${hits.size} baris cocok"
        }
    }
    Screen("Cari di Proyek", close) {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(find, { find = it; sure = false }, singleLine = true, placeholder = { T("Cari teks", color = Muted) })
            OutlinedTextField(replace, { replace = it; sure = false }, singleLine = true, placeholder = { T("Ganti dengan", color = Muted) })
            Pill("Cari", Modifier.fillMaxWidth()) { search() }
            // Penggantian membedakan huruf besar/kecil
            Pill(if (sure) "Yakin? Ketuk lagi" else "Ganti semua", Modifier.fillMaxWidth(), false) {
                if (find.isEmpty() || busy) return@Pill
                if (!sure) { sure = true; return@Pill }
                sure = false; busy = true
                scope.launch {
                    val changed = withContext(Dispatchers.IO) {
                        textFiles(folder).count { (f, text) -> find in text && runCatching { f.writeText(text.replace(find, replace)) }.isSuccess }
                    }
                    busy = false; hits = emptyList(); status = "$changed file diubah. Buka ulang tab yang terbuka."
                }
            }
            T(status, 12, Muted)
            hits.forEach { (f, line, text) ->
                Column(Modifier.fillMaxWidth().tap { open(f); close() }.padding(vertical = 6.dp)) {
                    T("${f.relativeTo(folder).path}:$line", 12, Orange)
                    T(text, 12, mono = true)
                }
            }
        }
    }
}
