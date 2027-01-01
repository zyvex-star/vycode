package com.zyvex.vycode

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import java.io.File
import java.net.URL
import kotlin.concurrent.thread

private const val ROOTFS = "https://dl-cdn.alpinelinux.org/alpine/v3.22/releases/aarch64/alpine-minirootfs-3.22.8-aarch64.tar.gz"
private const val PATHS = "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
private val VYD = """#!/bin/sh
c="${'$'}1"; [ ${'$'}# -gt 0 ] && shift
case "${'$'}c" in
  i|install) apk add "${'$'}@" ;;
  rm|remove) apk del "${'$'}@" ;;
  s|search) apk search "${'$'}@" ;;
  up|update) apk update && apk upgrade ;;
  ls|list) apk info ;;
  *) echo "vyd i <paket> | vyd rm <paket> | vyd s <nama> | vyd up | vyd ls" ;;
esac
"""

// Sesi disimpan di luar layar supaya tetap hidup saat pindah tab
object Shell {
    private val history = ArrayDeque<ByteArray>()
    var sink: ((ByteArray) -> Unit)? = null
    private var cols = 80
    private var rows = 24
    var running by mutableStateOf(false)
    var busy by mutableStateOf(false)
    private var proc: Process? = null
    private val main = Handler(Looper.getMainLooper())

    private fun emit(b: ByteArray) {
        main.post {
            history.addLast(b)
            var total = history.sumOf { it.size }
            while (total > 200_000 && history.size > 1) total -= history.removeFirst().size
            sink?.invoke(b)
        }
    }
    private fun print(s: String) = emit(s.replace("\n", "\r\n").toByteArray())
    fun attach(out: (ByteArray) -> Unit) { history.forEach(out); sink = out }
    fun clear() { history.clear() }
    fun tail() = history.joinToString("") { String(it) }.replace(Regex("\u001B\\[[0-9;?]*[A-Za-z]"), "").takeLast(2500).trim()

    fun resize(ctx: Context, c: Int, r: Int) {
        if (c == cols && r == rows) return
        cols = c; rows = r
        val fs = File(ctx.filesDir, "alpine")
        val tty = File(fs, "tmp/tty")
        if (running && tty.exists()) thread {
            runCatching { proot(ctx, listOf("-r", fs.path, "-b", "/dev", "/bin/stty", "-F", tty.readText().trim(), "cols", "$c", "rows", "$r")).waitFor() }
        }
    }

    private fun proot(ctx: Context, args: List<String>): Process {
        val bin = File(ctx.filesDir, "bin").apply { mkdirs() }
        listOf("proot", "loader", "loader32").forEach { n ->
            val f = File(bin, n)
            if (!f.exists()) ctx.assets.open("proot/$n").use { i -> f.outputStream().use { i.copyTo(it) } }
            f.setExecutable(true)
        }
        return ProcessBuilder(listOf("$bin/proot") + args).redirectErrorStream(true).apply {
            environment()["PROOT_LOADER"] = "$bin/loader"
            environment()["PROOT_LOADER_32"] = "$bin/loader32"
            environment()["PROOT_TMP_DIR"] = ctx.cacheDir.path
        }.start()
    }

    private fun install(ctx: Context, fs: File) {
        if (File(fs, ".siap").exists()) return
        File(ctx.filesDir, "ubuntu").let { if (it.exists()) proot(ctx, listOf("/system/bin/rm", "-rf", it.path)).waitFor() }
        fs.deleteRecursively()
        fs.mkdirs()
        val tar = File(ctx.cacheDir, "base.tar.gz")
        print("Menyiapkan terminal (sekali saja, butuh internet)...\n")
        URL(ROOTFS).openStream().use { i -> tar.outputStream().use { i.copyTo(it) } }
        val x = proot(ctx, listOf("--link2symlink", "/system/bin/tar", "-xzf", tar.path, "-C", fs.path))
        x.inputStream.bufferedReader().readText()
        x.waitFor()
        tar.delete()
        check(File(fs, "bin/busybox").exists()) { "Ekstrak gagal" }
        File(fs, "etc/resolv.conf").apply { delete(); writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n") }
        File(fs, "usr/local/bin").mkdirs()
        File(fs, "usr/local/bin/vyd").apply { writeText(VYD); setExecutable(true) }
        print("Memasang Node.js dan npm...\n")
        val p = proot(ctx, listOf("--kill-on-exit", "--link2symlink", "-0", "-r", fs.path, "-b", "/dev", "-b", "/proc", "-b", "/sys",
            "/usr/bin/env", "-i", "HOME=/root", PATHS, "/bin/sh", "-c", "apk update && apk add nodejs npm util-linux-misc"))
        p.inputStream.bufferedReader().forEachLine { print(it + "\n") }
        check(p.waitFor() == 0) { "Pemasangan gagal. Cek internet lalu ketuk Mulai." }
        File(fs, ".siap").createNewFile()
    }

    fun start(ctx: Context, projects: File) {
        if (busy || running) return
        busy = true
        thread {
            try {
                check(android.os.Build.SUPPORTED_ABIS.first() == "arm64-v8a") { "HP ini bukan arm64, belum didukung." }
                val fs = File(ctx.filesDir, "alpine")
                install(ctx, fs)
                File(fs, "root/projects").mkdirs()
                File(fs, "root/hp").mkdirs()
                File(fs, "usr/local/bin").mkdirs()
                mapOf("vyd" to VYD, "cakra" to agent("cakra", "curl python3 git"), "karsa" to agent("karsa", "curl python3 git gcompat libgcc"))
                    .forEach { (name, text) -> File(fs, "usr/local/bin/$name").apply { writeText(text); setExecutable(true) } }
                val p = proot(ctx, listOf("--kill-on-exit", "--link2symlink", "-0", "-r", fs.path, "-b", "/dev", "-b", "/proc", "-b", "/sys",
                    "-b", "${projects.path}:/root/projects", "-b", "/storage/emulated/0:/root/hp", "-w", "/root/projects", "/usr/bin/env", "-i", "HOME=/root/projects", "LANG=C.UTF-8", "npm_config_cache=/root/.npm", "GIT_CONFIG_GLOBAL=/root/.gitconfig", "HISTFILE=/root/.ash_history",
                    "TERM=xterm-256color", "COLORTERM=truecolor", "PS1=vycode:\\w \\$ ",
                    PATHS, "/usr/bin/script", "-qfc", "stty cols $cols rows $rows; tty > /tmp/tty; exec /bin/sh -i", "/dev/null"))
                proc = p
                main.post { running = true; busy = false }
                val keep = android.content.Intent(ctx, TerminalService::class.java)
                runCatching { if (android.os.Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(keep) else ctx.startService(keep) }
                print("Vycode Terminal siap. Ketik help.\n")
                val input = p.inputStream
                val buf = ByteArray(4096)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    emit(buf.copyOf(n))
                }
                print("Sesi selesai.\n")
            } catch (e: Exception) {
                print("Error: ${e.message}\n")
            } finally {
                main.post { running = false; busy = false; ctx.stopService(android.content.Intent(ctx, TerminalService::class.java)) }
            }
        }
    }

    fun send(cmd: String) = write("$cmd\r")

    fun write(text: String) {
        thread { runCatching { proc?.outputStream?.run { write(text.toByteArray()); flush() } } }
    }

    fun launch(ctx: Context, projects: File, cwd: String, cmd: List<String>): Process {
        val fs = File(ctx.filesDir, "alpine")
        return proot(ctx, listOf("--kill-on-exit", "--link2symlink", "-0", "-r", fs.path, "-b", "/dev", "-b", "/proc", "-b", "/sys",
            "-b", "${projects.path}:/root/projects", "-b", "/storage/emulated/0:/root/hp", "-w", cwd, "/usr/bin/env", "-i", "HOME=/root", PATHS) + cmd)
    }

    fun stop() { proc?.destroy() }
}

// Dipasang otomatis saat pertama kali dipanggil
private fun agent(name: String, deps: String) = """#!/bin/sh
B=/root/.local/bin/$name
if [ ! -x "${'$'}B" ]; then
  echo "Memasang $name..."
  apk add $deps || exit 1
  curl -fsSL https://raw.githubusercontent.com/zyvex-star/$name/main/install.sh -o /tmp/$name.sh || exit 1
  ${name.uppercase()}_INSTALL_DIR=/root/.local/bin sh /tmp/$name.sh || exit 1
fi
exec "${'$'}B" "${'$'}@"
"""

class Bridge2(private val ctx: Context, private val web: android.webkit.WebView, private val projects: File, private val font: Int) {
    private val main = Handler(Looper.getMainLooper())
    @android.webkit.JavascriptInterface fun size() = font
    @android.webkit.JavascriptInterface fun options() = org.json.JSONObject().put("blink", Options.blink).put("scrollback", Options.scrollback).put("keys", Options.termKeys).toString()
    @android.webkit.JavascriptInterface fun input(s: String) = Shell.write(s)
    @android.webkit.JavascriptInterface fun resize(c: Int, r: Int) { main.post { Shell.resize(ctx, c, r) } }
    @android.webkit.JavascriptInterface fun ready(c: Int, r: Int) {
        main.post {
            Shell.resize(ctx, c, r)
            Shell.attach { web.evaluateJavascript("out('${android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP)}')", null) }
            Shell.start(ctx, projects)
        }
    }
    @android.webkit.JavascriptInterface fun clipboard(): String =
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: ""
}

// Keyboard tanpa saran kata agar ketikan tidak dobel
class TermView(c: Context) : android.webkit.WebView(c) {
    override fun onCreateInputConnection(info: android.view.inputmethod.EditorInfo): android.view.inputmethod.InputConnection? {
        val connection = super.onCreateInputConnection(info)
        info.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        return connection
    }
}

@Composable
fun VyTerminal(projects: File, size: Int) {
    val ctx = LocalContext.current.applicationContext
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.padding(16.dp, 10.dp), Arrangement.spacedBy(20.dp)) {
            T("Terminal", 16, Color.White, true, Modifier.weight(1f))
            T("Fix AI", color = Orange, m = Modifier.tap { fixRequest?.invoke("Output terminal:\n" + Shell.tail()) })
            T(if (Shell.busy) "Menyiapkan..." else if (Shell.running) "Stop" else "Mulai", color = Muted,
                m = Modifier.tap { if (Shell.running) Shell.stop() else Shell.start(ctx, projects) })
        }
        androidx.compose.ui.viewinterop.AndroidView({ c ->
            TermView(c).apply {
                layoutParams = android.view.ViewGroup.LayoutParams(-1, -1)
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.javaScriptEnabled = true
                settings.allowFileAccess = true
                addJavascriptInterface(Bridge2(ctx, this, projects, size), "App")
                loadUrl("file:///android_asset/term.html")
            }
        }, Modifier.fillMaxWidth().weight(1f), onRelease = { Shell.sink = null; it.destroy() })
    }
}

@Composable
fun LocalPreview(back: () -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("vycode", 0)
    var address by remember { mutableStateOf(prefs.getString("url", null) ?: "localhost:5173") }
    var web by remember { mutableStateOf<android.webkit.WebView?>(null) }
    fun open() {
        val url = address.trim().let { if ("://" in it) it else "http://$it" }
        prefs.edit().putString("url", address.trim()).apply()
        web?.loadUrl(url)
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
            T("‹", 24, Orange, m = Modifier.tap(back).padding(end = 14.dp))
            BasicTextField(address, { address = it }, Modifier.weight(1f).background(Panel).padding(10.dp), singleLine = true,
                textStyle = TextStyle(color = Fg, fontSize = 14.sp), cursorBrush = SolidColor(Orange),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onGo = { open() }))
            T("↻", 22, Orange, m = Modifier.tap { open() }.padding(start = 14.dp))
        }
        androidx.compose.ui.viewinterop.AndroidView({ c ->
            android.webkit.WebView(c).apply {
                layoutParams = android.view.ViewGroup.LayoutParams(-1, -1)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webViewClient = android.webkit.WebViewClient()
                web = this
                open()
            }
        }, Modifier.fillMaxSize(), onRelease = { it.destroy() })
    }
}
