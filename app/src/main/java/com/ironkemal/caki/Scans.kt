package com.ironkemal.caki

import android.content.Context
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import com.ironkemal.caki.viewer.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Taranan belgelerin kaydı. */
object Scans {
    const val FOLDER = "Infinity File Taramalar"
    /** Önceki sürümlerin tarama klasörü (Taramalar listesinde görünmeye devam etsin) */
    const val LEGACY_FOLDER = "Çakı Taramalar"

    fun defaultName(): String =
        "Tarama " + SimpleDateFormat("yyyy-MM-dd HH.mm", Locale("tr")).format(Date())

    /**
     * Tarayıcının ürettiği PDF'i varsayılan yere kaydeder:
     * izin varsa Belgeler/Infinity File Taramalar, yoksa İndirilenler/Infinity File Taramalar.
     */
    fun pdfName(rawName: String): String {
        var name = FileOps.safeName(rawName.trim().ifEmpty { defaultName() })
        if (!name.endsWith(".pdf", ignoreCase = true)) name += ".pdf"
        return name
    }

    /** Tarama sonucunu (geçici adres) önbellekte bir dosyaya kopyalar. */
    suspend fun toTemp(context: Context, source: Uri, rawName: String): File = withContext(Dispatchers.IO) {
        val tmp = FileOps.newTempFile(context, pdfName(rawName))
        context.contentResolver.openInputStream(source)!!.use { i -> tmp.outputStream().use { i.copyTo(it) } }
        tmp
    }

    suspend fun save(context: Context, source: Uri, rawName: String): Doc = withContext(Dispatchers.IO) {
        val name = pdfName(rawName)
        val tmp = toTemp(context, source, name)
        if (Storage.hasAllFilesAccess(context)) {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), FOLDER)
            dir.mkdirs()
            var target = File(dir, name)
            var i = 2
            while (target.exists()) {
                target = File(dir, name.removeSuffix(".pdf") + " ($i).pdf"); i++
            }
            tmp.inputStream().use { inp -> target.outputStream().use { inp.copyTo(it) } }
            MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf("application/pdf"), null)
            Doc.fromFile(target)
        } else {
            FileOps.saveToDownloads(context, name, "application/pdf", tmp, FOLDER)
        }
    }

    /** Yedek yol (Google tarayıcısı yoksa): seçilen resimleri sırayla A4 sayfalara yerleştirip PDF yapar. */
    suspend fun imagesToPdf(context: Context, uris: List<Uri>): Uri = withContext(Dispatchers.IO) {
        val pdf = PdfDocument()
        try {
            uris.forEachIndexed { index, uri ->
                val bmp = ImageIO.load(context, Doc.resolve(context, uri), maxSide = 2000)
                val landscape = bmp.width > bmp.height
                val pw = if (landscape) 842 else 595
                val ph = if (landscape) 595 else 842
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(pw, ph, index + 1).create())
                val m = 18f
                val s = minOf((pw - 2 * m) / bmp.width, (ph - 2 * m) / bmp.height)
                val w = bmp.width * s
                val h = bmp.height * s
                val l = (pw - w) / 2
                val t = (ph - h) / 2
                page.canvas.drawBitmap(bmp, null, RectF(l, t, l + w, t + h), Paint(Paint.FILTER_BITMAP_FLAG))
                pdf.finishPage(page)
                bmp.recycle()
            }
            val out = FileOps.newTempFile(context, defaultName() + ".pdf")
            out.outputStream().use { pdf.writeTo(it) }
            Uri.fromFile(out)
        } finally {
            pdf.close()
        }
    }
}
