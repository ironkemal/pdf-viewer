package com.ironkemal.caki.viewer

import android.app.Activity
import android.net.Uri
import android.util.Base64
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.ironkemal.caki.FileOps
import com.ironkemal.caki.Printing
import com.ironkemal.caki.ui.ViewerScaffold
import com.ironkemal.caki.ui.rememberSaveAs
import com.ironkemal.caki.ui.rememberViewerController
import com.ironkemal.caki.ui.toast
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** pdf.js'in kaydettiği PDF baytlarını parça parça alan köprü. */
class PdfJsBridge(private val cacheDir: File) {
    /** Belge açılamadığında (ana iş parçacığında) çağrılır. */
    @Volatile
    var onLoadErrorListener: ((String) -> Unit)? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    @JavascriptInterface
    fun onLoaded(pages: String) {
        android.util.Log.i("Caki", "PDF yüklendi, sayfa: $pages")
    }

    @JavascriptInterface
    fun onLoadError(message: String) {
        android.util.Log.w("Caki", "PDF yüklenemedi: $message")
        main.post { onLoadErrorListener?.invoke(message) }
    }

    private class Pending(val file: File, var out: FileOutputStream?, val result: CompletableDeferred<File>)

    private val pending = ConcurrentHashMap<Int, Pending>()
    private val ids = AtomicInteger(1)

    fun newRequest(name: String): Pair<Int, CompletableDeferred<File>> {
        val id = ids.getAndIncrement()
        val dir = File(cacheDir, "pdfsave/" + System.nanoTime()).apply { mkdirs() }
        val p = Pending(File(dir, FileOps.safeName(name)), null, CompletableDeferred())
        pending[id] = p
        return id to p.result
    }

    @JavascriptInterface
    fun saveBegin(id: Int, size: Int) {
        val p = pending[id] ?: return
        p.out = FileOutputStream(p.file)
    }

    @JavascriptInterface
    fun saveChunk(id: Int, base64: String) {
        val p = pending[id] ?: return
        try {
            p.out?.write(Base64.decode(base64, Base64.DEFAULT))
        } catch (e: Exception) {
            fail(id, e.message ?: "yazma hatası")
        }
    }

    @JavascriptInterface
    fun saveEnd(id: Int) {
        val p = pending.remove(id) ?: return
        try {
            p.out?.close()
            p.result.complete(p.file)
        } catch (e: Exception) {
            p.result.completeExceptionally(e)
        }
    }

    @JavascriptInterface
    fun saveError(id: Int, message: String) = fail(id, message)

    private fun fail(id: Int, message: String) {
        val p = pending.remove(id) ?: return
        try { p.out?.close() } catch (_: Exception) {}
        p.result.completeExceptionally(IllegalStateException(message))
    }
}

/** pdf.js durumu: noapp (betikler çalışmadı) / loading / nopaint (sayfa çizilmedi) / ok. */
private const val PDFJS_STATE_JS = """(function(){var a=window.PDFViewerApplication;if(!a||!a.initialized&&!a.pdfDocument)return 'noapp';
if(!a.pdfDocument)return 'loading';if(!(a.pagesCount>0))return 'loading';
return document.querySelector('.page canvas, .page .canvasWrapper img')?'ok':'nopaint';})()"""

@Composable
fun PdfViewer(doc: Doc, onBack: () -> Unit, onDocChanged: (Doc) -> Unit, onDeleted: () -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx as Activity
    val (controller, busy) = rememberViewerController()
    var loadError by remember { mutableStateOf<String?>(null) }
    val served = rememberServed(doc) { loadError = it }
    /** pdf.js açılamadıysa nedeni; o zaman belge yerleşik çiziciyle gösterilir. */
    var fallbackReason by remember { mutableStateOf<String?>(null) }
    val bridge = remember { PdfJsBridge(ctx.cacheDir) }
    bridge.onLoadErrorListener = { msg -> if (fallbackReason == null) fallbackReason = "PDF.js hatası: $msg" }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var askUnsaved by remember { mutableStateOf(false) }
    val saveAs = rememberSaveAs()

    var pendingChooser by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingChooser?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
        pendingChooser = null
    }
    val chrome = remember {
        FileChooserChrome { types, cb ->
            pendingChooser?.onReceiveValue(null)
            pendingChooser = cb
            chooser.launch(types)
        }
    }

    // Bekçi: pdf.js belli sürede açılıp sayfa çizmezse yerleşik görüntüleyiciye geç ve nedenini göster.
    LaunchedEffect(served) {
        if (served == null) return@LaunchedEffect
        var waited = 0
        while (fallbackReason == null && loadError == null) {
            delay(1000)
            waited++
            val state = webView?.evalJs(PDFJS_STATE_JS)?.trim('"') ?: "webview-yok"
            val giveUp = when (state) {
                "ok" -> return@LaunchedEffect
                "loading" -> false // parola soruluyor olabilir; pdf.js kendi hatasını bildirir
                "nopaint" -> waited >= 20
                else -> waited >= 12 // "noapp": pdf.js betikleri hiç çalışmadı
            }
            if (giveUp) {
                val errs = chrome.errors.joinToString("\n").ifEmpty { "-" }
                fallbackReason = "Düzenleme görünümü başlatılamadı (durum: $state, ${webViewVersion()}).\n$errs"
            }
        }
    }

    suspend fun isModified(): Boolean = webView?.evalJs("window.caki && caki.isModified()") == "true"

    /** Düzenlemelerle birlikte güncel PDF (değişiklik yoksa özgün dosya). */
    suspend fun currentPdf(forceExport: Boolean = false): File {
        val wv = webView ?: throw IllegalStateException("Belge hazır değil")
        if (!forceExport && !isModified()) {
            return doc.file?.takeIf { it.canRead() } ?: FileOps.cacheCopy(ctx, doc)
        }
        val (id, result) = bridge.newRequest(doc.name)
        wv.evaluateJavascript("caki.save($id)", null)
        return withTimeout(180_000) { result.await() }
    }

    suspend fun save(): Boolean {
        if (!isModified()) {
            toast(ctx, "Kaydedilecek değişiklik yok"); return true
        }
        val f = currentPdf(forceExport = true)
        if (FileOps.overwrite(ctx, doc, f)) {
            webView?.evaluateJavascript("caki.markSaved()", null)
            toast(ctx, "Kaydedildi")
            onDocChanged(doc.copy(size = f.length(), lastModified = System.currentTimeMillis()))
            return true
        }
        // Özgün dosyaya yazılamıyor (başka uygulamaya ait): nereye kaydedileceğini sor.
        toast(ctx, "Özgün dosyaya yazılamıyor; kaydedilecek yeri seçin")
        val saved = saveAs.save(doc.name, "application/pdf", f) {
            FileOps.saveToDownloads(ctx, doc.name, "application/pdf", f)
        } ?: return false
        webView?.evaluateJavascript("caki.markSaved()", null)
        toast(ctx, "Kaydedildi: ${saved.name}")
        return true
    }

    BackHandler {
        controller.run { if (isModified()) { askUnsaved = true } else { onBack() } }
    }

    ViewerScaffold(
        doc = doc,
        controller = controller,
        busy = busy,
        onBack = { controller.run { if (isModified()) { askUnsaved = true } else { onBack() } } },
        onDocChanged = onDocChanged,
        onDeleted = onDeleted,
        share = {
            val f = currentPdf()
            FileOps.share(ctx, FileOps.providerUri(ctx, f), "application/pdf", doc.name)
        },
        print = { Printing.printPdf(activity, currentPdf(), doc.name) },
        copySource = { currentPdf() },
        topActions = {
            IconButton(onClick = { controller.run("Kaydedilemedi") { save() } }) {
                Icon(Icons.Default.Save, "Kaydet")
            }
        },
        extraMenu = { close ->
            com.ironkemal.caki.ui.MenuItem("PDF araçları", Icons.Default.Build) {
                close()
                controller.run("Açılamadı") {
                    // Kaydedilmemiş düzenlemeler varsa onları içeren güncel PDF ile çalış
                    val intent = if (isModified()) {
                        com.ironkemal.caki.pdf.PdfToolsActivity.intentForWork(ctx, doc, currentPdf(forceExport = true))
                    } else com.ironkemal.caki.pdf.PdfToolsActivity.intent(ctx, listOf(doc))
                    ctx.startActivity(intent)
                }
            }
        },
    ) {
        val reason = fallbackReason
        if (loadError != null) {
            LoadErrorPanel(loadError!!, doc)
        } else if (served != null && reason != null) {
            Column(Modifier.fillMaxSize()) {
                Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            "Basit görünüm: form doldurma/çizim bu modda yok. Paylaş ve yazdır çalışır.",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(reason, style = MaterialTheme.typography.bodySmall, maxLines = 6)
                    }
                }
                NativePdfView(served.file, Modifier.weight(1f)) { loadError = it }
            }
        } else if (served != null) AndroidView(
            modifier = Modifier.fillMaxSize().imePadding(),
            factory = { c ->
                WebView(c).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    applyCakiSettings(javaScript = true, zoom = false)
                    addJavascriptInterface(bridge, "CakiAndroid")
                    webViewClient = CakiWebViewClient(c.applicationContext)
                    webChromeClient = chrome
                    loadUrl(DocServer.pdfViewerUrl(served.token, doc))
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

    if (askUnsaved) {
        AlertDialog(
            onDismissRequest = { askUnsaved = false },
            title = { Text("Değişiklikler kaydedilsin mi?") },
            text = { Text("Formda ya da belgede kaydedilmemiş değişiklikler var.") },
            confirmButton = {
                TextButton(onClick = {
                    askUnsaved = false
                    controller.run("Kaydedilemedi") { if (save()) onBack() }
                }) { Text("Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { askUnsaved = false; onBack() }) { Text("Kaydetme") }
            },
        )
    }
}
