package com.ironkemal.caki.ui

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileKind
import com.ironkemal.caki.FileOps
import com.ironkemal.caki.Printing
import com.ironkemal.caki.ViewerActivity
import com.ironkemal.caki.viewer.ImageIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Listelerdeki dosyalar için ortak işlemler (aç, paylaş, yazdır, yeniden adlandır, sil, bilgi). */
class FileActions(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onChanged: () -> Unit,
) {
    var renameTarget by mutableStateOf<Doc?>(null)
    var deleteTarget by mutableStateOf<Doc?>(null)
    var infoTarget by mutableStateOf<Doc?>(null)

    private fun launch(errorPrefix: String, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: SecurityException) {
                toast(
                    context,
                    "$errorPrefix: dosyaya erişim izni bitmiş. Dosyayı geldiği uygulamadan (WhatsApp, e-posta…) " +
                        "bir kez daha açın; bundan sonra buradan da paylaşılabilir."
                )
            } catch (e: Exception) {
                toast(context, "$errorPrefix: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun open(doc: Doc) {
        context.startActivity(ViewerActivity.intentForDoc(context, doc))
    }

    fun share(doc: Doc) = launch("Paylaşılamadı") { FileOps.shareDoc(context, doc) }

    fun openWith(doc: Doc) = launch("Açılamadı") { FileOps.openWith(context, doc) }

    fun print(doc: Doc) = launch("Yazdırılamadı") {
        val activity = context as Activity
        when (doc.kind) {
            FileKind.PDF -> {
                val f = doc.file?.takeIf { it.canRead() } ?: FileOps.cacheCopy(context, doc)
                Printing.printPdf(activity, f, doc.name)
            }
            FileKind.IMAGE -> {
                val bmp = withContext(Dispatchers.IO) { ImageIO.load(context, doc) }
                Printing.printBitmap(activity, bmp, doc.name)
            }
            else -> open(doc) // Word/tablo vb. görüntüleyicideki yazdır düğmesiyle
        }
    }

    fun rename(doc: Doc, newName: String) = launch("Yeniden adlandırılamadı") {
        val renamed = FileOps.rename(context, doc, newName)
        toast(context, "Yeni ad: ${renamed.name}")
        onChanged()
    }

    fun delete(doc: Doc) = launch("Silinemedi") {
        FileOps.delete(context, doc)
        toast(context, "Silindi")
        onChanged()
    }
}

@Composable
fun rememberFileActions(onChanged: () -> Unit): FileActions {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onChanged)
    return remember { FileActions(ctx, scope) { latest() } }
}

@Composable
fun FileActionsDialogs(actions: FileActions) {
    actions.renameTarget?.let { doc ->
        RenameDialog(doc.name, onDismiss = { actions.renameTarget = null }) { name ->
            actions.renameTarget = null
            actions.rename(doc, name)
        }
    }
    actions.deleteTarget?.let { doc ->
        ConfirmDialog(
            title = "Silinsin mi?",
            text = "\"${doc.name}\" kalıcı olarak silinecek.",
            confirm = "Sil",
            destructive = true,
            onDismiss = { actions.deleteTarget = null },
        ) {
            actions.deleteTarget = null
            actions.delete(doc)
        }
    }
    actions.infoTarget?.let { doc -> InfoDialog(doc) { actions.infoTarget = null } }
}

/** Bir dosya satırının "⋮" menüsündeki ortak öğeler. */
@Composable
fun ColumnScope.FileMenuItems(doc: Doc, actions: FileActions, close: () -> Unit) {
    MenuItem("Paylaş", Icons.Default.Share) { close(); actions.share(doc) }
    if (doc.kind == FileKind.PDF || doc.kind == FileKind.IMAGE) {
        MenuItem("Yazdır", Icons.Default.Print) { close(); actions.print(doc) }
    }
    MenuDivider()
    MenuItem("Yeniden adlandır", Icons.Default.DriveFileRenameOutline) { close(); actions.renameTarget = doc }
    MenuItem("Başka uygulamayla aç", Icons.AutoMirrored.Filled.OpenInNew) { close(); actions.openWith(doc) }
    MenuItem("Bilgi", Icons.Default.Info) { close(); actions.infoTarget = doc }
    MenuDivider()
    MenuItem("Sil", Icons.Default.Delete, destructive = true) { close(); actions.deleteTarget = doc }
}
