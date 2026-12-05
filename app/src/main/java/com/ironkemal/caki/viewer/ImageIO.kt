package com.ironkemal.caki.viewer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.pdf.PdfDocument
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileKind
import com.ironkemal.caki.FileOps
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

object ImageIO {
    /** Düzenleme için en uzun kenar sınırı (bellek dostu). */
    const val MAX_SIDE = 3264

    fun load(context: Context, doc: Doc, maxSide: Int = MAX_SIDE): Bitmap {
        val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val src = ImageDecoder.createSource(context.contentResolver, doc.uri)
            ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                val w = info.size.width
                val h = info.size.height
                val longest = max(w, h)
                if (longest > maxSide) {
                    val s = maxSide.toFloat() / longest
                    decoder.setTargetSize((w * s).roundToInt().coerceAtLeast(1), (h * s).roundToInt().coerceAtLeast(1))
                }
            }
        } else {
            loadLegacy(context, doc, maxSide)
        }
        return if (bmp.config == Bitmap.Config.ARGB_8888) bmp else bmp.copy(Bitmap.Config.ARGB_8888, false)
    }

    private fun loadLegacy(context: Context, doc: Doc, maxSide: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        FileOps.open(context, doc).use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = FileOps.open(context, doc).use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IllegalStateException("Resim çözülemedi")
        val longest = max(bmp.width, bmp.height)
        if (longest > maxSide) {
            val s = maxSide.toFloat() / longest
            bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * s).roundToInt(), (bmp.height * s).roundToInt(), true)
        }
        val orientation = try {
            FileOps.open(context, doc).use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            else -> return bmp
        }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    @Suppress("DEPRECATION")
    fun formatFor(name: String): Bitmap.CompressFormat = when (FileKind.extensionOf(name)) {
        "png" -> Bitmap.CompressFormat.PNG
        "webp" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY
            else Bitmap.CompressFormat.WEBP
        else -> Bitmap.CompressFormat.JPEG
    }

    /** Bitmap'i (adı korunarak) önbellekte bir dosyaya yazar. Biçim yazılamıyorsa JPEG'e çevirir. */
    fun writeTemp(context: Context, bitmap: Bitmap, name: String): File {
        val ext = FileKind.extensionOf(name)
        val supported = ext in setOf("jpg", "jpeg", "png", "webp")
        val outName = if (supported) name else name.substringBeforeLast('.') + ".jpg"
        val f = FileOps.newTempFile(context, outName)
        f.outputStream().use { bitmap.compress(formatFor(outName), 92, it) }
        return f
    }

    /** Resmi A4 sayfaya sığdırarak tek sayfalık PDF oluşturur. */
    fun toPdf(context: Context, bitmap: Bitmap, name: String): File {
        val pageW = 595
        val pageH = 842
        val landscape = bitmap.width > bitmap.height
        val pw = if (landscape) pageH else pageW
        val ph = if (landscape) pageW else pageH
        val margin = 24f
        val pdf = PdfDocument()
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(pw, ph, 1).create())
        val s = minOf((pw - 2 * margin) / bitmap.width, (ph - 2 * margin) / bitmap.height)
        val dw = bitmap.width * s
        val dh = bitmap.height * s
        val left = (pw - dw) / 2
        val top = (ph - dh) / 2
        page.canvas.drawBitmap(
            bitmap, null,
            android.graphics.RectF(left, top, left + dw, top + dh),
            android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        )
        pdf.finishPage(page)
        val f = FileOps.newTempFile(context, name.substringBeforeLast('.') + ".pdf")
        f.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        return f
    }

    /** En uzun kenarı [maxSide] olacak şekilde küçültüp JPEG olarak geçici dosyaya yazar. */
    fun resizedJpeg(context: Context, bitmap: Bitmap, maxSide: Int, quality: Int, originalName: String): File {
        val scale = minOf(1f, maxSide.toFloat() / maxOf(bitmap.width, bitmap.height))
        val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, w, h, true) else bitmap
        val opaque = if (scaled.hasAlpha()) {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                android.graphics.Canvas(it).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(scaled, 0f, 0f, null) }
            }
        } else scaled
        val base = originalName.substringBeforeLast('.').ifEmpty { "resim" }
        val out = FileOps.newTempFile(context, "$base (${w}x$h).jpg")
        out.outputStream().use { opaque.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        if (opaque !== scaled && opaque !== bitmap) opaque.recycle()
        if (scaled !== bitmap) scaled.recycle()
        return out
    }
}
