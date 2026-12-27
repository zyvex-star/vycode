package com.zyvex.vycode

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

// nama, jenis protokol, alamat dasar
val providers = listOf(
    Triple("Anthropic", "anthropic", "https://api.anthropic.com"),
    Triple("OpenAI", "openai", "https://api.openai.com/v1"),
    Triple("OpenRouter", "openai", "https://openrouter.ai/api/v1"),
    Triple("Gemini", "openai", "https://generativelanguage.googleapis.com/v1beta/openai"),
    Triple("Groq", "openai", "https://api.groq.com/openai/v1"))

object Cakra {
    val chat = mutableStateListOf<Pair<String, String>>()
    var busy by mutableStateOf(false)
    var ask by mutableStateOf<String?>(null)
    var models by mutableStateOf(listOf<String>())
    private val answer = LinkedBlockingQueue<Boolean>()
    private val main = Handler(Looper.getMainLooper())
    private var proc: Process? = null
    private var folder: File? = null

    private fun add(role: String, text: String) { main.post { chat.add(role to text.take(4000)) } }

    fun reply(ok: Boolean) { ask = null; answer.offer(ok) }

    fun stop() {
        val old = proc
        proc = null
        old?.destroy()
        if (ask != null) reply(false)
        busy = false
    }

    private fun write(p: Process, o: JSONObject) = synchronized(this) {
        p.outputStream.write((o.toString() + "\n").toByteArray())
        p.outputStream.flush()
    }

    private fun message(method: String, params: JSONObject) = JSONObject().put("jsonrpc", "2.0").put("id", method).put("method", method).put("params", params)

    private fun connect(ctx: Context, root: File, host: File, guest: String): Process {
        proc?.let { if (folder == host) return it
            proc = null
            it.destroy() }
        val target = File(ctx.filesDir, "alpine/opt/cakra_agent")
        fun copy(path: String, to: File) {
            val list = ctx.assets.list(path).orEmpty()
            if (list.isEmpty()) ctx.assets.open(path).use { i -> to.outputStream().use { i.copyTo(it) } }
            else { to.mkdirs(); list.forEach { copy("$path/$it", File(to, it)) } }
        }
        target.parentFile!!.mkdirs()
        copy("cakra_agent", target)
        val p = Shell.launch(ctx, root, guest, listOf("/bin/sh", "-c",
            "command -v python3 >/dev/null || apk add python3 >&2; PYTHONPATH=/opt CAKRA_CWD=\"\$PWD\" exec python3 -u -m cakra_agent"))
        proc = p
        folder = host
        thread {
            var last = ""
            runCatching { p.inputStream.bufferedReader().forEachLine { line ->
                if (line.startsWith("{")) { handle(ctx, root, p, JSONObject(line), host, guest) } else { last = line }
            } }
            if (proc === p) {
                proc = null
                add("error", "Cakra berhenti. $last")
                main.post { busy = false }
            }
        }
        return p
    }

    private fun handle(ctx: Context, root: File, p: Process, m: JSONObject, host: File, guest: String) {
        val params = m.optJSONObject("params") ?: JSONObject()
        when (m.optString("method")) {
            "stream.delta" -> add("ai", params.optString("text"))
            "error" -> add("error", params.optString("message"))
            "session.done" -> main.post { busy = false }
            "tool.call" -> {
                val result = runCatching { tool(ctx, root, params.optString("name"), params.getJSONObject("args"), host, guest) }
                write(p, JSONObject().put("jsonrpc", "2.0").put("id", m.get("id")).put("result",
                    JSONObject().put("ok", result.isSuccess).put("output", result.getOrElse { it.message ?: "gagal" })))
            }
            "" -> m.optJSONObject("result")?.let { r ->
                val list = r.optJSONArray("models")
                if (list == null) add("error", r.optString("error", "Daftar model kosong"))
                else main.post { models = (0 until list.length()).map { (list.get(it) as? JSONObject)?.optString("id") ?: list.getString(it) } }
            }
        }
    }

    // Setiap perubahan file dan perintah harus disetujui pengguna
    private fun approve(what: String) {
        answer.clear()
        main.post { ask = what }
        check(answer.take()) { "Ditolak pengguna" }
    }

    private fun tool(ctx: Context, root: File, name: String, a: JSONObject, host: File, guest: String): String {
        add("tool", "$name  ${a.optString("path", a.optString("command"))}")
        if (name == "bash") {
            val cmd = a.getString("command")
            approve("Jalankan perintah?\n\n$cmd")
            val p = Shell.launch(ctx, root, guest, listOf("/usr/bin/timeout", "60", "/bin/sh", "-c", cmd))
            p.outputStream.close()
            return p.inputStream.bufferedReader().useLines { it.take(400).joinToString("\n") }.also { p.destroy() }
        }
        val f = File(host, a.getString("path").removePrefix("$guest/")).canonicalFile
        val base = host.canonicalPath
        check(f.path == base || f.path.startsWith("$base/")) { "Di luar folder proyek" }
        return when (name) {
            "read" -> if (f.isDirectory) f.list().orEmpty().joinToString("\n") else {
                check(f.length() < 1_000_000) { "File terlalu besar" }
                f.readLines().drop(a.optInt("offset", 1) - 1).take(a.optInt("limit", 600)).joinToString("\n")
            }
            "write" -> { approve("Tulis file ${f.name}?"); f.parentFile?.mkdirs(); f.writeText(a.getString("content")); "Tersimpan" }
            "edit" -> {
                val text = f.readText()
                val old = a.getString("old_string")
                val count = if (old.isEmpty()) 0 else text.split(old).size - 1
                check(count == 1 || (count > 1 && a.optBoolean("replace_all"))) { "old_string ditemukan $count kali" }
                approve("Ubah file ${f.name}?")
                f.writeText(text.replace(old, a.getString("new_string")))
                "Diubah"
            }
            else -> error("Tool tidak dikenal")
        }
    }

    fun request(ctx: Context, root: File, host: File, guest: String, provider: Int, key: String, model: String, text: String?) {
        if (text != null) { chat.add("user" to text); busy = true }
        thread {
            try {
                val p = connect(ctx, root, host, guest)
                val (name, kind, url) = providers[provider]
                write(p, message("provider.set", JSONObject().put("id", name).put("kind", kind).put("base_url", url).put("api_key", key).put("model", model)))
                if (text == null) write(p, message("models.list", JSONObject()))
                else write(p, message("session.send", JSONObject().put("text", text).put("mode", "build")))
            } catch (e: Exception) {
                add("error", e.message ?: "gagal")
                main.post { busy = false }
            }
        }
    }
}

object Karsa {
    var url by mutableStateOf<String?>(null)
    var log by mutableStateOf("")
    private var proc: Process? = null
    private val main = Handler(Looper.getMainLooper())

    fun start(ctx: Context, root: File, guest: String) {
        if (proc != null) return
        log = "Menjalankan Karsa..."
        thread {
            try {
                val p = Shell.launch(ctx, root, guest, listOf("/usr/local/bin/karsa", "run", "--port", "8787"))
                proc = p
                p.inputStream.bufferedReader().forEachLine { raw ->
                    val line = raw.replace(Regex("\u001B\\[[0-9;?]*[A-Za-z]"), "")
                    val found = Regex("http://127\\.0\\.0\\.1:\\d+/#\\w+").find(line)?.value
                    main.post { if (found != null) { url = found } else { log = (log + "\n" + line).takeLast(2000) } }
                }
            } catch (e: Exception) {
                main.post { log += "\n${e.message}" }
            }
            proc = null
            main.post { url = null }
        }
    }

    fun stop() { proc?.destroy(); proc = null; url = null }
}

@Composable
private fun Field(value: String, hint: String, secret: Boolean = false, m: Modifier = Modifier.fillMaxWidth(), change: (String) -> Unit) =
    OutlinedTextField(value, change, m, textStyle = TextStyle(color = Fg), placeholder = { T(hint, 13, Muted) }, maxLines = 4, singleLine = secret,
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None)

@Composable
fun AiScreen(root: File, dir: File) {
    val ctx = LocalContext.current.applicationContext
    val prefs = remember { ctx.getSharedPreferences("vycode", 0) }
    var agent by remember { mutableIntStateOf(prefs.getInt("agent", 0)) }
    var provider by remember { mutableIntStateOf(prefs.getInt("provider", 0)) }
    var key by remember { mutableStateOf(prefs.getString("key$provider", "") ?: "") }
    var model by remember { mutableStateOf(prefs.getString("model$provider", "") ?: "") }
    var setup by remember { mutableStateOf(key.isEmpty() || model.isEmpty()) }
    var input by remember { mutableStateOf("") }
    val guest = if (dir.path.startsWith(root.path)) "/root/projects" + dir.path.removePrefix(root.path) else "/root/hp" + dir.path.removePrefix("/storage/emulated/0")
    fun save() = prefs.edit().putInt("agent", agent).putInt("provider", provider).putString("key$provider", key.trim()).putString("model$provider", model.trim()).apply()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(16.dp, 10.dp), Arrangement.spacedBy(8.dp)) {
            listOf("Cakra", "Karsa").forEachIndexed { i, n -> Pill(n, Modifier.weight(1f), agent == i) { agent = i; save() } }
        }
        T("Proyek: ${dir.name}", 11, Muted, m = Modifier.padding(horizontal = 16.dp))
        if (!File(ctx.filesDir, "alpine/.siap").exists()) Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center) {
            T(if (Shell.busy) "Menyiapkan, butuh beberapa menit..." else "AI butuh disiapkan sekali.", color = Muted)
            if (!Shell.busy) Pill("Siapkan", Modifier.fillMaxWidth().padding(top = 16.dp)) { Shell.start(ctx, root) }
        } else if (agent == 1) {
            val url = Karsa.url
            if (url == null) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                Pill("Jalankan Karsa", Modifier.fillMaxWidth()) { Karsa.start(ctx, root, guest) }
                T(Karsa.log, 11, Muted, m = Modifier.padding(top = 12.dp), mono = true)
            } else {
                T("Hentikan Karsa", 12, Orange, m = Modifier.tap { Karsa.stop() }.padding(16.dp, 6.dp))
                androidx.compose.ui.viewinterop.AndroidView({ c ->
                    android.webkit.WebView(c).apply {
                        layoutParams = android.view.ViewGroup.LayoutParams(-1, -1)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = android.webkit.WebViewClient()
                        loadUrl(url)
                    }
                }, Modifier.fillMaxSize(), onRelease = { it.destroy() })
            }
        } else {
            Row(Modifier.padding(16.dp, 8.dp), Arrangement.spacedBy(20.dp)) {
                T(if (setup) "Tutup pengaturan" else "${providers[provider].first} · $model", 12, Orange, m = Modifier.weight(1f).tap { setup = !setup })
                T("Chat baru", 12, Muted, m = Modifier.tap { Cakra.stop(); Cakra.chat.clear() })
            }
            if (setup) Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(10.dp)) {
                T("Provider: ${providers[provider].first}  (ketuk untuk ganti)", color = Orange, m = Modifier.tap {
                    save(); provider = (provider + 1) % providers.size
                    key = prefs.getString("key$provider", "") ?: ""; model = prefs.getString("model$provider", "") ?: ""
                    Cakra.models = emptyList()
                })
                Field(key, "API key", true) { key = it }
                Field(model, "Nama model") { model = it }
                T("Muat daftar model", color = Orange, m = Modifier.tap { save(); Cakra.request(ctx, root, dir, guest, provider, key.trim(), "", null) })
                Cakra.models.filter { it.contains(model, true) || model in Cakra.models }.take(40).forEach { T(it, 13, m = Modifier.fillMaxWidth().tap { model = it }.padding(6.dp)) }
                Cakra.chat.lastOrNull { it.first == "error" }?.let { T(it.second, 12, Color(0xFFFF6B6B)) }
                Pill("Simpan", Modifier.fillMaxWidth()) { save(); Cakra.stop(); setup = key.isBlank() || model.isBlank() }
            } else {
                val scroll = rememberScrollState()
                LaunchedEffect(Cakra.chat.size, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(12.dp), Arrangement.spacedBy(8.dp)) {
                    if (Cakra.chat.isEmpty()) T("Tanya apa saja tentang proyek ini.", color = Muted)
                    Cakra.chat.forEach { (role, text) ->
                        val mine = role == "user"
                        if (role == "tool") T("⚙ $text", 11, Muted, mono = true)
                        else Box(Modifier.fillMaxWidth(), if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                            T(text, 14, if (mine) Color.Black else if (role == "error") Color(0xFFFF6B6B) else Fg,
                                m = Modifier.fillMaxWidth(if (mine) .85f else 1f).clip(RoundedCornerShape(16.dp)).background(if (mine) Orange else Panel).padding(12.dp))
                        }
                    }
                    if (Cakra.busy) T("Cakra sedang bekerja...", 12, Orange)
                }
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Field(input, "Tulis pesan", m = Modifier.weight(1f)) { input = it }
                    T(if (Cakra.busy) "■" else "➤", 24, Orange, m = Modifier.tap {
                        if (Cakra.busy) Cakra.stop()
                        else if (input.isNotBlank()) { Cakra.request(ctx, root, dir, guest, provider, key.trim(), model.trim(), input.trim()); input = "" }
                    }.padding(14.dp))
                }
            }
        }
    }
    Cakra.ask?.let { what ->
        AlertDialog(onDismissRequest = { Cakra.reply(false) }, containerColor = Panel,
            title = { T("Izinkan Cakra?", 17, bold = true) },
            text = { Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) { T(what, 13, mono = true) } },
            confirmButton = { T("Izinkan", color = Orange, bold = true, m = Modifier.tap { Cakra.reply(true) }.padding(12.dp)) },
            dismissButton = { T("Tolak", color = Muted, m = Modifier.tap { Cakra.reply(false) }.padding(12.dp)) })
    }
}
