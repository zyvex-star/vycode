package com.zyvex.vycode

import android.os.Bundle
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.graphics.luminance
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

// Diisi layar utama; dipakai tombol Fix AI di editor dan terminal
var fixRequest: ((String) -> Unit)? = null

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
    @android.webkit.JavascriptInterface fun extra() = org.json.JSONObject().put("highlightActiveLine", Options.activeLine).put("showInvisibles", Options.invisibles)
        .put("displayIndentGuides", Options.guides).put("behavioursEnabled", Options.pairs).toString()
    @android.webkit.JavascriptInterface fun keys() = Options.editorKeys
    @android.webkit.JavascriptInterface fun fix(problem: String) { main.post { fixRequest?.invoke(problem) } }
    @android.webkit.JavascriptInterface fun template() = htmlTemplate.trimEnd()
    @android.webkit.JavascriptInterface fun change(value: String) { text = value; main.post { onChange(value) } }
}
val Orange get() = Color(Event.theme?.takeIf { Options.follow }?.color ?: Options.color)
val Bg get() = if (dark) Color(0xFF000000) else Color(0xFFF2F2F7)
val Panel get() = if (Options.glass) (if (dark) Color.White.copy(alpha = .11f) else Color.White.copy(alpha = .6f)) else if (dark) Color(0xFF1C1C1E) else Color.White
// Untuk dialog dan menu yang harus tetap terbaca
val Solid get() = if (!Options.glass) Panel else if (dark) Color(0xE61C1C1E) else Color(0xEBFFFFFF)
val Fg get() = if (dark) Color.White else Color(0xFF151518)
val Muted = Color(0xFF8E8E93)

// Sentuhan tanpa ripple / highlight
@Composable
fun Modifier.tap(onClick: () -> Unit) =
    clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)

@Composable
fun T(s: String, size: Int = 14, color: Color = Fg, bold: Boolean = false, m: Modifier = Modifier, mono: Boolean = false, center: Boolean = false) =
    EmojiText(s, m, color, size, if (bold) FontWeight.Bold else FontWeight.Normal,
        if (mono) FontFamily.Monospace else FontFamily.SansSerif, if (center) TextAlign.Center else TextAlign.Start)

@Composable
fun Ic(i: ImageVector, tint: Color = Fg, size: Int = 22, m: Modifier = Modifier) = Icon(i, null, m.size(size.dp), tint)

@Composable
fun Pill(label: String, m: Modifier, filled: Boolean = true, onClick: () -> Unit) =
    Box(m.height(48.dp).clip(RoundedCornerShape(14.dp)).background(if (filled) Orange else Panel).tap(onClick), Alignment.Center) {
        T(label, 15, if (!filled) Fg else if (Orange.luminance() < .3f) Color.White else Color.Black, true)
    }

@Composable
fun Logo(size: Int) = Image(painterResource(R.drawable.ic_v), null, Modifier.size(size.dp).clip(RoundedCornerShape(22)))

class MainActivity : ComponentActivity() {
    override fun onStop() {
        super.onStop()
        Event.applyIcon(applicationContext)
        syncPush(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Box(Modifier.fillMaxSize().background(Bg).systemBarsPadding().imePadding()) { GlassBackdrop(); App(); EventLayer() } }
    }
}

@Composable
fun App() {
    val prefs = LocalContext.current.getSharedPreferences("vycode", 0)
    val ctx = LocalContext.current
    remember { Options.load(ctx); Event.load(ctx) }
    val view = androidx.compose.ui.platform.LocalView.current
    SideEffect { view.keepScreenOn = Options.awake }
    LaunchedEffect(Unit) { runCatching { scheduleChecks(ctx.applicationContext) }; syncPush(ctx.applicationContext) }
    var screen by remember { mutableIntStateOf(0) } // 0 splash, 1-3 intro, 4 utama
    when (screen) {
        0 -> Splash { screen = if (prefs.getBoolean("welcome", false)) 4 else 1 }
        1 -> Welcome { prefs.edit().putBoolean("welcome", true).apply(); screen = 4 }
        else -> { Main(); Notice(); Birthday(); Warnings(); RestReminder(); AdminCard(); Updater() }
    }
}

// Kartu sambutan, hanya muncul sekali setelah dipasang
@Composable
fun Welcome(next: () -> Unit) =
    Column(Modifier.fillMaxSize().background(Color(0xFF030303))) {
        Image(painterResource(R.drawable.welcome), "Selamat datang di Vycode", Modifier.weight(1f).fillMaxWidth(),
            contentScale = androidx.compose.ui.layout.ContentScale.Fit)
        Pill("Lanjut  ›", Modifier.fillMaxWidth().padding(24.dp, 16.dp).height(52.dp), onClick = next)
    }

@Composable
fun Splash(done: () -> Unit) {
    val pop = remember { androidx.compose.animation.core.Animatable(.6f) }
    val show = remember { androidx.compose.animation.core.Animatable(0f) }
    val load = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.coroutineScope {
            launch { pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .55f, stiffness = 200f)) }
            launch { show.animateTo(1f, androidx.compose.animation.core.tween(1100)) }
            launch { load.animateTo(1f, androidx.compose.animation.core.tween(2800)) }
        }
        delay(500)
        done()
    }
    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Orange.copy(alpha = .22f), Color.Transparent)))) {
        Column(Modifier.align(Alignment.Center).graphicsLayer { alpha = show.value }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }) { Logo(112) }
            T("Vycode", 34, bold = true, m = Modifier.padding(top = 18.dp))
            T("Code. Edit. Build.", 14, Muted)
            Event.theme?.let { T("${it.label.substringBefore(' ')} ${it.greeting}", 14, Color(it.color), true, Modifier.padding(top = 12.dp), center = true) }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(140.dp).height(5.dp).clip(CircleShape).background(Muted.copy(alpha = .25f))) {
                Box(Modifier.fillMaxWidth(load.value).fillMaxHeight().background(Orange))
            }
            T("by Zyvex Dev", 12, Muted, m = Modifier.padding(top = 14.dp))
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
    val drafts = remember { mutableStateMapOf<String, String>() }
    var server by remember { mutableStateOf(false) }
    var cwd by remember { mutableStateOf(root) }

    var workspace by remember { mutableStateOf<File?>(null) }
    var sidebar by remember { mutableStateOf(true) }
    fixRequest = fix@{ problem ->
        val f = file
        if (f != null) { f.writeText(drafts[f.path] ?: code); drafts.remove(f.path) }
        if (f != null && !f.path.startsWith(dir.path + "/")) dir = f.parentFile!!
        val about = if (f != null) "di file ${f.path.removePrefix(dir.path + "/")}" else "di proyek ini"
        val sent = fixWithAi(ctx, root, dir, "Perbaiki error berikut $about. Baca filenya dulu, lalu ubah seperlunya.\n\n$problem")
        if (!sent) Toast.makeText(ctx, "Siapkan AI dan isi API key di Pengaturan dulu", Toast.LENGTH_LONG).show()
        tab = if (sent) 5 else 4
    }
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
                                    T((if (x.path in drafts) "● " else "") + x.name, 12, if (x.path in drafts) Orange else if (x == f) Fg else Muted, m = Modifier.padding(horizontal = 8.dp))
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
                            if (runCommand(f, "") != null) Ic(Icons.Outlined.PlayArrow, Orange, m = Modifier.padding(end = 20.dp).tap {
                                f.writeText(code); drafts.remove(f.path)
                                val path = if (f.path.startsWith(root.path)) "/root/projects" + f.path.removePrefix(root.path) else "/root/hp" + f.path.removePrefix("/storage/emulated/0")
                                if (Shell.running) Shell.send("cd ${quote(path.substringBeforeLast('/'))} && ${runCommand(f, path)}")
                                else Toast.makeText(ctx, "Tunggu Terminal siap, lalu tekan Run lagi", Toast.LENGTH_LONG).show()
                                tab = 1
                            })
                            Ic(if (preview) Icons.Outlined.Code else Icons.Outlined.Visibility, m = Modifier.tap { preview = !preview })
                        }
                        if (preview) AndroidView({ WebView(it).apply {
                            settings.javaScriptEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            webViewClient = ProjectPreview(f.parentFile!!)
                        } }, Modifier.fillMaxSize()) {
                            it.loadDataWithBaseURL("https://${ProjectPreview.HOST}/", code, if (f.extension in listOf("html", "htm")) "text/html" else if (f.extension == "svg") "image/svg+xml" else "text/plain", "UTF-8", null)
                        } else key(f.path, dark, size, lines, Options.theme, Options.tab, Options.wrap, Options.complete) {
                            AndroidView({ c ->
                                WebView(c).apply {
                                    layoutParams = android.view.ViewGroup.LayoutParams(-1, -1)
                                    setBackgroundColor(if (dark) 0xFF282C34.toInt() else -1)
                                    settings.javaScriptEnabled = true
                                    settings.allowFileAccess = true
                                    // Diperlukan agar pemeriksa error (Web Worker) berjalan dari aset
                                    settings.allowFileAccessFromFileURLs = true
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
                    Item({ Logo(48) }, "Vycode", "v" + ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName)
                    Section("Tampilan") {
                    Dropdown("Tema", listOf("Gelap", "Terang"), if (dark) 0 else 1) { dark = it == 0 }
                                        Dropdown("Ukuran Font", listOf(12, 14, 16, 18, 20).map { "${it}px" }, (size - 12) / 2) { size = 12 + it * 2 }
                    }
                    Section("Editor") {
                    Toggle("Line Numbers", lines) { lines = !lines }
                                        Toggle("Auto Save", auto) { auto = !auto }
                    }
                    Section("Terminal") {
                    Dropdown("Ukuran Font Terminal", listOf(10, 12, 14, 16, 18).map { "${it}px" }, (term - 10) / 2) { term = 10 + it * 2 }
                    Setting("Bersihkan Riwayat", "Hapus") { Shell.clear() }
                    }
                    MoreSettings()
                    T("Powered by Zyvex Dev", 12, Muted, m = Modifier.fillMaxWidth().padding(24.dp), center = true)
                }
            }
        }
        Row(Modifier.padding(12.dp, 6.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Panel).glassEdge(RoundedCornerShape(28.dp)).padding(vertical = 10.dp)) {
            listOf("Beranda" to Icons.Outlined.Home, "Terminal" to Icons.Outlined.Terminal, "Preview" to Icons.Outlined.Visibility,
                "AI" to Icons.Outlined.AutoAwesome, "Git" to Icons.Outlined.AccountTree, "Pengaturan" to Icons.Outlined.Settings).forEachIndexed { pos, (name, icon) ->
                val i = listOf(0, 1, 2, 5, 3, 4)[pos]
                val c = if (tab == i) Orange else Muted
                Column(Modifier.weight(1f).height(52.dp).tap {
                    // Muat ulang dari disk: file bisa diubah AI atau Terminal
                    if (i == 2) file?.let { if (it.path !in drafts && it.isFile && it.length() < 1_000_000) code = it.readText() }
                    tab = i
                }, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    // Label hanya untuk menu aktif supaya tidak sesak
                    Box(Modifier.clip(CircleShape).background(if (tab == i) Orange.copy(alpha = .16f) else Color.Transparent).padding(14.dp, 5.dp)) { Ic(icon, c) }
                    if (tab == i) T(name, 10, c)
                }
            }
        }
    }
}

@Composable
fun Empty(text: String) = Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) { T(text, color = Muted, center = true) }

@Composable
fun Header(title: String) = T(title, 32, bold = true, m = Modifier.padding(20.dp, 14.dp))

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
        val x by androidx.compose.animation.core.animateDpAsState(if (on) 20.dp else 0.dp, label = "switch")
        Box(Modifier.size(51.dp, 31.dp).clip(CircleShape).background(if (on) Orange else Muted.copy(alpha = .4f)).padding(2.dp)) {
            Box(Modifier.offset(x = x).size(27.dp).clip(CircleShape).background(Color.White))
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
    fun tree(d: File, depth: Int): List<Pair<File, Int>> = d.listFiles().orEmpty().filter { Options.hidden || !it.name.startsWith(".") }
        .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        .flatMap { listOf(it to depth) + if (it.isDirectory && it.path in expanded) tree(it, depth + 1) else emptyList() }
    val nodes = remember(dir, version, expanded.toList()) { tree(dir, 0) }
    BackHandler(dir != base) { go(dir.parentFile!!) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Logo(28); T("Vycode", 18, bold = true, m = Modifier.padding(start = 10.dp).weight(1f)); CommunityButtons() }
            Clock()
            EventTag()
            Row(Modifier.padding(16.dp, 4.dp), Arrangement.spacedBy(8.dp)) {
                Pill("Proyek Saya", Modifier.weight(1f), !inHp) { go(root) }
                Pill("Folder HP", Modifier.weight(1f), inHp) {
                    ask.launch(arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE, android.Manifest.permission.WRITE_EXTERNAL_STORAGE))
                }
            }
            if (dir == base) T(if (inHp) base.name else "Proyek Saya", bold = true, m = Modifier.padding(16.dp, 4.dp))
            else T("‹  ${dir.name}", bold = true, m = Modifier.tap { go(dir.parentFile!!) }.padding(16.dp, 4.dp))
            if (inHp) T("Ganti folder", 13, Orange, m = Modifier.tap { pick.launch(null) }.padding(16.dp, 6.dp))
            var searching by remember { mutableStateOf(false) }
            T("Cari di proyek", 13, Orange, m = Modifier.tap { searching = true }.padding(16.dp, 6.dp))
            if (searching) ProjectSearch(dir, open) { searching = false }
            FileTools(target, menu, { menu = null }, { doomed = it }, removed) { version++ }
            if (files.isNotEmpty()) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(16.dp, 4.dp), singleLine = true,
                textStyle = TextStyle(color = Fg), placeholder = { T("Cari file atau folder", color = Muted) })
            if (files.isEmpty()) Empty("Belum ada file atau folder.\nTekan + untuk membuat.")
            else Column(Modifier.verticalScroll(rememberScrollState())) {
                Column(Modifier.padding(16.dp, 6.dp).clip(RoundedCornerShape(14.dp)).background(Panel)) {
                nodes.filter { it.first.name.contains(query, ignoreCase = true) }.forEach { (f, depth) ->
                    val opened = f.path in expanded
                    Row(Modifier.fillMaxWidth().background(if (f == target) Orange.copy(alpha = .14f) else Color.Transparent).tap {
                        if (!f.isDirectory) open(f)
                        else choose = f
                    }.padding(start = (12 + depth * 18).dp, end = 16.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(if (!f.isDirectory) "" else if (opened) "▾" else "▸", 14, Muted, m = Modifier.width(18.dp))
                        if (f.isDirectory) Ic(Icons.Outlined.Folder, Orange, 20) else FileLogo(f, 20)
                        T(f.name, m = Modifier.padding(start = 10.dp).weight(1f))
                        Ic(Icons.Outlined.MoreVert, Muted, 20, Modifier.tap { menu = f })
                    }
                    Box(Modifier.padding(start = (48 + depth * 18).dp).fillMaxWidth().height(1.dp).background(Muted.copy(alpha = .2f)))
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

