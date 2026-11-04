package com.ironkemal.caki.ui

import android.content.Context
import android.net.Uri
import com.ironkemal.caki.Doc
import android.provider.MediaStore
import com.ironkemal.caki.FileKind
import java.io.File
import java.text.Collator
import java.util.Locale

data class FileEntry(val file: File, val name: String, val size: Long, val modified: Long, val isDir: Boolean) {
    val kind: FileKind get() = FileKind.detect(name, null)

    fun toDoc() = Doc(Uri.fromFile(file), file, name, Doc.mimeForName(name), size, modified)
}

enum class Category(val label: String, val exts: List<String>) {
    DOCS("Belgeler", listOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "txt", "csv", "rtf")),
    PDF("PDF", listOf("pdf")),
    WORD("Word", listOf("doc", "docx", "odt", "rtf")),
    EXCEL("Excel", listOf("xls", "xlsx", "ods", "csv")),
    IMAGES("Resimler", listOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp")),
    ARCHIVES("Arşivler", listOf("zip", "rar", "7z", "apk")),
    ALL("Tümü", emptyList()),
}

object FileQueries {
    private val collator: Collator = Collator.getInstance(Locale("tr")).apply { strength = Collator.PRIMARY }

    /** MediaStore üzerinden cihazdaki dosyaları (en yeni önce) listeler. "Tüm dosyalara erişim" gerekir. */
    fun byCategory(context: Context, category: Category, limit: Int = 2000): List<FileEntry> {
        val uri = MediaStore.Files.getContentUri("external")
        @Suppress("DEPRECATION")
        val dataCol = MediaStore.MediaColumns.DATA
        val projection = arrayOf(
            dataCol, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )
        val (selection, args) = if (category.exts.isEmpty()) {
            "${MediaStore.MediaColumns.MIME_TYPE} IS NOT NULL AND ${MediaStore.MediaColumns.SIZE} > 0" to emptyArray<String>()
        } else {
            category.exts.joinToString(" OR ", "(", ")") { "$dataCol LIKE ?" } to
                category.exts.map { "%.$it" }.toTypedArray()
        }
        val out = ArrayList<FileEntry>()
        context.contentResolver.query(
            uri, projection, selection, args, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        )?.use { c ->
            while (c.moveToNext() && out.size < limit) {
                val path = c.getString(0) ?: continue
                if (path.contains("/.") || path.contains("/Android/data/") || path.contains("/Android/obb/")) continue
                val f = File(path)
                val name = c.getString(1) ?: f.name
                out += FileEntry(f, name, c.getLong(2), c.getLong(3) * 1000, false)
            }
        }
        return out.filter { it.file.exists() }
    }

    fun listDir(dir: File, showHidden: Boolean): List<FileEntry> {
        val files = dir.listFiles() ?: return emptyList()
        return files
            .filter { showHidden || !it.name.startsWith(".") }
            .map { FileEntry(it, it.name, if (it.isDirectory) -1 else it.length(), it.lastModified(), it.isDirectory) }
            .sortedWith(compareBy<FileEntry> { !it.isDir }.thenComparator { a, b -> collator.compare(a.name, b.name) })
    }
}
