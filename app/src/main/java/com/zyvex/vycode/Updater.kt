package com.zyvex.vycode

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.URL

private class Release(val version: String, val url: String, val size: Long, val notes: String)

private fun weight(v: String) = v.split(".").map { it.toIntOrNull() ?: 0 }.let { it.getOrElse(0) { 0 } * 1_000_000 + it.getOrElse(1) { 0 } * 1000 + it.getOrElse(2) { 0 } }

private fun latest(c: Context): Release? {
    val o = JSONObject(URL("https://api.github.com/repos/zyvex-star/vycode/releases/latest").openStream().bufferedReader().use { it.readText() })
    val version = Regex("^v(\\d+\\.\\d+\\.\\d+)").find(o.optString("tag_name"))?.groupValues?.get(1) ?: return null
    if (weight(version) <= weight(c.packageManager.getPackageInfo(c.packageName, 0).versionName.orEmpty())) return null
    val assets = o.getJSONArray("assets")
    val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk") } ?: return null
    return Release(version, apk.getString("browser_download_url"), apk.optLong("size"), o.optString("body"))
}

// Unduh langsung ke sesi pemasang Android, lalu minta persetujuan pengguna
private fun install(c: Context, r: Release, progress: (Float) -> Unit) {
    val installer = c.packageManager.packageInstaller
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(c.packageName) }
    val id = installer.createSession(params)
    try {
        installer.openSession(id).use { session ->
            val connection = URL(r.url).openConnection()
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            var done = 0L
            connection.getInputStream().use { input ->
                session.openWrite("vycode.apk", 0, r.size).use { out ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        done += n
                        progress(if (r.size > 0) done.toFloat() / r.size else 0f)
                    }
                    session.fsync(out)
                }
            }
            check(r.size <= 0 || done == r.size) { "Unduhan tidak lengkap" }
            val result = PendingIntent.getBroadcast(c, 6, Intent(c, InstallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT)
            session.commit(result.intentSender)
        }
    } catch (e: Exception) {
        runCatching { installer.abandonSession(id) }
        throw e
    }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            confirm?.let { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        } else if (status != PackageInstaller.STATUS_SUCCESS)
            Toast.makeText(c, "Pembaruan dibatalkan atau gagal", Toast.LENGTH_LONG).show()
    }
}

@Composable
fun Updater() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var release by remember { mutableStateOf<Release?>(null) }
    var progress by remember { mutableFloatStateOf(-1f) }
    LaunchedEffect(Unit) { release = withContext(Dispatchers.IO) { runCatching { latest(ctx.applicationContext) }.getOrNull() } }
    val r = release ?: return
    AlertDialog(onDismissRequest = {},
        title = { T("Vycode ${r.version} tersedia", 18, bold = true, center = true) },
        text = {
            Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                T(r.notes.ifBlank { "Perbaikan dan peningkatan." }, 13)
                if (progress >= 0) {
                    Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(Muted.copy(alpha = .3f))) {
                        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(Orange))
                    }
                    T("Mengunduh ${(progress * 100).toInt()}%", 12, Muted)
                }
            }
        },
        dismissButton = { T("Nanti", color = Muted, m = Modifier.tap { release = null }.padding(14.dp)) },
        confirmButton = {
            T("Perbarui", color = if (progress < 0) Orange else Muted, bold = true, m = Modifier.tap {
                if (progress >= 0) return@tap
                if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
                    Toast.makeText(ctx, "Izinkan Vycode memasang aplikasi, lalu tekan Perbarui lagi", Toast.LENGTH_LONG).show()
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")))
                    return@tap
                }
                progress = 0f
                scope.launch {
                    val error = withContext(Dispatchers.IO) { runCatching { install(ctx.applicationContext, r) { progress = it } }.exceptionOrNull() }
                    progress = -1f
                    if (error != null) Toast.makeText(ctx, "Gagal: ${error.message}", Toast.LENGTH_LONG).show()
                }
            }.padding(14.dp))
        })
}
