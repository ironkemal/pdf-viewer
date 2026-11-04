package com.ironkemal.caki.ui

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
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
 * çok sayfa, galeriden ekleme) → ad sor → Belgeler/Çakı Taramalar'a PDF olarak kaydet → aç.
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

    pending?.let { (uri, pages) ->
        SaveScanDialog(
            pages = pages,
            onDismiss = { pending = null },
            onSave = { name ->
                pending = null
                scope.launch {
                    try {
                        val doc = Scans.save(ctx, uri, name)
                        toast(ctx, "Kaydedildi: ${doc.name}")
                        onSaved()
                        ctx.startActivity(ViewerActivity.intentForDoc(ctx, doc))
                    } catch (e: Exception) {
                        toast(ctx, "Kaydedilemedi: ${e.message}")
                    }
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

@Composable
private fun SaveScanDialog(pages: Int, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(Scans.defaultName()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Taramayı kaydet") },
        text = {
            Column {
                Text("$pages sayfa", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Dosya adı") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name) }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
