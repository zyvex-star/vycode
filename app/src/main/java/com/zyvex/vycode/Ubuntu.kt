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

private const val ROOTFS = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz"

// Sesi disimpan di luar layar supaya tetap hidup saat pindah tab
object Ubuntu {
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
        fs.deleteRecursively()
        fs.mkdirs()
        val tar = File(ctx.cacheDir, "ubuntu.tar.gz")
        print("Mengunduh Ubuntu 24.04 (sekitar 29 MB)...\n")
        URL(ROOTFS).openStream().use { i -> tar.outputStream().use { i.copyTo(it) } }
        print("Mengekstrak, tunggu sebentar...\n")
        val p = proot(ctx, listOf("--link2symlink", "/system/bin/tar", "-xzf", tar.path, "-C", fs.path))
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        tar.delete()
        check(File(fs, "usr/bin/bash").exists()) { "Ekstrak gagal: ${out.takeLast(500)}" }
        File(fs, "etc/resolv.conf").apply { delete(); writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n") }
        File(fs, "etc/hosts").writeText("127.0.0.1 localhost\n")
        File(fs, "etc/apt/apt.conf.d/99vycode").writeText("APT::Sandbox::User \"root\";\n")
        File(fs, ".siap").createNewFile()
    }

    fun start(ctx: Context, projects: File) {
        if (busy || running) return
        busy = true
        thread {
            try {
                check(android.os.Build.SUPPORTED_ABIS.first() == "arm64-v8a") { "HP ini bukan arm64, belum didukung." }
                val fs = File(ctx.filesDir, "ubuntu")
                install(ctx, fs)
                File(fs, "root/projects").mkdirs()
                val p = proot(ctx, listOf("--kill-on-exit", "--link2symlink", "-0", "-r", fs.path, "-b", "/dev", "-b", "/proc", "-b", "/sys",
                    "-b", "${projects.path}:/root/projects", "-w", "/root/projects", "/usr/bin/env", "-i", "HOME=/root", "LANG=C.UTF-8",
                    "TERM=dumb",
                    "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin", "/usr/bin/script", "-qfc", "/bin/bash -i", "/dev/null"))
                proc = p
                main.post { running = true; busy = false }
                print("Ubuntu siap. Coba: apt update\n")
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
fun UbuntuTerminal(projects: File, size: Int) {
    val ctx = LocalContext.current.applicationContext
    var cmd by remember { mutableStateOf("") }
    val scroll = rememberScrollState()
    LaunchedEffect(Unit) { Ubuntu.start(ctx, projects) }
    LaunchedEffect(Ubuntu.log, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.padding(16.dp)) {
            T("Ubuntu", 16, Color.White, true, Modifier.weight(1f))
            if (Ubuntu.running) T("Ctrl+C", color = Orange, bold = true, m = Modifier.tap { Ubuntu.interrupt() }.padding(end = 24.dp))
            T(if (Ubuntu.busy) "Menyiapkan..." else if (Ubuntu.running) "Stop" else "Mulai", color = Orange,
                m = Modifier.tap { if (Ubuntu.running) Ubuntu.stop() else Ubuntu.start(ctx, projects) })
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(12.dp)) { T(Ubuntu.log, size, Color.White, mono = true) }
        Row(Modifier.padding(12.dp)) {
            T("› ", size, Color(0xFFA6E22E), mono = true)
            BasicTextField(cmd, { cmd = it }, Modifier.weight(1f), singleLine = true, enabled = Ubuntu.running,
                textStyle = TextStyle(color = Color.White, fontSize = size.sp, fontFamily = FontFamily.Monospace), cursorBrush = SolidColor(Orange),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onSend = {
                    if (cmd == "clear") Ubuntu.log = "" else Ubuntu.send(cmd)
                    cmd = ""
                }))
        }
    }
}
