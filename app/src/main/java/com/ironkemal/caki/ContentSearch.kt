package com.ironkemal.caki

import android.content.Context
import com.ironkemal.caki.pdf.PdfAndroid
import com.ironkemal.caki.ui.Category
import com.ironkemal.caki.ui.FileEntry
import com.ironkemal.caki.ui.FileQueries
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile

/** Dosya içeriğinde arama (PDF, Word, OpenDocument, metin). Çıkarılan metin önbelleğe yazılır. */
object ContentSearch {
    data class Hit(val entry: FileEntry, val snippet: String)

    private val tr = Locale("tr")
    private val textExts = setOf("txt", "md", "csv", "json", "xml", "log", "html", "htm", "ini", "srt")
    private const val MAX_PDF = 40L * 1024 * 1024
    private const val MAX_OTHER = 15L * 1024 * 1024

    private fun cacheDir(context: Context) = File(context.cacheDir, "textindex").apply { mkdirs() }

    private fun cacheFile(context: Context, f: File): File {
        val key = f.absolutePath + "|" + f.lastModified() + "|" + f.length()
        val h = MessageDigest.getInstance("MD5").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(cacheDir(context), "$h.txt")
    }

    fun supports(name: String): Boolean {
        val e = FileKind.extensionOf(name)
        return e == "pdf" || e == "docx" || e == "odt" || e in textExts
    }

    /** Dosyanın düz metni (önbellekten ya da çıkararak). Desteklenmiyorsa null. */
    fun textOf(context: Context, f: File): String? {
        val ext = FileKind.extensionOf(f.name)
        if (!supports(f.name)) return null
        if (f.length() > (if (ext == "pdf") MAX_PDF else MAX_OTHER)) return null
        val c = cacheFile(context, f)
        if (c.exists()) return try { c.readText() } catch (_: Exception) { null }
        val text = try {
            when (ext) {
                "pdf" -> { PdfAndroid.init(context); com.ironkemal.caki.pdf.PdfCore.extractText(f) }
                "docx" -> xmlText(f, "word/document.xml")
                "odt" -> xmlText(f, "content.xml")
                else -> f.readText()
            }
        } catch (_: Throwable) {
            ""
        }
        try { c.writeText(text) } catch (_: Exception) {}
        return text
    }

    /** docx/odt içindeki XML'den yazıları çıkarır (paragraf sonlarında satır atlar). */
    internal fun xmlText(f: File, entry: String): String = ZipFile(f).use { z ->
        val e = z.getEntry(entry) ?: return ""
        val xml = z.getInputStream(e).bufferedReader().readText()
        // Alan kodları, silinmiş (izlenen) yazı ve metin kutularının yedek kopyası görünen metin değildir
        xml.replace(Regex("<(w:instrText|w:delText|mc:Fallback)\\b[^>]*>.*?</\\1>", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("<w:br/>|<text:line-break/>"), " ")
            .replace(Regex("</(w:p|text:p|text:h)>"), "\n")
            .replace(Regex("<w:tab/>|<text:tab/>"), " ")
            .replace(Regex("<[^>]+>"), "")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
    }

    private fun norm(s: String) = s.lowercase(tr)

    private fun snippet(text: String, idx: Int, len: Int): String {
        val start = (idx - 40).coerceAtLeast(0)
        val end = (idx + len + 60).coerceAtMost(text.length)
        return (if (start > 0) "…" else "") + text.substring(start, end).replace(Regex("\\s+"), " ").trim() +
            (if (end < text.length) "…" else "")
    }

    /**
     * Belgelerde [query] arar. Bulunanlar [onHit] ile hemen bildirilir; [onProgress] (taranan, toplam).
     * [isCancelled] true dönerse durur.
     */
    fun search(
        context: Context, query: String,
        onProgress: (Int, Int) -> Unit, onHit: (Hit) -> Unit, isCancelled: () -> Boolean,
    ) {
        val q = norm(query.trim())
        if (q.length < 2) return
        val files = FileQueries.byCategory(context, Category.ALL, "", com.ironkemal.caki.ui.SortOrder.NEWEST, 20000)
            .filter { supports(it.name) }
        files.forEachIndexed { i, e ->
            if (isCancelled()) return
            onProgress(i + 1, files.size)
            val text = textOf(context, e.file) ?: return@forEachIndexed
            val idx = norm(text).indexOf(q)
            if (idx >= 0) onHit(Hit(e, snippet(text, idx, q.length)))
        }
    }
}
