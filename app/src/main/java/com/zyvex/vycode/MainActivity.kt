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

var dark by mutableStateOf(true)
val Orange = Color(0xFFFF7A00)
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
    var screen by remember { mutableIntStateOf(0) } // 0 splash, 1-3 intro, 4 utama
    when (screen) {
        0 -> Splash { screen = 1 }
        in 1..3 -> Intro(screen - 1) { screen = it }
        else -> Main()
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

val sample = """<!DOCTYPE html>
<html lang="id">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>Vycode</title>
  <style>
    * { -webkit-tap-highlight-color: transparent; }
    body { background:#0b0b0d; color:#fff; font-family:sans-serif; text-align:center; padding-top:25vh }
    h1 { font-size:40px; margin:0 }
    button { background:#ff7a00; border:0; border-radius:30px; padding:14px 24px }
  </style>
</head>
<body>
  <h1>Vycode</h1>
  <p>Code. Edit. Build.</p>
  <p>Editor kode terbaik di Android.</p>
  <button>Mulai Sekarang</button>
</body>
</html>"""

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
fun Header(title: String, action: ImageVector? = null, onAction: () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        T(title, 18, bold = true, m = Modifier.weight(1f))
        if (action != null) Ic(action, m = Modifier.tap(onAction))
    }

@Composable
fun Main() {
    var tab by remember { mutableIntStateOf(0) }
    var code by remember { mutableStateOf(sample) }
    var editing by remember { mutableStateOf(true) }
    var lines by remember { mutableStateOf(true) }
    var size by remember { mutableIntStateOf(13) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> Home { editing = true; tab = 2 }
                1 -> Terminal()
                2 -> Column {
                    Header(if (editing) "index.html" else "http://localhost:5173", if (editing) Icons.Outlined.PlayArrow else Icons.Outlined.Code) { editing = !editing }
                    if (editing) Row(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp)) {
                        val style = TextStyle(color = Fg, fontSize = size.sp, fontFamily = FontFamily.Monospace, lineHeight = (size * 1.6).sp)
                        if (lines) Text((1..code.lines().size).joinToString("\n"), Modifier.padding(end = 12.dp), style = style.copy(color = Muted))
                        Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                            BasicTextField(code, { code = it }, textStyle = style, cursorBrush = SolidColor(Orange), visualTransformation = highlight)
                        }
                    } else AndroidView({ WebView(it) }, Modifier.fillMaxSize()) { it.loadDataWithBaseURL(null, code, "text/html", "UTF-8", null) }
                }
                3 -> Column {
                    Header("Git")
                    T("Belum ada repositori yang terhubung.", color = Muted, m = Modifier.padding(16.dp))
                }
                else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    Header("Pengaturan")
                    Item({ Logo(48) }, "Vycode", "v1.0.0")
                    T("Tampilan", bold = true, m = Modifier.padding(16.dp))
                    Setting("Tema", if (dark) "Dark" else "Light") { dark = !dark }
                    Setting("Ukuran Font", "${size}px") { size = if (size >= 18) 12 else size + 1 }
                    Setting("Line Numbers", if (lines) "Aktif" else "Mati") { lines = !lines }
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(Panel).padding(vertical = 8.dp)) {
            listOf("Beranda" to Icons.Outlined.Home, "Terminal" to Icons.Outlined.Terminal, "Preview" to Icons.Outlined.Visibility,
                "Git" to Icons.Outlined.AccountTree, "Pengaturan" to Icons.Outlined.Settings).forEachIndexed { i, (name, icon) ->
                val c = if (tab == i) Orange else Muted
                Column(Modifier.weight(1f).tap { tab = i; if (i == 2) editing = true }, horizontalAlignment = Alignment.CenterHorizontally) { Ic(icon, c); T(name, 10, c) }
            }
        }
    }
}

@Composable
fun Item(lead: @Composable () -> Unit, title: String, sub: String, onClick: () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().tap(onClick).padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        lead()
        Column(Modifier.padding(start = 16.dp).weight(1f)) { T(title); T(sub, 11, Muted) }
        T("›", 20, Muted)
    }

@Composable
fun Setting(name: String, value: String, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().background(Panel).tap(onClick).padding(16.dp)) {
        T(name, m = Modifier.weight(1f)); T("$value  ›", color = Orange)
    }

@Composable
fun Home(open: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Logo(28); T("Vycode", 18, bold = true, m = Modifier.padding(start = 10.dp)) }
            T("Proyek Saya", bold = true, m = Modifier.padding(16.dp, 4.dp))
            listOf("my-website", "android-app", "scripts").forEach {
                Item({ Ic(Icons.Outlined.Folder, Orange, 34) }, it, "/Download/$it")
            }
            listOf(Triple("index.html", "2.4 KB", 0xFFE44D26), Triple("main.js", "1.8 KB", 0xFFF0B90B), Triple("style.css", "1.2 KB", 0xFF2965F1)).forEach { (n, s, c) ->
                Item({ Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(Color(c)), Alignment.Center) { T(n.substringAfter('.').uppercase().take(4), 9, Color.White, true) } }, n, s) { if (n == "index.html") open() }
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(20.dp).size(56.dp).clip(CircleShape).background(Orange).tap(open), Alignment.Center) { Ic(Icons.Outlined.Add, Color.Black, 28) }
    }
}

@Composable
fun Terminal() {
    val prompt = "ZVX@localhost:~/my-project\$ "
    var log by remember { mutableStateOf("${prompt}npm run dev\n\n> my-project@1.0.0 dev\n> vite\n\nVITE v7.0.0  ready in 300ms\n\n➜ Local:   http://localhost:5173/\n➜ Network: use --host to expose\n") }
    var cmd by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        T("Terminal (simulasi)", 16, Color.White, true, Modifier.padding(16.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp)) { T(log, 12, Color.White, mono = true) }
        Row(Modifier.padding(12.dp)) {
            T("$ ", color = Color(0xFFA6E22E), mono = true)
            BasicTextField(cmd, { cmd = it }, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = TextStyle(Color.White, fontFamily = FontFamily.Monospace), cursorBrush = SolidColor(Orange),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = {
                    log = if (cmd == "clear") "" else "$log\n$prompt$cmd\nMode simulasi: perintah tidak dijalankan."
                    cmd = ""
                }),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Done))
        }
    }
}
