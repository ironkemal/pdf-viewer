package com.ironkemal.caki

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/** Depolama temizliği için taramalar (MediaStore üzerinden; "Tüm dosyalara erişim" gerekir). */
object StorageScan {
    data class Item(val file: File, val size: Long, val modified: Long)
    data class Space(val total: Long, val free: Long)

    @Suppress("DEPRECATION")
    private const val DATA = MediaStore.MediaColumns.DATA

    fun space(): Space = try {
        val s = StatFs(Environment.getExternalStorageDirectory().absolutePath)
        Space(s.totalBytes, s.availableBytes)
    } catch (_: Exception) {
        Space(0, 0)
    }

    private fun skip(path: String) =
        path.contains("/.") || path.contains("/Android/data/") || path.contains("/Android/obb/")

    private fun query(context: Context, selection: String, args: Array<String>, order: String, limit: Int = 5000): List<Item> {
        val out = ArrayList<Item>()
        context.contentResolver.query(
            MediaStore.Files.getContentUri("external"),
            arrayOf(DATA, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED),
            selection, args, order,
        )?.use { c ->
            while (c.moveToNext() && out.size < limit) {
                val p = c.getString(0) ?: continue
                if (skip(p)) continue
                val f = File(p)
                if (!f.isFile) continue
                out += Item(f, c.getLong(1), c.getLong(2) * 1000)
            }
        }
        return out
    }

    fun largeFiles(context: Context, minBytes: Long = 50L * 1024 * 1024): List<Item> =
        query(context, "${MediaStore.MediaColumns.SIZE} >= ?", arrayOf(minBytes.toString()),
            "${MediaStore.MediaColumns.SIZE} DESC", 300)

    fun apkFiles(context: Context): List<Item> =
        query(context, "$DATA LIKE ?", arrayOf("%.apk"), "${MediaStore.MediaColumns.SIZE} DESC", 500)

    /** WhatsApp'ın kendi medya klasörlerindeki, [days] günden eski dosyalar. */
    fun oldWhatsApp(context: Context, days: Int = 90): List<Item> {
        val before = (System.currentTimeMillis() - days * 86_400_000L) / 1000
        return query(
            context,
            "($DATA LIKE ? OR $DATA LIKE ?) AND ${MediaStore.MediaColumns.DATE_MODIFIED} < ?",
            arrayOf("%/WhatsApp/Media/%", "%/WhatsApp Business/Media/%", before.toString()),
            "${MediaStore.MediaColumns.SIZE} DESC",
        )
    }

    /** İndirilenler klasöründeki, [days] günden eski dosyalar. */
    @Suppress("DEPRECATION")
    fun oldDownloads(context: Context, days: Int = 90): List<Item> {
        val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath
        val before = (System.currentTimeMillis() - days * 86_400_000L) / 1000
        return query(context, "$DATA LIKE ? AND ${MediaStore.MediaColumns.DATE_MODIFIED} < ?",
            arrayOf("$dl/%", before.toString()), "${MediaStore.MediaColumns.SIZE} DESC")
    }

    private fun hash(f: File): String {
        val md = MessageDigest.getInstance("MD5")
        val len = f.length()
        RandomAccessFile(f, "r").use { raf ->
            val buf = ByteArray(64 * 1024)
            if (len <= 16L * 1024 * 1024) {
                while (true) { val n = raf.read(buf); if (n <= 0) break; md.update(buf, 0, n) }
            } else {
                // Büyük dosyalarda baş, orta ve son 64 KB + boyut
                for (pos in listOf(0L, len / 2, len - buf.size)) {
                    raf.seek(pos); val n = raf.read(buf); if (n > 0) md.update(buf, 0, n)
                }
                md.update(len.toString().toByteArray())
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Aynı içerikli dosya grupları (önce boyuta, sonra özete göre). Her grupta en eski dosya
     * "asıl" kabul edilir ve listenin başındadır.
     */
    fun duplicates(context: Context, minBytes: Long = 100L * 1024, onProgress: (Int, Int) -> Unit = { _, _ -> }): List<List<Item>> {
        val all = query(context, "${MediaStore.MediaColumns.SIZE} >= ?", arrayOf(minBytes.toString()),
            "${MediaStore.MediaColumns.SIZE} DESC", 20000)
        val bySize = all.groupBy { it.size }.values.filter { it.size > 1 }
        val total = bySize.sumOf { it.size }
        var done = 0
        val groups = ArrayList<List<Item>>()
        for (same in bySize) {
            val byHash = same.groupBy {
                done++
                if (done % 10 == 0) onProgress(done, total)
                try { hash(it.file) } catch (_: Exception) { it.file.absolutePath }
            }
            for (g in byHash.values) if (g.size > 1) groups += g.sortedBy { it.modified }
        }
        return groups.sortedByDescending { g -> g.drop(1).sumOf { it.size } }
    }
}
