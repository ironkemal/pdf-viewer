package com.ironkemal.caki.ui

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.ironkemal.caki.Scans
import com.ironkemal.caki.ViewerActivity
import kotlinx.coroutines.launch

/** Tarayıcıyı başlatan işlev ve gerekli diyalogları sağlar. */
class ScannerHandle(val start: () -> Unit)

/**
 * Belge tarama akışı: Google'ın belge tarayıcısı (kenar algılama, köşe sürükleme, filtre,
 * çok sayfa, galeriden ekleme) → doğrudan sistem "Farklı kaydet" penceresi (konum + ad) → aç.
 * Vazgeçilirse: yeniden konum seç / Taramalar klasörüne kaydet / sil.
 * Tarayıcı kullanılamazsa galeriden resim seçip PDF yapma yolu önerilir.
 */
@Composable
fun rememberScanner(onSaved: () -> Unit): ScannerHandle {
    val ctx = LocalContext.current
    val activity = ctx as Activity
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Pair<Uri, Int>?>(null) }
    var unavailable by remember { mutableStateOf<String?>(null) }

    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val result = GmsDocumentScanningResult.fromActivityResultIntent(res.data)
            val pdf = result?.pdf
            if (pdf != null) pending = pdf.uri to pdf.pageCount
            else toast(ctx, "Tarama sonucu alınamadı")
        }
    }

    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            try {
                pending = Scans.imagesToPdf(ctx, uris) to uris.size
            } catch (e: Exception) {
                toast(ctx, "PDF oluşturulamadı: ${e.message}")
            }
        }
    }

    val scanner = remember {
        GmsDocumentScanning.getClient(
            GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setPageLimit(100)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build()
        )
    }

    val saveAs = rememberSaveAs()
    var saving by remember { mutableStateOf(false) }
    /** Kullanıcı konum seçmekten vazgeçti: tarama kaybolmasın diye ne yapılacağını sor. */
    var cancelled by remember { mutableStateOf(false) }

    fun finish(doc: com.ironkemal.caki.Doc) {
        pending = null
        cancelled = false
        toast(ctx, "Kaydedildi: ${doc.name}")
        onSaved()
        ctx.startActivity(ViewerActivity.intentForDoc(ctx, doc))
    }

    /** Sistem "Farklı kaydet" penceresini (dosya yöneticisi + ad alanı) açar. */
    fun pickTarget(uri: Uri) {
        if (saving) return
        saving = true
        cancelled = false
        scope.launch {
            try {
                val name = Scans.defaultName()
                val tmp = Scans.toTemp(ctx, uri, name)
                // Seçici yoksa (çok nadir) varsayılan Taramalar klasörüne kaydedilir.
                val doc = saveAs.save(tmp.name, "application/pdf", tmp) { Scans.save(ctx, uri, name) }
                if (doc != null) finish(doc) else cancelled = true
            } catch (e: Exception) {
                toast(ctx, "Kaydedilemedi: ${e.message}")
                cancelled = true
            } finally {
                saving = false
            }
        }
    }

    fun saveDefault(uri: Uri) {
        if (saving) return
        saving = true
        cancelled = false
        scope.launch {
            try {
                finish(Scans.save(ctx, uri, Scans.defaultName()))
            } catch (e: Exception) {
                toast(ctx, "Kaydedilemedi: ${e.message}")
                cancelled = true
            } finally {
                saving = false
            }
        }
    }

    // Tarama biter bitmez doğrudan konum seçme penceresi açılır (ad da orada yazılır).
    LaunchedEffect(pending) {
        pending?.let { pickTarget(it.first) }
    }

    val current = pending
    if (current != null && cancelled && !saving) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Tarama kaydedilmedi") },
            text = {
                Text(
                    "${current.second} sayfalık tarama henüz kaydedilmedi. Konum seçebilir ya da " +
                        "Belgeler/${Scans.FOLDER} klasörüne hızlıca kaydedebilirsiniz."
                )
            },
            confirmButton = { TextButton(onClick = { pickTarget(current.first) }) { Text("Konum seç…") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { pending = null; cancelled = false }) { Text("Sil") }
                    TextButton(onClick = { saveDefault(current.first) }) { Text("Taramalar'a") }
                }
            },
        )
    }

    unavailable?.let { reason ->
        AlertDialog(
            onDismissRequest = { unavailable = null },
            title = { Text("Tarayıcı açılamadı") },
            text = {
                Text(
                    "Belge tarayıcısı Google Play hizmetleri gerektirir ve ilk kullanımda kısa bir indirme yapar " +
                        "(internet gerekli).\n\nBunun yerine galeriden fotoğraf seçip PDF yapabilirsiniz.\n\n($reason)"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    unavailable = null
                    pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Fotoğraf seç") }
            },
            dismissButton = { TextButton(onClick = { unavailable = null }) { Text("Vazgeç") } },
        )
    }

    return remember {
        ScannerHandle {
            scanner.getStartScanIntent(activity)
                .addOnSuccessListener { sender ->
                    scanLauncher.launch(IntentSenderRequest.Builder(sender).build())
                }
                .addOnFailureListener { e ->
                    unavailable = e.message ?: e.javaClass.simpleName
                }
        }
    }
}
