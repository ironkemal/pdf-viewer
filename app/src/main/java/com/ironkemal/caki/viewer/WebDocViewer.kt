package com.ironkemal.caki.viewer

import android.app.Activity
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.layout.fillMaxSize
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
import com.ironkemal.caki.Printing
import com.ironkemal.caki.ui.ViewerScaffold
import com.ironkemal.caki.ui.rememberViewerController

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
    ) {
        if (loadError != null) {
            LoadErrorPanel(loadError!!, doc)
        } else if (url != null) AndroidView(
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
                    webViewClient = CakiWebViewClient(c.applicationContext)
                    loadUrl(url)
                    webView = this
                }
            },
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.destroy()
            webView = null
        }
    }
}
