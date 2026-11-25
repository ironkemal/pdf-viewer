package com.ironkemal.caki

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Birden çok dosya/klasör üzerinde yapılan işlemler (çoklu paylaş, sil, kopyala, taşı, ZIP). */
object BulkOps {

    private fun scan(context: Context, paths: Collection<String>) {
        if (paths.isEmpty()) return
        MediaScannerConnection.scanFile(context, paths.toTypedArray(), null, null)
    }

    private fun allFiles(f: File): List<File> =
        if (f.isDirectory) f.walkTopDown().filter { it.isFile }.toList() else listOf(f)

    /** Hedef klasörde çakışmayan ad: "ad (2).uzantı". */
    fun uniqueTarget(dir: File, name: String): File {
        var target = File(dir, FileOps.safeName(name))
        if (!target.exists()) return target
        val ext = if (File(dir, name).isDirectory) "" else FileKind.extensionOf(name)
        val base = if (ext.isNotEmpty()) name.removeSuffix(".$ext") else name
        var i = 2
        while (target.exists()) {
            target = File(dir, FileOps.safeName("$base ($i)" + if (ext.isNotEmpty()) ".$ext" else ""))
            i++
        }
        return target
    }

    /** Ortak MIME türü: hepsi aynıysa o, aynı ana türdense ör. image/(her biri), değilse her tür. */
    fun commonMime(mimes: List<String?>): String {
        val list = mimes.map { it ?: "*/*" }
        if (list.isEmpty()) return "*/*"
        if (list.all { it == list[0] }) return list[0]
        val top = list.map { it.substringBefore('/') }
        return if (top.all { it == top[0] } && top[0] != "*") "${top[0]}/*" else "*/*"
    }

    /** Birden çok dosyayı tek seferde paylaşır (WhatsApp, e-posta, Drive…). */
    suspend fun share(context: Context, docs: List<Doc>) {
        val files = docs.filter { it.file?.isDirectory != true }
        require(files.isNotEmpty()) { "Paylaşılacak dosya yok (klasörler paylaşılamaz; önce ZIP yapın)" }
        if (files.size == 1) return FileOps.shareDoc(context, files[0])
        val uris = ArrayList<Uri>()
        for (d in files) uris += FileOps.shareableUri(context, d)
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = commonMime(files.map { it.mime })
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            // İzinlerin tüm dosyalara geçmesi için ClipData da doldurulur.
            val clip = ClipData.newRawUri(files[0].name, uris[0])
            for (i in 1 until uris.size) clip.addItem(ClipData.Item(uris[i]))
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "${files.size} dosyayı paylaş").apply {
            putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, ViewerActivity::class.java)))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }

    /** Dosya ya da klasör siler. Klasörler içindekilerle birlikte silinir. Silinemeyenlerin sayısını döndürür. */
    suspend fun delete(context: Context, docs: List<Doc>): Int = withContext(Dispatchers.IO) {
        var failed = 0
        val scanned = ArrayList<String>()
        for (d in docs) {
            val f = d.file
            try {
                if (f != null && f.isDirectory) {
                    val inside = allFiles(f).map { it.absolutePath }
                    if (!f.deleteRecursively()) throw IllegalStateException()
                    scanned += inside
                    Favorites.removeUnder(context, f.absolutePath)
                } else {
                    FileOps.delete(context, d)
                }
            } catch (_: Exception) {
                failed++
            }
        }
        scan(context, scanned)
        failed
    }

    /** Dosyaları/klasörleri [dest] klasörüne kopyalar ya da taşır. Başarılı olan sayısını döndürür. */
    suspend fun transfer(context: Context, docs: List<Doc>, dest: File, move: Boolean): Int = withContext(Dispatchers.IO) {
        require(dest.isDirectory && dest.canWrite()) { "Bu klasöre yazılamıyor" }
        var ok = 0
        val scanned = ArrayList<String>()
        for (d in docs) {
            val src = d.file
            if (src != null && src.isDirectory) {
                require(!dest.absolutePath.startsWith(src.absolutePath + "/") && dest != src) {
                    "Bir klasör kendi içine kopyalanamaz"
                }
            }
            if (move && src != null && src.parentFile == dest) { ok++; continue }
            val target = uniqueTarget(dest, d.name)
            try {
                if (src != null && src.exists() && src.canRead()) {
                    val wasDir = src.isDirectory
                    val before = allFiles(src).map { it.absolutePath }
                    if (move && src.renameTo(target)) {
                        scanned += before
                    } else {
                        if (src.isDirectory) src.copyRecursively(target) else src.copyTo(target)
                        if (move) {
                            if (!src.deleteRecursively()) throw IllegalStateException("Kaynak silinemedi")
                            scanned += before
                        }
                    }
                    if (move) {
                        if (wasDir) Favorites.moveUnder(context, src.absolutePath, target.absolutePath)
                        else {
                            Favorites.move(context, src.absolutePath, target.absolutePath)
                            Recents.replace(context, d.uri, Doc.fromFile(target))
                        }
                    }
                } else {
                    if (move) throw IllegalStateException("Bu dosya başka bir uygulamaya ait; taşınamaz")
                    FileOps.open(context, d).use { i -> target.outputStream().use { i.copyTo(it) } }
                }
                scanned += allFiles(target).map { it.absolutePath }
                ok++
            } catch (_: Exception) {
            }
        }
        scan(context, scanned)
        ok
    }

    /** Kopyası aynı klasörde "ad (2).uzantı" olarak oluşturulur. */
    suspend fun duplicate(context: Context, doc: Doc): Doc = withContext(Dispatchers.IO) {
        val src = doc.file
        if (src != null && src.exists() && src.parentFile?.canWrite() == true && Storage.hasAllFilesAccess(context)) {
            val target = uniqueTarget(src.parentFile!!, doc.name)
            if (src.isDirectory) src.copyRecursively(target) else src.copyTo(target)
            scan(context, allFiles(target).map { it.absolutePath })
            Doc.fromFile(target)
        } else {
            val tmp = FileOps.cacheCopy(context, doc)
            FileOps.saveToDownloads(context, doc.name, doc.mime, tmp)
        }
    }

    /** Seçilenleri tek ZIP dosyasında toplar. Yazılabilirse ilk öğenin klasörüne, değilse İndirilenler'e. */
    suspend fun zip(context: Context, docs: List<Doc>, rawName: String): Doc = withContext(Dispatchers.IO) {
        var name = FileOps.safeName(rawName.trim().ifEmpty { "Arşiv" })
        if (!name.endsWith(".zip", true)) name += ".zip"
        val tmp = FileOps.newTempFile(context, name)
        val used = HashSet<String>()
        fun entryName(n: String): String {
            var e = n
            var i = 2
            while (!used.add(e)) {
                val ext = FileKind.extensionOf(n)
                e = (if (ext.isNotEmpty()) n.removeSuffix(".$ext") else n) + " ($i)" + if (ext.isNotEmpty()) ".$ext" else ""
                i++
            }
            return e
        }
        ZipOutputStream(tmp.outputStream().buffered()).use { zout ->
            for (d in docs) {
                val f = d.file
                if (f != null && f.isDirectory) {
                    val rootName = entryName(f.name)
                    f.walkTopDown().forEach { c ->
                        val rel = c.relativeTo(f).invariantSeparatorsPath
                        if (c.isDirectory) {
                            zout.putNextEntry(ZipEntry("$rootName/" + if (rel.isEmpty()) "" else "$rel/"))
                            zout.closeEntry()
                        } else {
                            zout.putNextEntry(ZipEntry("$rootName/$rel"))
                            c.inputStream().use { it.copyTo(zout) }
                            zout.closeEntry()
                        }
                    }
                } else {
                    zout.putNextEntry(ZipEntry(entryName(d.name)))
                    FileOps.open(context, d).use { it.copyTo(zout) }
                    zout.closeEntry()
                }
            }
        }
        val dir = docs.firstOrNull()?.file?.parentFile
        if (dir != null && dir.canWrite() && Storage.hasAllFilesAccess(context)) {
            val target = uniqueTarget(dir, name)
            tmp.copyTo(target)
            tmp.delete()
            scan(context, listOf(target.absolutePath))
            Doc.fromFile(target)
        } else {
            FileOps.saveToDownloads(context, name, "application/zip", tmp)
        }
    }

    /**
     * ZIP'i, arşivle aynı adlı bir klasöre çıkarır (yazılabilirse arşivin yanına,
     * değilse İndirilenler/Infinity File altına). Çıkarılan klasörü döndürür.
     */
    @Suppress("DEPRECATION")
    suspend fun unzip(context: Context, doc: Doc): File = withContext(Dispatchers.IO) {
        val parent = doc.file?.parentFile?.takeIf { it.canWrite() && Storage.hasAllFilesAccess(context) }
            ?: File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), AppInfo.DOWNLOAD_DIR)
                .apply { mkdirs() }
        val baseName = doc.name.substringBeforeLast('.').ifEmpty { "Arşiv" }
        var lastError: Exception? = null
        for (cs in listOf(Charsets.UTF_8, Charset.forName("IBM857"))) {
            val outDir = uniqueTarget(parent, baseName)
            try {
                outDir.mkdirs()
                val rootPath = outDir.canonicalPath + File.separator
                ZipInputStream(FileOps.open(context, doc), cs).use { zin ->
                    while (true) {
                        val e = zin.nextEntry ?: break
                        val out = File(outDir, e.name)
                        // "../" ile arşiv dışına yazmayı engelle
                        if (!out.canonicalPath.startsWith(rootPath)) continue
                        if (e.isDirectory) out.mkdirs()
                        else {
                            out.parentFile?.mkdirs()
                            out.outputStream().use { zin.copyTo(it) }
                        }
                    }
                }
                scan(context, allFiles(outDir).map { it.absolutePath })
                return@withContext outDir
            } catch (e: IllegalArgumentException) {
                // Türkçe adlı (Windows) arşivlerde UTF-8 çözülemez; diğer karakter setiyle yeniden dene
                outDir.deleteRecursively()
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Arşiv açılamadı")
    }

    fun createFolder(parent: File, rawName: String): File {
        val name = rawName.trim().replace('/', '_')
        require(name.isNotEmpty()) { "Ad boş olamaz" }
        val dir = File(parent, name)
        require(!dir.exists()) { "Bu adda bir klasör zaten var" }
        if (!dir.mkdirs()) throw IllegalStateException("Klasör oluşturulamadı")
        return dir
    }

    fun renameFolder(context: Context, dir: File, rawName: String): File {
        val name = rawName.trim().replace('/', '_')
        require(name.isNotEmpty()) { "Ad boş olamaz" }
        val target = File(dir.parentFile, name)
        if (target == dir) return dir
        require(!target.exists()) { "Bu adda bir klasör zaten var" }
        val before = allFiles(dir).map { it.absolutePath }
        if (!dir.renameTo(target)) throw IllegalStateException("Yeniden adlandırılamadı")
        Favorites.moveUnder(context, dir.absolutePath, target.absolutePath)
        scan(context, before + allFiles(target).map { it.absolutePath })
        return target
    }
}
