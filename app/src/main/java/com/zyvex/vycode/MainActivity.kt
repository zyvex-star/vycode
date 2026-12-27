package com.zyvex.vycode

import android.os.Bundle
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalContext
import java.io.File
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

var dark by mutableStateOf(true)

class Bridge(private val n: String, private var text: String, private val d: Boolean, private val s: Int, private val l: Boolean, private val onChange: (String) -> Unit) {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    @android.webkit.JavascriptInterface fun name() = n
    @android.webkit.JavascriptInterface fun code() = text
    @android.webkit.JavascriptInterface fun dark() = d
    @android.webkit.JavascriptInterface fun size() = s
    @android.webkit.JavascriptInterface fun lines() = l
    @android.webkit.JavascriptInterface fun theme() = themes[Options.theme].second
    @android.webkit.JavascriptInterface fun tabSize() = Options.tab
    @android.webkit.JavascriptInterface fun wrap() = Options.wrap
    @android.webkit.JavascriptInterface fun complete() = Options.complete
    @android.webkit.JavascriptInterface fun template() = htmlTemplate.trimEnd()
    @android.webkit.JavascriptInterface fun change(value: String) { text = value; main.post { onChange(value) } }
}
val Orange get() = Color(accents[Options.accent].second)
val Bg get() = if (dark) Color(0xFF0B0B0D) else Color(0xFFF6F6F7)
val Panel get() = if (dark) Color(0xFF17171A) else Color.White
val Fg get() = if (dark) Color.White else Color(0xFF151518)
val Muted = Color(0xFF8E8E96)

// Sentuhan tanpa ripple / highlight
@Composable
fun Modifier.tap(onClick: () -> Unit) =
    clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)

@Composable
fun T(s: String, size: Int = 14, color: Color = Fg, bold: Boolean = false, m: Modifier = Modifier, mono: Boolean = false, center: Boolean = false) =
    Text(s, m, color, size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        fontFamily = if (mono) FontFamily.Monospace else FontFamily.SansSerif,
        textAlign = if (center) TextAlign.Center else TextAlign.Start, lineHeight = (size * 1.5).sp)

@Composable
fun Ic(i: ImageVector, tint: Color = Fg, size: Int = 22, m: Modifier = Modifier) = Icon(i, null, m.size(size.dp), tint)

@Composable
fun Pill(label: String, m: Modifier, filled: Boolean = true, onClick: () -> Unit) =
    Box(m.height(48.dp).clip(CircleShape).background(if (filled) Orange else Panel).tap(onClick), Alignment.Center) {
        T(label, 15, if (filled) Color.Black else Fg, true)
    }

@Composable
fun Logo(size: Int) = Image(painterResource(R.drawable.ic_v), null, Modifier.size(size.dp).clip(RoundedCornerShape(22)))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Box(Modifier.fillMaxSize().background(Bg).systemBarsPadding().imePadding()) { App() } }
    }
}

@Composable
fun App() {
    val prefs = LocalContext.current.getSharedPreferences("vycode", 0)
    val ctx = LocalContext.current
    remember { Options.load(ctx) }
    var screen by remember { mutableIntStateOf(0) } // 0 splash, 1-3 intro, 4 utama
    when (screen) {
        0 -> Splash { screen = if (prefs.getBoolean("intro", false)) 4 else 1 }
        in 1..3 -> Intro(screen - 1) { screen = it; if (it == 4) prefs.edit().putBoolean("intro", true).apply() }
        else -> { Main(); Notice() }
    }
}

@Composable
fun Splash(done: () -> Unit) {
    var p by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { while (p < 1f) { delay(20); p += .01f }; done() }
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Logo(120); T("Vycode", 32, bold = true); T("Code. Edit. Build.", 14)
        Spacer(Modifier.height(64.dp))
        Box(Modifier.fillMaxWidth().height(4.dp).background(Panel)) { Box(Modifier.fillMaxWidth(p.coerceAtMost(1f)).fillMaxHeight().background(Orange)) }
        T("Memuat aplikasi...", 12, Muted, m = Modifier.padding(top = 16.dp))
    }
}

@Composable
fun Intro(i: Int, go: (Int) -> Unit) {
    val (icon, title, desc) = listOf(
        Triple(Icons.Outlined.Code, "Selamat Datang di Vycode!", "Editor kode powerful di Android\ndengan fitur lengkap dan modern."),
        Triple(Icons.Outlined.Terminal, "Jalankan & Preview", "Run kode, buka preview\nlangsung di aplikasi."),
        Triple(Icons.Outlined.Folder, "Kelola Proyek", "Atur proyek, gunakan Git,\ndan produktivitas lebih tinggi."))[i]
    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        T("Lewati", color = Fg, m = Modifier.align(Alignment.End).tap { go(4) }.padding(8.dp))
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(210.dp).clip(RoundedCornerShape(48.dp)).background(Brush.linearGradient(listOf(Panel, Color(0xFF5A2B00)))), Alignment.Center) { Ic(icon, Orange, 120) }
        Spacer(Modifier.height(48.dp))
        T(title, 20, bold = true, center = true)
        T(desc, 14, Muted, center = true, m = Modifier.padding(top = 12.dp))
        Spacer(Modifier.weight(1f))
        Row(Modifier.padding(bottom = 24.dp), Arrangement.spacedBy(10.dp)) {
            repeat(3) { Box(Modifier.size(8.dp).clip(CircleShape).background(if (it == i) Orange else Muted)) }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            if (i > 0) Pill("Kembali", Modifier.weight(1f), false) { go(i) }
            Pill(if (i == 2) "Mulai  ›" else "Lanjut  ›", Modifier.weight(1f)) { go(i + 2) }
        }
    }
}

val highlight = VisualTransformation { src ->
    val out = buildAnnotatedString {
        append(src.text)
        fun paint(r: String, c: Long) = Regex(r).findAll(src.text).forEach { addStyle(SpanStyle(Color(c)), it.range.first, it.range.last + 1) }
        paint("</?[!\\w]+|/?>", 0xFFFF6FB5)
        paint("\\b[\\w-]+(?==)", 0xFF9D8CFF)
        paint("\"[^\"\n]*\"", 0xFFA6E22E)
    }
    TransformedText(out, OffsetMapping.Identity)
}

@Composable
fun Main() {
    val ctx = LocalContext.current
    val p = remember { ctx.getSharedPreferences("vycode", 0) }
    val root = remember { File(ctx.filesDir, "projects").apply { mkdirs() }.canonicalFile }
    var tab by remember { mutableIntStateOf(0) }
    var dir by remember { mutableStateOf(root) }
    var file by remember { mutableStateOf<File?>(null) }
    var code by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf(false) }
    var lines by remember { mutableStateOf(p.getBoolean("lines", true)) }
    var color by remember { mutableStateOf(p.getBoolean("color", true)) }
    var auto by remember { mutableStateOf(p.getBoolean("auto", true)) }
    var size by remember { mutableIntStateOf(p.getInt("size", 14)) }
    var term by remember { mutableIntStateOf(p.getInt("term", 12)) }
    var font by remember { mutableIntStateOf(p.getInt("font", 0)) }
    remember { dark = p.getBoolean("dark", true) }
    LaunchedEffect(dark, lines, color, auto, size, term, font) {
        p.edit().putBoolean("dark", dark).putBoolean("lines", lines).putBoolean("color", color)
            .putBoolean("auto", auto).putInt("size", size).putInt("term", term).putInt("font", font).apply()
    }
    var log by remember { mutableStateOf("") }
    val tabs = remember { mutableStateListOf<File>() }
    val drafts = remember { mutableMapOf<String, String>() }
    var server by remember { mutableStateOf(false) }
    var cwd by remember { mutableStateOf(root) }

    var workspace by remember { mutableStateOf<File?>(null) }
    var sidebar by remember { mutableStateOf(true) }
    fun openFile(f: File) {
                    val text = if (f.length() > 1_000_000) null else runCatching { f.readText() }.getOrNull()
                    if (text == null || '\u0000' in text) Toast.makeText(ctx, "File terlalu besar atau bukan teks", Toast.LENGTH_SHORT).show()
                    else { if (f !in tabs) tabs.add(f); file = f; code = drafts[f.path] ?: text; preview = false; server = false; tab = 2 }
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> Home(root, dir, { dir = it }, { openFile(it) }, { d -> workspace = d; dir = d; server = false; sidebar = true; tab = 2 }) { gone ->
                    if (workspace?.let { it == gone || it.path.startsWith(gone.path + "/") } == true) workspace = null
                    tabs.removeAll { it == gone || it.path.startsWith(gone.path + "/") }
                    drafts.keys.removeAll { it == gone.path || it.startsWith(gone.path + "/") }
                    if (file?.let { it == gone || it.path.startsWith(gone.path + "/") } == true) file = null
                    if (cwd == gone || cwd.path.startsWith(gone.path + "/")) cwd = root
                }
                1 -> VyTerminal(root, term)
                2 -> Column {
                    val opened = workspace
                    if (opened != null) Row(Modifier.fillMaxWidth().padding(14.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        T("☰", 20, Orange, m = Modifier.tap { sidebar = !sidebar }.padding(end = 14.dp))
                        T(opened.name, 15, bold = true, m = Modifier.weight(1f))
                        T("✕", 20, m = Modifier.tap {
                            if (!auto && drafts.isNotEmpty()) Toast.makeText(ctx, "Simpan dulu atau tutup tab yang belum disimpan", Toast.LENGTH_LONG).show()
                            else { workspace = null; file = null; tabs.clear(); server = false; tab = 0 }
                        }.padding(horizontal = 8.dp))
                    }
                    Row(Modifier.weight(1f)) {
                    if (opened != null && sidebar) Explorer(opened, file) { openFile(it); sidebar = false }
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                    val f = file
                    if (server) LocalPreview { server = false }
                    else if (f == null) Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                        T("Belum ada file dibuka.\nPilih file di pohon folder atau di Beranda.", color = Muted, center = true)
                        Pill("Buka localhost", Modifier.padding(top = 20.dp).width(200.dp)) { server = true }
                    }
                    else Column {
                        fun show(x: File) { file = x; code = drafts[x.path] ?: runCatching { x.readText() }.getOrDefault(""); preview = false }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).background(Panel)) {
                            tabs.toList().forEach { x ->
                                Row(Modifier.background(if (x == f) Bg else Panel).tap { show(x) }.padding(12.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    FileLogo(x, 16)
                                    T(x.name, 12, if (x == f) Fg else Muted, m = Modifier.padding(horizontal = 8.dp))
                                    T("×", 18, Muted, m = Modifier.tap {
                                        val i = tabs.indexOf(x)
                                        tabs.remove(x)
                                        drafts.remove(x.path)
                                        if (x == f) { val next = tabs.getOrNull(i.coerceAtMost(tabs.lastIndex)); if (next != null) show(next) else file = null }
                                    }.padding(horizontal = 4.dp))
                                }
                            }
                        }
                        Row(Modifier.padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            FileLogo(f, 22); T(f.name, 18, bold = true, m = Modifier.padding(start = 10.dp).weight(1f))
                            if (!auto) Ic(Icons.Outlined.Save, m = Modifier.padding(end = 20.dp).tap { f.writeText(code); drafts.remove(f.path); Toast.makeText(ctx, "Tersimpan", Toast.LENGTH_SHORT).show() })
                            Ic(Icons.Outlined.Language, m = Modifier.padding(end = 20.dp).tap { server = true })
                            Ic(if (preview) Icons.Outlined.Code else Icons.Outlined.PlayArrow, m = Modifier.tap { preview = !preview })
                        }
                        if (preview) AndroidView({ WebView(it).apply { settings.javaScriptEnabled = true; settings.allowFileAccess = true } }, Modifier.fillMaxSize()) {
                            it.loadDataWithBaseURL("file://${f.parent}/", code, if (f.extension in listOf("html", "htm")) "text/html" else "text/plain", "UTF-8", null)
                        } else key(f.path, dark, size, lines, Options.theme, Options.tab, Options.wrap, Options.complete) {
                            AndroidView({ c ->
                                WebView(c).apply {
                                    layoutParams = android.view.ViewGroup.LayoutParams(-1, -1)
                                    setBackgroundColor(if (dark) 0xFF282C34.toInt() else -1)
                                    settings.javaScriptEnabled = true
                                    settings.allowFileAccess = true
                                    addJavascriptInterface(Bridge(f.name, code, dark, size, lines) { if (file == f) code = it; if (auto) f.writeText(it) else drafts[f.path] = it }, "App")
                                    loadUrl("file:///android_asset/editor.html")
                                }
                            }, Modifier.fillMaxSize(), onRelease = { it.destroy() })
                        }
                    }
                }
                    }
                }
                3 -> GitScreen(root, dir) { tab = 1 }
                5 -> AiScreen(root, dir)
                else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    Header("Pengaturan")
                    Item({ Logo(48) }, "Vycode", "v3.0.0")
                    T("Tampilan", bold = true, m = Modifier.padding(16.dp))
                    Setting("Tema", if (dark) "Dark" else "Light") { dark = !dark }
                                        Setting("Ukuran Font", "${size}px") { size = if (size >= 20) 12 else size + 2 }
                    T("Editor", bold = true, m = Modifier.padding(16.dp))
                    Toggle("Line Numbers", lines) { lines = !lines }
                                        Toggle("Auto Save", auto) { auto = !auto }
                    T("Terminal", bold = true, m = Modifier.padding(16.dp))
                    Setting("Ukuran Font Terminal", "${term}px") { term = if (term >= 18) 10 else term + 2 }
                    Setting("Bersihkan Riwayat", "Hapus") { Shell.clear() }
                    MoreSettings()
                    T("Powered by Zyvex Dev", 12, Muted, m = Modifier.fillMaxWidth().padding(24.dp), center = true)
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(Panel).padding(vertical = 8.dp)) {
            listOf("Beranda" to Icons.Outlined.Home, "Terminal" to Icons.Outlined.Terminal, "Preview" to Icons.Outlined.Visibility,
                "AI" to Icons.Outlined.AutoAwesome, "Git" to Icons.Outlined.AccountTree, "Pengaturan" to Icons.Outlined.Settings).forEachIndexed { pos, (name, icon) ->
                val i = listOf(0, 1, 2, 5, 3, 4)[pos]
                val c = if (tab == i) Orange else Muted
                Column(Modifier.weight(1f).tap { tab = i }, horizontalAlignment = Alignment.CenterHorizontally) { Ic(icon, c); T(name, 10, c) }
            }
        }
    }
}

@Composable
fun Empty(text: String) = Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) { T(text, color = Muted, center = true) }

@Composable
fun Header(title: String) = T(title, 18, bold = true, m = Modifier.padding(16.dp))

@Composable
fun Item(lead: @Composable () -> Unit, title: String, sub: String, onClick: () -> Unit = {}, onDelete: (() -> Unit)? = null) =
    Row(Modifier.fillMaxWidth().tap(onClick).padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        lead()
        Column(Modifier.padding(start = 16.dp).weight(1f)) { T(title); T(sub, 11, Muted) }
        if (onDelete != null) Ic(Icons.Outlined.MoreVert, Muted, m = Modifier.tap(onDelete))
    }

@Composable
fun Setting(name: String, value: String, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().background(Panel).tap(onClick).padding(16.dp)) {
        T(name, m = Modifier.weight(1f)); T("$value  ›", color = Orange)
    }

@Composable
fun Toggle(name: String, on: Boolean, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().background(Panel).tap(onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        T(name, m = Modifier.weight(1f))
        Box(Modifier.size(40.dp, 22.dp).clip(CircleShape).background(if (on) Orange else Muted).padding(3.dp), if (on) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.size(16.dp).clip(CircleShape).background(Color.White))
        }
    }

@Composable
fun Home(root: File, dir: File, go: (File) -> Unit, open: (File) -> Unit, editor: (File) -> Unit, removed: (File) -> Unit) {
    var version by remember { mutableIntStateOf(0) }
    var form by remember { mutableStateOf(false) }
    var doomed by remember { mutableStateOf<File?>(null) }
    var menu by remember { mutableStateOf<File?>(null) }
    var name by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val files = remember(dir, version) { dir.listFiles().orEmpty().sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) }
    var query by remember(dir) { mutableStateOf("") }
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("vycode", 0) }
    var chosen by remember { mutableStateOf(prefs.getString("hp", null)) }
    val inHp = !dir.path.startsWith(root.path)
    val base = if (inHp) File(chosen ?: "/storage/emulated/0") else root
    // Pengguna memilih sendiri folder HP yang dibuka
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val id = android.provider.DocumentsContract.getTreeDocumentId(uri)
            val volume = id.substringBefore(':')
            val sub = id.substringAfter(':', "")
            val top = if (volume == "primary") File("/storage/emulated/0") else File("/storage/$volume")
            val folder = if (sub.isEmpty()) top else File(top, sub)
            if (uri.authority == "com.android.externalstorage.documents" && folder.isDirectory) {
                chosen = folder.path
                prefs.edit().putString("hp", folder.path).apply()
                go(folder)
                version++
            } else Toast.makeText(ctx, "Pilih folder dari penyimpanan HP atau kartu SD", Toast.LENGTH_LONG).show()
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) {
            val saved = chosen?.let { File(it) }
            if (saved?.isDirectory == true) { go(saved); version++ } else pick.launch(null)
        }
        else Toast.makeText(ctx, "Izin penyimpanan ditolak. Aktifkan di Setelan > Aplikasi.", Toast.LENGTH_LONG).show()
    }
    val expanded = remember { mutableStateListOf<String>() }
    var choose by remember { mutableStateOf<File?>(null) }
    var target by remember(dir) { mutableStateOf(dir) }
    if (!target.isDirectory) target = dir
    fun tree(d: File, depth: Int): List<Pair<File, Int>> = d.listFiles().orEmpty()
        .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        .flatMap { listOf(it to depth) + if (it.isDirectory && it.path in expanded) tree(it, depth + 1) else emptyList() }
    val nodes = remember(dir, version, expanded.toList()) { tree(dir, 0) }
    BackHandler(dir != base) { go(dir.parentFile!!) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Logo(28); T("Vycode", 18, bold = true, m = Modifier.padding(start = 10.dp)) }
            Row(Modifier.padding(16.dp, 4.dp), Arrangement.spacedBy(8.dp)) {
                Pill("Proyek Saya", Modifier.weight(1f), !inHp) { go(root) }
                Pill("Folder HP", Modifier.weight(1f), inHp) {
                    ask.launch(arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE, android.Manifest.permission.WRITE_EXTERNAL_STORAGE))
                }
            }
            if (dir == base) T(if (inHp) base.name else "Proyek Saya", bold = true, m = Modifier.padding(16.dp, 4.dp))
            else T("‹  ${dir.name}", bold = true, m = Modifier.tap { go(dir.parentFile!!) }.padding(16.dp, 4.dp))
            if (inHp) T("Ganti folder", 13, Orange, m = Modifier.tap { pick.launch(null) }.padding(16.dp, 6.dp))
            FileTools(target, menu, { menu = null }, { doomed = it }, removed) { version++ }
            if (files.isNotEmpty()) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(16.dp, 4.dp), singleLine = true,
                textStyle = TextStyle(color = Fg), placeholder = { T("Cari file atau folder", color = Muted) })
            if (files.isEmpty()) Empty("Belum ada file atau folder.\nTekan + untuk membuat.")
            else Column(Modifier.verticalScroll(rememberScrollState())) {
                nodes.filter { it.first.name.contains(query, ignoreCase = true) }.forEach { (f, depth) ->
                    val opened = f.path in expanded
                    Row(Modifier.fillMaxWidth().background(if (f == target) Panel else Bg).tap {
                        if (!f.isDirectory) open(f)
                        else choose = f
                    }.padding(start = (12 + depth * 18).dp, end = 16.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(if (!f.isDirectory) "" else if (opened) "▾" else "▸", 14, Muted, m = Modifier.width(18.dp))
                        if (f.isDirectory) Ic(Icons.Outlined.Folder, Orange, 20) else FileLogo(f, 20)
                        T(f.name, m = Modifier.padding(start = 10.dp).weight(1f))
                        Ic(Icons.Outlined.MoreVert, Muted, 20, Modifier.tap { menu = f })
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(20.dp).size(56.dp).clip(CircleShape).background(Orange).tap { name = ""; error = ""; form = true }, Alignment.Center) { Ic(Icons.Outlined.Add, Color.Black, 28) }
    }
    choose?.let { d ->
        AlertDialog(onDismissRequest = { choose = null }, containerColor = Panel, confirmButton = {},
            title = { T(d.name, 16, bold = true) },
            text = {
                Column {
                    Action("Buka di Editor") { choose = null; editor(d) }
                    Action(if (d.path in expanded) "Tutup cabang" else "Lihat cabang") {
                        if (d.path in expanded) { expanded.remove(d.path); target = d.parentFile!! } else { expanded.add(d.path); target = d }
                        choose = null
                    }
                }
            })
    }
    if (form) AlertDialog(onDismissRequest = { form = false }, containerColor = Panel,
        title = { T("Buat di ${target.name}", 18, bold = true) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("File", Modifier.weight(1f), !folder) { folder = false }
                    Pill("Folder", Modifier.weight(1f), folder) { folder = true }
                }
                OutlinedTextField(name, { name = it; error = "" }, Modifier.padding(top = 12.dp), singleLine = true,
                    textStyle = TextStyle(color = Fg), placeholder = { T(if (folder) "nama-folder" else "index.html", color = Muted) })
                if (error.isNotEmpty()) T(error, 12, Orange)
            }
        },
        confirmButton = {
            T("Buat", color = Orange, bold = true, m = Modifier.tap {
                val n = name.trim()
                val f = File(target, n)
                if (n.isEmpty() || "/" in n || n == "." || n == "..") error = "Nama tidak valid"
                else if (f.exists()) error = "Nama sudah dipakai"
                else if (!runCatching { if (folder) f.mkdir() else f.createNewFile() }.getOrDefault(false)) error = "Gagal membuat"
                else {
                    if (!folder && f.extension.lowercase() in listOf("html", "htm")) f.writeText(htmlTemplate)
                    form = false; version++; if (!folder) open(f)
                }
            }.padding(12.dp))
        },
        dismissButton = { T("Batal", color = Muted, m = Modifier.tap { form = false }.padding(12.dp)) })
    doomed?.let { f ->
        AlertDialog(onDismissRequest = { doomed = null }, containerColor = Panel,
            title = { T("Hapus ${f.name}?", 18, bold = true) }, text = { T(if (f.isDirectory) "Folder dan SELURUH isinya akan dihapus permanen." else "File akan dihapus permanen.", color = Muted) },
            confirmButton = { T("Hapus", color = Orange, bold = true, m = Modifier.tap { f.deleteRecursively(); removed(f); doomed = null; version++ }.padding(12.dp)) },
            dismissButton = { T("Batal", color = Muted, m = Modifier.tap { doomed = null }.padding(12.dp)) })
    }
}

val htmlTemplate = """<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Document</title>
</head>
<body>
    
</body>
</html>
"""

@Composable
fun FileLogo(f: File, size: Int) {
    val logo = when (f.extension.lowercase()) {
        "html", "htm" -> "html5"
        "css" -> "css3"
        "js" -> "javascript"
        "ts" -> "typescript"
        "kt", "kts" -> "kotlin"
        "py" -> "python"
        "java" -> "java"
        "php" -> "php"
        "c" -> "c"
        "cpp" -> "cplusplus"
        "rb" -> "ruby"
        "go" -> "go"
        "rs" -> "rust"
        "swift" -> "swift"
        "dart" -> "dart"
        "cs" -> "csharp"
        "sh" -> "bash"
        "lua" -> "lua"
        "r" -> "r"
        "scala" -> "scala"
        "pl" -> "perl"
        "hs" -> "haskell"
        "ex", "exs" -> "elixir"
        "jsx", "tsx" -> "react"
        "vue" -> "vuejs"
        "scss" -> "sass"
        "sql" -> "mysql"
        "yml", "yaml" -> "yaml"
        "xml" -> "xml"
        "json" -> "json"
        "md" -> "markdown"
        else -> null
    }
    if (logo == null) return Ic(Icons.Outlined.Description, Orange, size)
    val ctx = LocalContext.current
    val loader = remember { ImageLoader.Builder(ctx).components { add(SvgDecoder.Factory()) }.build() }
    // Logo hitam diberi latar putih agar terlihat di tema gelap
    val back = if (logo in listOf("json", "markdown", "rust", "bash")) Color.White else Color.Transparent
    AsyncImage("file:///android_asset/icons/$logo.svg", logo, loader, Modifier.size(size.dp).clip(RoundedCornerShape(4.dp)).background(back))
}
