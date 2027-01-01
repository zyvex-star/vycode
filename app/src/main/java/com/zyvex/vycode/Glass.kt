package com.zyvex.vycode

import android.os.Build
import android.view.WindowManager
import android.webkit.MimeTypeMap
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import java.io.File

// Cahaya warna lembut di belakang, supaya permukaan kaca terlihat tembus
@Composable
fun GlassBackdrop() {
    if (!Options.glass) return
    val accent = Orange
    Canvas(Modifier.fillMaxSize()) {
        fun blob(color: Color, x: Float, y: Float, radius: Float) {
            val center = Offset(size.width * x, size.height * y)
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = .45f), Color.Transparent), center, size.width * radius), size.width * radius, center)
        }
        blob(accent, .1f, .12f, .75f)
        blob(Color(0xFF0A84FF), .95f, .42f, .7f)
        blob(Color(0xFFBF5AF2), .2f, .85f, .8f)
    }
}

// Garis tepi mengilap khas kaca
fun Modifier.glassEdge(shape: Shape): Modifier = if (!Options.glass) this else border(1.dp,
    Brush.linearGradient(listOf(Color.White.copy(alpha = .45f), Color.White.copy(alpha = .06f), Color.White.copy(alpha = .22f))), shape)

// Android 12 ke atas: latar di belakang dialog benar-benar diburamkan
@Composable
fun BlurBehind() {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        if (Build.VERSION.SDK_INT >= 31 && Options.glass) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = 60 }
        }
    }
}

// Preview hanya boleh membaca file di dalam folder proyeknya
class ProjectPreview(private val folder: File) : WebViewClient() {
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        if (request.url.host != HOST) return null
        val missing = WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), "".byteInputStream())
        val root = folder.canonicalPath + File.separator
        val file = File(folder, request.url.path.orEmpty().trimStart('/')).canonicalFile
        if (!file.path.startsWith(root) || !file.isFile) return missing
        val type = when (val ext = file.extension.lowercase()) {
            "js", "mjs" -> "text/javascript"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
        return WebResourceResponse(type, "UTF-8", file.inputStream())
    }

    companion object {
        const val HOST = "preview.vycode.local"
    }
}
