package com.zyvex.vycode

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject
import kotlin.random.Random
import androidx.compose.ui.graphics.nativeCanvas
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

class Theme(val id: String, val label: String, val color: Long, val alias: String, val particles: List<String>, val greeting: String)

// particles kosong berarti salju
val eventThemes = listOf(
    Theme("natal", "🎄 Natal", 0xFFE5383B, "IconNatal", emptyList(), "Selamat Natal"),
    Theme("tahunbaru", "🎆 Tahun Baru", 0xFF8B5CF6, "IconTahunBaru", listOf("🎉", "✨"), "Selamat Tahun Baru"),
    Theme("ramadan", "🌙 Ramadan", 0xFF10B981, "IconRamadan", listOf("🌙", "⭐", "🏮"), "Selamat menunaikan ibadah puasa"),
    Theme("idulfitri", "🕌 Idulfitri", 0xFF22C55E, "IconLebaran", listOf("🕌", "✨", "🌙"), "Selamat Idulfitri, mohon maaf lahir dan batin"),
    Theme("merdeka", "🇮🇩 17 Agustus", 0xFFEF4444, "IconMerdeka", listOf("🇮🇩", "🎊"), "Dirgahayu Indonesia"),
    Theme("imlek", "🧧 Imlek", 0xFFD9342B, "IconImlek", listOf("🏮", "🧧", "✨"), "Gong Xi Fa Cai"),
    Theme("ultah", "🎂 Ulang Tahun Vycode", 0xFFEC4899, "IconUltah", listOf("🎂", "🎊", "🎈"), "Selamat ulang tahun, Vycode"))

// Event yang diaktifkan admin dari server
object Event {
    var name by mutableStateOf("")
    val theme get() = eventThemes.firstOrNull { it.id == name }

    fun load(c: Context) { name = c.getSharedPreferences("vycode", 0).getString("event", "") ?: "" }

    fun save(c: Context, value: String) {
        name = value
        c.getSharedPreferences("vycode", 0).edit().putString("event", value).apply()
    }

    // Ikon diganti saat aplikasi ditinggalkan, supaya tidak menutup aplikasi yang sedang dipakai
    fun applyIcon(c: Context) {
        val pm = c.packageManager
        fun set(alias: String, on: Boolean) {
            val target = ComponentName(c, "com.zyvex.vycode.$alias")
            val state = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            if (pm.getComponentEnabledSetting(target) != state) pm.setComponentEnabledSetting(target, state, PackageManager.DONT_KILL_APP)
        }
        // Aktifkan yang baru dulu agar selalu ada satu ikon
        runCatching {
            val wanted = theme?.alias ?: "IconNormal"
            set(wanted, true)
            (listOf("IconNormal") + eventThemes.map { it.alias }).filter { it != wanted }.forEach { set(it, false) }
        }
    }
}

private class Flake(var x: Float, var y: Float, val radius: Float, val speed: Float, val drift: Float)

// Salju turun dan menumpuk di bawah layar; tidak menghalangi sentuhan
@Composable
private fun Snow() {
    val flakes = remember { List(90) { Flake(Random.nextFloat(), Random.nextFloat() - 1f, Random.nextFloat() * 3f + 1.5f, Random.nextFloat() * .09f + .05f, Random.nextFloat() * .04f - .02f) } }
    val pile = remember { FloatArray(48) }
    var frame by remember { mutableLongStateOf(0) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { time ->
            val step = if (last == 0L) 0f else ((time - last) / 1e9f).coerceAtMost(.05f)
            last = time
            flakes.forEach { f ->
                f.y += f.speed * step
                f.x = (f.x + f.drift * step + 1f) % 1f
                val column = (f.x * pile.size).toInt().coerceIn(0, pile.size - 1)
                if (f.y >= 1f - pile[column]) {
                    pile[column] = (pile[column] + .0016f).coerceAtMost(.045f)
                    // Sedikit merata ke kolom sebelah
                    if (column > 0) pile[column - 1] = maxOf(pile[column - 1], pile[column] - .006f)
                    if (column < pile.size - 1) pile[column + 1] = maxOf(pile[column + 1], pile[column] - .006f)
                    f.y = -.05f
                    f.x = Random.nextFloat()
                }
            }
            frame = time
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        if (frame < 0) return@Canvas
        flakes.forEach { drawCircle(Color.White.copy(alpha = .85f), it.radius * density, Offset(it.x * size.width, it.y * size.height)) }
        val path = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, size.height * (1f - pile[0]))
            pile.forEachIndexed { i, h -> lineTo(size.width * (i + .5f) / pile.size, size.height * (1f - h)) }
            lineTo(size.width, size.height * (1f - pile.last()))
            lineTo(size.width, size.height)
            close()
        }
        drawPath(path, Color.White.copy(alpha = .9f))
    }
}

// Emoji berjatuhan untuk event selain Natal
@Composable
private fun Falling(symbols: List<String>) {
    val items = remember(symbols) { List(28) { Flake(Random.nextFloat(), Random.nextFloat() * 1.2f - 1.2f, Random.nextFloat() * 8f + 12f, Random.nextFloat() * .08f + .06f, Random.nextFloat() * .06f - .03f) } }
    var frame by remember { mutableLongStateOf(0) }
    LaunchedEffect(symbols) {
        var last = 0L
        while (true) withFrameNanos { time ->
            val step = if (last == 0L) 0f else ((time - last) / 1e9f).coerceAtMost(.05f)
            last = time
            items.forEach { f ->
                f.y += f.speed * step
                f.x = (f.x + f.drift * step + 1f) % 1f
                if (f.y > 1.05f) { f.y = -.05f; f.x = Random.nextFloat() }
            }
            frame = time
        }
    }
    val ctx = LocalContext.current.applicationContext
    var images by remember(symbols) { mutableStateOf<List<android.graphics.Bitmap>>(emptyList()) }
    LaunchedEffect(symbols) {
        images = symbols.mapNotNull { symbol ->
            val name = Emoji.split(ctx, symbol).firstNotNullOfOrNull { it.second } ?: return@mapNotNull null
            val request = coil.request.ImageRequest.Builder(ctx).data("file:///android_asset/twemoji/$name.svg").size(96).allowHardware(false).build()
            (Emoji.loader(ctx).execute(request).drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
        }
    }
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG) }
    val box = remember { android.graphics.RectF() }
    Canvas(Modifier.fillMaxSize()) {
        if (frame < 0 || images.isEmpty()) return@Canvas
        items.forEachIndexed { i, f ->
            val side = f.radius * density
            box.set(f.x * size.width, f.y * size.height, f.x * size.width + side, f.y * size.height + side)
            drawContext.canvas.nativeCanvas.drawBitmap(images[i % images.size], null, box, paint)
        }
    }
}

// Kembang api untuk Tahun Baru
@Composable
private fun Fireworks() {
    var time by remember { mutableLongStateOf(0) }
    LaunchedEffect(Unit) { while (true) withFrameNanos { time = it } }
    val colors = listOf(Color(0xFFFF5A5F), Color(0xFFFFC83D), Color(0xFF34D17A), Color(0xFF3B9EFF), Color(0xFFB07CFF))
    Canvas(Modifier.fillMaxSize()) {
        repeat(3) { k ->
            val t = time / 1e9f / 1.6f + k / 3f
            val round = t.toInt()
            val p = t - round
            val random = Random(round * 31 + k)
            val center = Offset(size.width * (.15f + random.nextFloat() * .7f), size.height * (.12f + random.nextFloat() * .4f))
            val color = colors[random.nextInt(colors.size)].copy(alpha = (1f - p).coerceIn(0f, 1f))
            repeat(24) { i ->
                val angle = i / 24f * 6.2832f
                val reach = 110f * density * (1f - (1f - p) * (1f - p))
                drawCircle(color, 2.5f * density, Offset(center.x + cos(angle) * reach, center.y + sin(angle) * reach + p * p * 40f * density))
            }
        }
    }
}

// Lapisan event di atas seluruh layar, diperiksa tiap menit
@Composable
fun EventLayer() {
    val ctx = LocalContext.current.applicationContext
    LaunchedEffect(Unit) {
        while (true) {
            withContext(Dispatchers.IO) { runCatching { JSONObject(Api.call(ctx, "/event")).optString("event") }.getOrNull() }
                ?.let { Event.save(ctx, it) }
            delay(60000)
        }
    }
    val theme = Event.theme ?: return
    if (theme.particles.isEmpty()) Snow()
    else {
        if (theme.id == "tahunbaru") Fireworks()
        Falling(theme.particles)
    }
}

@Composable
fun EventTag() {
    val theme = Event.theme ?: return
    var countdown by remember { mutableStateOf("") }
    LaunchedEffect(theme.id) {
        while (theme.id == "tahunbaru") {
            val now = Calendar.getInstance()
            val next = Calendar.getInstance().apply { clear(); set(now.get(Calendar.YEAR) + 1, 0, 1) }
            val left = (next.timeInMillis - now.timeInMillis) / 1000
            // Sepanjang 1 Januari tampilkan ucapan, bukan hitung mundur
            countdown = if (now.get(Calendar.DAY_OF_YEAR) == 1) " ${now.get(Calendar.YEAR)}!"
                else " · ${left / 86400}h ${left % 86400 / 3600}j ${left % 3600 / 60}m ${left % 60}d lagi"
            delay(1000)
        }
    }
    Box(Modifier.padding(16.dp, 4.dp).clip(CircleShape).background(Color(theme.color)).padding(12.dp, 4.dp)) {
        T(theme.label.substringBefore(' ') + " " + theme.greeting + countdown, 12, Color.White, true)
    }
}
