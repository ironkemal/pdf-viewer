package com.ironkemal.caki.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Cihaz içinde (internetsiz) metin tanıma: Google ML Kit, Latin alfabesi (Türkçe dahil). */
object Ocr {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    class NotReady : Exception(
        "Metin tanıma modülü Google Play hizmetleri tarafından indiriliyor. İnternete bağlıyken birkaç dakika sonra tekrar deneyin."
    )

    private fun recognizeBlocking(bmp: Bitmap): Text = try {
        Tasks.await(recognizer.process(InputImage.fromBitmap(bmp, 0)))
    } catch (e: java.util.concurrent.ExecutionException) {
        val c = e.cause
        if (c is MlKitException && c.errorCode == MlKitException.UNAVAILABLE) throw NotReady()
        throw (c as? Exception) ?: e
    }

    /** Resimdeki metni satır satır döndürür. */
    suspend fun recognize(bmp: Bitmap): String = withContext(Dispatchers.IO) { toPlain(recognizeBlocking(bmp)) }

    private fun toPlain(t: Text): String =
        t.textBlocks.joinToString("\n\n") { b -> b.lines.joinToString("\n") { it.text } }.trim()

    /**
     * Taranmış PDF'in sayfalarını tanır. Zaten metin içeren sayfalar atlanır.
     * @return sayfa → satırlar (punto, sol üst kökenli) ve düz metin
     */
    suspend fun recognizePdf(
        src: File, onPageText: (Int, String) -> Unit = { _, _ -> }, onProgress: (Int, Int) -> Unit,
    ): Pair<Map<Int, List<OcrLine>>, String> = withContext(Dispatchers.IO) {
        val sizes = PdfCore.visibleSizes(src)
        val hasText = PdfCore.pagesWithText(src)
        val result = HashMap<Int, List<OcrLine>>()
        val plain = StringBuilder()
        ParcelFileDescriptor.open(src, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                for (i in 0 until r.pageCount) {
                    withContext(Dispatchers.Main) { onProgress(i + 1, r.pageCount) }
                    if (i in hasText) continue
                    val (wPt, hPt) = sizes.getOrElse(i) { 595f to 842f }
                    r.openPage(i).use { p ->
                        val scale = minOf(3f, 2200f / maxOf(p.width, p.height))
                        val bw = (p.width * scale).toInt().coerceAtLeast(1)
                        val bh = (p.height * scale).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        val t = recognizeBlocking(bmp)
                        bmp.recycle()
                        val sx = wPt / bw
                        val sy = hPt / bh
                        val lines = t.textBlocks.flatMap { it.lines }.mapNotNull { ln ->
                            val b = ln.boundingBox ?: return@mapNotNull null
                            OcrLine(ln.text, b.left * sx, b.top * sy, b.right * sx, b.bottom * sy)
                        }
                        result[i] = lines
                        val txt = toPlain(t)
                        onPageText(i, txt)
                        if (txt.isNotEmpty()) plain.append("— Sayfa ${i + 1} —\n").append(txt).append("\n\n")
                    }
                }
            }
        }
        result to plain.toString().trim()
    }

    /** Taranmış PDF'i aranabilir/seçilebilir hale getirir. Tanınan sayfa sayısını ve metni döndürür. */
    suspend fun makeSearchable(context: Context, src: File, out: File, onProgress: (Int, Int) -> Unit): Pair<Int, String> {
        val (lines, plain) = recognizePdf(src, onProgress = onProgress)
        val pages = lines.count { it.value.isNotEmpty() }
        if (pages > 0) withContext(Dispatchers.IO) { PdfCore.addTextLayer(src, out, lines, PdfAndroid.font(context)) }
        return pages to plain
    }
}
