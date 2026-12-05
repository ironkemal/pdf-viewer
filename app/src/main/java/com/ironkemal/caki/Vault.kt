package com.ironkemal.caki

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class VaultItem(val id: String, val name: String, val size: Long, val addedAt: Long, val from: String?)

/**
 * Gizli kasa: dosyalar Android Keystore'daki bir AES anahtarıyla şifrelenip uygulamanın özel klasöründe
 * saklanır (başka uygulamalar ve galeri göremez). Uygulama kaldırılırsa kasadaki dosyalar da silinir.
 *
 * Biçim: "CKV1" + parçalar [12 bayt IV][4 bayt uzunluk][şifreli parça + 16 bayt etiket], parça = 1 MB.
 */
object Vault {
    private const val KEY_ALIAS = "caki_vault_v1"
    private const val PREFS = "vault"
    private const val CHUNK = 1024 * 1024
    private val MAGIC = byteArrayOf('C'.code.toByte(), 'K'.code.toByte(), 'V'.code.toByte(), '1'.code.toByte())

    private fun dir(context: Context) = File(context.filesDir, "vault").apply { mkdirs() }
    fun openDir(context: Context) = File(context.cacheDir, "vault-open")

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(input: InputStream, output: OutputStream) {
        val k = key()
        val out = DataOutputStream(output.buffered())
        out.write(MAGIC)
        val buf = ByteArray(CHUNK)
        while (true) {
            var n = 0
            while (n < CHUNK) { val r = input.read(buf, n, CHUNK - n); if (r <= 0) break; n += r }
            if (n == 0) break
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, k)
            val enc = c.doFinal(buf, 0, n)
            out.write(c.iv)
            out.writeInt(enc.size)
            out.write(enc)
            if (n < CHUNK) break
        }
        out.flush()
    }

    private fun decrypt(input: InputStream, output: OutputStream) {
        val k = key()
        val inp = DataInputStream(input.buffered())
        val magic = ByteArray(4)
        inp.readFully(magic)
        require(magic.contentEquals(MAGIC)) { "Kasa dosyası bozuk" }
        val iv = ByteArray(12)
        while (true) {
            val r = inp.read(iv)
            if (r <= 0) break
            if (r < 12) inp.readFully(iv, r, 12 - r)
            val len = inp.readInt()
            require(len in 1..(CHUNK + 64)) { "Kasa dosyası bozuk" }
            val enc = ByteArray(len)
            inp.readFully(enc)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, iv))
            output.write(c.doFinal(enc))
        }
        output.flush()
    }

    @Synchronized
    fun list(context: Context): List<VaultItem> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("items", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                VaultItem(o.getString("id"), o.getString("name"), o.optLong("size"), o.optLong("at"),
                    o.optString("from").ifEmpty { null })
            }.filter { File(dir(context), it.id).exists() }.sortedByDescending { it.addedAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    private fun save(context: Context, items: List<VaultItem>) {
        val arr = JSONArray()
        items.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("size", it.size).put("at", it.addedAt).put("from", it.from ?: "")) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("items", arr.toString()).commit()
    }

    /**
     * Belgeyi şifreleyip kasaya ekler. [removeOriginal] true ise özgün dosya kalıcı silinir
     * (çöp kutusuna gitmez, yoksa kasanın anlamı kalmaz).
     */
    suspend fun add(context: Context, doc: Doc, removeOriginal: Boolean): VaultItem = withContext(Dispatchers.IO) {
        require(doc.file?.isDirectory != true) { "Klasörler kasaya eklenemez" }
        val id = System.currentTimeMillis().toString(36) + "-" + (100000..999999).random()
        val target = File(dir(context), id)
        try {
            FileOps.open(context, doc).use { i -> target.outputStream().use { o -> encrypt(i, o) } }
        } catch (e: Exception) {
            target.delete(); throw e
        }
        val item = VaultItem(id, doc.name, doc.size.takeIf { it >= 0 } ?: 0, System.currentTimeMillis(), doc.file?.parent)
        synchronized(this@Vault) { save(context, listOf(item) + list(context)) }
        if (removeOriginal) {
            try {
                FileOps.delete(context, doc)
            } catch (_: Exception) {
                // özgün silinemese de kasaya eklendi
            }
        }
        item
    }

    /** Görüntülemek için geçici olarak çözer (uygulamanın önbelleğine). */
    suspend fun openTemp(context: Context, item: VaultItem): File = withContext(Dispatchers.IO) {
        val d = File(openDir(context), item.id).apply { mkdirs() }
        val out = File(d, FileOps.safeName(item.name))
        File(dir(context), item.id).inputStream().use { i -> out.outputStream().use { o -> decrypt(i, o) } }
        out
    }

    /** Kasadan çıkarır: özgün klasörüne (yoksa İndirilenler/Infinity File) şifresiz kaydeder ve kasadan siler. */
    suspend fun export(context: Context, item: VaultItem): Doc = withContext(Dispatchers.IO) {
        val tmp = openTemp(context, item)
        val origin = item.from?.let { File(it) }?.takeIf { it.isDirectory && it.canWrite() && Storage.hasAllFilesAccess(context) }
        val doc = if (origin != null) {
            val t = BulkOps.uniqueTarget(origin, item.name)
            tmp.copyTo(t)
            android.media.MediaScannerConnection.scanFile(context, arrayOf(t.absolutePath), null, null)
            Doc.fromFile(t)
        } else {
            FileOps.saveToDownloads(context, item.name, Doc.mimeForName(item.name), tmp)
        }
        tmp.delete()
        delete(context, listOf(item))
        doc
    }

    suspend fun delete(context: Context, items: List<VaultItem>) = withContext(Dispatchers.IO) {
        val ids = items.map { it.id }.toSet()
        items.forEach { File(dir(context), it.id).delete() }
        synchronized(this@Vault) { save(context, list(context).filterNot { it.id in ids }) }
    }

    /** Açılmış geçici kopyaları temizler. */
    fun cleanTemp(context: Context) {
        try { openDir(context).deleteRecursively() } catch (_: Exception) {}
    }
}
