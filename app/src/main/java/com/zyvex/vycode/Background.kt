package com.zyvex.vycode

import android.app.*
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import kotlin.concurrent.thread

private fun builder(c: Context, channel: String, label: String, importance: Int): Notification.Builder {
    if (Build.VERSION.SDK_INT < 26) {
        @Suppress("DEPRECATION")
        val old = Notification.Builder(c)
        return old
    }
    c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(channel, label, importance))
    return Notification.Builder(c, channel)
}

// Ikon vektor digambar ke bitmap untuk ikon besar notifikasi
private fun logoBitmap(c: Context) = android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888).also { bitmap ->
    c.getDrawable(R.drawable.ic_v)!!.apply { setBounds(0, 0, 128, 128); draw(android.graphics.Canvas(bitmap)) }
}

internal fun createNewsChannel(c: Context) {
    builder(c, "news", "Pengumuman dan peringatan", NotificationManager.IMPORTANCE_DEFAULT)
}

private fun openApp(c: Context) = PendingIntent.getActivity(c, 3, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

internal fun notify(c: Context, id: Int, title: String, text: String, color: Int = 0xFFFF7A00.toInt()) {
    val n = builder(c, "news", "Pengumuman dan peringatan", NotificationManager.IMPORTANCE_DEFAULT)
        .setSmallIcon(R.drawable.ic_notif).setColor(color).setContentTitle(title).setContentText(text)
        .setStyle(Notification.BigTextStyle().bigText(text)).setLargeIcon(logoBitmap(c)).setContentIntent(openApp(c)).setAutoCancel(true).build()
    (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(id, n)
}

// Menjaga terminal tetap hidup saat aplikasi di latar belakang
class TerminalService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") { Shell.stop(); stopSelf(); return START_NOT_STICKY }
        val stop = PendingIntent.getService(this, 4, Intent(this, TerminalService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
        startForeground(10, builder(this, "terminal", "Terminal berjalan", NotificationManager.IMPORTANCE_LOW)
            .setSmallIcon(R.drawable.ic_notif).setColor(0xFFFF7A00.toInt()).setContentTitle("Terminal Vycode berjalan")
            .setContentIntent(openApp(this)).addAction(0, "Hentikan", stop).setOngoing(true).build())
        return START_NOT_STICKY
    }
}

// Cek berkala oleh Android, sekitar tiap 15 menit
class CheckJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        thread {
            runCatching { check(applicationContext) }
            jobFinished(params, false)
        }
        return true
    }
    override fun onStopJob(params: JobParameters) = false

    private fun check(c: Context) {
        val prefs = c.getSharedPreferences("vycode", 0)
        if (!prefs.getBoolean("notify", true)) return
        runCatching {
            val news = JSONArray(Api.call(c, "/announcements"))
            val top = news.optJSONObject(0) ?: return@runCatching
            val id = top.optLong("id")
            if (id > maxOf(prefs.getLong("seenNews", 0), prefs.getLong("notifiedNews", 0))) {
                prefs.edit().putLong("notifiedNews", id).apply()
                notify(c, 20, top.optString("title"), top.optString("body"))
            }
        }
        if (!prefs.getBoolean("pushOk", false) && Secure.get(c, "session").isNotEmpty()) runCatching {
            val list = JSONArray(Api.call(c, "/notices", JSONObject()))
            if (list.length() > 0) {
                val text = (0 until list.length()).joinToString("\n\n") { list.getString(it) }
                // Disimpan agar tetap muncul sebagai popup saat aplikasi dibuka
                prefs.edit().putString("pendingWarning", text).apply()
                notify(c, 21, "⚠️ Peringatan", text)
            }
        }
        runCatching {
            val release = URL("https://api.github.com/repos/zyvex-star/vycode/releases/latest").openStream().bufferedReader().use { JSONObject(it.readText()) }
            val latest = Regex("^v(\\d+)\\.(\\d+)\\.(\\d+)").find(release.optString("tag_name"))?.groupValues?.drop(1)?.map { it.toInt() } ?: return@runCatching
            val mine = c.packageManager.getPackageInfo(c.packageName, 0).versionName.orEmpty().split(".").map { it.toIntOrNull() ?: 0 }
            fun weight(v: List<Int>) = v.getOrElse(0) { 0 } * 1_000_000 + v.getOrElse(1) { 0 } * 1000 + v.getOrElse(2) { 0 }
            if (weight(latest) > weight(mine) && prefs.getInt("notifiedVersion", 0) != weight(latest)) {
                prefs.edit().putInt("notifiedVersion", weight(latest)).apply()
                notify(c, 22, "Versi baru Vycode", "Vycode ${latest.joinToString(".")} sudah tersedia.")
            }
        }
    }
}

fun scheduleChecks(c: Context) {
    val jobs = c.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
    if (jobs.getPendingJob(1) != null) return
    jobs.schedule(JobInfo.Builder(1, ComponentName(c, CheckJob::class.java))
        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(15 * 60 * 1000L).setPersisted(true).build())
}
