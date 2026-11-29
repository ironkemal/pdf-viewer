package com.ironkemal.caki.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.File
import java.io.InputStream
import java.util.IdentityHashMap

/** PDF araçlarının Android'e özgü kısmı: PDFBox başlatma, küçültme, sayfaları resme çevirme. */
object PdfAndroid {
    private const val FONT_ASSET = "pdfjs/web/caki/LiberationSans-Regular.ttf"

    fun init(context: Context) {
        if (!PDFBoxResourceLoader.isReady()) PDFBoxResourceLoader.init(context.applicationContext)
    }

    /** Türkçe karakterleri de içeren gömülü yazı tipi. */
    fun font(context: Context): () -> InputStream = { context.assets.open(FONT_ASSET) }

    /**
     * Resimleri yeniden JPEG olarak sıkıştırıp küçültür. Metin/vektör içerik değişmez.
     * [quality] 0..1, [maxSide] resmin en uzun kenarı (piksel).
     */
    fun compress(context: Context, src: File, out: File, quality: Float = 0.6f, maxSide: Int = 1600, password: String? = null) {
        init(context)
        PdfCore.load(src, password).use { doc ->
            val done = IdentityHashMap<COSStream, PDImageXObject?>()
            val visited = IdentityHashMap<COSStream, Boolean>()
            for (page in doc.pages) compressResources(doc, page.resources, done, visited, quality, maxSide)
            doc.isAllSecurityToBeRemoved = password != null
            doc.save(out)
        }
    }

    private fun compressResources(
        doc: PDDocument, res: PDResources?, done: IdentityHashMap<COSStream, PDImageXObject?>,
        visited: IdentityHashMap<COSStream, Boolean>, quality: Float, maxSide: Int,
    ) {
        if (res == null) return
        for (name in res.xObjectNames.toList()) {
            val x = try { res.getXObject(name) } catch (_: Exception) { null } ?: continue
            when (x) {
                is PDImageXObject -> {
                    val key = x.cosObject
                    val replacement = if (done.containsKey(key)) done[key] else {
                        val r = try { recompress(doc, x, quality, maxSide) } catch (_: Throwable) { null }
                        done[key] = r
                        r
                    }
                    if (replacement != null) res.put(name, replacement)
                }
                is PDFormXObject -> {
                    if (visited.put(x.cosObject, true) == null) {
                        compressResources(doc, x.resources, done, visited, quality, maxSide)
                    }
                }
            }
        }
    }

    private fun recompress(doc: PDDocument, img: PDImageXObject, quality: Float, maxSide: Int): PDImageXObject? {
        if (img.isStencil) return null
        val w = img.width
        val h = img.height
        if (w * h < 250 * 250) return null // küçük resimlerde kazanç yok
        val originalLength = img.cosObject.length
        val longest = maxOf(w, h)
        var sub = 1
        while (longest / (sub * 2) >= maxSide) sub *= 2
        val decoded: Bitmap = img.getImage(null, sub) ?: return null
        val scale = minOf(1f, maxSide.toFloat() / maxOf(decoded.width, decoded.height))
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1), true)
        } else decoded
        // JPEG saydamlık taşımaz: beyaz zemine yerleştir
        val opaque = if (scaled.hasAlpha()) {
            val o = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(o).apply { drawColor(Color.WHITE); drawBitmap(scaled, 0f, 0f, null) }
            o
        } else scaled
        val jpg = JPEGFactory.createFromImage(doc, opaque, quality)
        // Saydamlık maskesi varsa koru
        img.cosObject.getItem(COSName.SMASK)?.let { jpg.cosObject.setItem(COSName.SMASK, it) }
        if (decoded !== scaled) decoded.recycle()
        if (opaque !== scaled) opaque.recycle()
        scaled.recycle()
        return if (jpg.cosObject.length < originalLength * 0.9) jpg else null
    }

    /** Sayfaları JPEG olarak [outDir]'e yazar ("ad - 01.jpg" …). Şifreli PDF'ler önce çözülmeli. */
    fun toImages(src: File, outDir: File, baseName: String, dpi: Int = 150, onProgress: (Int, Int) -> Unit = { _, _ -> }): List<File> {
        val result = ArrayList<File>()
        ParcelFileDescriptor.open(src, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                val n = r.pageCount
                val width = maxOf(2, n.toString().length)
                for (i in 0 until n) {
                    onProgress(i + 1, n)
                    r.openPage(i).use { p ->
                        var scale = dpi / 72f
                        // Çok büyük sayfalarda bellek taşmasın
                        while (p.width * scale * p.height * scale > 24_000_000) scale *= 0.8f
                        val bmp = Bitmap.createBitmap((p.width * scale).toInt(), (p.height * scale).toInt(), Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        val f = File(outDir, "$baseName - ${(i + 1).toString().padStart(width, '0')}.jpg")
                        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                        bmp.recycle()
                        result += f
                    }
                }
            }
        }
        return result
    }
}

/**
 * Küçük resim çizici: bir PDF'i açık tutar, sayfaları sırayla çizer.
 * PdfRenderer aynı anda tek sayfa açabildiği için çağrılar senkronize edilir.
 */
class PdfThumbs(file: File) : AutoCloseable {
    private val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(pfd)
    val pageCount: Int get() = renderer.pageCount

    @Synchronized
    fun render(index: Int, widthPx: Int): Bitmap = renderer.openPage(index).use { p ->
        val w = widthPx.coerceAtLeast(16)
        val h = (w * p.height.toFloat() / p.width).toInt().coerceAtLeast(16)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bmp
    }

    @Synchronized
    override fun close() {
        try { renderer.close() } catch (_: Exception) {}
        try { pfd.close() } catch (_: Exception) {}
    }
}
