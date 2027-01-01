package com.zyvex.vycode

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

val accents = listOf("Oranye" to 0xFFFF7A00, "Biru" to 0xFF3B9EFF, "Hijau" to 0xFF34D17A, "Ungu" to 0xFFB07CFF, "Merah" to 0xFFFF5A5F,
    "Pink" to 0xFFFF6FB5, "Toska" to 0xFF2DD4BF, "Kuning" to 0xFFFFCC33, "Indigo" to 0xFF7C83FF, "Putih" to 0xFFD4D4D8)
val themes = listOf("Otomatis" to "", "Monokai" to "monokai", "Dracula" to "dracula", "GitHub" to "github", "Tomorrow Night" to "tomorrow_night")

object Options {
    var accent by mutableIntStateOf(0)
    var custom by mutableStateOf("")
    var follow by mutableStateOf(true)
    var glass by mutableStateOf(false)
    val color: Long get() = accents.getOrNull(accent)?.second ?: custom.toLongOrNull(16)?.let { 0xFF000000 or it } ?: accents[0].second
    var theme by mutableIntStateOf(0)
    var tab by mutableIntStateOf(4)
    var wrap by mutableStateOf(false)
    var complete by mutableStateOf(true)
    var activeLine by mutableStateOf(true)
    var invisibles by mutableStateOf(false)
    var guides by mutableStateOf(true)
    var pairs by mutableStateOf(true)
    var editorKeys by mutableStateOf(true)
    var termKeys by mutableStateOf(true)
    var blink by mutableStateOf(true)
    var scrollback by mutableIntStateOf(3000)
    var awake by mutableStateOf(false)
    var hidden by mutableStateOf(true)

    fun load(c: Context) = c.getSharedPreferences("vycode", 0).let {
        accent = it.getInt("accent", 0); custom = it.getString("custom", "") ?: ""; follow = it.getBoolean("follow", true); glass = it.getBoolean("glass", false); theme = it.getInt("theme", 0); tab = it.getInt("tab", 4)
        wrap = it.getBoolean("wrap", false); complete = it.getBoolean("complete", true)
        activeLine = it.getBoolean("activeLine", true); invisibles = it.getBoolean("invisibles", false)
        guides = it.getBoolean("guides", true); pairs = it.getBoolean("pairs", true)
        editorKeys = it.getBoolean("editorKeys", true); termKeys = it.getBoolean("termKeys", true)
        blink = it.getBoolean("blink", true); scrollback = it.getInt("scrollback", 3000)
        awake = it.getBoolean("awake", false); hidden = it.getBoolean("hidden", true)
    }

    fun save(c: Context) = c.getSharedPreferences("vycode", 0).edit().putInt("accent", accent).putString("custom", custom).putBoolean("follow", follow).putBoolean("glass", glass).putInt("theme", theme)
        .putInt("tab", tab).putBoolean("wrap", wrap).putBoolean("complete", complete)
        .putBoolean("activeLine", activeLine).putBoolean("invisibles", invisibles).putBoolean("guides", guides).putBoolean("pairs", pairs)
        .putBoolean("editorKeys", editorKeys).putBoolean("termKeys", termKeys).putBoolean("blink", blink).putInt("scrollback", scrollback)
        .putBoolean("awake", awake).putBoolean("hidden", hidden).apply()
}

val languages = listOf(
    "JavaScript (bawaan)" to "nodejs npm",
    "TypeScript" to "nodejs npm && npm i -g typescript",
    "Python" to "python3 py3-pip",
    "PHP" to "php83",
    "Java" to "openjdk21",
    "C / C++" to "build-base",
    "C#" to "dotnet8-sdk",
    "Go" to "go",
    "Rust" to "rust cargo",
    "Ruby" to "ruby",
    "Lua" to "lua5.4",
    "Perl" to "perl",
    "R" to "R",
    "Zig" to "zig",
    "Nim" to "nim",
    "Crystal" to "crystal",
    "Elixir" to "elixir",
    "Erlang" to "erlang",
    "Haskell" to "ghc",
    "OCaml" to "ocaml",
    "Fortran" to "gfortran",
    "Assembly" to "nasm",
    "Lisp" to "sbcl",
    "Tcl" to "tcl",
    "SQL" to "sqlite")

@Composable
fun AccentPicker(save: () -> Unit) {
    var hex by remember { mutableStateOf(Options.custom) }
    Column(Modifier.fillMaxWidth().background(Panel).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        T("Warna Aksen: ${accents.getOrNull(Options.accent)?.first ?: "#${Options.custom}"}")
        accents.indices.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                row.forEach { i ->
                    Box(Modifier.size(38.dp).border(2.dp, if (Options.accent == i) Fg else Color.Transparent, CircleShape)
                        .padding(5.dp).clip(CircleShape).background(Color(accents[i].second)).tap { Options.accent = i; Options.follow = false; save() })
                }
            }
        }
        OutlinedTextField(hex, { input ->
            hex = input.removePrefix("#").filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }.take(6).uppercase()
            if (hex.length == 6) { Options.custom = hex; Options.accent = accents.size; Options.follow = false; save() }
        }, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(color = Fg), prefix = { T("#", color = Muted) },
            placeholder = { T("Warna sendiri, contoh 00E5FF", 13, Muted) })
    }
}

@Composable
fun MoreSettings() {
    val ctx = LocalContext.current
    fun save() = Options.save(ctx)
    Section("Kustomisasi") {
    Toggle("Liquid Glass", Options.glass) { Options.glass = !Options.glass; save() }
    Toggle("Warna Ikut Tema Event", Options.follow) { Options.follow = !Options.follow; save() }
    AccentPicker { save() }
    Dropdown("Tema Editor", themes.map { it.first }, Options.theme) { Options.theme = it; save() }
    Dropdown("Lebar Tab", listOf("2 spasi", "4 spasi"), if (Options.tab == 2) 0 else 1) { Options.tab = if (it == 0) 2 else 4; save() }
    Toggle("Bungkus Baris Panjang", Options.wrap) { Options.wrap = !Options.wrap; save() }
    Toggle("Saran Kode Otomatis", Options.complete) { Options.complete = !Options.complete; save() }
    }
    Section("Tampilan Editor") {
    Toggle("Sorot Baris Aktif", Options.activeLine) { Options.activeLine = !Options.activeLine; save() }
    Toggle("Garis Panduan Indentasi", Options.guides) { Options.guides = !Options.guides; save() }
    Toggle("Tampilkan Spasi & Tab", Options.invisibles) { Options.invisibles = !Options.invisibles; save() }
    Toggle("Kurung & Tag Otomatis", Options.pairs) { Options.pairs = !Options.pairs; save() }
    Toggle("Tombol Simbol Editor", Options.editorKeys) { Options.editorKeys = !Options.editorKeys; save() }
    }
    Section("Opsi Terminal") {
    Toggle("Tombol Bantu Terminal", Options.termKeys) { Options.termKeys = !Options.termKeys; save() }
    Toggle("Kursor Berkedip", Options.blink) { Options.blink = !Options.blink; save() }
    val lines = listOf(1000, 3000, 10000)
    Dropdown("Riwayat Gulir", lines.map { "$it baris" }, lines.indexOf(Options.scrollback)) { Options.scrollback = lines[it]; save() }
    }
    Section("Umum") {
    var notify by remember { mutableStateOf(ctx.getSharedPreferences("vycode", 0).getBoolean("notify", true)) }
    Toggle("Notifikasi Latar Belakang", notify) { notify = !notify; ctx.getSharedPreferences("vycode", 0).edit().putBoolean("notify", notify).apply() }
    RestSettings()
    Toggle("Layar Tetap Menyala", Options.awake) { Options.awake = !Options.awake; save() }
    Toggle("Tampilkan File Tersembunyi", Options.hidden) { Options.hidden = !Options.hidden; save() }
    Setting("Cek Pembaruan", "Buka") {
        runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/zyvex-star/vycode/releases/latest"))) }
    }
    }
    Section("Bahasa Pemrograman") {
    Dropdown("Pasang Bahasa", languages.map { it.first }, -1) { i ->
        val ready = Shell.running
        if (ready) Shell.send("vyd i ${languages[i].second}")
        android.widget.Toast.makeText(ctx, if (ready) "Dipasang di Terminal" else "Buka tab Terminal sampai siap, lalu pilih lagi", android.widget.Toast.LENGTH_LONG).show()
    }
    }
    Section("Asisten AI") { AiSettings() }
    BirthdaySettings()
    SupportSettings()
    Section("Data") {
    Setting("Hapus API Key AI", "Hapus") {
        val e = ctx.getSharedPreferences("vycode", 0).edit()
        providers.forEach { e.remove("key_${it.name}") }
        e.apply()
        Cakra.stop()
        android.widget.Toast.makeText(ctx, "API key dihapus", android.widget.Toast.LENGTH_SHORT).show()
    }
    }
}
