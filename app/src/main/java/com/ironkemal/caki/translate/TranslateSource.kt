package com.ironkemal.caki.translate

import android.content.Context
import com.ironkemal.caki.ContentSearch
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileKind
import com.ironkemal.caki.FileOps
import com.ironkemal.caki.pdf.Ocr
import com.ironkemal.caki.pdf.PdfCore
import com.ironkemal.caki.pdf.PdfFiles
import com.ironkemal.caki.pdf.PdfSource
import com.ironkemal.caki.viewer.ImageIO
import com.ironkemal.caki.viewer.decode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Belgenin sayfa sayfa paragrafları. [note]: kullanıcıya gösterilecek eksiklik (ör. okunamayan taranmış sayfa). */
class TranslateSource(val pages: List<List<String>>, val note: String? = null) {
    companion object {
        fun supports(kind: FileKind) =
            kind == FileKind.PDF || kind == FileKind.WORD || kind == FileKind.TEXT || kind == FileKind.IMAGE

        private const val MAX_TEXT = 3 * 1024 * 1024
        private const val MIN_CHARS = 20

        /** [work]: kaydedilmemiş düzenlemeleri içeren geçici dosya. Şifre sorulup vazgeçilirse null döner. */
        suspend fun load(
            context: Context, doc: Doc, kind: FileKind, work: File?,
            askPassword: suspend (String, Boolean) -> String?, onStatus: (String) -> Unit,
        ): TranslateSource? = when (kind) {
            FileKind.PDF -> {
                val src = if (work != null) PdfSource(doc, work, false) else PdfFiles.prepare(context, doc, askPassword)
                src?.let { pdf(it.work, onStatus) }
            }
            FileKind.IMAGE -> {
                onStatus("Resimdeki yazı okunuyor")
                val bmp = withContext(Dispatchers.IO) { ImageIO.load(context, if (work != null) Doc.fromFile(work) else doc) }
                TranslateSource(listOf(TextFlow.paragraphs(Ocr.recognize(bmp), reflow = true)))
            }
            FileKind.WORD -> withContext(Dispatchers.IO) {
                val f = doc.file?.takeIf { it.canRead() } ?: FileOps.cacheCopy(context, doc)
                TranslateSource(listOf(TextFlow.paragraphs(ContentSearch.xmlText(f, "word/document.xml"), reflow = false)))
            }
            else -> withContext(Dispatchers.IO) {
                val bytes = FileOps.open(context, doc).use { it.readBytes() }
                if (bytes.size > MAX_TEXT) throw IllegalStateException("Dosya çeviri için çok büyük (3 MB üstü)")
                val text = decode(bytes).first
                // Elle satırlanmış metin (e-posta gibi) toplanır; uzun satırlılar zaten paragraf
                TranslateSource(listOf(TextFlow.paragraphs(text, reflow = text.lineSequence().all { it.length <= 100 })))
            }
        }

        private suspend fun pdf(file: File, onStatus: (String) -> Unit): TranslateSource {
            onStatus("Metin okunuyor")
            val pages = withContext(Dispatchers.IO) { PdfCore.extractPages(file) }.toMutableList()
            var note: String? = null
            if (pages.any { p -> p.count { !it.isWhitespace() } < MIN_CHARS }) {
                try {
                    Ocr.recognizePdf(file, onPageText = { i, t -> if (t.isNotBlank()) pages[i] = t }) { i, n ->
                        onStatus("Taranmış sayfalar okunuyor ($i/$n)")
                    }
                } catch (e: Ocr.NotReady) {
                    if (pages.all { it.isBlank() }) throw e
                    note = "Bazı sayfalar taranmış resim; metin tanıma modülü henüz inmediği için çevrilemedi."
                }
            }
            return TranslateSource(pages.map { TextFlow.paragraphs(it, reflow = true) }, note)
        }
    }
}
