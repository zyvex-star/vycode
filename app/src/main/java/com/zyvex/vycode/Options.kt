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

    fun load(c: Context) = c.getSharedPreferences("vycode", 0).let {
        accent = it.getInt("accent", 0); theme = it.getInt("theme", 0); tab = it.getInt("tab", 4)
        wrap = it.getBoolean("wrap", false); complete = it.getBoolean("complete", true)
    }

    fun save(c: Context) = c.getSharedPreferences("vycode", 0).edit().putInt("accent", accent).putInt("theme", theme)
        .putInt("tab", tab).putBoolean("wrap", wrap).putBoolean("complete", complete).apply()
}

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
