package com.ironkemal.caki.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

class QrHandle(val start: () -> Unit)

/** QR / barkod okuyucu (Google Play hizmetleri; kamera izni gerekmez). Sonuç pencerede gösterilir. */
@Composable
fun rememberQrScanner(): QrHandle {
    val ctx = LocalContext.current
    var result by remember { mutableStateOf<Barcode?>(null) }
    val handle = remember {
        QrHandle {
            try {
                GmsBarcodeScanning.getClient(ctx).startScan()
                    .addOnSuccessListener { result = it }
                    .addOnFailureListener { e ->
                        toast(ctx, "QR okuyucu açılamadı: ${e.message ?: "Google Play hizmetleri gerekli"}")
                    }
            } catch (e: Exception) {
                toast(ctx, "QR okuyucu açılamadı: ${e.message}")
            }
        }
    }
    result?.let { b -> QrResultDialog(b) { result = null } }
    return handle
}

@Composable
private fun QrResultDialog(b: Barcode, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val raw = b.rawValue ?: b.displayValue ?: ""
    val (title, details, action) = describe(b)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (details != null) {
                    Text(details, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                }
                SelectionContainer { Text(raw, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Row {
                if (action != null) TextButton(onClick = {
                    try { ctx.startActivity(action.second) } catch (_: Exception) { toast(ctx, "Açacak uygulama yok") }
                }) { Text(action.first) }
                TextButton(onClick = { copyToClipboard(ctx, b.wifi?.password?.takeIf { it.isNotEmpty() } ?: raw) }) {
                    Text(if (b.valueType == Barcode.TYPE_WIFI) "Şifreyi kopyala" else "Kopyala")
                }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { shareText(ctx, raw) }) { Text("Paylaş") }
                TextButton(onClick = onDismiss) { Text("Kapat") }
            }
        },
    )
}

private fun describe(b: Barcode): Triple<String, String?, Pair<String, Intent>?> = when (b.valueType) {
    Barcode.TYPE_URL -> {
        val url = b.url?.url ?: b.rawValue ?: ""
        Triple("Bağlantı", b.url?.title?.takeIf { it.isNotBlank() },
            "Aç" to Intent(Intent.ACTION_VIEW, Uri.parse(if (url.contains("://")) url else "https://$url")))
    }
    Barcode.TYPE_WIFI -> Triple(
        "Wi-Fi ağı",
        "Ağ: ${b.wifi?.ssid ?: "?"}\nŞifre: ${b.wifi?.password ?: "-"}",
        "Wi-Fi ayarları" to Intent(android.provider.Settings.ACTION_WIFI_SETTINGS),
    )
    Barcode.TYPE_PHONE -> Triple("Telefon numarası", b.phone?.number,
        "Ara" to Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + (b.phone?.number ?: ""))))
    Barcode.TYPE_EMAIL -> Triple("E-posta", b.email?.address,
        "E-posta yaz" to Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + (b.email?.address ?: ""))))
    Barcode.TYPE_SMS -> Triple("SMS", b.sms?.phoneNumber,
        "Mesaj yaz" to Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + (b.sms?.phoneNumber ?: ""))).putExtra("sms_body", b.sms?.message))
    Barcode.TYPE_GEO -> Triple("Konum", "${b.geoPoint?.lat}, ${b.geoPoint?.lng}",
        "Haritada aç" to Intent(Intent.ACTION_VIEW, Uri.parse("geo:${b.geoPoint?.lat},${b.geoPoint?.lng}")))
    Barcode.TYPE_CONTACT_INFO -> Triple("Kişi", b.contactInfo?.name?.formattedName, null)
    Barcode.TYPE_PRODUCT, Barcode.TYPE_ISBN -> Triple("Ürün barkodu", null,
        "İnternette ara" to Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(b.rawValue ?: ""))))
    else -> Triple("Okunan kod", null, null)
}
