package com.ironkemal.caki.pdf

import android.content.Context
import android.net.Uri
import com.ironkemal.caki.AppInfo
import com.ironkemal.caki.BulkOps
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileOps
import com.ironkemal.caki.Storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Araçlarda kullanılan PDF: özgün belge + okunabilir, şifresi çözülmüş çalışma kopyası. */
class PdfSource(val doc: Doc, val work: File, val wasEncrypted: Boolean)

/** Kaydedilen sonuç: tek dosya ya da bir klasördeki birden çok dosya. */
class PdfResult(val docs: List<Doc>, val where: String, val folder: File? = null, val text: String? = null)

object PdfFiles {

    fun docFromString(context: Context, s: String): Doc =
        if (s.startsWith("/")) Doc.fromFile(File(s)) else Doc.resolve(context, Uri.parse(s))

    fun tempDir(context: Context): File =
        File(context.cacheDir, "pdftools/" + System.nanoTime()).apply { mkdirs() }

    /**
     * Belgeyi araçlar için hazırlar. Şifreliyse [askPassword] ile şifre sorulur (null = vazgeç);
     * çalışma kopyası şifresiz hale getirilir.
     */
    suspend fun prepare(context: Context, doc: Doc, askPassword: suspend (name: String, wrong: Boolean) -> String?): PdfSource? {
        PdfAndroid.init(context)
        val readable = withContext(Dispatchers.IO) {
            doc.file?.takeIf { it.canRead() } ?: FileOps.cacheCopy(context, doc)
        }
        val locked = withContext(Dispatchers.IO) { PdfCore.needsPassword(readable) }
        if (!locked) {
            // Sahip şifresi (yazdırma/kopyalama kısıtı) olanlar da çözülmüş kopyayla çalışsın
            val restricted = withContext(Dispatchers.IO) {
                try { PdfCore.load(readable).use { it.isEncrypted } } catch (_: Exception) { false }
            }
            if (!restricted) return PdfSource(doc, readable, false)
            val out = File(tempDir(context), FileOps.safeName(doc.name))
            withContext(Dispatchers.IO) { PdfCore.load(readable).use { it.isAllSecurityToBeRemoved = true; it.save(out) } }
            return PdfSource(doc, out, false)
        }
        var wrong = false
        while (true) {
            val pw = askPassword(doc.name, wrong) ?: return null
            val out = File(tempDir(context), FileOps.safeName(doc.name))
            try {
                withContext(Dispatchers.IO) { PdfCore.decrypt(readable, out, pw) }
                return PdfSource(doc, out, true)
            } catch (_: PdfPasswordException) {
                wrong = true
            }
        }
    }

    /** Sonucun kaydedileceği klasör: özgün dosyanın klasörü yazılabiliyorsa o, değilse null (İndirilenler'e gider). */
    private fun writableDirOf(context: Context, doc: Doc): File? =
        doc.file?.parentFile?.takeIf { it.canWrite() && Storage.hasAllFilesAccess(context) }

    /** Tek dosyayı özgün belgenin yanına (olmazsa İndirilenler/Infinity File) yeni adla kaydeder. */
    suspend fun saveNew(context: Context, base: Doc, tmp: File, name: String): PdfResult = withContext(Dispatchers.IO) {
        val dir = writableDirOf(context, base)
        if (dir != null) {
            val target = BulkOps.uniqueTarget(dir, name)
            tmp.copyTo(target)
            android.media.MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), null, null)
            PdfResult(listOf(Doc.fromFile(target)), dir.name)
        } else {
            val d = FileOps.saveToDownloads(context, name, Doc.mimeForName(name), tmp)
            PdfResult(listOf(d), "İndirilenler/${AppInfo.DOWNLOAD_DIR}")
        }
    }

    /** Birden çok dosyayı yeni bir klasörde toplar. */
    suspend fun saveMany(context: Context, base: Doc, files: List<File>, folderName: String): PdfResult = withContext(Dispatchers.IO) {
        val dir = writableDirOf(context, base)
        if (dir != null) {
            val folder = BulkOps.uniqueTarget(dir, folderName).apply { mkdirs() }
            val docs = files.map { f ->
                val t = File(folder, f.name)
                f.copyTo(t, overwrite = true)
                Doc.fromFile(t)
            }
            android.media.MediaScannerConnection.scanFile(context, docs.map { it.file!!.absolutePath }.toTypedArray(), null, null)
            PdfResult(docs, "${dir.name}/${folder.name}", folder)
        } else {
            val sub = AppInfo.DOWNLOAD_DIR + "/" + FileOps.safeName(folderName)
            val docs = files.map { FileOps.saveToDownloads(context, it.name, Doc.mimeForName(it.name), it, sub) }
            PdfResult(docs, "İndirilenler/$sub")
        }
    }

    fun baseName(name: String) = name.substringBeforeLast('.').ifEmpty { name }
}
