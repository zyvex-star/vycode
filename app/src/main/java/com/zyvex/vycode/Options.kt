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
    Setting("Warna Aksen", accents[Options.accent].first) { Options.accent = (Options.accent + 1) % accents.size; save() }
    Setting("Tema Editor", themes[Options.theme].first) { Options.theme = (Options.theme + 1) % themes.size; save() }
    Setting("Lebar Tab", "${Options.tab} spasi") { Options.tab = if (Options.tab == 4) 2 else 4; save() }
    Toggle("Bungkus Baris Panjang", Options.wrap) { Options.wrap = !Options.wrap; save() }
    Toggle("Saran Kode Otomatis", Options.complete) { Options.complete = !Options.complete; save() }
    T("Data", bold = true, m = Modifier.padding(16.dp))
    Setting("Hapus API Key AI", "Hapus") {
        val e = ctx.getSharedPreferences("vycode", 0).edit()
        providers.indices.forEach { e.remove("key$it") }
        e.apply()
        Cakra.stop()
        android.widget.Toast.makeText(ctx, "API key dihapus", android.widget.Toast.LENGTH_SHORT).show()
    }
    Setting("Tampilkan Intro Lagi", "Aktifkan") {
        ctx.getSharedPreferences("vycode", 0).edit().putBoolean("intro", false).apply()
        android.widget.Toast.makeText(ctx, "Intro muncul saat aplikasi dibuka lagi", android.widget.Toast.LENGTH_SHORT).show()
    }
}
