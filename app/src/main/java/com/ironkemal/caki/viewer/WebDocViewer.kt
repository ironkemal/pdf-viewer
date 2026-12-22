package com.ironkemal.caki.viewer

import android.app.Activity
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.ironkemal.caki.Doc
import com.ironkemal.caki.DocServer
import com.ironkemal.caki.FileKind
import com.ironkemal.caki.FileOps
import com.ironkemal.caki.Printing
import com.ironkemal.caki.ViewerActivity
import com.ironkemal.caki.ui.MenuItem
import com.ironkemal.caki.ui.ViewerScaffold
import com.ironkemal.caki.ui.toast
import androidx.compose.material.icons.filled.PictureAsPdf
import com.ironkemal.caki.ui.rememberViewerController
import kotlinx.coroutines.withTimeout

/** Word (docx), tablo (xlsx/xls/ods/csv), düz metin ve HTML/SVG görüntüleyici. */
@Composable
fun WebDocViewer(
    doc: Doc,
    kind: FileKind,
    onBack: () -> Unit,
    onDocChanged: (Doc) -> Unit,
    onDeleted: () -> Unit,
) {
    val ctx = LocalContext.current
    val activity = ctx as Activity
    val (controller, busy) = rememberViewerController()
    var loadError by remember { mutableStateOf<String?>(null) }
    val token = rememberServed(doc) { loadError = it }?.token
    var webView by remember { mutableStateOf<WebView?>(null) }
    var editing by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }
    val editable = kind == FileKind.TEXT && !doc.name.endsWith(".csv", true)

    if (editing) {
        TextEditor(doc) { saved ->
            editing = false
            if (saved != null) { onDocChanged(saved); reloadKey++ }
        }
        return
    }

    // Word sayfalarını PDF'e çeviren betikten baytları alır (pdf.js kaydetme köprüsüyle aynı).
    val bridge = remember { PdfJsBridge(ctx.cacheDir) }

    /** Word belgesini birebir görünümüyle PDF'e çevirir, İndirilenler'e kaydedip PDF düzenleyicide açar. */
    suspend fun editAsPdf() {
        val wv = webView ?: throw IllegalStateException("Belge hazır değil")
        if (wv.evalJs("!!(window.cakiDoc && cakiDoc.ready)") != "true") {
            throw IllegalStateException("Belge henüz yüklenmedi")
        }
        val pdfName = doc.name.substringBeforeLast('.') + ".pdf"
        val (id, result) = bridge.newRequest(pdfName)
        wv.evaluateJavascript("cakiDoc.exportPdf($id)", null)
        val file = withTimeout(180_000) { result.await() }
        val saved = FileOps.saveToDownloads(ctx, pdfName, "application/pdf", file)
        toast(ctx, "PDF olarak kaydedildi: İndirilenler/${com.ironkemal.caki.AppInfo.DOWNLOAD_DIR}/${saved.name}")
        ctx.startActivity(ViewerActivity.intentForDoc(ctx, saved))
    }

    val url = if (token == null) null else when (kind) {
        FileKind.WORD -> DocServer.docViewerUrl(token, doc, "word")
        FileKind.SHEET -> DocServer.docViewerUrl(token, doc, "sheet")
        FileKind.HTML -> DocServer.rawUrl(token, doc)
        else -> DocServer.docViewerUrl(token, doc, "text")
    }

    ViewerScaffold(
        doc = doc,
        controller = controller,
        busy = busy,
        onBack = onBack,
        onDocChanged = onDocChanged,
        onDeleted = onDeleted,
        print = { webView?.let { Printing.printWebView(activity, it, doc.name) } },
        topActions = {
            if (editable) IconButton(onClick = { editing = true }) { Icon(Icons.Default.Edit, "Düzenle") }
            if (kind == FileKind.WORD) {
                IconButton(onClick = { controller.run("PDF'e çevrilemedi") { editAsPdf() } }) {
                    Icon(Icons.Default.Edit, "PDF olarak düzenle")
                }
            }
        },
        extraMenu = { close ->
            if (com.ironkemal.caki.translate.TranslateSource.supports(kind)) MenuItem("Google ile çevir", Icons.Default.Translate) {
                close()
                ctx.startActivity(com.ironkemal.caki.translate.TranslateActivity.intent(ctx, doc, kind))
            }
            MenuItem("PDF olarak kaydet", Icons.Default.PictureAsPdf) {
                close()
                controller.run("PDF oluşturulamadı") {
                    val wv = webView ?: return@run
                    val base = doc.name.substringBeforeLast('.').ifEmpty { doc.name }
                    val out = com.ironkemal.caki.FileOps.newTempFile(ctx, "$base.pdf")
                    com.ironkemal.caki.exportWebViewToPdf(wv, doc.name, out)
                    if (out.length() == 0L) throw IllegalStateException("boş çıktı")
                    val r = com.ironkemal.caki.pdf.PdfFiles.saveNew(ctx, doc, out, out.name)
                    toast(ctx, "PDF kaydedildi: ${r.docs[0].name} (${r.where})")
                    ctx.startActivity(com.ironkemal.caki.ViewerActivity.intentForDoc(ctx, r.docs[0]))
                }
            }
        },
    ) {
        if (loadError != null) {
            LoadErrorPanel(loadError!!, doc)
        } else if (url != null) androidx.compose.runtime.key(reloadKey) { AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                WebView(c).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    // HTML dosyalarında betikler kapalı; kendi görüntüleyici sayfalarımızda açık.
                    applyCakiSettings(javaScript = kind != FileKind.HTML, zoom = true)
                    if (kind != FileKind.HTML) settings.loadWithOverviewMode = false
                    if (kind != FileKind.HTML) settings.useWideViewPort = false
                    if (kind == FileKind.WORD) addJavascriptInterface(bridge, "CakiAndroid")
                    webViewClient = CakiWebViewClient(c.applicationContext)
                    loadUrl(url)
                    webView = this
                }
            },
        ) }
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.destroy()
            webView = null
        }
    }
}
