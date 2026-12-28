package com.zyvex.vycode

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.Calendar

// Tanggal lahir (tanpa tahun) hanya disimpan di HP ini
private val months = listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")
private const val GREETING = "Selamat ulang tahun! 🎉 Semoga kodemu bebas error hari ini."

private fun prefs(c: Context) = c.getSharedPreferences("vycode", 0)
private fun daysIn(month: Int) = listOf(31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)[month]

// Waktu berikutnya pada tanggal tersebut; 29 Februari jatuh ke 1 Maret di tahun biasa
private fun nextTime(day: Int, month: Int, hour: Int, minute: Int): Long {
    val now = Calendar.getInstance()
    var year = now.get(Calendar.YEAR)
    while (true) {
        val t = Calendar.getInstance().apply { clear(); set(year, month, day, hour, minute) }
        if (t.after(now)) return t.timeInMillis
        year++
    }
}

private fun isToday(day: Int, month: Int): Boolean {
    val now = Calendar.getInstance()
    val t = Calendar.getInstance().apply { clear(); set(now.get(Calendar.YEAR), month, day) }
    return t.get(Calendar.DAY_OF_MONTH) == now.get(Calendar.DAY_OF_MONTH) && t.get(Calendar.MONTH) == now.get(Calendar.MONTH)
}

fun schedule(c: Context) {
    val alarms = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = PendingIntent.getBroadcast(c, 1, Intent(c, BirthdayReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    alarms.cancel(intent)
    val day = prefs(c).getInt("birthDay", 0)
    if (day == 0) return
    // Membuat kanal sejak awal agar Android 13+ langsung menanyakan izin notifikasi
    if (android.os.Build.VERSION.SDK_INT >= 26) (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
        .createNotificationChannel(NotificationChannel("birthday", "Ucapan ulang tahun", NotificationManager.IMPORTANCE_DEFAULT))
    val time = nextTime(day, prefs(c).getInt("birthMonth", 0), prefs(c).getInt("birthHour", 9), prefs(c).getInt("birthMinute", 0))
    // Tepat waktu; bila sistem menolak, pakai alarm biasa
    runCatching { alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, intent) }
        .onFailure { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, intent) }
}

class BirthdayReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val day = prefs(c).getInt("birthDay", 0)
        // Tanpa action berarti dipicu alarm, bukan boot atau update
        if (intent.action == null && day != 0 && isToday(day, prefs(c).getInt("birthMonth", 0))) {
            val open = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val builder = if (android.os.Build.VERSION.SDK_INT >= 26) Notification.Builder(c, "birthday") else @Suppress("DEPRECATION") Notification.Builder(c)
            (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(1,
                builder.setSmallIcon(android.R.drawable.star_on).setContentTitle("Vycode").setContentText(GREETING)
                    .setStyle(Notification.BigTextStyle().bigText(GREETING)).setContentIntent(open).setAutoCancel(true).build())
        }
        schedule(c)
    }
}

private fun save(c: Context, day: Int, month: Int) {
    prefs(c).edit().putInt("birthDay", day).putInt("birthMonth", month).putBoolean("birthAsked2", true).apply()
    schedule(c)
}

@Composable
private fun DatePick(day: Int, month: Int, change: (Int, Int) -> Unit) {
    Dropdown("Bulan", months, month) { change(day.coerceAtMost(daysIn(it)), it) }
    Dropdown("Tanggal", (1..daysIn(month.coerceAtLeast(0))).map { "$it" }, day - 1) { change(it + 1, month) }
}

@Composable
private fun TimePick() {
    val ctx = LocalContext.current.applicationContext
    var hour by remember { mutableIntStateOf(prefs(ctx).getInt("birthHour", 9)) }
    var minute by remember { mutableIntStateOf(prefs(ctx).getInt("birthMinute", 0)) }
    fun store() {
        prefs(ctx).edit().putInt("birthHour", hour).putInt("birthMinute", minute).apply()
        schedule(ctx)
    }
    Dropdown("Jam", (0..23).map { "%02d".format(it) }, hour) { hour = it; store() }
    Dropdown("Menit", (0..59).map { "%02d".format(it) }, minute) { minute = it; store() }
}

@Composable
fun Birthday() {
    val ctx = LocalContext.current.applicationContext
    var ask by remember { mutableStateOf(!prefs(ctx).getBoolean("birthAsked2", false) && prefs(ctx).getInt("birthDay", 0) == 0) }
    var greet by remember { mutableStateOf(false) }
    var day by remember { mutableIntStateOf(0) }
    var month by remember { mutableIntStateOf(-1) }
    LaunchedEffect(Unit) {
        schedule(ctx)
        val d = prefs(ctx).getInt("birthDay", 0)
        val year = Calendar.getInstance().get(Calendar.YEAR)
        if (d != 0 && isToday(d, prefs(ctx).getInt("birthMonth", 0)) && prefs(ctx).getInt("greeted", 0) != year) {
            prefs(ctx).edit().putInt("greeted", year).apply()
            greet = true
        }
    }
    if (ask) AlertDialog(onDismissRequest = {}, containerColor = Panel,
        title = { T("Mau dapat ucapan ulang tahun?", 17, bold = true) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                T("Disimpan di HP ini saja, tanpa tahun lahir.", 12, Muted)
                DatePick(day, month) { d, m -> day = d; month = m }
                TimePick()
            }
        },
        confirmButton = {
            T("Simpan", color = if (day > 0 && month >= 0) Orange else Muted, bold = true,
                m = Modifier.tap { if (day > 0 && month >= 0) { save(ctx, day, month); ask = false } }.padding(12.dp))
        },
        dismissButton = { T("Lewati", color = Muted, m = Modifier.tap { save(ctx, 0, 0); ask = false }.padding(12.dp)) })
    if (greet) AlertDialog(onDismissRequest = { greet = false }, containerColor = Panel,
        title = { T("Hari spesialmu", 17, bold = true) }, text = { T(GREETING) },
        confirmButton = { T("Makasih", color = Orange, bold = true, m = Modifier.tap { greet = false }.padding(12.dp)) })
}

@Composable
fun BirthdaySettings() {
    val ctx = LocalContext.current.applicationContext
    var day by remember { mutableIntStateOf(prefs(ctx).getInt("birthDay", 0)) }
    var month by remember { mutableIntStateOf(if (day == 0) -1 else prefs(ctx).getInt("birthMonth", 0)) }
    Section("Ulang Tahun") {
        DatePick(day, month) { d, m -> day = d; month = m; if (d > 0 && m >= 0) save(ctx, d, m) }
        TimePick()
        if (day > 0) Setting("Hapus Tanggal", "Hapus") { save(ctx, 0, 0); day = 0; month = -1 }
    }
}
