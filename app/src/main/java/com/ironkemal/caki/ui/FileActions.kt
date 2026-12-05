package com.ironkemal.caki.ui

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Unarchive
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
import com.ironkemal.caki.BulkOps
import com.ironkemal.caki.Doc
import com.ironkemal.caki.Scans
import java.io.File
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
    /** Çoklu silme onayı bekleyen öğeler */
    var deleteManyTarget by mutableStateOf<List<Doc>?>(null)
    /** ZIP adı sorulan öğeler */
    var zipTarget by mutableStateOf<List<Doc>?>(null)
    /** Yeni klasör oluşturulacak üst klasör */
    var newFolderParent by mutableStateOf<File?>(null)
    var folderRenameTarget by mutableStateOf<File?>(null)
    /** Kopyala/taşı için "pano": Klasörler sekmesinde hedef seçilip "Buraya yapıştır" denir. */
    var clipboard by mutableStateOf<List<Doc>?>(null)
    var clipboardMove by mutableStateOf(false)

    /** Gizli kasaya taşınmak üzere onay bekleyenler */
    var vaultTarget by mutableStateOf<List<Doc>?>(null)
    /** Ana ekran tarafından atanır: kimlik doğrulayıp kasayı açar. */
    var openVault: () -> Unit = {}

    /** Ana ekran tarafından atanır: Klasörler sekmesinde verilen klasörü açar. */
    var navigateTo: (File) -> Unit = {}
    /** Ana ekran tarafından atanır: işlem bitince çoklu seçimi kapatır. */
    var clearSelection: () -> Unit = {}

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
        val trashed = com.ironkemal.caki.Trash.deleteOrTrash(context, doc)
        toast(context, if (trashed) "Çöp kutusuna taşındı" else "Silindi")
        onChanged()
    }

    fun duplicate(doc: Doc) = launch("Kopya oluşturulamadı") {
        val copy = BulkOps.duplicate(context, doc)
        toast(context, "Kopya: ${copy.name}")
        onChanged()
    }

    /** PDF araçları; birden çok PDF verilirse birleştirme (sayfa düzenleyici) açılır. */
    fun pdfTools(docs: List<Doc>) {
        context.startActivity(com.ironkemal.caki.pdf.PdfToolsActivity.intent(context, docs))
        clearSelection()
    }

    fun showInFolder(doc: Doc) {
        doc.file?.parentFile?.let { navigateTo(it) }
    }

    fun unzip(doc: Doc) = launch("Çıkarılamadı") {
        val dir = BulkOps.unzip(context, doc)
        toast(context, "Çıkarıldı: ${dir.name}")
        onChanged()
        navigateTo(dir)
    }

    // ---- Çoklu seçim işlemleri ----

    fun shareMany(docs: List<Doc>) = launch("Paylaşılamadı") {
        BulkOps.share(context, docs)
        clearSelection()
    }

    fun deleteMany(docs: List<Doc>) = launch("Silinemedi") {
        val failed = BulkOps.delete(context, docs)
        val ok = docs.size - failed
        toast(context, if (failed == 0) "$ok öğe silindi (çöp kutusundan geri alınabilir)" else "$ok öğe silindi, $failed öğe silinemedi")
        clearSelection()
        onChanged()
    }

    fun zip(docs: List<Doc>, name: String) = launch("ZIP oluşturulamadı") {
        toast(context, "Sıkıştırılıyor…")
        val z = BulkOps.zip(context, docs, name)
        toast(context, "Oluşturuldu: ${z.name}" + (z.file?.parentFile?.let { " (${it.name})" } ?: ""))
        clearSelection()
        onChanged()
    }

    /** Seçilen resimleri sırayla tek PDF yapar (Taramalar klasörüne kaydedilir) ve açar. */
    fun imagesToPdf(docs: List<Doc>) = launch("PDF oluşturulamadı") {
        toast(context, "PDF hazırlanıyor…")
        val tmp = Scans.imagesToPdf(context, docs.map { it.uri })
        val saved = Scans.save(context, tmp, Scans.defaultName())
        clearSelection()
        onChanged()
        open(saved)
    }

    fun setStarred(docs: List<Doc>, starred: Boolean) {
        com.ironkemal.caki.Favorites.setAll(context, docs.map { com.ironkemal.caki.Favorites.keyOf(it) }, starred)
        toast(context, if (starred) "${docs.size} öğe yıldızlandı" else "${docs.size} öğenin yıldızı kaldırıldı")
        clearSelection()
    }

    fun startTransfer(docs: List<Doc>, move: Boolean) {
        clipboard = docs
        clipboardMove = move
        clearSelection()
        navigateTo(docs.firstOrNull()?.file?.parentFile ?: com.ironkemal.caki.Storage.root)
        toast(context, "Hedef klasörü açıp \"Buraya yapıştır\"a dokunun")
    }

    fun paste(dest: File) = launch(if (clipboardMove) "Taşınamadı" else "Kopyalanamadı") {
        val docs = clipboard ?: return@launch
        val move = clipboardMove
        toast(context, if (move) "Taşınıyor…" else "Kopyalanıyor…")
        val ok = BulkOps.transfer(context, docs, dest, move)
        clipboard = null
        val failed = docs.size - ok
        toast(
            context,
            (if (move) "$ok öğe taşındı" else "$ok öğe kopyalandı") + if (failed > 0) ", $failed öğe yapılamadı" else ""
        )
        onChanged()
    }

    fun moveToVault(docs: List<Doc>) = launch("Kasaya taşınamadı") {
        val reason = com.ironkemal.caki.AppLock.unavailableReason(context)
        if (reason != null) throw IllegalStateException(reason)
        toast(context, "Şifreleniyor…")
        for (d in docs) com.ironkemal.caki.Vault.add(context, d, removeOriginal = true)
        toast(context, "${docs.size} dosya gizli kasaya taşındı (menü > Gizli kasa)")
        clearSelection()
        onChanged()
    }

    fun createFolder(parent: File, name: String) = launch("Klasör oluşturulamadı") {
        withContext(Dispatchers.IO) { BulkOps.createFolder(parent, name) }
        onChanged()
    }

    fun renameFolder(dir: File, name: String) = launch("Yeniden adlandırılamadı") {
        withContext(Dispatchers.IO) { BulkOps.renameFolder(context, dir, name) }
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
    val context = LocalContext.current
    actions.renameTarget?.let { doc ->
        RenameDialog(doc.name, onDismiss = { actions.renameTarget = null }) { name ->
            actions.renameTarget = null
            actions.rename(doc, name)
        }
    }
    actions.deleteTarget?.let { doc ->
        ConfirmDialog(
            title = "Silinsin mi?",
            text = deleteText(context, listOf(doc)),
            confirm = "Sil",
            destructive = true,
            onDismiss = { actions.deleteTarget = null },
        ) {
            actions.deleteTarget = null
            actions.delete(doc)
        }
    }
    actions.infoTarget?.let { doc -> InfoDialog(doc) { actions.infoTarget = null } }
    actions.deleteManyTarget?.let { docs ->
        ConfirmDialog(
            title = if (docs.size == 1) "Silinsin mi?" else "${docs.size} öğe silinsin mi?",
            text = deleteText(context, docs),
            confirm = "Sil",
            onDismiss = { actions.deleteManyTarget = null },
        ) {
            actions.deleteManyTarget = null
            actions.deleteMany(docs)
        }
    }
    actions.vaultTarget?.let { docs ->
        ConfirmDialog(
            title = if (docs.size == 1) "Gizli kasaya taşınsın mı?" else "${docs.size} dosya gizli kasaya taşınsın mı?",
            text = "Dosyalar şifrelenip kasaya alınır, asılları silinir; artık yalnızca bu uygulamadaki kasadan " +
                "(parmak izi / ekran kilidiyle) açılabilir. Uygulama kaldırılırsa kasadakiler de silinir.",
            confirm = "Taşı",
            onDismiss = { actions.vaultTarget = null },
        ) {
            actions.vaultTarget = null
            actions.moveToVault(docs)
        }
    }
    actions.zipTarget?.let { docs ->
        val suggested = if (docs.size == 1) docs[0].name.substringBeforeLast('.').ifEmpty { docs[0].name } else "Arşiv"
        RenameDialog(
            "$suggested.zip", onDismiss = { actions.zipTarget = null },
            title = "ZIP olarak sıkıştır", confirmLabel = "Oluştur",
        ) { name ->
            actions.zipTarget = null
            actions.zip(docs, name)
        }
    }
    actions.newFolderParent?.let { parent ->
        RenameDialog(
            "Yeni klasör", onDismiss = { actions.newFolderParent = null },
            title = "Yeni klasör", confirmLabel = "Oluştur", keepExtension = false,
        ) { name ->
            actions.newFolderParent = null
            actions.createFolder(parent, name)
        }
    }
    actions.folderRenameTarget?.let { dir ->
        RenameDialog(dir.name, onDismiss = { actions.folderRenameTarget = null }, keepExtension = false) { name ->
            actions.folderRenameTarget = null
            actions.renameFolder(dir, name)
        }
    }
}

/** Bir dosya satırının "⋮" menüsündeki ortak öğeler. */
@Composable
fun ColumnScope.FileMenuItems(doc: Doc, actions: FileActions, close: () -> Unit, showInFolder: Boolean = false) {
    MenuItem("Paylaş", Icons.Default.Share) { close(); actions.share(doc) }
    if (doc.kind == FileKind.PDF || doc.kind == FileKind.IMAGE) {
        MenuItem("Yazdır", Icons.Default.Print) { close(); actions.print(doc) }
    }
    MenuDivider()
    MenuItem("Yeniden adlandır", Icons.Default.DriveFileRenameOutline) { close(); actions.renameTarget = doc }
    MenuItem("Kopyasını oluştur", Icons.Default.ContentCopy) { close(); actions.duplicate(doc) }
    if (doc.kind == FileKind.PDF) {
        MenuItem("PDF araçları", Icons.Default.Build) { close(); actions.pdfTools(listOf(doc)) }
    }
    if (doc.kind == FileKind.ARCHIVE && doc.name.endsWith(".zip", true)) {
        MenuItem("Klasöre çıkar", Icons.Default.Unarchive) { close(); actions.unzip(doc) }
    }
    if (showInFolder && doc.file?.parentFile != null) {
        MenuItem("Klasörde göster", Icons.Default.FolderOpen) { close(); actions.showInFolder(doc) }
    }
    MenuItem("Başka uygulamayla aç", Icons.AutoMirrored.Filled.OpenInNew) { close(); actions.openWith(doc) }
    MenuItem("Bilgi", Icons.Default.Info) { close(); actions.infoTarget = doc }
    MenuDivider()
    MenuItem("Sil", Icons.Default.Delete, destructive = true) { close(); actions.deleteTarget = doc }
}

/** Klasör satırının "⋮" menüsü. */
@Composable
fun ColumnScope.FolderMenuItems(dir: File, actions: FileActions, close: () -> Unit) {
    MenuItem("Yeniden adlandır", Icons.Default.DriveFileRenameOutline) { close(); actions.folderRenameTarget = dir }
    MenuItem("Kopyasını oluştur", Icons.Default.ContentCopy) { close(); actions.duplicate(Doc.fromFile(dir)) }
    MenuItem("Sil", Icons.Default.Delete) { close(); actions.deleteManyTarget = listOf(Doc.fromFile(dir)) }
}
