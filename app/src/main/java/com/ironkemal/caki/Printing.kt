package com.ironkemal.caki

import android.app.Activity
import android.graphics.Bitmap
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.webkit.WebView
import androidx.print.PrintHelper
import java.io.File
import java.io.FileOutputStream

object Printing {
    private fun manager(activity: Activity) =
        activity.getSystemService(Activity.PRINT_SERVICE) as PrintManager

    private fun jobName(name: String) = "${AppInfo.NAME} - $name"

    /** Hazır bir PDF dosyasını sistem yazdırma ekranına gönderir. */
    fun printPdf(activity: Activity, file: File, name: String) {
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?,
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled(); return
                }
                val info = PrintDocumentInfo.Builder(name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, oldAttributes != newAttributes)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback,
            ) {
                try {
                    file.inputStream().use { input ->
                        FileOutputStream(destination.fileDescriptor).use { input.copyTo(it) }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        manager(activity).print(jobName(name), adapter, null)
    }

    fun printBitmap(activity: Activity, bitmap: Bitmap, name: String) {
        PrintHelper(activity).apply { scaleMode = PrintHelper.SCALE_MODE_FIT }
            .printBitmap(jobName(name), bitmap)
    }

    fun printWebView(activity: Activity, webView: WebView, name: String) {
        val adapter = webView.createPrintDocumentAdapter(jobName(name))
        manager(activity).print(jobName(name), adapter, PrintAttributes.Builder().build())
    }
}

/** WebView içeriğini (Word, tablo, metin) yazdırma ekranı açmadan A4 PDF olarak [out] dosyasına yazar. */
suspend fun exportWebViewToPdf(webView: WebView, name: String, out: File) =
    kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
        val attrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setResolution(PrintAttributes.Resolution("pdf", "pdf", 600, 600))
            .setMinMargins(PrintAttributes.Margins(500, 500, 500, 500))
            .build()
        android.print.PdfExporter.export(webView.createPrintDocumentAdapter(name), attrs, out) { ok, error ->
            if (!cont.isActive) return@export
            if (ok) cont.resumeWith(Result.success(Unit))
            else cont.resumeWith(Result.failure(IllegalStateException(error ?: "PDF oluşturulamadı")))
        }
    }
