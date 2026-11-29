package com.ironkemal.caki.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.ThumbnailUtils
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ironkemal.caki.FileKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import java.io.File

/** Listelerdeki küçük resimler: PDF ilk sayfa, fotoğraf, video karesi. Bellekte önbelleklenir. */
object Thumbnails {
    private const val PX = 144
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    /** Küçük resmi üretilemeyenler (tekrar denenmesin) */
    private val failed = java.util.Collections.synchronizedSet(HashSet<String>())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val io = Dispatchers.IO.limitedParallelism(3)

    fun supports(kind: FileKind) = kind == FileKind.PDF || kind == FileKind.IMAGE || kind == FileKind.VIDEO

    private fun key(f: File) = f.absolutePath + ":" + f.lastModified() + ":" + f.length()

    fun cached(f: File): Bitmap? = cache.get(key(f))

    suspend fun load(f: File, kind: FileKind): Bitmap? {
        val k = key(f)
        cache.get(k)?.let { return it }
        if (k in failed) return null
        return withContext(io) {
            val b = try { make(f, kind) } catch (_: Throwable) { null }
            if (b != null) cache.put(k, b) else failed += k
            b
        }
    }

    private fun make(f: File, kind: FileKind): Bitmap? {
        if (!f.canRead() || f.length() == 0L) return null
        return when (kind) {
            FileKind.PDF -> ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { r ->
                    if (r.pageCount == 0) return null
                    r.openPage(0).use { p ->
                        val w = PX
                        val h = (w * p.height.toFloat() / p.width).toInt().coerceIn(16, PX * 2)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
            FileKind.IMAGE -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ThumbnailUtils.createImageThumbnail(f, Size(PX, PX), null)
            } else {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.absolutePath, o)
                var s = 1
                while (o.outWidth / (s * 2) >= PX && o.outHeight / (s * 2) >= PX) s *= 2
                BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
            }
            FileKind.VIDEO -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ThumbnailUtils.createVideoThumbnail(f, Size(PX, PX), null)
            } else {
                @Suppress("DEPRECATION")
                ThumbnailUtils.createVideoThumbnail(f.absolutePath, android.provider.MediaStore.Images.Thumbnails.MINI_KIND)
            }
            else -> null
        }
    }
}

/** Dosya simgesi yerine (destekleniyorsa) küçük resim; yüklenene kadar simge görünür. */
@Composable
fun FileThumb(file: File?, kind: FileKind, size: Dp = 40.dp) {
    val supported = file != null && Thumbnails.supports(kind)
    var img by remember(file?.absolutePath) {
        mutableStateOf<ImageBitmap?>(if (supported) Thumbnails.cached(file!!)?.asImageBitmap() else null)
    }
    if (supported) {
        LaunchedEffect(file!!.absolutePath, file.lastModified()) {
            if (img == null) img = Thumbnails.load(file, kind)?.asImageBitmap()
        }
    }
    val shape = RoundedCornerShape(6.dp)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        val i = img
        if (i != null) {
            Image(
                i, null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(shape).background(androidx.compose.ui.graphics.Color.White, shape),
            )
        } else {
            Icon(iconFor(kind), null, tint = colorFor(kind))
        }
    }
}
