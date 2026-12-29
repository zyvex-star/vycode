package com.zyvex.vycode

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Pilihan batas pemakaian dalam menit; 0 berarti mati
private val limits = listOf("Mati" to 0, "1 menit (tes)" to 1, "1 jam" to 60, "2 jam" to 120, "4 jam" to 240, "8 jam" to 480)

// Jam berjalan sesuai waktu HP
@Composable
fun Clock() {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(1000 - System.currentTimeMillis() % 1000)
        }
    }
    val locale = Locale("id", "ID")
    Row(Modifier.padding(16.dp, 2.dp), verticalAlignment = Alignment.Bottom) {
        T(SimpleDateFormat("HH:mm:ss", locale).format(now), 26, bold = true, mono = true)
        T(SimpleDateFormat("EEEE, d MMMM yyyy", locale).format(now), 12, Muted, m = Modifier.padding(start = 10.dp, bottom = 5.dp))
    }
}

// Menghitung waktu pemakaian; jeda 30 menit atau lebih dianggap sudah istirahat
@Composable
fun RestReminder() {
    val activity = LocalContext.current as? ComponentActivity ?: return
    var minutes by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        val prefs = activity.getSharedPreferences("vycode", 0)
        while (true) {
            delay(5000)
            if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) continue
            val now = System.currentTimeMillis()
            val away = now - prefs.getLong("lastSeen", now)
            val used = if (away > 30 * 60_000L) 5000L else prefs.getLong("used", 0) + 5000
            prefs.edit().putLong("used", used).putLong("lastSeen", now).apply()
            val limit = prefs.getInt("restAfter", 480)
            if (limit > 0 && used >= limit * 60_000L) minutes = limit
        }
    }
    if (minutes == 0) return
    fun close() {
        activity.getSharedPreferences("vycode", 0).edit().putLong("used", 0).apply()
        minutes = 0
    }
    val spent = if (minutes >= 60) "${minutes / 60} jam" else "$minutes menit"
    AlertDialog(onDismissRequest = {}, title = { T("Istirahat dulu ☕", 18, bold = true) },
        text = { T("Kamu sudah memakai Vycode selama $spent. Regangkan badan, minum air, dan istirahatkan mata sebentar.", 14, center = true) },
        confirmButton = { T("Lanjut lagi", color = Orange, bold = true, m = Modifier.tap { close() }.padding(14.dp)) })
}

@Composable
fun RestSettings() {
    val prefs = LocalContext.current.getSharedPreferences("vycode", 0)
    var selected by remember { mutableIntStateOf(limits.indexOfFirst { it.second == prefs.getInt("restAfter", 480) }) }
    Dropdown("Pengingat Istirahat", limits.map { it.first }, selected) {
        selected = it
        prefs.edit().putInt("restAfter", limits[it].second).putLong("used", 0).apply()
    }
}
