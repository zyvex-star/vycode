package com.zyvex.vycode

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.*
import java.util.zip.*

fun zipTo(source: File, target: File) = ZipOutputStream(target.outputStream()).use { zip ->
    source.walkTopDown().filter { it.isFile && it != target }.forEach { f ->
        zip.putNextEntry(ZipEntry(f.relativeTo(source.parentFile!!).invariantSeparatorsPath))
        f.inputStream().use { it.copyTo(zip) }
        zip.closeEntry()
    }
}

// Ekstrak ke folder baru agar file lama tidak tertimpa
fun unzipTo(input: InputStream, parent: File, name: String) {
    var out = File(parent, name)
    var n = 2
    while (out.exists()) out = File(parent, "$name-${n++}")
    check(out.mkdirs()) { "Folder tidak bisa dibuat" }
    val top = out.canonicalPath + File.separator
    var count = 0
    ZipInputStream(input).use { zip ->
        while (true) {
            val e = zip.nextEntry ?: break
            val f = File(out, e.name)
            check(f.canonicalPath.startsWith(top)) { "ZIP tidak aman" }
            if (e.isDirectory) f.mkdirs()
            else { f.parentFile?.mkdirs(); f.outputStream().use { zip.copyTo(it) } }
            count++
        }
    }
    if (count == 0) { out.delete(); error("Bukan file ZIP atau ZIP kosong") }
}

@Composable
fun Action(label: String, onClick: () -> Unit) = T(label, 15, Orange, m = Modifier.fillMaxWidth().tap(onClick).padding(vertical = 10.dp))

@Composable
fun FileTools(dir: File, menu: File?, close: () -> Unit, delete: (File) -> Unit, removed: (File) -> Unit, refresh: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var clip by remember { mutableStateOf<File?>(null) }
    var move by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<File?>(null) }
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()
    fun work(done: String, block: () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            val error = withContext(Dispatchers.IO) { runCatching(block).exceptionOrNull() }
            busy = false
            refresh()
            toast(if (error == null) done else "Gagal: ${error.message}")
        }
    }
    val pickZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) work("ZIP diimpor") { ctx.contentResolver.openInputStream(uri)!!.use { unzipTo(it, dir, "import") } }
    }
    Row(Modifier.padding(16.dp, 4.dp), Arrangement.spacedBy(20.dp)) {
        if (busy) T("Memproses...", 13, Muted)
        else {
            T("Import ZIP", 13, Orange, m = Modifier.tap { pickZip.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) })
            clip?.let { src ->
                T("Tempel ${src.name}", 13, Orange, true, Modifier.weight(1f).tap {
                    val to = File(dir, src.name)
                    if (to.exists()) toast("Nama sudah ada di folder ini")
                    else if (src.isDirectory && (dir.canonicalPath + "/").startsWith(src.canonicalPath + "/")) toast("Tidak bisa ke dalam folder itu sendiri")
                    else {
                        val moving = move
                        clip = null
                        if (moving) removed(src)
                        work(if (moving) "Dipindahkan" else "Disalin") {
                            if (!moving || !src.renameTo(to)) {
                                check(src.copyRecursively(to)) { "Salin tidak lengkap" }
                                if (moving) src.deleteRecursively()
                            }
                        }
                    }
                })
                T("Batal", 13, Muted, m = Modifier.tap { clip = null })
            }
        }
    }
    menu?.let { f ->
        AlertDialog(onDismissRequest = close, containerColor = Panel, confirmButton = {},
            title = { T(f.name, 16, bold = true) },
            text = {
                Column {
                    Action("Ganti nama") { name = f.name; renaming = f; close() }
                    Action("Salin") { clip = f; move = false; close() }
                    Action("Pindah") { clip = f; move = true; close() }
                    Action("Export ZIP") {
                        close()
                        val download = File("/storage/emulated/0/Download")
                        val place = if (download.canWrite()) download else dir
                        var target = File(place, "${f.name}.zip")
                        var n = 2
                        while (target.exists()) target = File(place, "${f.name}-${n++}.zip")
                        work("Tersimpan: ${target.path}") { zipTo(f, target) }
                    }
                    if (f.extension.lowercase() == "zip") Action("Ekstrak di sini") {
                        close()
                        work("Diekstrak") { f.inputStream().use { unzipTo(it, dir, f.nameWithoutExtension) } }
                    }
                    Action("Hapus") { delete(f); close() }
                }
            })
    }
    renaming?.let { f ->
        AlertDialog(onDismissRequest = { renaming = null }, containerColor = Panel,
            title = { T("Ganti nama", 16, bold = true) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, textStyle = TextStyle(color = Fg)) },
            confirmButton = {
                T("Simpan", color = Orange, bold = true, m = Modifier.tap {
                    val n = name.trim()
                    val to = File(f.parentFile, n)
                    if (n.isEmpty() || "/" in n || n == "." || n == "..") toast("Nama tidak valid")
                    else if (to.exists()) toast("Nama sudah dipakai")
                    else if (!f.renameTo(to)) toast("Gagal mengganti nama")
                    else { removed(f); renaming = null; refresh() }
                }.padding(12.dp))
            },
            dismissButton = { T("Batal", color = Muted, m = Modifier.tap { renaming = null }.padding(12.dp)) })
    }
}

fun quote(s: String) = "'" + s.replace("'", "'\\''") + "'"

@Composable
fun GitScreen(root: File, dir: File, terminal: () -> Unit) {
    val ctx = LocalContext.current
    var url by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val inside = dir.path.startsWith(root.path)
    val path = if (inside) "/root/projects" + dir.path.removePrefix(root.path) else "/root/hp" + dir.path.removePrefix("/storage/emulated/0")
    fun run(cmd: String) {
        if (!Shell.running) Toast.makeText(ctx, "Tunggu Terminal siap, lalu coba lagi", Toast.LENGTH_LONG).show()
        else Shell.send("cd ${quote(path)} && $cmd")
        terminal()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("Git")
        T("Folder: $path\n(ikut folder yang dibuka di Beranda)", 12, Muted, m = Modifier.padding(horizontal = 32.dp))
        Section("Persiapan") {
            Setting("Pasang git", "Sekali saja") { run("vyd i git && git config --global --add safe.directory '*'") }
        }
        Section("Repositori") {
            Column(Modifier.fillMaxWidth().background(Panel).padding(12.dp)) {
                OutlinedTextField(url, { url = it }, singleLine = true, placeholder = { T("URL repo", color = Muted) })
            }
            Setting("Clone", "") { if (url.isNotBlank()) run("git clone ${quote(url.trim())}") }
            Setting("Init", "") { run("git init -b main") }
            Setting("Status", "") { run("git status") }
            Setting("Pull", "") { run("git pull") }
        }
        Section("Commit") {
            Column(Modifier.fillMaxWidth().background(Panel).padding(12.dp)) {
                OutlinedTextField(message, { message = it }, singleLine = true, placeholder = { T("Pesan commit", color = Muted) })
            }
            Setting("Commit semua", "") { if (message.isNotBlank()) run("git add -A && git commit -m ${quote(message.trim())}") }
            Setting("Push", "") { run("git push -u origin HEAD") }
        }
        Spacer(Modifier.height(24.dp))
    }
}
