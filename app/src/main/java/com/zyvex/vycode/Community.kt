package com.zyvex.vycode

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal object Api {
    var base = ""
        private set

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
    fun server(): String {
        if (base.isEmpty()) base = JSONObject(open("https://raw.githubusercontent.com/zyvex-star/vycode/main/pengumuman.json", null, emptyMap()).first)
            .optString("api").trimEnd('/')
        check(base.startsWith("https://")) { "Server belum disiapkan" }
        return base
    }

    fun call(c: Context, path: String, body: JSONObject? = null) = open(server() + path, body, mapOf("X-Session" to Secure.get(c, "session"))).first

    // Semua urusan akun lewat Worker supaya bisa dibatasi
    fun auth(c: Context, action: String, body: JSONObject) {
        val session = JSONObject(open(server() + "/auth/$action", body, emptyMap()).first).optString("session")
        if (action == "sign-in") Secure.put(c, "session", session)
    }

    fun sign(c: Context, email: String, password: String, name: String?) =
        auth(c, if (name != null) "sign-up" else "sign-in", JSONObject().put("email", email).put("password", password).put("name", name ?: ""))
}

private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

@Composable
internal fun Screen(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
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
internal fun Input(value: String, hint: String, m: Modifier = Modifier.fillMaxWidth(), secret: Boolean = false, lines: Int = 1, change: (String) -> Unit) =
    Box(m.clip(RoundedCornerShape(if (lines == 1) 22.dp else 14.dp)).background(Panel).padding(16.dp, 12.dp)) {
        if (value.isEmpty()) T(hint, 15, Muted)
        BasicTextField(value, change, Modifier.fillMaxWidth(), singleLine = lines == 1, maxLines = lines, textStyle = TextStyle(color = Fg, fontSize = 15.sp), cursorBrush = SolidColor(Orange),
            visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None)
    }

@Composable
private fun RowScope.Field(icon: ImageVector, value: String, hint: String, type: KeyboardType = KeyboardType.Text, secret: Boolean = false, change: (String) -> Unit) {
    Ic(icon, Muted, 20, Modifier.padding(end = 12.dp))
    Box(Modifier.weight(1f)) {
        if (value.isEmpty()) T(hint, 15, Muted)
        BasicTextField(value, change, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(color = Fg, fontSize = 15.sp), cursorBrush = SolidColor(Orange),
            keyboardOptions = KeyboardOptions(keyboardType = type, autoCorrectEnabled = false),
            visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None)
    }
}

@Composable
private fun Line() = Box(Modifier.padding(start = 48.dp).fillMaxWidth().height(1.dp).background(Muted.copy(alpha = .25f)))

// Tombol lonceng dan diskusi di Beranda
@Composable
fun CommunityButtons() {
    val ctx = LocalContext.current.applicationContext
    val prefs = remember { ctx.getSharedPreferences("vycode", 0) }
    val scope = rememberCoroutineScope()
    var news by remember { mutableStateOf(listOf<JSONObject>()) }
    var seen by remember { mutableLongStateOf(prefs.getLong("seenNews", 0)) }
    var bell by remember { mutableStateOf(false) }
    var chat by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf<JSONObject?>(null) }
    var bellAt by remember { mutableStateOf(IntOffset.Zero) }
    val bounce = remember { Animatable(1f) }
    LaunchedEffect(bell) {
        while (true) {
            news = withContext(Dispatchers.IO) { runCatching { JSONArray(Api.call(ctx, "/announcements")).objects() }.getOrDefault(news) }
            // Pengumuman baru yang belum pernah diterbangkan
            val newest = news.maxByOrNull { it.optLong("id") }
            if (!bell && banner == null && newest != null && newest.optLong("id") > maxOf(seen, prefs.getLong("flownNews", 0))) banner = newest
            delay(30000)
        }
    }
    banner?.let { item ->
        NewsBanner(item, bellAt) {
            prefs.edit().putLong("flownNews", item.optLong("id")).apply()
            banner = null
            scope.launch {
                bounce.animateTo(1.6f, tween(120))
                bounce.animateTo(1f, spring(dampingRatio = .3f, stiffness = 500f))
            }
        }
    }
    // Titik merah menyala setelah banner mendarat di lonceng
    val latest = news.filter { it.optLong("id") != banner?.optLong("id") }.maxOfOrNull { it.optLong("id") } ?: 0
    var profile by remember { mutableStateOf(false) }
    var clubs by remember { mutableStateOf(false) }
    Ic(Icons.Outlined.Groups, m = Modifier.padding(end = 18.dp).tap { clubs = true })
    Ic(Icons.Outlined.AccountCircle, m = Modifier.padding(end = 18.dp).tap { profile = true })
    if (profile) Profile({ profile = false; chat = true }) { profile = false }
    Ic(Icons.Outlined.Forum, m = Modifier.padding(end = 18.dp).tap { chat = true })
    Box(Modifier.onGloballyPositioned {
        val p = it.positionInWindow()
        bellAt = IntOffset((p.x + it.size.width / 2).toInt(), (p.y + it.size.height / 2).toInt())
    }.graphicsLayer { scaleX = bounce.value; scaleY = bounce.value }.tap { banner = null; bell = true; seen = latest; prefs.edit().putLong("seenNews", latest).apply() }) {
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
    if (clubs) Clubs { clubs = false }
}

@Composable
internal fun Chat(club: JSONObject? = null, close: () -> Unit) {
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
    var show by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var verifying by remember { mutableStateOf(false) }
    var reset by remember { mutableIntStateOf(0) } // 0 tidak, 1 minta kode, 2 password baru
    var code by remember { mutableStateOf("") }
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
            val result = withContext(Dispatchers.IO) { runCatching { JSONArray(Api.call(ctx, "/chat" + (club?.let { "?club=${it.optLong("id")}" } ?: ""))).objects() } }
            result.onSuccess { messages = it; status = "" }.onFailure { status = it.message ?: "Tidak tersambung" }
            delay(5000)
        }
    }
    var warning by remember { mutableStateOf("") }
    var viewing by remember { mutableStateOf<String?>(null) }
    if (warning.isNotEmpty()) AlertDialog(onDismissRequest = { warning = "" }, containerColor = Panel,
        title = { T("⚠️ Peringatan", 17, bold = true) }, text = { T(warning) },
        confirmButton = { T("Saya mengerti", color = Orange, bold = true, m = Modifier.tap { warning = "" }.padding(12.dp)) })
    viewing?.let { UserProfile(it) { viewing = null } }
    Screen(club?.optString("name") ?: "Diskusi", close) {
        if (status.isNotEmpty()) T(status, 12, Color(0xFFFF6B6B))
        if (login && !logged && reset > 0) Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            Spacer(Modifier.height(20.dp))
            Logo(72)
            T("Lupa password", 26, bold = true)
            T(if (reset == 1) "Kode akan dikirim ke emailmu" else "Masukkan kode dari email dan password baru", 13, Muted, center = true)
            Input(email, "Email") { email = it.trim() }
            if (reset == 2) {
                Input(code, "Kode 6 digit") { code = it.filter(Char::isDigit).take(6) }
                Input(password, "Password baru (min. 8 karakter)", secret = true) { password = it }
            }
            Pill(if (reset == 1) "Kirim kode" else "Simpan password", Modifier.fillMaxWidth()) {
                if (reset == 1) work({ Api.auth(ctx, "forgot", JSONObject().put("email", email)) }) { code = ""; password = ""; reset = 2 }
                else if (code.length != 6 || password.length < 8) toast("Lengkapi isian dulu")
                else work({ Api.auth(ctx, "reset", JSONObject().put("email", email).put("otp", code).put("password", password)) }) {
                    reset = 0; password = ""; code = ""; register = false; toast("Password diganti, silakan masuk")
                }
            }
            T("Kembali", 13, Muted, m = Modifier.tap { reset = 0 }.padding(8.dp))
        } else if (login && !logged && verifying) Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(24.dp))
            Logo(72)
            T("Cek emailmu", 26, bold = true, m = Modifier.padding(top = 14.dp))
            T("Masukkan 6 digit kode yang dikirim ke\n$email\nBerlaku 5 menit. Lihat juga folder spam.", 13, Muted, center = true)
            Row(Modifier.padding(top = 20.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel).padding(16.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Field(Icons.Outlined.Lock, code, "Kode verifikasi", KeyboardType.Number) { code = it.filter(Char::isDigit).take(6) }
            }
            Pill(if (busy) "Memproses..." else "Verifikasi", Modifier.padding(top = 18.dp).fillMaxWidth().height(52.dp)) {
                if (busy) return@Pill
                if (code.length != 6) toast("Kode harus 6 digit")
                else {
                    busy = true
                    scope.launch {
                        val e = withContext(Dispatchers.IO) {
                            runCatching {
                                Api.auth(ctx, "verify", JSONObject().put("email", email).put("otp", code))
                                Api.sign(ctx, email, password, null)
                            }.exceptionOrNull()
                        }
                        busy = false
                        if (e != null) toast(e.message ?: "Gagal")
                        else { verifying = false; logged = true; password = ""; code = "" }
                    }
                }
            }
            T("Kirim ulang kode", 15, Orange, m = Modifier.tap {
                work({ Api.auth(ctx, "resend", JSONObject().put("email", email)) }) { toast("Kode baru dikirim") }
            }.padding(16.dp))
            T("Kembali", 13, Muted, m = Modifier.tap { verifying = false; register = false }.padding(8.dp))
        } else if (login && !logged) Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(20.dp))
            Logo(72)
            T(if (register) "Buat akun" else "Selamat datang", 26, bold = true, m = Modifier.padding(top = 14.dp))
            T("Masuk hanya untuk ikut berdiskusi", 13, Muted)
            // Pilihan segmen ala iOS
            Row(Modifier.padding(top = 20.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).padding(3.dp)) {
                listOf("Masuk", "Daftar").forEachIndexed { i, label ->
                    val on = register == (i == 1)
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) Muted.copy(alpha = .3f) else Color.Transparent)
                        .tap { register = i == 1 }.padding(vertical = 8.dp), Alignment.Center) { T(label, 14, bold = on) }
                }
            }
            Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel)) {
                if (register) {
                    Row(Modifier.padding(16.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) { Field(Icons.Outlined.Person, name, "Nama tampilan") { name = it.take(24) } }
                    Line()
                }
                Row(Modifier.padding(16.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) { Field(Icons.Outlined.Email, email, "Email", KeyboardType.Email) { email = it.trim() } }
                Line()
                Row(Modifier.padding(16.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically) { Field(Icons.Outlined.Lock, password, "Password (min. 8 karakter)", KeyboardType.Password, !show) { password = it } } }
                    Ic(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, Muted, 20, Modifier.tap { show = !show })
                }
            }
            Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))) {
                Toggle("Saya sopan dan tidak spam", agree) { agree = !agree }
            }
            T("Jangan bagikan data pribadi di diskusi.", 12, Muted, m = Modifier.padding(top = 6.dp))
            Pill(if (busy) "Memproses..." else if (register) "Daftar" else "Masuk", Modifier.padding(top = 18.dp).fillMaxWidth().height(52.dp)) {
                if (busy) return@Pill
                if (!agree) toast("Aktifkan persetujuan dulu")
                else if (email.isEmpty() || password.length < 8 || (register && name.isBlank())) toast("Lengkapi isian dulu")
                else {
                    busy = true
                    val signingUp = register
                    scope.launch {
                        val e = withContext(Dispatchers.IO) { runCatching { Api.sign(ctx, email, password, if (signingUp) name.trim() else null) }.exceptionOrNull() }
                        busy = false
                        // Akun yang belum terverifikasi juga diarahkan ke layar kode
                        if (e != null && !signingUp && e.message?.contains("verif", true) == true) {
                            verifying = true
                            work({ Api.auth(ctx, "resend", JSONObject().put("email", email)) }) {}
                        }
                        else if (e != null) toast(e.message ?: "Gagal")
                        else if (signingUp) { code = ""; verifying = true }
                        else { logged = true; password = "" }
                    }
                }
            }
            if (!register) T("Lupa password?", 14, Orange, m = Modifier.tap { reset = 1; password = "" }.padding(8.dp))
            T("Nanti saja", 15, Orange, m = Modifier.tap { login = false }.padding(16.dp))
        } else {
            val scroll = rememberScrollState()
            LaunchedEffect(messages.firstOrNull()?.optLong("id"), scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll), Arrangement.spacedBy(8.dp)) {
                messages.asReversed().filter { it.optString("user_id") !in blocked }.forEach { m ->
                    Row(Modifier.fillMaxWidth()) {
                    Avatar(m, m.optString("user_id"), 34, Modifier.padding(end = 8.dp).tap { viewing = m.optString("user_id") })
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Panel).tap { picked = m }.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            T(m.optString("name"), 13, Orange, true, Modifier.tap { viewing = m.optString("user_id") })
                            if (m.optBoolean("verified")) Ic(Icons.Outlined.Verified, Color(0xFF3B9EFF), 16, Modifier.padding(start = 4.dp))
                            NameBadge(m)
                        }
                        T(m.optString("body"))
                    }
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
                        if (body.isNotEmpty()) scope.launch {
                            val e = withContext(Dispatchers.IO) { runCatching { Api.call(ctx, "/chat", JSONObject().put("text", body).put("club", club?.optLong("id") ?: 0)) }.exceptionOrNull() }
                            if (e == null) text = "" else if (e.message?.contains("kasar", true) == true || e.message?.contains("bisu", true) == true) warning = e.message!! else toast(e.message ?: "Gagal")
                        }
                    }.padding(14.dp))
                }
            }
        }
    }
}

@Composable
private fun Profile(login: () -> Unit, close: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var me by remember { mutableStateOf<JSONObject?>(null) }
    var name by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var mood by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    var version by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("Memuat...") }
    var admin by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    val logged = remember { Secure.get(ctx, "session").isNotEmpty() }
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()
    fun work(path: String, body: JSONObject, done: (String) -> Unit) {
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { Api.call(ctx, path, body) } }.onSuccess(done).onFailure { status = it.message ?: "Gagal"; toast(status) }
        }
    }
    LaunchedEffect(version) {
        if (logged) work("/me", JSONObject()) {
            val o = JSONObject(it)
            me = o; name = o.optString("name"); bio = o.optString("bio"); mood = o.optString("status"); status = ""
        }
    }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val image = withContext(Dispatchers.IO) { runCatching { shrink(ctx, uri) }.getOrNull() }
            if (image == null) toast("Foto tidak bisa dibaca") else work("/avatar", JSONObject().put("image", image)) { version++ }
        }
    }
    Screen("Profil", close) {
        Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            val u = me
            if (!logged) {
                T("Kamu belum masuk. Aplikasi tetap bisa dipakai seperti biasa.", color = Muted, center = true, m = Modifier.padding(vertical = 24.dp))
                Pill("Masuk atau daftar", Modifier.fillMaxWidth(), onClick = login)
            } else if (u == null) T(status, color = Muted, m = Modifier.padding(24.dp))
            else {
                Avatar(u, u.optString("id"), 96, Modifier.padding(top = 8.dp).tap { photo.launch("image/*") })
                Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(22.dp)) {
                    T("Ganti foto", 13, Orange, m = Modifier.tap { photo.launch("image/*") })
                    if (u.optInt("avatar_v") > 0) T("Hapus foto", 13, Muted, m = Modifier.tap { work("/avatar", JSONObject().put("image", "")) { version++ } })
                }
                ProfileName(u)
                T(u.optString("email"), 13, Muted)
                LinkRow(links(u))
                Stats(u)
                Badges(u)
                Card("Tentang") {
                    FormRow("Nama", name, "Nama tampilan") { name = it.take(24) }
                    FormRow("Status", mood, "Lagi ngoding 🚀") { mood = it.take(60) }
                    FormRow("Bio", bio, "Tulis apa saja", 6) { bio = it.take(300) }
                    CardButton("Simpan profil") {
                        work("/profile", JSONObject().put("name", name).put("bio", bio).put("status", mood)) { toast("Tersimpan"); version++ }
                    }
                }
                Card("Di samping nama") {
                    val owned = u.optJSONArray("badges")
                    val choices = listOf("Tidak ada") + (0 until (owned?.length() ?: 0)).map { owned!!.getString(it) }.filter { it != "Terverifikasi" && it != "Limited Edition" }
                    Dropdown("Badge", choices, choices.indexOf(u.optString("title")).coerceAtLeast(0)) { i ->
                        work("/title", JSONObject().put("title", if (i == 0) "" else choices[i])) { version++ }
                    }
                    val mine = u.optJSONArray("clubs")?.objects().orEmpty()
                    if (mine.isNotEmpty()) {
                        val options = listOf("Otomatis", "Sembunyikan") + mine.map { it.optString("name") }
                        val chosen = if (u.isNull("club_tag")) 0 else if (u.optLong("club_tag") == 0L) 1 else (mine.indexOfFirst { it.optLong("id") == u.optLong("club_tag") } + 2).let { if (it < 2) 0 else it }
                        Dropdown("Tag klub", options, chosen) { i ->
                            val value: Any = when (i) { 0 -> JSONObject.NULL; 1 -> 0; else -> mine[i - 2].optLong("id") }
                            work("/clubtag", JSONObject().put("club", value)) { version++ }
                        }
                    }
                }
                val mineLinks = links(u)
                val max = if (u.optBoolean("verified")) 200 else 50
                fun saveLinks(list: List<String>, done: () -> Unit) =
                    work("/links", JSONObject().put("links", JSONArray(list))) { done(); version++ }
                Card("Tautan ${mineLinks.size}/$max") {
                    mineLinks.forEachIndexed { i, url ->
                        Row(Modifier.fillMaxWidth().background(Panel).padding(14.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            LinkLogo(url, 30)
                            T(url.removePrefix("https://").take(34), 13, m = Modifier.weight(1f).padding(horizontal = 10.dp))
                            T("✕", 16, Color(0xFFFF453A), m = Modifier.tap { saveLinks(mineLinks.filterIndexed { n, _ -> n != i }) {} }.padding(8.dp))
                        }
                    }
                    FormRow("Baru", link, "github.com/namamu") { link = it.trim().take(200) }
                    CardButton("Tambah tautan") {
                        val url = if ("://" in link) link else "https://$link"
                        if (link.isEmpty()) toast("Isi tautannya dulu")
                        else if (mineLinks.size >= max) toast("Batas tautan sudah penuh")
                        else saveLinks(mineLinks + url) { link = "" }
                    }
                }
                Card("Akun") {
                    if (u.optBoolean("owner")) CardButton("Admin Panel") { admin = true }
                    CardButton("Keluar") { Secure.put(ctx, "session", ""); close() }
                    CardButton(if (sure) "Ketuk lagi untuk hapus akun" else "Hapus akun", Color(0xFFFF453A)) {
                        if (!sure) sure = true else work("/account/delete", JSONObject()) { Secure.put(ctx, "session", ""); toast("Akun dihapus"); close() }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (admin) Admin { admin = false }
}

@Composable
private fun Admin(close: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var badge by remember { mutableStateOf("") }
    var level by remember { mutableStateOf("") }
    // path null berarti hanya memuat ulang
    fun run(path: String?, payload: JSONObject = JSONObject(), done: () -> Unit = {}) {
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    if (path != null) Api.call(ctx, path, payload)
                    JSONObject(Api.call(ctx, "/admin/data"))
                }
            }.onSuccess { data = it; done() }.onFailure { Toast.makeText(ctx, it.message ?: "Gagal", Toast.LENGTH_LONG).show() }
        }
    }
    LaunchedEffect(Unit) { run(null) }

    @Composable
    fun Item(heading: String, text: String, actions: List<Triple<String, String, Any>>) =
        Column(Modifier.padding(bottom = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel).padding(14.dp)) {
            T(heading, 14, bold = true)
            T(text, 13)
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(22.dp)) {
                actions.forEach { (label, path, id) ->
                    val key = "$path$id"
                    // Ketuk dua kali supaya tidak salah hapus
                    T(if (confirm == key) "Yakin?" else label, 13, Orange, m = Modifier.tap {
                        if (confirm != key) confirm = key else { confirm = ""; run(path, JSONObject().put("id", id)) { Toast.makeText(ctx, "Berhasil: $label", Toast.LENGTH_SHORT).show() } }
                    })
                }
            }
        }

    Screen("Admin Panel", close) {
        Segmented(listOf("Info", "Pesan", "User", "Lapor", "Klub"), tab) { tab = it }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val d = data
            if (d == null) T("Memuat...", color = Muted)
            else if (tab == 0) {
                Section("Event") {
                    Dropdown("Event aktif", listOf("Tidak ada") + eventThemes.map { it.label }, eventThemes.indexOfFirst { it.id == Event.name } + 1) { i ->
                        val next = if (i == 0) "" else eventThemes[i - 1].id
                        run("/admin/event", JSONObject().put("event", next)) { Event.save(ctx, next) }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Input(title, "Judul") { title = it.take(80) }
                Input(body, "Isi pengumuman") { body = it.take(1000) }
                Pill("Kirim ke semua", Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    if (title.isNotBlank() && body.isNotBlank()) run("/admin/announce", JSONObject().put("title", title).put("body", body)) { title = ""; body = "" }
                }
                d.getJSONArray("announcements").objects().forEach {
                    Item(it.optString("title"), it.optString("body"), listOf(Triple("Hapus", "/admin/announce/delete", it.get("id"))))
                }
            } else if (tab == 1) d.getJSONArray("messages").objects().forEach {
                val reports = it.optInt("reports")
                Item(it.optString("name") + (if (it.isNull("club")) "" else " di ${it.optString("club")}") + if (reports > 0) " · dilaporkan ${reports}x" else "", it.optString("body"),
                    listOf(Triple("Hapus", "/admin/message/delete", it.get("id")), Triple("Ban/Unban", "/admin/ban", it.get("user_id"))))
            } else if (tab == 4) {
                T("Hadiah redeem", bold = true)
                Input(badge, "Nama badge, contoh: 🏆 Klub Elit", Modifier.fillMaxWidth().padding(top = 8.dp)) { badge = it.take(30) }
                Input(level, "Level minimal (1-100)", Modifier.fillMaxWidth().padding(top = 8.dp)) { level = it.filter(Char::isDigit).take(3) }
                Pill("Simpan hadiah", Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    run("/admin/reward", JSONObject().put("badge", badge).put("level", level.toIntOrNull() ?: 0)) { level = "" }
                }
                d.getJSONArray("rewards").objects().forEach {
                    Item(it.optString("badge"), "Level ${it.optInt("level")}", listOf(Triple("Hapus", "/admin/reward/delete", it.get("id"))))
                }
                T("Pasang badge ke komunitas", bold = true, m = Modifier.padding(vertical = 10.dp))
                T("Isi nama badge di atas untuk memasangnya lewat kartu komunitas.", 12, Muted)
                d.getJSONArray("clubs").objects().forEach { club ->
                    val id = club.get("id")
                    val level = club.optInt("level")
                    val banned = club.optBoolean("banned")
                    val marked = "Terverifikasi" in owned(club)
                    // Kartu berkelompok ala iOS
                    Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Muted.copy(alpha = .25f)), Arrangement.spacedBy(1.dp)) {
                        Column(Modifier.fillMaxWidth().background(Panel).padding(16.dp, 12.dp)) {
                            T(club.optString("name") + if (banned) " · DIBLOKIR" else "", 16, if (banned) Color(0xFFFF6B6B) else Fg, true)
                            T("${club.optInt("members")} anggota · ${club.optInt("chats")} pesan", 12, Muted)
                            T(owned(club).joinToString(", ").ifEmpty { "Belum ada badge" }, 12, Muted)
                        }
                        Row(Modifier.fillMaxWidth().background(Panel).padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            T("Level $level" + if (club.isNull("level_override")) " (otomatis)" else "", 14, m = Modifier.weight(1f))
                            Row(Modifier.clip(RoundedCornerShape(9.dp)).background(Muted.copy(alpha = .25f))) {
                                T("−", 20, m = Modifier.tap { if (level > 1) run("/admin/club/level", JSONObject().put("id", id).put("level", level - 1)) }.padding(18.dp, 2.dp))
                                T("+", 20, m = Modifier.tap { if (level < 100) run("/admin/club/level", JSONObject().put("id", id).put("level", level + 1)) }.padding(18.dp, 2.dp))
                            }
                        }
                        if (!club.isNull("level_override")) Setting("Level", "Kembalikan otomatis") { run("/admin/club/level", JSONObject().put("id", id).put("level", 0)) }
                        Setting(if (badge.isBlank()) "Pasang badge (isi nama di atas)" else "Pasang/cabut badge", badge) {
                            if (badge.isNotBlank()) run("/admin/club/badge", JSONObject().put("id", id).put("badge", badge))
                        }
                        Setting("Verifikasi", if (marked) "✓ Cabut" else "Beri") { run("/admin/club/badge", JSONObject().put("id", id).put("badge", "Terverifikasi")) }
                        val key = "ban$id"
                        Box(Modifier.fillMaxWidth().background(Panel).tap {
                            if (confirm != key) confirm = key else { confirm = ""; run("/admin/club/ban", JSONObject().put("id", id)) }
                        }.padding(14.dp), Alignment.Center) {
                            T(if (confirm == key) "Ketuk lagi untuk konfirmasi" else if (banned) "Buka blokir klub" else "Blokir klub", 15, Color(0xFFFF6B6B))
                        }
                    }
                }
            } else if (tab == 3) d.getJSONArray("tickets").objects().forEach {
                val target = it.optString("target_id")
                Item("Dari ${it.optString("name")}" + if (it.isNull("target")) "" else " · tentang ${it.optString("target")}", it.optString("body"),
                    listOf(Triple("Selesai", "/admin/ticket/done", it.get("id"))) + if (it.isNull("target_id")) emptyList() else
                        listOf(Triple("Peringatkan", "/admin/warn", target), Triple("Ban/Unban", "/admin/ban", target)))
            } else d.getJSONArray("users").objects().forEach {
                Item(it.optString("name") + if (it.optBoolean("verified")) " ✔" else "", (if (it.optBoolean("banned")) "Diban" else "Aktif") + " · ${it.optInt("warnings")} peringatan · " + (it.optJSONArray("badges")?.let { a -> (0 until a.length()).joinToString(", ") { i -> a.getString(i) } } ?: ""),
                    listOf(Triple("Ban/Unban", "/admin/ban", it.get("id")), Triple("Peringatkan", "/admin/warn", it.get("id"))))
                val id = it.getString("id")
                val owned = it.optJSONArray("badges")?.toString() ?: ""
                val checked = it.optBoolean("verified")
                T(if (checked) "✓ Terverifikasi" else "+ Verifikasi", 13, Color(0xFF3B9EFF), m = Modifier.tap { run("/admin/verify", JSONObject().put("id", id)) }.padding(bottom = 8.dp))
                T("Hapus foto profil", 12, Muted, m = Modifier.tap { run("/admin/avatar/remove", JSONObject().put("id", id)) }.padding(bottom = 8.dp))
                Row(Modifier.padding(bottom = 12.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
                    listOf("Moderator", "Kontributor", "Penguji", "Donatur", "Perayaan").forEach { badge ->
                        T((if (owned.contains("\"$badge\"")) "✓ " else "+ ") + badge, 12, if (owned.contains("\"$badge\"")) Orange else Muted, m = Modifier.tap { run("/admin/badge", JSONObject().put("id", id).put("badge", badge)) })
                    }
                }
            }
        }
    }
}

// Kartu berkelompok selebar layar, ala Pengaturan iPhone
@Composable
private fun Card(title: String, content: @Composable ColumnScope.() -> Unit) {
    T(title.uppercase(), 12, Muted, m = Modifier.fillMaxWidth().padding(start = 16.dp, top = 20.dp, bottom = 6.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Muted.copy(alpha = .25f)), Arrangement.spacedBy(1.dp), content = content)
}

@Composable
private fun CardButton(label: String, color: Color = Orange, onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth().background(Panel).tap(onClick).padding(14.dp), Alignment.Center) { T(label, 16, color) }

@Composable
private fun FormRow(label: String, value: String, hint: String, lines: Int = 1, change: (String) -> Unit) =
    Row(Modifier.fillMaxWidth().background(Panel).padding(16.dp, 13.dp)) {
        T(label, 15, m = Modifier.width(64.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) T(hint, 15, Muted)
            BasicTextField(value, change, Modifier.fillMaxWidth(), singleLine = lines == 1, maxLines = lines,
                textStyle = TextStyle(color = Fg, fontSize = 15.sp, lineHeight = 22.sp), cursorBrush = SolidColor(Orange))
        }
    }

@Composable
private fun ProfileName(u: JSONObject) {
    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        T(u.optString("name"), 24, bold = true)
        if (u.optBoolean("verified")) Ic(Icons.Outlined.Verified, Color(0xFF3B9EFF), 20, Modifier.padding(start = 6.dp))
    }
    Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { NameBadge(u) }
}

@Composable
private fun Stats(u: JSONObject) =
    Row(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel).padding(vertical = 12.dp)) {
        listOf("messages" to "Pesan", "followers" to "Pengikut", "following" to "Mengikuti").forEach { (field, label) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { T("${u.optInt(field)}", 19, bold = true); T(label, 12, Muted) }
        }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Badges(u: JSONObject) {
    val list = u.optJSONArray("badges") ?: return
    if (list.length() == 0) return
    Card("Badge") {
        FlowRow(Modifier.fillMaxWidth().background(Panel).padding(12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            for (i in 0 until list.length()) {
                val badge = list.getString(i)
                val (icon, color) = badgeStyle[badge] ?: (Icons.Outlined.Star to 0xFFFFCC33)
                Row(Modifier.clip(CircleShape).background(Color(color).copy(alpha = .16f)).padding(10.dp, 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ic(icon, Color(color), 14)
                    T(badge, 12, Color(color), true, Modifier.padding(start = 5.dp))
                }
            }
        }
    }
}

// Profil pengguna lain
@Composable
internal fun UserProfile(id: String, close: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var u by remember { mutableStateOf<JSONObject?>(null) }
    var version by remember { mutableIntStateOf(0) }
    var reporting by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()
    fun send(path: String, body: JSONObject, done: () -> Unit) {
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { Api.call(ctx, path, body) } }.onSuccess { done() }.onFailure { toast(it.message ?: "Gagal") }
        }
    }
    LaunchedEffect(version) {
        withContext(Dispatchers.IO) { runCatching { JSONObject(Api.call(ctx, "/user?id=" + android.net.Uri.encode(id))) } }
            .onSuccess { u = it }.onFailure { toast(it.message ?: "Gagal") }
    }
    Screen("Profil", close) {
        val p = u
        if (p == null) T("Memuat...", color = Muted)
        else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(p, p.optString("id"), 96, Modifier.padding(top = 8.dp))
            ProfileName(p)
            if (p.optString("status").isNotEmpty()) T(p.optString("status"), 13, Muted, center = true)
            LinkRow(links(p))
            Stats(p)
            if (p.optString("bio").isNotEmpty()) Card("Bio") { T(p.optString("bio"), 14, m = Modifier.fillMaxWidth().background(Panel).padding(16.dp)) }
            Badges(p)
            if (!p.optBoolean("self")) {
                Pill(if (p.optBoolean("followed")) "Berhenti mengikuti" else "Ikuti", Modifier.fillMaxWidth().padding(top = 18.dp), !p.optBoolean("followed")) {
                    send("/follow", JSONObject().put("id", id)) { version++ }
                }
                T("Laporkan ke admin", 14, Color(0xFFFF6B6B), m = Modifier.tap { reporting = !reporting }.padding(16.dp))
                if (reporting) {
                    Input(reason, "Alasan laporan") { reason = it.take(500) }
                    Pill("Kirim laporan", Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        if (reason.isNotBlank()) send("/ticket", JSONObject().put("text", reason).put("target", id)) { toast("Terkirim ke admin"); reporting = false; reason = "" }
                    }
                }
            }
        }
    }
}

internal val badgeStyle = mapOf(
    "Perayaan" to (Icons.Outlined.Cake to 0xFFEC4899),
    "Limited Edition" to (Icons.Outlined.WorkspacePremium to 0xFFFFC83D),
    "Terverifikasi" to (Icons.Outlined.Verified to 0xFF3B9EFF), "Moderator" to (Icons.Outlined.Shield to 0xFF34D17A),
    "Kontributor" to (Icons.Outlined.Code to 0xFFB07CFF), "Penguji" to (Icons.Outlined.BugReport to 0xFF2DD4BF),
    "Donatur" to (Icons.Outlined.Favorite to 0xFFFF6FB5), "Pendatang Baru" to (Icons.Outlined.Spa to 0xFF9AE66E),
    "Anggota Lama" to (Icons.Outlined.Star to 0xFFFFCC33), "Aktif Ngobrol" to (Icons.Outlined.Forum to 0xFFFF7A00),
    "Legenda" to (Icons.Outlined.EmojiEvents to 0xFFFFB020), "Populer" to (Icons.Outlined.Whatshot to 0xFFFF5A5F))

@Composable
internal fun Avatar(u: JSONObject, id: String, size: Int, m: Modifier = Modifier, path: String = "avatar") =
    Box(m.size(size.dp).clip(CircleShape).background(Orange), Alignment.Center) {
        T(u.optString("name").take(1).uppercase(), size * 2 / 5, Color.White, true)
        val v = u.optInt("avatar_v")
        if (v > 0) AsyncImage("${Api.base}/$path?id=${android.net.Uri.encode(id)}&v=$v", null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }

// Potong tengah dan kecilkan menjadi JPEG 192 px
internal fun shrink(c: Context, uri: android.net.Uri): String {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    c.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
    val options = BitmapFactory.Options().apply { inSampleSize = (minOf(bounds.outWidth, bounds.outHeight) / 384).coerceAtLeast(1) }
    val full = c.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, options) }!!
    val side = minOf(full.width, full.height)
    val square = Bitmap.createBitmap(full, (full.width - side) / 2, (full.height - side) / 2, side, side)
    val out = java.io.ByteArrayOutputStream()
    Bitmap.createScaledBitmap(square, 192, 192, true).compress(Bitmap.CompressFormat.JPEG, 80, out)
    return android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
}

// Peringatan muncul di layar mana pun, diperiksa tiap 15 detik
@Composable
fun Warnings() {
    val ctx = LocalContext.current.applicationContext
    var warning by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            val prefs = ctx.getSharedPreferences("vycode", 0)
            prefs.getString("pendingWarning", null)?.let { warning = it; prefs.edit().remove("pendingWarning").apply() }
            if (warning.isEmpty() && Secure.get(ctx, "session").isNotEmpty()) {
                val list = withContext(Dispatchers.IO) { runCatching { JSONArray(Api.call(ctx, "/notices", JSONObject())) }.getOrNull() }
                if (list != null && list.length() > 0) warning = (0 until list.length()).joinToString("\n\n") { list.getString(it) }
            }
            delay(15000)
        }
    }
    if (warning.isNotEmpty()) AlertDialog(onDismissRequest = {}, containerColor = Panel,
        title = { T("⚠️ Peringatan", 17, bold = true) }, text = { T(warning) },
        confirmButton = { T("Saya mengerti", color = Orange, bold = true, m = Modifier.tap { warning = "" }.padding(12.dp)) })
}

// Badge pilihan pengguna yang tampil di samping nama
@Composable
internal fun NameBadge(u: JSONObject) {
    if (u.optBoolean("limited")) Row(Modifier.padding(start = 5.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFFFFC83D)).padding(5.dp, 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Ic(Icons.Outlined.WorkspacePremium, Color.Black, 12)
        T("LIMITED", 9, Color.Black, true, Modifier.padding(start = 2.dp))
    }
    badgeStyle[u.optString("title")]?.let { (icon, color) -> Ic(icon, Color(color), 16, Modifier.padding(start = 4.dp)) }
    val club = u.optString("club")
    if (club.isNotEmpty()) Row(Modifier.padding(start = 5.dp).clip(RoundedCornerShape(6.dp)).background(Orange.copy(alpha = .16f)).padding(6.dp, 1.dp), verticalAlignment = Alignment.CenterVertically) {
        T(club, 10, Orange, true)
        if (u.optBoolean("club_verified")) Ic(Icons.Outlined.Verified, Color(0xFF3B9EFF), 12, Modifier.padding(start = 3.dp))
    }
}

// Segmented control ala iOS
@Composable
private fun Segmented(options: List<String>, selected: Int, select: (Int) -> Unit) =
    Row(Modifier.padding(vertical = 10.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Muted.copy(alpha = .22f)).padding(2.dp)) {
        options.forEachIndexed { i, label ->
            Box(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (i == selected) Panel else Color.Transparent).tap { select(i) }.padding(vertical = 7.dp), Alignment.Center) {
                T(label, 13, bold = i == selected)
            }
        }
    }
