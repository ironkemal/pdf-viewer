package com.ironkemal.caki.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.ironkemal.caki.Doc

@Composable
fun RenameDialog(
    currentName: String,
    onDismiss: () -> Unit,
    title: String = "Yeniden adlandır",
    confirmLabel: String = "Kaydet",
    /** false ise (klasörler) uzantı ayrı tutulmaz, tüm ad seçilir. */
    keepExtension: Boolean = true,
    onConfirm: (String) -> Unit,
) {
    val baseLen = if (!keepExtension) currentName.length
    else currentName.lastIndexOf('.').let { if (it > 0) it else currentName.length }
    var value by remember { mutableStateOf(TextFieldValue(currentName, TextRange(0, baseLen))) }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.focusRequester(focus),
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.text) }, enabled = value.text.isNotBlank()) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    /** Geri alınamaz işlem (sil, temizle): onay düğmesi kırmızı. */
    destructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium, color = App.colors.secondaryLabel) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = if (destructive) App.colors.destructive else App.colors.accent
                ),
            ) { Text(confirm, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
fun InfoDialog(doc: Doc, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dosya bilgisi", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                Modifier.clip(RoundedCornerShape(12.dp)).background(App.colors.fill).padding(14.dp)
            ) {
                InfoRow("Ad", doc.name)
                InfoRow("Tür", doc.kind.label + (doc.mime?.let { " ($it)" } ?: ""))
                InfoRow("Boyut", Fmt.size(doc.size))
                if (doc.lastModified > 0) InfoRow("Değiştirilme", Fmt.date(doc.lastModified))
                InfoRow("Konum", doc.file?.absolutePath ?: doc.uri.toString())
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tamam") } },
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = App.colors.secondaryLabel)
    Text(value, style = MaterialTheme.typography.bodyMedium, color = App.colors.label)
    Spacer(Modifier.height(10.dp))
}

/** Silme onayı metni: çöp kutusuna mı gidecek, kalıcı mı silinecek. */
fun deleteText(context: android.content.Context, docs: List<Doc>): String {
    val trash = docs.all { com.ironkemal.caki.Trash.canTrash(context, it) }
    val what = if (docs.size == 1) "\"${docs[0].name}\"" else "Seçilen ${docs.size} öğe"
    val dirs = docs.any { it.file?.isDirectory == true }
    return if (trash) "$what çöp kutusuna taşınacak. ${com.ironkemal.caki.Trash.KEEP_DAYS} gün içinde geri alabilirsiniz." +
        (if (dirs) " Klasörler içindekilerle birlikte taşınır." else "")
    else "$what kalıcı olarak silinecek." + (if (dirs) " Klasörler içindekilerle birlikte silinir." else "")
}
