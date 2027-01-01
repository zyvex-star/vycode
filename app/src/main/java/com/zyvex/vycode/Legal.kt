package com.zyvex.vycode

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// Kelompok baris ala iOS: kartu membulat dengan garis pemisah tipis
@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    T(title.uppercase(), 12, Muted, m = Modifier.padding(start = 32.dp, top = 22.dp, bottom = 6.dp))
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Muted.copy(alpha = .25f)).glassEdge(RoundedCornerShape(14.dp)),
        Arrangement.spacedBy(1.dp), content = content)
}

private val documents = listOf(
    "Kebijakan Privasi" to """File proyek, pengaturan, dan riwayat chat disimpan di HP kamu. Data itu tidak dikirim ke server Zyvex Dev.

Aplikasi memakai internet untuk: mengambil pengumuman dari GitHub, mengunduh sistem terminal dan paket, serta memakai AI.

Saat memakai AI, pesanmu, isi file yang dibaca asisten, dan hasil perintah dikirim ke provider yang kamu pilih, sesuai kebijakan provider tersebut.

API key disimpan terenkripsi di HP.

Untuk notifikasi, Firebase Cloud Messaging (Google) membuat token perangkat. Bila kamu masuk akun, token itu disimpan di server dan dihapus saat keluar.

Komunitas, keanggotaan, dan pesannya disimpan di server dan dapat dilihat pengguna lain.

Foto profil, status, bio, dan tautan yang kamu isi tampil publik dan bisa dihapus kapan saja.

Nama, bio, badge, dan jumlah pengikut tampil di profil publik. Pesan diperiksa otomatis terhadap kata kasar. Laporan ke admin hanya dibaca admin.

Jika kamu membuat akun untuk Diskusi, email dan password dikelola Neon Auth, sedangkan nama tampilan dan pesan disimpan di database Neon lewat server Cloudflare. Pesan tampil publik. Akun dan pesan bisa dihapus lewat tombol Hapus akun.

Jika kamu mengisi tanggal dan bulan ulang tahun, data itu hanya disimpan di HP untuk menampilkan ucapan, dan bisa dihapus di Pengaturan.

Laporan masalah berisi teks yang kamu tulis, versi aplikasi, versi Android, dan tipe HP. Laporan tampil PUBLIK di GitHub, jadi jangan tulis data pribadi.

Izin penyimpanan dipakai hanya untuk membuka dan menyimpan file yang kamu pilih atau kelola.""",
    "Ketentuan Penggunaan" to """Vycode disediakan sebagaimana adanya, tanpa jaminan. Cadangkan file penting.

Kamu bertanggung jawab atas kode yang dijalankan, perintah terminal, dan perubahan AI yang kamu setujui.

Jawaban AI bisa salah. Periksa sebelum dipakai.

Biaya pemakaian API ditanggung pemilik API key.

Dilarang memakai aplikasi ini untuk kegiatan yang melanggar hukum atau merugikan orang lain.""",
    "Lisensi Sumber Terbuka" to """Ace (BSD-3-Clause)
xterm.js (MIT)
Twemoji (grafis CC-BY 4.0, github.com/jdecked/twemoji)
Devicon (MIT). Logo adalah milik pemilik merek masing-masing.
Coil (Apache-2.0)
Jetpack Compose dan AndroidX (Apache-2.0)
proot (GPL-2.0): github.com/green-green-avk/build-proot-android
Alpine Linux dan paketnya: lisensi masing-masing.""")

@Composable
fun SupportSettings() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var doc by remember { mutableStateOf<Int?>(null) }
    var report by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()
    Section("Bantuan") { Setting("Laporkan Masalah", "Tulis") { report = true } }
    Section("Legal") { documents.forEachIndexed { i, d -> Setting(d.first, "") { doc = i } } }
    doc?.let { i ->
        AlertDialog(onDismissRequest = { doc = null }, containerColor = Panel,
            title = { T(documents[i].first, 17, bold = true) },
            text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) { T(documents[i].second, 13) } },
            confirmButton = { T("Tutup", color = Orange, bold = true, m = Modifier.tap { doc = null }.padding(12.dp)) })
    }
    if (report) AlertDialog(onDismissRequest = { report = false }, containerColor = Panel,
        title = { T("Laporkan masalah", 17, bold = true) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it.take(100) }, singleLine = true, textStyle = TextStyle(color = Fg), placeholder = { T("Judul", color = Muted) })
                OutlinedTextField(body, { body = it.take(3000) }, minLines = 4, maxLines = 8, textStyle = TextStyle(color = Fg), placeholder = { T("Apa yang terjadi?", color = Muted) })
                T("Laporan tampil publik di GitHub. Jangan tulis API key atau data pribadi.", 11, Muted)
            }
        },
        confirmButton = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            T("Ke Admin", color = Orange, bold = true, m = Modifier.tap {
                if (title.isBlank() || body.isBlank()) { toast("Isi judul dan penjelasan"); return@tap }
                scope.launch {
                    val e = withContext(Dispatchers.IO) { runCatching { Api.call(ctx, "/ticket", JSONObject().put("text", "$title\n$body")) }.exceptionOrNull() }
                    if (e == null) { toast("Terkirim ke admin"); title = ""; body = ""; report = false } else toast(e.message ?: "Gagal")
                }
            }.padding(12.dp))
            T(if (sending) "Mengirim..." else "Ke GitHub", color = Orange, bold = true, m = Modifier.tap {
                if (sending) return@tap
                if (title.isBlank() || body.isBlank()) { toast("Isi judul dan penjelasan"); return@tap }
                sending = true
                val version = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
                val full = "$body\n\n---\nVycode $version · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}"
                scope.launch {
                    val sent = withContext(Dispatchers.IO) { runCatching { send(title, full) }.getOrDefault(false) }
                    sending = false
                    if (sent) { toast("Laporan terkirim"); title = ""; body = ""; report = false }
                    else runCatching {
                        // Cadangan: buka formulir issue yang sudah terisi
                        val link = "https://github.com/zyvex-star/vycode/issues/new?title=${Uri.encode(title)}&body=${Uri.encode(full)}"
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                        report = false
                    }
                }
            }.padding(12.dp))
            }
        },
        dismissButton = { T("Batal", color = Muted, m = Modifier.tap { report = false }.padding(12.dp)) })
}

// Alamat server laporan dibaca dari pengumuman.json, jadi bisa diisi tanpa build ulang
private fun send(title: String, body: String): Boolean {
    val config = URL("https://raw.githubusercontent.com/zyvex-star/vycode/main/pengumuman.json").openConnection()
    config.connectTimeout = 5000
    config.readTimeout = 5000
    val endpoint = JSONObject(config.getInputStream().bufferedReader().use { it.readText() }).optString("lapor")
    if (!endpoint.startsWith("https://")) return false
    val c = URL(endpoint).openConnection() as HttpURLConnection
    c.connectTimeout = 8000
    c.readTimeout = 8000
    c.doOutput = true
    c.setRequestProperty("Content-Type", "application/json")
    c.outputStream.use { it.write(JSONObject().put("title", title).put("body", body).toString().toByteArray()) }
    return c.responseCode in 200..299
}
