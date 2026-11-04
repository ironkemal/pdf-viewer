package com.ironkemal.caki

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

data class RecentItem(
    val uri: String,
    val path: String?,
    val name: String,
    val mime: String?,
    val size: Long,
    val openedAt: Long,
)

/** Son açılan dosyalar (en fazla 60). */
object Recents {
    private const val PREFS = "recents"
    private const val KEY = "items"
    private const val MAX = 60

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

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
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    private fun save(context: Context, items: List<RecentItem>) {
        val arr = JSONArray()
        items.take(MAX).forEach {
            arr.put(JSONObject().apply {
                put("uri", it.uri)
                put("path", it.path ?: "")
                put("name", it.name)
                put("mime", it.mime ?: "")
                put("size", it.size)
                put("at", it.openedAt)
            })
        }
        prefs(context).edit().putString(KEY, arr.toString()).apply()
    }

    @Synchronized
    fun add(context: Context, doc: Doc) {
        // Önbellekteki geçici dosyaları (zip içinden açılanlar vb.) listeye alma
        if (doc.file?.absolutePath?.startsWith(context.cacheDir.absolutePath) == true) return
        val key = doc.file?.absolutePath
        val items = list(context).filterNot { it.uri == doc.uri.toString() || (key != null && it.path == key) }
        val item = RecentItem(doc.uri.toString(), doc.file?.absolutePath, doc.name, doc.mime, doc.size, System.currentTimeMillis())
        save(context, listOf(item) + items)
        if (doc.uri.scheme == "content") {
            try {
                context.contentResolver.takePersistableUriPermission(
                    doc.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
                // Kalıcı izin verilmeyen sağlayıcılar (ör. mesajlaşma uygulamaları) için normal.
            }
        }
    }

    @Synchronized
    fun remove(context: Context, uri: Uri) {
        save(context, list(context).filterNot { it.uri == uri.toString() })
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
