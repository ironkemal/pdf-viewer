package com.ironkemal.caki

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

object FileOps {

    fun authority(context: Context) = context.packageName + ".files"

    fun providerUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, authority(context), file)

    /** Dosya yolu biliniyor ve yazılabiliyorsa true. */
    fun canEditFile(context: Context, doc: Doc): Boolean {
        val f = doc.file ?: return false
        return f.exists() && Storage.hasAllFilesAccess(context) && (f.parentFile?.canWrite() == true)
    }

    private fun documentFlags(context: Context, uri: Uri): Int {
        if (!DocumentsContract.isDocumentUri(context, uri)) return 0
        return try {
            context.contentResolver.query(
                uri, arrayOf(DocumentsContract.Document.COLUMN_FLAGS), null, null, null
            )?.use { c -> if (c.moveToFirst()) c.getInt(0) else 0 } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    fun canRename(context: Context, doc: Doc): Boolean =
        canEditFile(context, doc) ||
            documentFlags(context, doc.uri) and DocumentsContract.Document.FLAG_SUPPORTS_RENAME != 0

    fun canDelete(context: Context, doc: Doc): Boolean =
        canEditFile(context, doc) ||
            documentFlags(context, doc.uri) and DocumentsContract.Document.FLAG_SUPPORTS_DELETE != 0

    /** Yeni adla güncellenmiş belgeyi döndürür; hata olursa istisna fırlatır. */
    suspend fun rename(context: Context, doc: Doc, newNameRaw: String): Doc = withContext(Dispatchers.IO) {
        var newName = newNameRaw.trim().replace('/', '_')
        require(newName.isNotEmpty()) { "Ad boş olamaz" }
        val oldExt = FileKind.extensionOf(doc.name)
        if (oldExt.isNotEmpty() && FileKind.extensionOf(newName).isEmpty()) newName = "$newName.$oldExt"
        if (newName == doc.name) return@withContext doc
        if (canEditFile(context, doc)) {
            val src = doc.file!!
            val dst = File(src.parentFile, newName)
            if (dst.exists()) throw IllegalStateException("Bu adda bir dosya zaten var")
            if (!src.renameTo(dst)) throw IllegalStateException("Yeniden adlandırılamadı")
            scan(context, src, dst)
            val renamed = Doc.fromFile(dst)
            Recents.replace(context, doc.uri, renamed)
            Favorites.move(context, Favorites.keyOf(doc), Favorites.keyOf(renamed))
            return@withContext renamed
        }
        if (DocumentsContract.isDocumentUri(context, doc.uri)) {
            val newUri = DocumentsContract.renameDocument(context.contentResolver, doc.uri, newName)
                ?: throw IllegalStateException("Yeniden adlandırılamadı")
            val renamed = Doc.resolve(context, newUri)
            Recents.replace(context, doc.uri, renamed)
            Favorites.move(context, Favorites.keyOf(doc), Favorites.keyOf(renamed))
            return@withContext renamed
        }
        throw IllegalStateException(
            "Bu dosya başka bir uygulamaya ait; yeniden adlandırılamıyor. \"Kopyasını kaydet\" ile farklı adla kaydedebilirsiniz."
        )
    }

    suspend fun delete(context: Context, doc: Doc) = withContext(Dispatchers.IO) {
        if (canEditFile(context, doc)) {
            val f = doc.file!!
            if (!f.delete()) throw IllegalStateException("Silinemedi")
            scan(context, f)
        } else if (DocumentsContract.isDocumentUri(context, doc.uri)) {
            if (!DocumentsContract.deleteDocument(context.contentResolver, doc.uri)) {
                throw IllegalStateException("Silinemedi")
            }
        } else {
            throw IllegalStateException("Bu dosya başka bir uygulamaya ait; silinemiyor.")
        }
        Recents.remove(context, doc.uri)
        Favorites.remove(context, Favorites.keyOf(doc))
    }

    private fun scan(context: Context, vararg files: File) {
        MediaScannerConnection.scanFile(context, files.map { it.absolutePath }.toTypedArray(), null, null)
    }

    fun open(context: Context, doc: Doc): InputStream =
        context.contentResolver.openInputStream(doc.uri)
            ?: throw IllegalStateException("Dosya açılamadı")

    /** Paylaşmak/yazdırmak için belgenin önbellekte bir kopyasını oluşturur (adı korunur). */
    suspend fun cacheCopy(context: Context, doc: Doc): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "share/" + System.nanoTime()).apply { mkdirs() }
        val out = File(dir, safeName(doc.name))
        open(context, doc).use { input -> out.outputStream().use { input.copyTo(it) } }
        out
    }

    fun newTempFile(context: Context, name: String): File {
        val dir = File(context.cacheDir, "share/" + System.nanoTime()).apply { mkdirs() }
        return File(dir, safeName(name))
    }

    fun safeName(name: String) = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "dosya" }

    /** Paylaşım için uygun bir content:// adresi. */
    suspend fun shareableUri(context: Context, doc: Doc): Uri {
        val f = doc.file
        if (f != null && f.canRead()) {
            return try { providerUri(context, f) } catch (_: Exception) { providerUri(context, cacheCopy(context, doc)) }
        }
        return providerUri(context, cacheCopy(context, doc))
    }

    fun share(context: Context, uri: Uri, mime: String?, name: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime ?: "*/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "Paylaş: $name").apply {
            putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, ViewerActivity::class.java)))
        }
        context.startActivity(chooser)
    }

    suspend fun shareDoc(context: Context, doc: Doc) {
        share(context, shareableUri(context, doc), doc.mime, doc.name)
    }

    suspend fun openWith(context: Context, doc: Doc) {
        val uri = shareableUri(context, doc)
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, doc.mime ?: "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(view, "Birlikte aç").apply {
            putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, ViewerActivity::class.java)))
        }
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Bu dosyayı açabilecek başka uygulama yok", Toast.LENGTH_LONG).show()
        }
    }

    /** Akışı kullanıcının seçtiği hedefe (CreateDocument sonucu) yazar. */
    suspend fun writeTo(context: Context, target: Uri, source: () -> InputStream) = withContext(Dispatchers.IO) {
        val out = context.contentResolver.openOutputStream(target, "wt")
            ?: throw IllegalStateException("Hedef açılamadı")
        out.use { o -> source().use { it.copyTo(o) } }
    }

    /**
     * Belgenin üzerine yazar. Yol biliniyorsa önce geçici dosyaya yazıp yer değiştirir;
     * değilse sağlayıcı izin veriyorsa doğrudan yazar. Yazılamıyorsa false döner.
     */
    suspend fun overwrite(context: Context, doc: Doc, data: File): Boolean = withContext(Dispatchers.IO) {
        if (canEditFile(context, doc)) {
            val target = doc.file!!
            val tmp = File(target.parentFile, ".${target.name}.caki-tmp")
            try {
                data.inputStream().use { i -> tmp.outputStream().use { i.copyTo(it) } }
                if (!target.delete() || !tmp.renameTo(target)) {
                    // yer değiştirme başarısızsa içeriği doğrudan kopyala
                    data.inputStream().use { i -> target.outputStream().use { i.copyTo(it) } }
                }
                scan(context, target)
                return@withContext true
            } finally {
                tmp.delete()
            }
        }
        if (doc.uri.scheme == "content") {
            return@withContext try {
                val out = context.contentResolver.openOutputStream(doc.uri, "wt") ?: return@withContext false
                out.use { o -> data.inputStream().use { it.copyTo(o) } }
                true
            } catch (_: Exception) {
                false
            }
        }
        false
    }

    /** "İndirilenler/Çakı" klasörüne kaydeder (izin gerektirmez). Kaydedilen belgeyi döndürür. */
    suspend fun saveToDownloads(context: Context, name: String, mime: String?, data: File, subDir: String = AppInfo.DOWNLOAD_DIR): Doc =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    if (mime != null) put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + subDir)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Kaydedilemedi")
                context.contentResolver.openOutputStream(uri)!!.use { o -> data.inputStream().use { it.copyTo(o) } }
                Doc.resolve(context, uri)
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), subDir)
                dir.mkdirs()
                var target = File(dir, safeName(name))
                var i = 1
                while (target.exists()) {
                    val base = name.substringBeforeLast('.')
                    val ext = FileKind.extensionOf(name)
                    target = File(dir, safeName("$base ($i)" + if (ext.isNotEmpty()) ".$ext" else ""))
                    i++
                }
                data.inputStream().use { i2 -> target.outputStream().use { i2.copyTo(it) } }
                scan(context, target)
                Doc.fromFile(target)
            }
        }
}
