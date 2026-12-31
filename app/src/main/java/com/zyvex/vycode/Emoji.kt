package com.zyvex.vycode

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.SvgDecoder

// Emoji digambar dari SVG Twemoji supaya tampilannya sama di semua HP
object Emoji {
    private var names: Set<String>? = null
    private var shared: ImageLoader? = null

    fun loader(c: Context): ImageLoader = shared
        ?: ImageLoader.Builder(c.applicationContext).components { add(SvgDecoder.Factory()) }.build().also { shared = it }

    private fun names(c: Context) = names
        ?: c.assets.list("twemoji").orEmpty().map { it.removeSuffix(".svg") }.toHashSet().also { names = it }

    // Nama file: kode titik dalam heksa; FE0F dibuang kecuali pada gabungan ber-ZWJ
    private fun key(codes: List<Int>): String {
        val kept = if (0x200D in codes) codes else codes.filter { it != 0xFE0F }
        return kept.joinToString("-") { Integer.toHexString(it) }
    }

    // Potongan teks: (teks asli, nama file emoji atau null)
    fun split(c: Context, text: String): List<Pair<String, String?>> {
        if (text.all { it.code < 0x2000 && it != '\uFE0F' && it != '\u20E3' }) return listOf(text to null)
        val set = names(c)
        val codes = text.codePoints().toArray()
        val parts = mutableListOf<Pair<String, String?>>()
        val plain = StringBuilder()
        var i = 0
        while (i < codes.size) {
            var found: String? = null
            var length = 0
            // Huruf dan angka biasa bukan emoji, kecuali diikuti FE0F atau tombol
            val may = codes[i] >= 0x2000 || (i + 1 < codes.size && (codes[i + 1] == 0xFE0F || codes[i + 1] == 0x20E3))
            if (may) for (n in minOf(10, codes.size - i) downTo 1) {
                val name = key(codes.copyOfRange(i, i + n).toList())
                if (name in set) { found = name; length = n; break }
            }
            if (found == null) {
                plain.appendCodePoint(codes[i])
                i++
            } else {
                if (plain.isNotEmpty()) { parts.add(plain.toString() to null); plain.clear() }
                parts.add(String(codes, i, length) to found)
                i += length
                if (i < codes.size && codes[i] == 0xFE0F) i++
            }
        }
        if (plain.isNotEmpty()) parts.add(plain.toString() to null)
        return parts
    }
}

@Composable
fun EmojiText(text: String, m: Modifier, color: Color, size: Int, weight: FontWeight, family: FontFamily,
              align: TextAlign, lines: Int = Int.MAX_VALUE) {
    val ctx = LocalContext.current
    val parts = remember(text) { Emoji.split(ctx, text) }
    val inline = mutableMapOf<String, InlineTextContent>()
    val styled = buildAnnotatedString {
        parts.forEach { (raw, name) ->
            if (name == null) append(raw)
            else {
                appendInlineContent(name, raw)
                inline[name] = InlineTextContent(Placeholder((size * 1.2).sp, (size * 1.2).sp, PlaceholderVerticalAlign.TextCenter)) {
                    AsyncImage("file:///android_asset/twemoji/$name.svg", raw, Emoji.loader(ctx), Modifier.fillMaxSize())
                }
            }
        }
    }
    Text(styled, m, color, size.sp, fontWeight = weight, fontFamily = family, textAlign = align, lineHeight = (size * 1.5).sp,
        maxLines = lines, overflow = TextOverflow.Ellipsis, inlineContent = inline)
}
