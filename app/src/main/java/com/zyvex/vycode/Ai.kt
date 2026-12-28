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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

data class Provider(val name: String, val kind: String, val url: String, val model: String)

// Daftar diambil dari repo Cakra
val providers = listOf(
    Provider("Anthropic", "anthropic", "https://api.anthropic.com", "claude-sonnet-5-5"),
    Provider("OpenAI", "openai", "https://api.openai.com/v1", "gpt-4o"),
    Provider("Google Gemini", "openai", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.0-flash"),
    Provider("OpenRouter", "openai", "https://openrouter.ai/api/v1", "openai/gpt-4o"),
    Provider("DeepSeek", "openai", "https://api.deepseek.com/v1", "deepseek-chat"),
    Provider("Groq", "openai", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
    Provider("xAI (Grok)", "openai", "https://api.x.ai/v1", "grok-3"),
    Provider("Mistral AI", "openai", "https://api.mistral.ai/v1", "mistral-large-latest"),
    Provider("Together AI", "openai", "https://api.together.xyz/v1", "meta-llama/Llama-3.3-70B-Instruct-Turbo"),
    Provider("Fireworks AI", "openai", "https://api.fireworks.ai/inference/v1", "accounts/fireworks/models/llama-v3p3-70b-instruct"),
    Provider("Cerebras", "openai", "https://api.cerebras.ai/v1", "llama-3.3-70b"),
    Provider("Moonshot (Kimi)", "openai", "https://api.moonshot.ai/v1", "kimi-k2-0905-preview"),
    Provider("Z.AI (GLM)", "openai", "https://api.z.ai/api/paas/v4", "glm-4.6"),
    Provider("Alibaba Qwen (DashScope)", "openai", "https://dashscope-intl.aliyuncs.com/compatible-mode/v1", "qwen-plus"),
    Provider("SiliconFlow", "openai", "https://api.siliconflow.com/v1", "Qwen/Qwen2.5-72B-Instruct"),
    Provider("NVIDIA NIM", "openai", "https://integrate.api.nvidia.com/v1", "meta/llama-3.3-70b-instruct"),
    Provider("Hugging Face", "openai", "https://router.huggingface.co/v1", "meta-llama/Llama-3.3-70B-Instruct"),
    Provider("GitHub Models", "openai", "https://models.github.ai/inference", "openai/gpt-4o"),
    Provider("DeepInfra", "openai", "https://api.deepinfra.com/v1/openai", "meta-llama/Llama-3.3-70B-Instruct"),
    Provider("Hyperbolic", "openai", "https://api.hyperbolic.xyz/v1", "meta-llama/Llama-3.3-70B-Instruct"),
    Provider("Ollama (lokal)", "openai", "http://localhost:11434/v1", "llama3.1"),
    Provider("LM Studio (lokal)", "openai", "http://localhost:1234/v1", "local-model"),
    Provider("llama.cpp / vLLM (lokal)", "openai", "http://localhost:8080/v1", "local"),
    Provider("Custom (kompatibel OpenAI)", "openai", "", ""))

object Cakra {
    val chat = mutableStateListOf<Pair<String, String>>()
    var busy by mutableStateOf(false)
    var ask by mutableStateOf<String?>(null)
    var models by mutableStateOf(listOf<String>())
    private val answer = LinkedBlockingQueue<Boolean>()
    private val main = Handler(Looper.getMainLooper())
    private var proc: Process? = null
    private var folder: File? = null
    private var store: File? = null
    private var history = JSONArray()
    private var kind = ""

    fun load(ctx: Context) {
        if (store != null) return
        store = File(ctx.filesDir, "chat.json")
        runCatching {
            val o = JSONObject(store!!.readText())
            history = o.getJSONArray("messages")
            kind = o.optString("kind")
            val saved = o.getJSONArray("chat")
            for (i in 0 until saved.length()) saved.getJSONArray(i).let { chat.add(it.getString(0) to it.getString(1)) }
        }
    }

    private fun persist() {
        runCatching {
            val saved = JSONArray()
            chat.takeLast(200).forEach { saved.put(JSONArray().put(it.first).put(it.second)) }
            store?.writeText(JSONObject().put("chat", saved).put("messages", history).put("kind", kind).toString())
        }
    }

    fun clear() {
        stop()
        chat.clear()
        history = JSONArray()
        persist()
    }

    private fun add(role: String, text: String) { main.post { chat.add(role to text.take(4000)); persist() } }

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
            "history" -> main.post { history = params.optJSONArray("messages") ?: JSONArray(); persist() }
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
                val (name, kind, base) = providers[provider]
                val url = base.ifEmpty { ctx.getSharedPreferences("vycode", 0).getString("customUrl", "") ?: "" }
                write(p, message("provider.set", JSONObject().put("id", name).put("kind", kind).put("base_url", url).put("api_key", key).put("model", model)))
                // Format pesan tiap protokol berbeda, jadi konteks hanya dipulihkan bila sama
                if (text != null && this.kind == kind && history.length() > 0) write(p, message("session.restore", JSONObject().put("messages", history)))
                if (text != null) this.kind = kind
                if (text == null) write(p, message("models.list", JSONObject()))
                else write(p, message("session.send", JSONObject().put("text", text).put("mode", "build")))
            } catch (e: Exception) {
                add("error", e.message ?: "gagal")
                main.post { busy = false }
            }
        }
    }
}

private fun selected(c: Context): Int {
    val name = c.getSharedPreferences("vycode", 0).getString("providerName", null)
    return providers.indexOfFirst { it.name == name }.coerceAtLeast(0)
}

fun fixWithAi(c: Context, root: File, folder: File, prompt: String): Boolean {
    val ctx = c.applicationContext
    val prefs = ctx.getSharedPreferences("vycode", 0)
    val index = selected(ctx)
    val p = providers[index]
    val key = Secure.get(ctx, "key_${p.name}")
    val model = prefs.getString("model_${p.name}", p.model) ?: p.model
    val local = p.url.startsWith("http://localhost") || p.url.startsWith("http://127.")
    if (!File(ctx.filesDir, "alpine/.siap").exists() || model.isEmpty() || (key.isEmpty() && !local) || Cakra.busy) return false
    Cakra.load(ctx)
    val guest = if (folder.path.startsWith(root.path)) "/root/projects" + folder.path.removePrefix(root.path) else "/root/hp" + folder.path.removePrefix("/storage/emulated/0")
    Cakra.request(ctx, root, folder, guest, index, key, model, prompt)
    return true
}

@Composable
private fun Field(value: String, hint: String, secret: Boolean = false, m: Modifier = Modifier.fillMaxWidth(), change: (String) -> Unit) =
    OutlinedTextField(value, change, m, textStyle = TextStyle(color = Fg), placeholder = { T(hint, 13, Muted) }, maxLines = 4, singleLine = secret,
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None)

@Composable
fun AiSettings() {
    val ctx = LocalContext.current.applicationContext
    val prefs = remember { ctx.getSharedPreferences("vycode", 0) }
    var agent by remember { mutableIntStateOf(prefs.getInt("agent", 0)) }
    var provider by remember { mutableIntStateOf(selected(ctx)) }
    val p = providers[provider]
    var key by remember(provider) { mutableStateOf(Secure.get(ctx, "key_${p.name}")) }
    var model by remember(provider) { mutableStateOf(prefs.getString("model_${p.name}", p.model) ?: p.model) }
    var url by remember { mutableStateOf(prefs.getString("customUrl", "") ?: "") }
    fun put(k: String, v: String) = prefs.edit().putString(k, v.trim()).apply()
    Dropdown("Asisten", listOf("Cakra", "Karsa ⚠️"), agent) { agent = it; prefs.edit().putInt("agent", it).apply() }
    if (agent == 1) T("⚠️ Masih dalam perbaikan", 13, Orange, m = Modifier.fillMaxWidth().background(Panel).padding(16.dp, 12.dp))
    else {
        Dropdown("Provider", providers.map { it.name }, provider) { i ->
            provider = i; put("providerName", providers[i].name); Cakra.models = emptyList(); Cakra.stop()
        }
        Column(Modifier.fillMaxWidth().background(Panel).padding(16.dp, 10.dp), Arrangement.spacedBy(10.dp)) {
            if (p.url.isEmpty()) Field(url, "Base URL, contoh https://server/v1") { url = it; put("customUrl", it) }
            Field(key, "API key", true) { key = it; Secure.put(ctx, "key_${p.name}", it); Cakra.stop() }
            Field(model, "Nama model") { model = it; put("model_${p.name}", it) }
            val root = File(ctx.filesDir, "projects")
            if (File(ctx.filesDir, "alpine/.siap").exists()) T("Muat daftar model", color = Orange, m = Modifier.tap {
                Cakra.models = emptyList()
                Cakra.request(ctx, root.canonicalFile, root.canonicalFile, "/root/projects", provider, key.trim(), "", null)
            })
            if (Cakra.models.isNotEmpty()) Dropdown("Pilih model", Cakra.models.take(100), Cakra.models.indexOf(model)) { i ->
                model = Cakra.models[i]; put("model_${p.name}", model)
            }
            Cakra.chat.lastOrNull { it.first == "error" }?.let { T(it.second, 12, Color(0xFFFF6B6B)) }
        }
    }
}

@Composable
fun AiScreen(root: File, dir: File) {
    val ctx = LocalContext.current.applicationContext
    val prefs = remember { ctx.getSharedPreferences("vycode", 0) }
    val agent = prefs.getInt("agent", 0)
    val provider = selected(ctx)
    val p = providers[provider]
    val key = Secure.get(ctx, "key_${p.name}")
    val model = prefs.getString("model_${p.name}", p.model) ?: p.model
    val local = p.url.startsWith("http://localhost") || p.url.startsWith("http://127.")
    var input by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { Cakra.load(ctx) }
    val guest = if (dir.path.startsWith(root.path)) "/root/projects" + dir.path.removePrefix(root.path) else "/root/hp" + dir.path.removePrefix("/storage/emulated/0")
    Column(Modifier.fillMaxSize()) {
        T(if (agent == 0) "Cakra" else "Karsa", 18, bold = true, m = Modifier.padding(16.dp, 10.dp))
        if (agent == 1) Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            T("⚠️ Masih dalam perbaikan", 16, Orange, true)
            T("Pilih Cakra di Pengaturan.", 13, Muted, m = Modifier.padding(top = 8.dp))
        } else if (!File(ctx.filesDir, "alpine/.siap").exists()) Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center) {
            T(if (Shell.busy) "Menyiapkan, butuh beberapa menit..." else "AI butuh disiapkan sekali.", color = Muted)
            if (!Shell.busy) Pill("Siapkan", Modifier.fillMaxWidth().padding(top = 16.dp)) { Shell.start(ctx, root) }
        } else {
            Row(Modifier.padding(16.dp, 4.dp), Arrangement.spacedBy(20.dp)) {
                T("${p.name} · $model\nProyek: ${dir.name}", 11, Muted, m = Modifier.weight(1f))
                T("Chat baru", 12, Orange, m = Modifier.tap { Cakra.clear() })
            }
            val scroll = rememberScrollState()
            LaunchedEffect(Cakra.chat.size, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(12.dp), Arrangement.spacedBy(8.dp)) {
                if ((key.isEmpty() && !local) || model.isEmpty()) T("Isi provider, API key, dan model di Pengaturan > Asisten AI.", color = Muted)
                else if (Cakra.chat.isEmpty()) T("Tanya apa saja tentang proyek ini.", color = Muted)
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
                    else if (input.isNotBlank() && (key.isNotEmpty() || local) && model.isNotEmpty()) { Cakra.request(ctx, root, dir, guest, provider, key, model, input.trim()); input = "" }
                }.padding(14.dp))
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
