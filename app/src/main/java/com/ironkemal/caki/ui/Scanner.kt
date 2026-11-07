package com.ironkemal.caki.ui

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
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
 * çok sayfa, galeriden ekleme) → ad + hedef sor (sistem "Farklı kaydet" ya da Belgeler/Infinity File Taramalar) → aç.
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

    fun finish(doc: com.ironkemal.caki.Doc) {
        pending = null
        toast(ctx, "Kaydedildi: ${doc.name}")
        onSaved()
        ctx.startActivity(ViewerActivity.intentForDoc(ctx, doc))
    }

    pending?.let { (uri, pages) ->
        SaveScanDialog(
            pages = pages,
            onDismiss = { pending = null },
            // Kullanıcı hedef klasörü seçer; vazgeçerse diyalog geri gelir, tarama kaybolmaz.
            onPickTarget = pick@{ name ->
                if (saving) return@pick
                saving = true
                scope.launch {
                    try {
                        val tmp = Scans.toTemp(ctx, uri, name)
                        val doc = saveAs.save(tmp.name, "application/pdf", tmp) { Scans.save(ctx, uri, name) }
                        if (doc != null) finish(doc)
                    } catch (e: Exception) {
                        toast(ctx, "Kaydedilemedi: ${e.message}")
                    } finally {
                        saving = false
                    }
                }
            },
            onSaveDefault = save@{ name ->
                if (saving) return@save
                saving = true
                scope.launch {
                    try {
                        finish(Scans.save(ctx, uri, name))
                    } catch (e: Exception) {
                        toast(ctx, "Kaydedilemedi: ${e.message}")
                    } finally {
                        saving = false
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
private fun SaveScanDialog(
    pages: Int,
    onDismiss: () -> Unit,
    onPickTarget: (String) -> Unit,
    onSaveDefault: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(Scans.defaultName()) }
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
                Spacer(Modifier.height(8.dp))
                Text(
                    "\"Konum seç\" ile kaydedilecek klasörü (telefon, SD kart, Drive…) siz belirlersiniz. " +
                        "\"Taramalar\" Belgeler/${Scans.FOLDER} klasörüne kaydeder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onPickTarget(name) }) { Text("Konum seç…") } },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text("Vazgeç") }
                TextButton(onClick = { onSaveDefault(name) }) { Text("Taramalar") }
            }
        },
    )
}
