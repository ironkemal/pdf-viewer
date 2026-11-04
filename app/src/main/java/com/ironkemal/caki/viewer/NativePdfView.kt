package com.ironkemal.caki.viewer

import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** PdfRenderer tek seferde tek sayfa açabilir; erişimi sıraya sokar. */
private class RendererHolder(file: File) {
    private val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    val renderer = PdfRenderer(pfd)
    val lock = Mutex()
    val pageCount get() = renderer.pageCount

    fun close() {
        try { renderer.close() } catch (_: Exception) {}
        try { pfd.close() } catch (_: Exception) {}
    }
}

/**
 * Android'in yerleşik PDF çizicisiyle salt-okunur görünüm (pdf.js açılamazsa yedek).
 * İki parmakla yakınlaştırma, çift dokunuşla 2,5x / normal.
 */
@Composable
fun NativePdfView(file: File, modifier: Modifier = Modifier, onError: (String) -> Unit) {
    val holder = remember(file) {
        try { RendererHolder(file) } catch (e: Exception) {
            onError(
                if (e is SecurityException) "PDF parola korumalı; yerleşik görüntüleyici açamıyor."
                else "PDF açılamadı: ${e.message ?: e.javaClass.simpleName}"
            )
            null
        }
    }
    DisposableEffect(holder) { onDispose { holder?.close() } }
    if (holder == null) return

    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(Color(0xFFE0E0E0))
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    zoom = if (zoom > 1f) 1f else 2.5f
                    pan = Offset.Zero
                })
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, p, z, _ ->
                    zoom = (zoom * z).coerceIn(1f, 5f)
                    pan = if (zoom <= 1f) Offset.Zero else pan + p
                }
            },
    ) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }.roundToInt().coerceIn(200, 1800)
        LazyColumn(
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoom; scaleY = zoom
                translationX = pan.x; translationY = pan.y
            },
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(holder.pageCount) { index -> PdfPage(holder, index, widthPx) }
        }
    }
}

@Composable
private fun PdfPage(holder: RendererHolder, index: Int, widthPx: Int) {
    val bitmap by produceState<Bitmap?>(null, holder, index, widthPx) {
        value = withContext(Dispatchers.IO) {
            holder.lock.withLock {
                try {
                    holder.renderer.openPage(index).use { page ->
                        val h = (widthPx.toFloat() * page.height / page.width).roundToInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(AColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                } catch (_: Exception) {
                    null
                }
            }
        }
    }
    val b = bitmap
    if (b == null) {
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxWidth().aspectRatio(1f / 1.414f).background(Color.White)
        )
    } else {
        Image(
            b.asImageBitmap(), "Sayfa ${index + 1}",
            Modifier.fillMaxWidth().aspectRatio(b.width.toFloat() / b.height),
        )
    }
}
