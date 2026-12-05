@file:OptIn(ExperimentalMaterial3Api::class)

package com.ironkemal.caki.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileOps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

/** Görüntüleyicilerin ortak durum/işlem yardımcıları. */
class ViewerController(
    val scope: CoroutineScope,
    private val setBusy: (Boolean) -> Unit,
) {
    fun run(errorPrefix: String = "Hata", block: suspend () -> Unit) {
        scope.launch {
            setBusy(true)
            try {
                block()
            } catch (e: Exception) {
                lastError?.invoke("$errorPrefix: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                setBusy(false)
            }
        }
    }

    internal var lastError: ((String) -> Unit)? = null
}

@Composable
fun rememberViewerController(): Pair<ViewerController, Boolean> {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val controller = remember { ViewerController(scope) { busy = it } }
    controller.lastError = { toast(ctx, it) }
    return controller to busy
}

/**
 * Tüm görüntüleyicilerin ortak üst çubuğu ve menüsü:
 * paylaş, yazdır, yeniden adlandır, kopyasını kaydet, başka uygulamayla aç, bilgi, sil.
 */
@Composable
fun ViewerScaffold(
    doc: Doc,
    controller: ViewerController,
    busy: Boolean,
    onBack: () -> Unit,
    onDocChanged: (Doc) -> Unit,
    onDeleted: () -> Unit,
    share: (suspend () -> Unit)? = null,
    print: (suspend () -> Unit)? = null,
    /** "Kopyasını kaydet" için yazılacak içerik (düzenlenmiş hali olabilir). */
    copySource: (suspend () -> File)? = null,
    topActions: @Composable RowScope.() -> Unit = {},
    extraMenu: @Composable ColumnScope.(close: () -> Unit) -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    /** Tam ekran: üst çubuk ve sistem çubukları gizlenir. */
    fullscreen: Boolean = false,
    content: @Composable (PaddingValues) -> Unit,
) {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(fullscreen) {
        val window = (view.context as? android.app.Activity)?.window
        val c = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        if (fullscreen) {
            c?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        onDispose { c?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
    }
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    val source: suspend () -> File = { copySource?.invoke() ?: FileOps.cacheCopy(ctx, doc) }

    val createDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(doc.mime ?: "application/octet-stream")
    ) { target ->
        if (target != null) controller.run("Kaydedilemedi") {
            val f = source()
            FileOps.writeTo(ctx, target) { f.inputStream() }
            toast(ctx, "Kaydedildi")
        }
    }

    Scaffold(
        topBar = {
            if (!fullscreen) Column {
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = App.colors.card,
                        navigationIconContentColor = App.colors.accent,
                        actionIconContentColor = App.colors.accent,
                        titleContentColor = App.colors.label,
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBackIos, "Geri")
                        }
                    },
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(doc.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium)
                            Text(doc.kind.label + " · " + Fmt.size(doc.size), maxLines = 1,
                                style = MaterialTheme.typography.labelSmall,
                                color = App.colors.secondaryLabel)
                        }
                    },
                    actions = {
                        topActions()
                        IconButton(onClick = {
                            controller.run("Paylaşılamadı") {
                                if (share != null) share() else FileOps.shareDoc(ctx, doc)
                            }
                        }) { Icon(Icons.Default.Share, "Paylaş") }
                        if (print != null) {
                            IconButton(onClick = { controller.run("Yazdırılamadı") { print() } }) {
                                Icon(Icons.Default.Print, "Yazdır")
                            }
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, "Diğer") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                val close = { menu = false }
                                extraMenu(close)
                                val starKey = com.ironkemal.caki.Favorites.keyOf(doc)
                                val starred = starKey in com.ironkemal.caki.Favorites.keys.value
                                MenuItem(
                                    if (starred) "Yıldızı kaldır" else "Yıldızla",
                                    if (starred) Icons.Default.Star else Icons.Default.StarBorder,
                                ) {
                                    close()
                                    com.ironkemal.caki.Favorites.toggle(ctx, starKey)
                                }
                                MenuItem("Yeniden adlandır", Icons.Default.DriveFileRenameOutline) {
                                    close(); renaming = true
                                }
                                MenuItem("Farklı kaydet (konum seç)…", Icons.Default.SaveAs) {
                                    close(); createDoc.launch(doc.name)
                                }
                                MenuItem("İndirilenler'e kaydet", Icons.Default.Download) {
                                    close()
                                    controller.run("Kaydedilemedi") {
                                        val saved = FileOps.saveToDownloads(ctx, doc.name, doc.mime, source())
                                        toast(ctx, "İndirilenler/${com.ironkemal.caki.AppInfo.DOWNLOAD_DIR} klasörüne kaydedildi: ${saved.name}")
                                    }
                                }
                                MenuItem("Başka uygulamayla aç", Icons.AutoMirrored.Filled.OpenInNew) {
                                    close(); controller.run { FileOps.openWith(ctx, doc) }
                                }
                                MenuItem("Bilgi", Icons.Default.Info) { close(); info = true }
                                MenuDivider()
                                MenuItem("Sil", Icons.Default.Delete, destructive = true) { close(); deleting = true }
                            }
                        }
                    },
                )
                Box(Modifier.fillMaxWidth().height(0.5.dp).background(App.colors.separator))
                if (busy) LinearProgressIndicator(
                    Modifier.fillMaxWidth().height(2.dp),
                    color = App.colors.accent,
                    trackColor = Color.Transparent,
                )
            }
        },
        bottomBar = { if (!fullscreen) bottomBar() },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            content(PaddingValues())
        }
    }

    if (renaming) {
        RenameDialog(doc.name, onDismiss = { renaming = false }) { newName ->
            renaming = false
            controller.run("Yeniden adlandırılamadı") {
                val renamed = FileOps.rename(ctx, doc, newName)
                onDocChanged(renamed)
                toast(ctx, "Yeni ad: ${renamed.name}")
            }
        }
    }
    if (deleting) {
        ConfirmDialog(
            title = "Silinsin mi?",
            text = deleteText(ctx, listOf(doc)),
            confirm = "Sil",
            destructive = true,
            onDismiss = { deleting = false },
        ) {
            deleting = false
            controller.run("Silinemedi") {
                val trashed = com.ironkemal.caki.Trash.deleteOrTrash(ctx, doc)
                toast(ctx, if (trashed) "Çöp kutusuna taşındı" else "Silindi")
                onDeleted()
            }
        }
    }
    if (info) InfoDialog(doc) { info = false }
}

@Composable
fun MenuItem(text: String, icon: ImageVector, destructive: Boolean = false, onClick: () -> Unit) {
    val color = if (destructive) App.colors.destructive else App.colors.label
    DropdownMenuItem(
        text = { Text(text, style = MaterialTheme.typography.bodyLarge, color = color) },
        trailingIcon = { Icon(icon, null, tint = if (destructive) color else App.colors.secondaryLabel) },
        onClick = onClick,
    )
}

/** Menüde benzer eylem gruplarını ayıran ince çizgi. */
@Composable
fun MenuDivider() {
    HorizontalDivider(Modifier.padding(vertical = 4.dp), thickness = 0.5.dp, color = App.colors.separator)
}
