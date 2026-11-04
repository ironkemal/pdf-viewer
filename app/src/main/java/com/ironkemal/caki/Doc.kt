package com.ironkemal.caki

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File

/**
 * Açılmış bir dosya. [file] yalnızca gerçek dosya yolu bilindiğinde doludur
 * (o zaman yeniden adlandırma / silme doğrudan yapılabilir).
 */
data class Doc(
    val uri: Uri,
    val file: File?,
    val name: String,
    val mime: String?,
    val size: Long,
    val lastModified: Long,
) {
    val kind: FileKind get() = FileKind.detect(name, mime)

    companion object {
        fun fromFile(file: File): Doc = Doc(
            uri = Uri.fromFile(file),
            file = file,
            name = file.name,
            mime = mimeForName(file.name),
            size = file.length(),
            lastModified = file.lastModified(),
        )

        fun mimeForName(name: String): String? {
            val ext = FileKind.extensionOf(name)
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: FileKind.fallbackMime(name)
        }

        /** content:// ya da file:// adresinden belge bilgisi çıkarır. */
        fun resolve(context: Context, uri: Uri, typeHint: String? = null): Doc {
            if (uri.scheme == ContentResolver.SCHEME_FILE) {
                val f = File(uri.path ?: "")
                return fromFile(f).copy(mime = mimeForName(f.name) ?: typeHint)
            }
            var name: String? = null
            var size = -1L
            var modified = 0L
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (ni >= 0 && !c.isNull(ni)) name = c.getString(ni)
                        val si = c.getColumnIndex(OpenableColumns.SIZE)
                        if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                        val mi = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                        if (mi >= 0 && !c.isNull(mi)) modified = c.getLong(mi)
                        if (modified == 0L) {
                            val di = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                            if (di >= 0 && !c.isNull(di)) modified = c.getLong(di) * 1000
                        }
                    }
                }
            } catch (_: Exception) {
            }
            val file = guessFile(context, uri)?.takeIf { it.exists() }
            val resolvedName = name ?: file?.name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "dosya"
            val providerMime = try { context.contentResolver.getType(uri) } catch (_: Exception) { null }
            val mime = providerMime?.takeIf { it != "application/octet-stream" }
                ?: typeHint?.takeIf { it != "*/*" && it != "application/octet-stream" }
                ?: mimeForName(resolvedName)
                ?: providerMime
            return Doc(
                uri = uri,
                file = file,
                name = resolvedName,
                mime = mime,
                size = if (size >= 0) size else file?.length() ?: -1,
                lastModified = if (modified > 0) modified else file?.lastModified() ?: 0,
            )
        }

        /** Bilinen sağlayıcılar için content:// adresinin gerçek dosya yolunu bulur. */
        private fun guessFile(context: Context, uri: Uri): File? {
            try {
                val authority = uri.authority ?: return null
                val root = Environment.getExternalStorageDirectory().absolutePath
                if (DocumentsContract.isDocumentUri(context, uri)) {
                    val id = DocumentsContract.getDocumentId(uri)
                    when (authority) {
                        "com.android.externalstorage.documents" -> {
                            val type = id.substringBefore(':')
                            val rel = id.substringAfter(':', "")
                            return if (type.equals("primary", true)) File(root, rel)
                            else File("/storage/$type", rel)
                        }
                        "com.android.providers.downloads.documents" -> {
                            if (id.startsWith("raw:")) return File(id.removePrefix("raw:"))
                        }
                    }
                }
                if (authority == "media" || authority == MediaStore.AUTHORITY ||
                    authority == "com.android.providers.media.documents"
                ) {
                    @Suppress("DEPRECATION")
                    val col = MediaStore.MediaColumns.DATA
                    val target = if (authority == "com.android.providers.media.documents") {
                        val id = DocumentsContract.getDocumentId(uri).substringAfter(':')
                        val type = DocumentsContract.getDocumentId(uri).substringBefore(':')
                        val base = when (type) {
                            "image" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                            "video" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                            else -> MediaStore.Files.getContentUri("external")
                        }
                        Uri.withAppendedPath(base, id)
                    } else uri
                    context.contentResolver.query(target, arrayOf(col), null, null, null)?.use { c ->
                        if (c.moveToFirst() && !c.isNull(0)) return File(c.getString(0))
                    }
                }
                // Bazı dosya yöneticileri /storage/emulated/0/... yolunu doğrudan içerir
                val path = uri.path
                if (path != null) {
                    val idx = path.indexOf("/storage/")
                    if (idx >= 0) return File(path.substring(idx))
                }
            } catch (_: Exception) {
            }
            return null
        }
    }
}
