package com.ironkemal.caki

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * WebView'a uygulama varlıklarını (pdf.js, mammoth, SheetJS) ve açılan belgeyi
 * https://appassets.androidplatform.net/ adresi altında sunar. Böylece dosya
 * erişimi açmadan, aynı köken içinde fetch/modül betikleri çalışır.
 */
object DocServer {
    const val HOST = "appassets.androidplatform.net"
    const val BASE = "https://$HOST"

    private val docs = ConcurrentHashMap<String, Doc>()

    fun register(doc: Doc): String {
        val token = UUID.randomUUID().toString().replace("-", "")
        docs[token] = doc
        return token
    }

    fun update(token: String, doc: Doc) {
        docs[token] = doc
    }

    fun docPath(token: String, doc: Doc) = "/doc/$token/" + Uri.encode(doc.name)

    fun pdfViewerUrl(token: String, doc: Doc) =
        "$BASE/assets/pdfjs/web/viewer.html?file=" + Uri.encode(docPath(token, doc)) + "#pagemode=none"

    fun docViewerUrl(token: String, doc: Doc, mode: String) =
        "$BASE/assets/viewers/doc.html?mode=$mode&name=" + Uri.encode(doc.name) +
            "&file=" + Uri.encode(docPath(token, doc))

    fun rawUrl(token: String, doc: Doc) = BASE + docPath(token, doc)

    private val mimes = mapOf(
        "html" to "text/html", "htm" to "text/html", "js" to "text/javascript", "mjs" to "text/javascript",
        "css" to "text/css", "json" to "application/json", "ftl" to "text/plain", "svg" to "image/svg+xml",
        "png" to "image/png", "gif" to "image/gif", "wasm" to "application/wasm", "ttf" to "font/ttf",
        "bcmap" to "application/octet-stream", "pfb" to "application/octet-stream",
        "icc" to "application/octet-stream", "md" to "text/plain",
    )

    private fun textual(mime: String) = mime.startsWith("text/") || mime == "application/json" || mime == "image/svg+xml"

    private fun error(code: Int, reason: String) = WebResourceResponse(
        "text/plain", "utf-8", code, reason, mapOf("Cache-Control" to "no-store"),
        ByteArrayInputStream(reason.toByteArray())
    )

    /** WebViewClient.shouldInterceptRequest'ten çağrılır. */
    fun intercept(context: Context, url: Uri): WebResourceResponse? {
        val scheme = url.scheme ?: return null
        if (scheme == "data" || scheme == "blob" || scheme == "about") return null
        // Dış ağa çıkışı engelle: belgeler internetten içerik çekmesin.
        if (url.host != HOST) return error(403, "Forbidden")
        val path = url.path ?: return error(404, "Not Found")
        return try {
            when {
                path.startsWith("/assets/") -> {
                    val assetPath = path.removePrefix("/assets/")
                    val ext = FileKind.extensionOf(assetPath)
                    val mime = mimes[ext] ?: "application/octet-stream"
                    val stream = context.assets.open(assetPath)
                    WebResourceResponse(
                        mime, if (textual(mime)) "utf-8" else null, 200, "OK",
                        mapOf("Cache-Control" to "max-age=3600"), stream
                    )
                }
                path.startsWith("/doc/") -> {
                    val token = path.removePrefix("/doc/").substringBefore('/')
                    val doc = docs[token] ?: return error(404, "Not Found")
                    val stream = context.contentResolver.openInputStream(doc.uri)
                        ?: return error(404, "Not Found")
                    val mime = doc.mime ?: "application/octet-stream"
                    WebResourceResponse(mime, null, 200, "OK", mapOf("Cache-Control" to "no-store"), stream)
                }
                else -> error(404, "Not Found")
            }
        } catch (_: FileNotFoundException) {
            error(404, "Not Found")
        } catch (e: SecurityException) {
            error(403, "Forbidden")
        } catch (e: Exception) {
            error(500, "Error")
        }
    }
}
