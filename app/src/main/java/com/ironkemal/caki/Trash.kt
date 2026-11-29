package com.ironkemal.caki

import android.content.Context
import android.media.MediaScannerConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class TrashItem(
    val id: String,
    /** Özgün tam yol (geri yüklemede buraya döner) */
    val path: String,
    val name: String,
    val deletedAt: Long,
    val size: Long,
    val isDir: Boolean,
) {
    val daysLeft: Int get() = (Trash.KEEP_DAYS - ((System.currentTimeMillis() - deletedAt) / 86_400_000L)).toInt().coerceAtLeast(0)
}

/**
 * Çöp kutusu: silinen dosya/klasörler ana bellekteki gizli bir klasöre taşınır, [KEEP_DAYS] gün sonra
 * kendiliğinden silinir. Yolu bilinmeyen (başka uygulamaya ait) dosyalar doğrudan silinir.
 */
object Trash {
    const val KEEP_DAYS = 30
    private const val PREFS = "trash"
    private const val KEY = "items"
    private const val DIR = ".InfinityFile-CopKutusu"

    fun dir(): File = File(Storage.root, DIR)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun list(context: Context): List<TrashItem> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TrashItem(o.getString("id"), o.getString("path"), o.getString("name"), o.getLong("at"),
                    o.optLong("size", -1), o.optBoolean("dir", false))
            }.filter { File(dir(), it.id).exists() }.sortedByDescending { it.deletedAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    private fun save(context: Context, items: List<TrashItem>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(JSONObject().put("id", it.id).put("path", it.path).put("name", it.name).put("at", it.deletedAt)
                .put("size", it.size).put("dir", it.isDir))
        }
        prefs(context).edit().putString(KEY, arr.toString()).apply()
    }

    private fun allPaths(f: File): List<String> =
        if (f.isDirectory) f.walkTopDown().filter { it.isFile }.map { it.absolutePath }.toList() else listOf(f.absolutePath)

    private fun scan(context: Context, paths: List<String>) {
        if (paths.isNotEmpty()) MediaScannerConnection.scanFile(context, paths.toTypedArray(), null, null)
    }

    /** Çöp kutusuna taşınabilir mi (yolu biliniyor ve yazma izni var mı)? */
    fun canTrash(context: Context, doc: Doc): Boolean {
        val f = doc.file ?: return false
        if (!f.exists() || !Storage.hasAllFilesAccess(context) || f.parentFile?.canWrite() != true) return false
        // Çöp kutusunun kendisindekiler kalıcı silinir
        return !f.absolutePath.startsWith(dir().absolutePath)
    }

    /**
     * Belgeyi çöp kutusuna taşır; taşınamıyorsa kalıcı siler.
     * @return true: çöp kutusuna taşındı, false: kalıcı silindi
     */
    suspend fun deleteOrTrash(context: Context, doc: Doc): Boolean = withContext(Dispatchers.IO) {
        if (!canTrash(context, doc)) {
            val f = doc.file
            if (f != null && f.isDirectory) {
                val paths = allPaths(f)
                if (!f.deleteRecursively()) throw IllegalStateException("Silinemedi")
                scan(context, paths)
            } else FileOps.delete(context, doc)
            return@withContext false
        }
        val src = doc.file!!
        val root = dir().apply { mkdirs() }
        File(root, ".nomedia").let { if (!it.exists()) it.createNewFile() }
        val id = System.currentTimeMillis().toString(36) + "-" + (1000..9999).random()
        val holder = File(root, id).apply { mkdirs() }
        val target = File(holder, src.name)
        val paths = allPaths(src)
        val size = if (src.isDirectory) src.walkTopDown().filter { it.isFile }.sumOf { it.length() } else src.length()
        val isDir = src.isDirectory
        if (!src.renameTo(target)) {
            // Farklı birimde (SD kart) olabilir: kopyala ve sil
            if (isDir) src.copyRecursively(target) else src.copyTo(target)
            if (!src.deleteRecursively()) {
                target.deleteRecursively(); holder.delete()
                throw IllegalStateException("Silinemedi")
            }
        }
        scan(context, paths)
        synchronized(this@Trash) {
            save(context, listOf(TrashItem(id, src.absolutePath, src.name, System.currentTimeMillis(), size, isDir)) + list(context))
        }
        Recents.remove(context, doc.uri)
        if (isDir) Favorites.removeUnder(context, src.absolutePath) else Favorites.remove(context, Favorites.keyOf(doc))
        true
    }

    /** Özgün yerine geri koyar (aynı adda dosya varsa "ad (2)"). Geri konan dosyayı döndürür. */
    suspend fun restore(context: Context, item: TrashItem): File = withContext(Dispatchers.IO) {
        val holder = File(dir(), item.id)
        val stored = File(holder, item.name)
        require(stored.exists()) { "Dosya çöp kutusunda bulunamadı" }
        val origin = File(item.path)
        val parent = origin.parentFile ?: Storage.root
        parent.mkdirs()
        val target = if (origin.exists()) BulkOps.uniqueTarget(parent, item.name) else origin
        if (!stored.renameTo(target)) {
            if (stored.isDirectory) stored.copyRecursively(target) else stored.copyTo(target)
            stored.deleteRecursively()
        }
        holder.deleteRecursively()
        synchronized(this@Trash) { save(context, list(context).filterNot { it.id == item.id }) }
        scan(context, allPaths(target))
        target
    }

    suspend fun deleteForever(context: Context, items: List<TrashItem>) = withContext(Dispatchers.IO) {
        val ids = items.map { it.id }.toSet()
        items.forEach { File(dir(), it.id).deleteRecursively() }
        synchronized(this@Trash) { save(context, list(context).filterNot { it.id in ids }) }
    }

    suspend fun empty(context: Context) = withContext(Dispatchers.IO) {
        dir().listFiles()?.forEach { if (it.name != ".nomedia") it.deleteRecursively() }
        save(context, emptyList())
    }

    fun totalSize(items: List<TrashItem>) = items.sumOf { it.size.coerceAtLeast(0) }

    /** Süresi dolanları (30 gün) siler; uygulama açılışında arka planda çağrılır. */
    fun purgeOldAsync(context: Context) {
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (!Storage.hasAllFilesAccess(app)) return@launch
                val old = list(app).filter { it.daysLeft <= 0 }
                if (old.isNotEmpty()) deleteForever(app, old)
                // Listede olmayan, KEEP_DAYS'ten eski artık klasörler
                val known = list(app).map { it.id }.toSet()
                val limit = System.currentTimeMillis() - KEEP_DAYS * 86_400_000L
                dir().listFiles()?.forEach {
                    if (it.isDirectory && it.name !in known && it.lastModified() < limit) it.deleteRecursively()
                }
            } catch (_: Exception) {
            }
        }
    }
}
