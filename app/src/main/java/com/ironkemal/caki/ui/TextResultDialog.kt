package com.ironkemal.caki.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

fun copyToClipboard(context: Context, text: String, label: String = "Metin") {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    toast(context, "Panoya kopyalandı")
}

fun shareText(context: Context, text: String, title: String = "Paylaş") {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, title))
}

/** Seçilebilir metin gösteren pencere: kopyala / paylaş / (isteğe bağlı) ek düğme. */
@Composable
fun TextResultDialog(
    title: String,
    text: String,
    onDismiss: () -> Unit,
    extraLabel: String? = null,
    onExtra: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            SelectionContainer(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(text.ifBlank { "Metin bulunamadı." })
            }
        },
        confirmButton = {
            Row {
                if (extraLabel != null && onExtra != null) TextButton(onClick = onExtra) { Text(extraLabel) }
                if (text.isNotBlank()) TextButton(onClick = { copyToClipboard(ctx, text) }) { Text("Kopyala") }
            }
        },
        dismissButton = {
            Row {
                if (text.isNotBlank()) TextButton(onClick = { shareText(ctx, text) }) { Text("Paylaş") }
                TextButton(onClick = onDismiss) { Text("Kapat") }
            }
        },
    )
}
