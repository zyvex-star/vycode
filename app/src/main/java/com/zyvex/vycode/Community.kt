package com.zyvex.vycode

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private object Api {
    private var base = ""

    private fun open(url: String, body: JSONObject?, headers: Map<String, String>): Pair<String, List<String>> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 10000
        headers.forEach { c.setRequestProperty(it.key, it.value) }
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
        }
        val ok = c.responseCode in 200..299
        val text = (if (ok) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        if (!ok) {
            val o = runCatching { JSONObject(text) }.getOrNull()
            error(o?.optString("error")?.ifEmpty { o.optString("message") }?.ifEmpty { null } ?: "Gagal (${c.responseCode})")
        }
        val cookies = c.headerFields.entries.filter { it.key.equals("Set-Cookie", true) }.flatMap { it.value }
        return text to cookies
    }

    // Alamat server dibaca dari pengumuman.json
    fun base(): String {
        if (base.isEmpty()) base = JSONObject(open("https://raw.githubusercontent.com/zyvex-star/vycode/main/pengumuman.json", null, emptyMap()).first)
            .optString("api").trimEnd('/')
        check(base.startsWith("https://")) { "Server belum disiapkan" }
        return base
    }

    fun call(c: Context, path: String, body: JSONObject? = null) = open(base() + path, body, mapOf("X-Session" to Secure.get(c, "session"))).first

    fun sign(c: Context, email: String, password: String, name: String?) {
        val auth = JSONObject(open(base() + "/config", null, emptyMap()).first).getString("auth")
        val body = JSONObject().put("email", email).put("password", password)
        if (name != null) body.put("name", name).put("callbackURL", base())
        val cookies = open(auth + if (name != null) "/sign-up/email" else "/sign-in/email", body, mapOf("Origin" to base())).second
        Secure.put(c, "session", cookies.joinToString("; ") { it.substringBefore(';') })
    }
}

private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

@Composable
private fun Screen(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Bg).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(title, 24, bold = true, m = Modifier.weight(1f))
                T("✕", 22, Muted, m = Modifier.tap(close).padding(10.dp))
            }
            content()
        }
    }

@Composable
private fun Input(value: String, hint: String, m: Modifier = Modifier.fillMaxWidth(), secret: Boolean = false, change: (String) -> Unit) =
    OutlinedTextField(value, change, m, singleLine = true, textStyle = TextStyle(color = Fg), placeholder = { T(hint, 13, Muted) },
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None)

// Tombol lonceng dan diskusi di Beranda
@Composable
fun CommunityButtons() {
    val ctx = LocalContext.current.applicationContext
    val prefs = remember { ctx.getSharedPreferences("vycode", 0) }
    var news by remember { mutableStateOf(listOf<JSONObject>()) }
    var seen by remember { mutableLongStateOf(prefs.getLong("seenNews", 0)) }
    var bell by remember { mutableStateOf(false) }
    var chat by remember { mutableStateOf(false) }
    LaunchedEffect(bell) {
        news = withContext(Dispatchers.IO) { runCatching { JSONArray(Api.call(ctx, "/announcements")).objects() }.getOrDefault(news) }
    }
    val latest = news.maxOfOrNull { it.optLong("id") } ?: 0
    Ic(Icons.Outlined.Forum, m = Modifier.padding(end = 18.dp).tap { chat = true })
    Box(Modifier.tap { bell = true; seen = latest; prefs.edit().putLong("seenNews", latest).apply() }) {
        Ic(Icons.Outlined.Notifications)
        if (latest > seen) Box(Modifier.align(Alignment.TopEnd).size(9.dp).clip(CircleShape).background(Color(0xFFFF453A)))
    }
    if (bell) Screen("Notifikasi", { bell = false; seen = latest; prefs.edit().putLong("seenNews", latest).apply() }) {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
            if (news.isEmpty()) T("Belum ada pengumuman.", color = Muted)
            news.forEach {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel).padding(14.dp)) {
                    T(it.optString("title"), bold = true)
                    T(it.optString("body"), 13)
                }
            }
        }
    }
    if (chat) Chat { chat = false }
}

@Composable
private fun Chat(close: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val prefs = remember { ctx.getSharedPreferences("vycode", 0) }
    val scope = rememberCoroutineScope()
    var logged by remember { mutableStateOf(Secure.get(ctx, "session").isNotEmpty()) }
    var login by remember { mutableStateOf(false) }
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var agree by remember { mutableStateOf(false) }
    var messages by remember { mutableStateOf(listOf<JSONObject>()) }
    var blocked by remember { mutableStateOf(prefs.getStringSet("blocked", emptySet())!!.toSet()) }
    var picked by remember { mutableStateOf<JSONObject?>(null) }
    var status by remember { mutableStateOf("") }
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()
    fun work(block: () -> Unit, done: () -> Unit) {
        scope.launch {
            val e = withContext(Dispatchers.IO) { runCatching(block).exceptionOrNull() }
            if (e == null) done() else toast(e.message ?: "Gagal")
        }
    }
    fun logout() { Secure.put(ctx, "session", ""); logged = false }
    LaunchedEffect(Unit) {
        while (true) {
            val result = withContext(Dispatchers.IO) { runCatching { JSONArray(Api.call(ctx, "/chat")).objects() } }
            result.onSuccess { messages = it; status = "" }.onFailure { status = it.message ?: "Tidak tersambung" }
            delay(5000)
        }
    }
    Screen("Diskusi", close) {
        if (status.isNotEmpty()) T(status, 12, Color(0xFFFF6B6B))
        if (login && !logged) Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
            if (register) Input(name, "Nama tampilan") { name = it.take(24) }
            Input(email, "Email") { email = it.trim() }
            Input(password, "Password (minimal 8 karakter)", secret = true) { password = it }
            T((if (agree) "☑" else "☐") + " Saya sopan, tidak spam, dan tidak membagikan data pribadi", 13, m = Modifier.tap { agree = !agree }.padding(6.dp))
            Pill(if (register) "Daftar" else "Masuk", Modifier.fillMaxWidth()) {
                if (!agree) toast("Setujui aturan dulu")
                else if (register) work({ Api.sign(ctx, email, password, name.ifBlank { "Pengguna" }) }) {
                    register = false; toast("Cek email, ketuk tautan verifikasi, lalu Masuk")
                } else work({ Api.sign(ctx, email, password, null) }) { logged = true; password = "" }
            }
            T(if (register) "Sudah punya akun? Masuk" else "Belum punya akun? Daftar", 13, Orange, m = Modifier.tap { register = !register }.padding(8.dp))
            T("Kembali", 13, Muted, m = Modifier.tap { login = false }.padding(8.dp))
        } else {
            val scroll = rememberScrollState()
            LaunchedEffect(messages.firstOrNull()?.optLong("id"), scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll), Arrangement.spacedBy(8.dp)) {
                messages.asReversed().filter { it.optString("user_id") !in blocked }.forEach { m ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).tap { picked = m }.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            T(m.optString("name"), 13, Orange, true)
                            if (m.optBoolean("verified")) Ic(Icons.Outlined.Verified, Color(0xFF3B9EFF), 16, Modifier.padding(start = 4.dp))
                        }
                        T(m.optString("body"))
                    }
                }
            }
            picked?.let { m ->
                Row(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(22.dp)) {
                    T("Laporkan", 13, Orange, m = Modifier.tap {
                        if (!logged) login = true else work({ Api.call(ctx, "/chat/report", JSONObject().put("id", m.optLong("id"))) }) { toast("Dilaporkan") }
                        picked = null
                    })
                    T("Blokir ${m.optString("name")}", 13, Orange, m = Modifier.tap {
                        blocked = blocked + m.optString("user_id"); prefs.edit().putStringSet("blocked", blocked).apply(); picked = null
                    })
                    T("Batal", 13, Muted, m = Modifier.tap { picked = null })
                }
            }
            if (!logged) Pill("Masuk untuk ikut ngobrol", Modifier.fillMaxWidth()) { login = true }
            else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Input(text, "Tulis pesan", Modifier.weight(1f)) { text = it.take(500) }
                    T("➤", 24, Orange, m = Modifier.tap {
                        val body = text.trim()
                        if (body.isNotEmpty()) work({ Api.call(ctx, "/chat", JSONObject().put("text", body)) }) { text = "" }
                    }.padding(14.dp))
                }
                Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(24.dp)) {
                    T("Keluar", 12, Muted, m = Modifier.tap { logout() })
                    var sure by remember { mutableStateOf(false) }
                    T(if (sure) "Ketuk lagi untuk hapus akun" else "Hapus akun", 12, Color(0xFFFF6B6B), m = Modifier.tap {
                        if (!sure) sure = true else work({ Api.call(ctx, "/account/delete", JSONObject()) }) { logout(); toast("Akun dihapus") }
                    })
                }
            }
        }
    }
}
