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
