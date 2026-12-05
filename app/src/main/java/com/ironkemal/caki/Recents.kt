package com.ironkemal.caki

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class RecentItem(
    val uri: String,
    val path: String?,
    val name: String,
    val mime: String?,
    val size: Long,
    val openedAt: Long,
    /** Başka uygulamadan geçici izinle gelen dosyanın uygulama içi kopyası (izin bitince kullanılır). */
    val copy: String? = null,
)

/** Son açılan dosyalar (en fazla 60). */
object Recents {
    private const val PREFS = "recents"
    private const val KEY = "items"
    private const val MAX = 60
    /** Bundan büyük dosyaların kopyası tutulmaz. */
    private const val MAX_COPY_BYTES = 100L * 1024 * 1024

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun copiesDir(context: Context) = File(context.filesDir, "recent-copies")

    @Synchronized
    fun list(context: Context): List<RecentItem> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                RecentItem(
                    uri = o.getString("uri"),
                    path = o.optString("path").ifEmpty { null },
                    name = o.optString("name", "dosya"),
                    mime = o.optString("mime").ifEmpty { null },
                    size = o.optLong("size", -1),
                    openedAt = o.optLong("at", 0),
                    copy = o.optString("copy").ifEmpty { null },
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    private fun save(context: Context, items: List<RecentItem>) {
        val kept = items.take(MAX)
        val arr = JSONArray()
        kept.forEach {
            arr.put(JSONObject().apply {
                put("uri", it.uri)
                put("path", it.path ?: "")
                put("name", it.name)
                put("mime", it.mime ?: "")
                put("size", it.size)
                put("at", it.openedAt)
                put("copy", it.copy ?: "")
            })
        }
        prefs(context).edit().putString(KEY, arr.toString()).apply()
        pruneCopies(context, kept)
    }

    /** Listede artık olmayan kopyaları sil. */
    private fun pruneCopies(context: Context, kept: List<RecentItem>) {
        val used = kept.mapNotNull { it.copy?.let { c -> File(c).parentFile?.absolutePath } }.toSet()
        copiesDir(context).listFiles()?.forEach { dir ->
            if (dir.absolutePath !in used) dir.deleteRecursively()
        }
    }

    private fun hasPersistedRead(context: Context, uri: Uri) =
        context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }

    private fun hash(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(20)

    /** Uygulamanın kendi oluşturduğu adresler (kopyalar, önbellek) listeye girmez. */
    private fun isInternal(context: Context, doc: Doc): Boolean {
        if (doc.uri.authority == FileOps.authority(context)) return true
        val p = doc.file?.absolutePath ?: (if (doc.uri.scheme == "file") doc.uri.path else null) ?: return false
        return p.startsWith(context.cacheDir.absolutePath) || p.startsWith(context.filesDir.absolutePath)
    }

    /** IO iş parçacığında çağrılmalı (gerekirse dosyayı kopyalar). */
    @Synchronized
    fun add(context: Context, doc: Doc) {
        if (isInternal(context, doc)) return
        val key = doc.file?.absolutePath
        val old = list(context)
        val previous = old.firstOrNull { it.uri == doc.uri.toString() }
        val items = old.filterNot { it.uri == doc.uri.toString() || (key != null && it.path == key) }

        var copy: String? = null
        if (doc.uri.scheme == "content" && doc.file == null) {
            try {
                context.contentResolver.takePersistableUriPermission(doc.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
                // Kalıcı izin verilmeyen sağlayıcılar (WhatsApp, Dosyalar, e-posta…) için normal.
            }
            if (!hasPersistedRead(context, doc.uri)) {
                // Geçici izin uygulama kapanınca biter; paylaş/aç sonradan çalışsın diye kopyasını sakla.
                copy = previous?.copy?.takeIf { File(it).exists() } ?: makeCopy(context, doc)
            }
        }
        val item = RecentItem(
            doc.uri.toString(), key, doc.name, doc.mime, doc.size, System.currentTimeMillis(), copy
        )
        save(context, listOf(item) + items)
    }

    private fun makeCopy(context: Context, doc: Doc): String? {
        if (doc.size > MAX_COPY_BYTES) return null
        return try {
            val dir = File(copiesDir(context), hash(doc.uri.toString())).apply { mkdirs() }
            val out = File(dir, FileOps.safeName(doc.name))
            context.contentResolver.openInputStream(doc.uri)?.use { i -> out.outputStream().use { i.copyTo(it) } }
                ?: return null
            if (out.length() > MAX_COPY_BYTES) { dir.deleteRecursively(); null } else out.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Listedeki bir öğeyi açılabilir/paylaşılabilir belgeye çevirir:
     * gerçek dosya yolu → kalıcı izinli adres → uygulama içi kopya → (son çare) özgün adres.
     */
    fun docOf(context: Context, item: RecentItem): Doc {
        val path = item.path
        if (path != null && File(path).exists()) return Doc.fromFile(File(path))
        val uri = Uri.parse(item.uri)
        val copy = item.copy?.let { File(it) }?.takeIf { it.exists() }
        if (uri.scheme == "content" && !hasPersistedRead(context, uri) && copy != null) {
            return Doc(FileOps.providerUri(context, copy), null, item.name, item.mime, copy.length(), item.openedAt)
        }
        return Doc(uri, null, item.name, item.mime, item.size, item.openedAt)
    }

    @Synchronized
    fun remove(context: Context, uri: Uri) {
        save(context, list(context).filterNot { it.uri == uri.toString() })
    }

    @Synchronized
    fun removeAll(context: Context, uris: Collection<String>) {
        val set = uris.toSet()
        save(context, list(context).filterNot { it.uri in set })
    }

    @Synchronized
    fun replace(context: Context, old: Uri, newDoc: Doc) {
        save(context, list(context).map {
            if (it.uri == old.toString()) it.copy(uri = newDoc.uri.toString(), path = newDoc.file?.absolutePath, name = newDoc.name)
            else it
        })
    }

    @Synchronized
    fun clear(context: Context) = save(context, emptyList())
}
