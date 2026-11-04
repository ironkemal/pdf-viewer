package com.ironkemal.caki.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileKind
import com.ironkemal.caki.FileOps
import com.ironkemal.caki.ui.ViewerScaffold
import com.ironkemal.caki.ui.iconFor
import com.ironkemal.caki.ui.rememberViewerController

/** Uygulama içinde gösterilemeyen türler (eski .doc, sunumlar, bilinmeyenler). */
@Composable
fun OtherViewer(
    doc: Doc,
    onBack: () -> Unit,
    onDocChanged: (Doc) -> Unit,
    onDeleted: () -> Unit,
    onShowAsText: () -> Unit,
) {
    val ctx = LocalContext.current
    val (controller, busy) = rememberViewerController()
    ViewerScaffold(
        doc = doc, controller = controller, busy = busy,
        onBack = onBack, onDocChanged = onDocChanged, onDeleted = onDeleted,
    ) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(iconFor(doc.kind), null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text(doc.name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                if (doc.kind == FileKind.SLIDES) "Sunum dosyaları uygulama içinde gösterilemiyor."
                else "Bu dosya türü uygulama içinde gösterilemiyor.",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Üstteki menüden paylaşabilir, yeniden adlandırabilir, silebilir ya da kaydedebilirsiniz.",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = { controller.run { FileOps.openWith(ctx, doc) } }) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null)
                Spacer(Modifier.size(8.dp))
                Text("Başka uygulamayla aç")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onShowAsText) {
                Icon(Icons.Default.TextFields, null)
                Spacer(Modifier.size(8.dp))
                Text("Metin olarak göster")
            }
        }
    }
}
