package com.zyvex.vycode

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

val accents = listOf("Oranye" to 0xFFFF7A00, "Biru" to 0xFF3B9EFF, "Hijau" to 0xFF34D17A, "Ungu" to 0xFFB07CFF, "Merah" to 0xFFFF5A5F)
val themes = listOf("Otomatis" to "", "Monokai" to "monokai", "Dracula" to "dracula", "GitHub" to "github", "Tomorrow Night" to "tomorrow_night")

object Options {
    var accent by mutableIntStateOf(0)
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
        accent = it.getInt("accent", 0); theme = it.getInt("theme", 0); tab = it.getInt("tab", 4)
        wrap = it.getBoolean("wrap", false); complete = it.getBoolean("complete", true)
        activeLine = it.getBoolean("activeLine", true); invisibles = it.getBoolean("invisibles", false)
        guides = it.getBoolean("guides", true); pairs = it.getBoolean("pairs", true)
        editorKeys = it.getBoolean("editorKeys", true); termKeys = it.getBoolean("termKeys", true)
        blink = it.getBoolean("blink", true); scrollback = it.getInt("scrollback", 3000)
        awake = it.getBoolean("awake", false); hidden = it.getBoolean("hidden", true)
    }

    fun save(c: Context) = c.getSharedPreferences("vycode", 0).edit().putInt("accent", accent).putInt("theme", theme)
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
fun MoreSettings() {
    val ctx = LocalContext.current
    fun save() = Options.save(ctx)
    T("Kustomisasi", bold = true, m = Modifier.padding(16.dp))
    Dropdown("Warna Aksen", accents.map { it.first }, Options.accent) { Options.accent = it; save() }
    Dropdown("Tema Editor", themes.map { it.first }, Options.theme) { Options.theme = it; save() }
    Dropdown("Lebar Tab", listOf("2 spasi", "4 spasi"), if (Options.tab == 2) 0 else 1) { Options.tab = if (it == 0) 2 else 4; save() }
    Toggle("Bungkus Baris Panjang", Options.wrap) { Options.wrap = !Options.wrap; save() }
    Toggle("Saran Kode Otomatis", Options.complete) { Options.complete = !Options.complete; save() }
    T("Tampilan Editor", bold = true, m = Modifier.padding(16.dp))
    Toggle("Sorot Baris Aktif", Options.activeLine) { Options.activeLine = !Options.activeLine; save() }
    Toggle("Garis Panduan Indentasi", Options.guides) { Options.guides = !Options.guides; save() }
    Toggle("Tampilkan Spasi & Tab", Options.invisibles) { Options.invisibles = !Options.invisibles; save() }
    Toggle("Kurung & Tag Otomatis", Options.pairs) { Options.pairs = !Options.pairs; save() }
    Toggle("Tombol Simbol Editor", Options.editorKeys) { Options.editorKeys = !Options.editorKeys; save() }
    T("Opsi Terminal", bold = true, m = Modifier.padding(16.dp))
    Toggle("Tombol Bantu Terminal", Options.termKeys) { Options.termKeys = !Options.termKeys; save() }
    Toggle("Kursor Berkedip", Options.blink) { Options.blink = !Options.blink; save() }
    val lines = listOf(1000, 3000, 10000)
    Dropdown("Riwayat Gulir", lines.map { "$it baris" }, lines.indexOf(Options.scrollback)) { Options.scrollback = lines[it]; save() }
    T("Umum", bold = true, m = Modifier.padding(16.dp))
    Toggle("Layar Tetap Menyala", Options.awake) { Options.awake = !Options.awake; save() }
    Toggle("Tampilkan File Tersembunyi", Options.hidden) { Options.hidden = !Options.hidden; save() }
    Setting("Cek Pembaruan", "Buka") {
        runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/zyvex-star/vycode/releases/latest"))) }
    }
    T("Bahasa Pemrograman", bold = true, m = Modifier.padding(16.dp))
    Dropdown("Pasang Bahasa", languages.map { it.first }, -1) { i ->
        val ready = Shell.running
        if (ready) Shell.send("vyd i ${languages[i].second}")
        android.widget.Toast.makeText(ctx, if (ready) "Dipasang di Terminal" else "Buka tab Terminal sampai siap, lalu pilih lagi", android.widget.Toast.LENGTH_LONG).show()
    }
    AiSettings()
    T("Data", bold = true, m = Modifier.padding(16.dp))
    Setting("Hapus API Key AI", "Hapus") {
        val e = ctx.getSharedPreferences("vycode", 0).edit()
        providers.forEach { e.remove("key_${it.name}") }
        e.apply()
        Cakra.stop()
        android.widget.Toast.makeText(ctx, "API key dihapus", android.widget.Toast.LENGTH_SHORT).show()
    }
}
