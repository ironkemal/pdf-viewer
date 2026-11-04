package com.ironkemal.caki.ui

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileKind
import com.ironkemal.caki.Scans
import java.io.File
import java.text.Collator
import java.util.Locale

data class FileEntry(val file: File, val name: String, val size: Long, val modified: Long, val isDir: Boolean) {
    val kind: FileKind get() = FileKind.detect(name, null)

    fun toDoc() = Doc(Uri.fromFile(file), file, name, Doc.mimeForName(name), size, modified)
}

enum class Category(val label: String, val exts: List<String>, val pathContains: List<String> = emptyList()) {
    STARRED("★ Yıldızlı", emptyList()),
    DOCS("Belgeler", listOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "txt", "csv", "rtf")),
    PDF("PDF", listOf("pdf")),
    SCANS("Taramalar", listOf("pdf"), listOf(Scans.FOLDER, Scans.LEGACY_FOLDER)),
    WORD("Word", listOf("doc", "docx", "odt", "rtf")),
    EXCEL("Excel", listOf("xls", "xlsx", "ods", "csv")),
    SLIDES("Sunum", listOf("ppt", "pptx", "odp")),
    IMAGES("Resimler", listOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp")),
    VIDEO("Video", listOf("mp4", "mkv", "mov", "3gp", "webm", "avi")),
    AUDIO("Ses", listOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac", "amr")),
    ARCHIVES("Arşivler", listOf("zip", "rar", "7z")),
    ALL("Tümü", emptyList()),
}

enum class SortOrder(val label: String, val sql: String) {
    NEWEST("En yeni", "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"),
    OLDEST("En eski", "${MediaStore.MediaColumns.DATE_MODIFIED} ASC"),
    NAME("Ada göre", "${MediaStore.MediaColumns.DISPLAY_NAME} COLLATE NOCASE ASC"),
    LARGEST("En büyük", "${MediaStore.MediaColumns.SIZE} DESC"),
}

object FileQueries {
    private val tr = Locale("tr")
    private val collator: Collator = Collator.getInstance(tr).apply { strength = Collator.PRIMARY }

    @Suppress("DEPRECATION")
    private const val DATA = MediaStore.MediaColumns.DATA

    private fun selectionFor(category: Category, query: String): Pair<String, Array<String>> {
        val parts = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (category.exts.isEmpty()) {
            parts += "${MediaStore.MediaColumns.MIME_TYPE} IS NOT NULL AND ${MediaStore.MediaColumns.SIZE} > 0"
        } else {
            parts += category.exts.joinToString(" OR ", "(", ")") { "$DATA LIKE ?" }
            args += category.exts.map { "%.$it" }
        }
        if (category.pathContains.isNotEmpty()) {
            parts += category.pathContains.joinToString(" OR ", "(", ")") { "$DATA LIKE ?" }
            args += category.pathContains.map { "%/$it/%" }
        }
        val q = query.trim()
        if (q.isNotEmpty()) {
            // SQLite LIKE yalnız ASCII'de büyük/küçük harf duyarsız; Türkçe harfler için varyantlar.
            val variants = linkedSetOf(
                q, q.lowercase(tr), q.uppercase(tr),
                q.lowercase(tr).replaceFirstChar { it.titlecase(tr) },
            )
            parts += variants.joinToString(" OR ", "(", ")") { "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?" }
            args += variants.map { "%$it%" }
        }
        return parts.joinToString(" AND ") to args.toTypedArray()
    }

    private fun skip(path: String) =
        path.contains("/.") || path.contains("/Android/data/") || path.contains("/Android/obb/")

    /** MediaStore üzerinden cihazdaki dosyaları listeler. "Tüm dosyalara erişim" gerekir. */
    fun byCategory(
        context: Context,
        category: Category,
        query: String = "",
        sort: SortOrder = SortOrder.NEWEST,
        limit: Int = 3000,
    ): List<FileEntry> {
        val (selection, args) = selectionFor(category, query)
        val projection = arrayOf(
            DATA, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )
        val out = ArrayList<FileEntry>()
        context.contentResolver.query(
            MediaStore.Files.getContentUri("external"), projection, selection, args, sort.sql
        )?.use { c ->
            while (c.moveToNext() && out.size < limit) {
                val path = c.getString(0) ?: continue
                if (skip(path)) continue
                val f = File(path)
                val name = c.getString(1) ?: f.name
                out += FileEntry(f, name, c.getLong(2), c.getLong(3) * 1000, false)
            }
        }
        return out.filter { it.file.exists() }
    }

    /** Yıldızlı dosyalar (yalnızca hâlâ var olan, yolu bilinen dosyalar). */
    fun starred(context: Context, query: String = ""): List<FileEntry> {
        com.ironkemal.caki.Favorites.load(context)
        val q = query.trim().lowercase(tr)
        return com.ironkemal.caki.Favorites.keys.value
            .filter { it.startsWith("/") }
            .map { File(it) }
            .filter { it.isFile && (q.isEmpty() || it.name.lowercase(tr).contains(q)) }
            .map { FileEntry(it, it.name, it.length(), it.lastModified(), false) }
            .sortedByDescending { it.modified }
    }

    /** Her kategorideki dosya sayısı (çipler üzerinde gösterilir). */
    fun counts(context: Context): Map<Category, Int> = Category.entries.associateWith { cat ->
        if (cat == Category.STARRED) return@associateWith starred(context).size
        try {
            val (selection, args) = selectionFor(cat, "")
            context.contentResolver.query(
                MediaStore.Files.getContentUri("external"), arrayOf(DATA), selection, args, null
            )?.use { c ->
                var n = 0
                while (c.moveToNext()) {
                    val p = c.getString(0) ?: continue
                    if (!skip(p)) n++
                }
                n
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    fun listDir(dir: File, showHidden: Boolean): List<FileEntry> {
        val files = dir.listFiles() ?: return emptyList()
        return files
            .filter { showHidden || !it.name.startsWith(".") }
            .map { FileEntry(it, it.name, if (it.isDirectory) -1 else it.length(), it.lastModified(), it.isDirectory) }
            .sortedWith(compareBy<FileEntry> { !it.isDir }.thenComparator { a, b -> collator.compare(a.name, b.name) })
    }
}

/** Yıldızlılar en üstte; kendi içlerinde mevcut sıra korunur. */
fun List<FileEntry>.starredFirst(keys: Set<String>): List<FileEntry> =
    if (keys.isEmpty()) this else sortedBy { if (it.file.absolutePath in keys) 0 else 1 }
