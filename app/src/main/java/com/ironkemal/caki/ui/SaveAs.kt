package com.ironkemal.caki.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileOps
import kotlinx.coroutines.CompletableDeferred
import java.io.File

/** Sistem "Farklı kaydet" penceresine verilen istek: önerilen ad + tür. */
data class SaveAsRequest(val name: String, val mime: String?)

/** ACTION_CREATE_DOCUMENT; [ActivityResultContracts.CreateDocument]'ten farkı türün her çağrıda verilebilmesi. */
class SaveAsContract : ActivityResultContract<SaveAsRequest, Uri?>() {
    override fun createIntent(context: Context, input: SaveAsRequest): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.mime?.takeIf { it.isNotBlank() && !it.contains('*') } ?: "application/octet-stream")
            .putExtra(Intent.EXTRA_TITLE, input.name)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

/**
 * Kaydetmeden önce kullanıcıya hedefi (klasör + ad) soran yardımcı.
 * [save] sistemin dosya seçicisini açar; kullanıcı vazgeçerse null döner.
 * Cihazda seçici yoksa (çok nadir) [fallback] ile varsayılan klasöre kaydeder.
 */
class SaveAsPicker internal constructor(private val context: Context) {
    internal var launch: ((SaveAsRequest) -> Unit)? = null
    private var pending: CompletableDeferred<Uri?>? = null

    internal fun onResult(uri: Uri?) {
        pending?.complete(uri)
        pending = null
    }

    /** Hedefi sorar; seçilen adresi döndürür (vazgeçilirse null). Seçici yoksa ActivityNotFoundException. */
    suspend fun pick(name: String, mime: String?): Uri? {
        pending?.complete(null)
        val d = CompletableDeferred<Uri?>()
        pending = d
        try {
            launch!!(SaveAsRequest(name, mime))
        } catch (e: ActivityNotFoundException) {
            pending = null
            throw e
        }
        return d.await()
    }

    /**
     * Hedef sorup [data]'yı oraya yazar ve kaydedilen belgeyi döndürür. Vazgeçilirse null.
     * Sistem seçicisi bulunamazsa [fallback] çağrılır.
     */
    suspend fun save(name: String, mime: String?, data: File, fallback: (suspend () -> Doc)? = null): Doc? {
        val target = try {
            pick(name, mime)
        } catch (e: ActivityNotFoundException) {
            return fallback?.invoke() ?: throw IllegalStateException("Dosya kaydetme penceresi açılamadı")
        } ?: return null
        FileOps.writeTo(context, target) { data.inputStream() }
        // Son açılanlarda sonradan da açılabilsin
        try {
            context.contentResolver.takePersistableUriPermission(
                target, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: Exception) {
        }
        return Doc.resolve(context, target, mime)
    }
}

@Composable
fun rememberSaveAs(): SaveAsPicker {
    val context = LocalContext.current
    val picker = remember { SaveAsPicker(context.applicationContext) }
    val launcher = rememberLauncherForActivityResult(SaveAsContract()) { picker.onResult(it) }
    picker.launch = { launcher.launch(it) }
    return picker
}
