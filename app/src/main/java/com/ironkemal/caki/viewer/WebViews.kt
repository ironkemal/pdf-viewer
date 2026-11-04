package com.ironkemal.caki.viewer

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.ironkemal.caki.DocServer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Yalnızca uygulamanın kendi içeriğini yükleyen, dış bağlantıları tarayıcıda açan istemci. */
open class CakiWebViewClient(private val context: Context) : WebViewClient() {
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
        DocServer.intercept(context, request.url)

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url
        if (url.host == DocServer.HOST) return false
        if (url.scheme == "http" || url.scheme == "https" || url.scheme == "mailto" || url.scheme == "tel") {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
        }
        return true
    }
}

/** <input type="file"> desteği (pdf.js resim/imza ekleme için). */
class FileChooserChrome(
    private val launch: (mimeTypes: Array<String>, callback: ValueCallback<Array<Uri>>) -> Unit,
) : WebChromeClient() {
    /** Son JS hataları (tanılama için). */
    val errors: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf())

    override fun onShowFileChooser(
        webView: WebView,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: FileChooserParams,
    ): Boolean {
        val types = fileChooserParams.acceptTypes
            .flatMap { it.split(',') }
            .map { it.trim() }
            .filter { it.contains('/') }
            .ifEmpty { listOf("*/*") }
        launch(types.toTypedArray(), filePathCallback)
        return true
    }

    override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
        if (message.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR) {
            errors.add("${message.message()} (${message.sourceId().substringAfterLast('/')}:${message.lineNumber()})")
            while (errors.size > 5) errors.removeAt(0)
        }
        android.util.Log.d("Caki/js", "${message.messageLevel()}: ${message.message()} (${message.sourceId()}:${message.lineNumber()})")
        return true
    }
}

@SuppressLint("SetJavaScriptEnabled")
fun WebView.applyCakiSettings(javaScript: Boolean, zoom: Boolean) {
    settings.apply {
        javaScriptEnabled = javaScript
        domStorageEnabled = javaScript
        allowFileAccess = false
        allowContentAccess = false
        setSupportMultipleWindows(false)
        javaScriptCanOpenWindowsAutomatically = false
        mediaPlaybackRequiresUserGesture = true
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        setSupportZoom(zoom)
        builtInZoomControls = zoom
        displayZoomControls = false
        loadWithOverviewMode = zoom
        useWideViewPort = zoom
        textZoom = 100
    }
}

suspend fun WebView.evalJs(script: String): String = suspendCancellableCoroutine { cont ->
    evaluateJavascript(script) { result -> if (cont.isActive) cont.resume(result ?: "null") }
}

/** WebView'a sunulan belge: DocServer jetonu ve okunabilir yerel dosya. */
class Served(val token: String, val file: java.io.File)

/**
 * WebView'a sunulacak belge. Gerçek dosya yolu okunabiliyorsa doğrudan o; değilse
 * (WhatsApp, Dosyalar, Drive vb. sağlayıcılar) içerik önce önbelleğe kopyalanır.
 * Hata olursa [onError] çağrılır ve null kalır.
 */
@androidx.compose.runtime.Composable
fun rememberServed(doc: com.ironkemal.caki.Doc, onError: (String) -> Unit): Served? {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var served by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Served?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        try {
            val f = doc.file
            served = if (f != null && f.canRead()) {
                Served(DocServer.register(doc), f)
            } else {
                val copy = com.ironkemal.caki.FileOps.cacheCopy(ctx, doc)
                if (copy.length() == 0L) throw IllegalStateException("Dosya boş ya da okunamadı (0 bayt)")
                Served(DocServer.register(doc.copy(uri = Uri.fromFile(copy), file = null, size = copy.length())), copy)
            }
        } catch (e: SecurityException) {
            onError("Bu dosyayı okuma izni yok. Dosyayı gönderen uygulamadan yeniden açmayı deneyin.")
        } catch (e: Exception) {
            onError("Dosya okunamadı: ${e.message ?: e.javaClass.simpleName}")
        }
    }
    return served
}

/** Cihazdaki WebView (Chrome) sürümü; tanılama mesajları için. */
fun webViewVersion(): String = try {
    WebView.getCurrentWebViewPackage()?.let { "${it.packageName} ${it.versionName}" } ?: "bilinmiyor"
} catch (_: Exception) {
    "bilinmiyor"
}
