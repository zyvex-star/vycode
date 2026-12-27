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
    var log by mutableStateOf("")
    var running by mutableStateOf(false)
    var busy by mutableStateOf(false)
    private var proc: Process? = null
    private val main = Handler(Looper.getMainLooper())

    private fun print(s: String) = main.post { log = (log + s.replace(Regex("\u001B\\[[0-9;?]*[A-Za-z]"), "").replace("\r\n", "\n").replace('\r', '\n')).takeLast(20000) }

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
                val p = proot(ctx, listOf("--kill-on-exit", "--link2symlink", "-0", "-r", fs.path, "-b", "/dev", "-b", "/proc", "-b", "/sys",
                    "-b", "${projects.path}:/root/projects", "-b", "/storage/emulated/0:/root/hp", "-w", "/root/projects", "/usr/bin/env", "-i", "HOME=/root", "LANG=C.UTF-8",
                    "TERM=dumb", "PS1=vycode:\\w\\$ ",
                    PATHS, "/usr/bin/script", "-qfc", "/bin/sh -i", "/dev/null"))
                proc = p
                main.post { running = true; busy = false }
                print("Vycode Terminal siap. Ketik help.\n")
                val reader = p.inputStream.reader()
                val buf = CharArray(4096)
                while (true) {
                    val n = reader.read(buf)
                    if (n < 0) break
                    print(String(buf, 0, n))
                }
                print("Sesi selesai.\n")
            } catch (e: Exception) {
                print("Error: ${e.message}\n")
            } finally {
                main.post { running = false; busy = false }
            }
        }
    }

    // PTY menampilkan sendiri perintah yang diketik
    fun send(cmd: String) = write("$cmd\n")

    fun interrupt() = write("\u0003")

    private fun write(s: String) {
        thread { runCatching { proc?.outputStream?.run { write(s.toByteArray()); flush() } } }
    }

    fun stop() { proc?.destroy() }
}

@Composable
fun VyTerminal(projects: File, size: Int) {
    val ctx = LocalContext.current.applicationContext
    var cmd by remember { mutableStateOf("") }
    val scroll = rememberScrollState()
    LaunchedEffect(Unit) { Shell.start(ctx, projects) }
    LaunchedEffect(Shell.log, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.padding(16.dp)) {
            T("Vycode Terminal", 16, Color.White, true, Modifier.weight(1f))
            if (Shell.running) T("Ctrl+C", color = Orange, bold = true, m = Modifier.tap { Shell.interrupt() }.padding(end = 24.dp))
            T(if (Shell.busy) "Menyiapkan..." else if (Shell.running) "Stop" else "Mulai", color = Orange,
                m = Modifier.tap { if (Shell.running) Shell.stop() else Shell.start(ctx, projects) })
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(12.dp)) { T(Shell.log, size, Color.White, mono = true) }
        Row(Modifier.padding(12.dp)) {
            T("› ", size, Color(0xFFA6E22E), mono = true)
            BasicTextField(cmd, { cmd = it }, Modifier.weight(1f), singleLine = true, enabled = Shell.running,
                textStyle = TextStyle(color = Color.White, fontSize = size.sp, fontFamily = FontFamily.Monospace), cursorBrush = SolidColor(Orange),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onSend = {
                    when (cmd.trim()) {
                        "clear" -> Shell.log = ""
                        "help" -> Shell.log += "help\nPasang paket: vyd i git\nHapus: vyd rm git | Cari: vyd s python\nTersedia: node, npm, ls, cd, cat, mkdir, rm, cp, mv\n"
                        else -> Shell.send(cmd)
                    }
                    cmd = ""
                }))
        }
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
                webViewClient = android.webkit.WebViewClient()
                web = this
                open()
            }
        }, Modifier.fillMaxSize(), onRelease = { it.destroy() })
    }
}
