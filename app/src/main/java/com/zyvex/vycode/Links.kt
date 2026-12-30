package com.zyvex.vycode

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import org.json.JSONObject

// domain ke nama logo
private val sites = mapOf("github.com" to "github", "gitlab.com" to "gitlab", "instagram.com" to "instagram", "tiktok.com" to "tiktok",
    "youtube.com" to "youtube", "youtu.be" to "youtube", "facebook.com" to "facebook", "fb.com" to "facebook", "x.com" to "x", "twitter.com" to "x",
    "threads.net" to "threads", "threads.com" to "threads", "t.me" to "telegram", "wa.me" to "whatsapp", "whatsapp.com" to "whatsapp",
    "discord.gg" to "discord", "discord.com" to "discord", "linkedin.com" to "linkedin", "twitch.tv" to "twitch", "spotify.com" to "spotify",
    "reddit.com" to "reddit", "medium.com" to "medium", "dev.to" to "devdotto", "stackoverflow.com" to "stackoverflow", "npmjs.com" to "npm",
    "figma.com" to "figma", "behance.net" to "behance", "dribbble.com" to "dribbble", "pinterest.com" to "pinterest", "snapchat.com" to "snapchat",
    "line.me" to "line", "steamcommunity.com" to "steam", "shopee.co.id" to "shopee", "codepen.io" to "codepen", "replit.com" to "replit", "ko-fi.com" to "kofi")

// Dicocokkan dari nama host, bukan isi tautan, supaya logo tidak bisa dipalsukan
private fun siteOf(url: String): String? {
    val host = Uri.parse(url).host?.lowercase() ?: return null
    return sites.entries.firstOrNull { host == it.key || host.endsWith("." + it.key) }?.value
}

fun links(u: JSONObject): List<String> = u.optJSONArray("links")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()

private var loader: ImageLoader? = null

@Composable
internal fun LinkLogo(url: String, size: Int, m: Modifier = Modifier) {
    val ctx = LocalContext.current.applicationContext
    val images = loader ?: ImageLoader.Builder(ctx).components { add(SvgDecoder.Factory()) }.build().also { loader = it }
    val site = siteOf(url)
    Box(m.size(size.dp).clip(CircleShape).background(Color.White), Alignment.Center) {
        if (site == null) Ic(Icons.Outlined.Language, Color(0xFF3B3B3F), size * 6 / 10)
        else AsyncImage("file:///android_asset/social/$site.svg", site, images, Modifier.size((size * 6 / 10).dp))
    }
}

private fun open(c: Context, url: String) {
    if (url.startsWith("https://")) runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

// Deretan logo; ketuk untuk membuka aplikasinya
@Composable
internal fun LinkRow(list: List<String>) {
    val ctx = LocalContext.current.applicationContext
    Column(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        list.chunked(6).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { url -> LinkLogo(url, 44, Modifier.tap { open(ctx, url) }) }
            }
        }
    }
}
