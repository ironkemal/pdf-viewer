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
import com.ironkemal.caki.ui.IconTile
import com.ironkemal.caki.ui.PrimaryButton
import com.ironkemal.caki.ui.SecondaryButton
import com.ironkemal.caki.ui.colorFor
import com.ironkemal.caki.ui.iconFor
import androidx.compose.foundation.layout.fillMaxWidth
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
            IconTile(iconFor(doc.kind), colorFor(doc.kind), size = 80.dp)
            Spacer(Modifier.height(20.dp))
            Text(doc.name, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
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
            PrimaryButton(
                "Başka uygulamayla aç",
                onClick = { controller.run { FileOps.openWith(ctx, doc) } },
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                "Metin olarak göster",
                onClick = onShowAsText,
                icon = Icons.Default.TextFields,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
