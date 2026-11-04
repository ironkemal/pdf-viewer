package com.ironkemal.caki.viewer

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileKind
import com.ironkemal.caki.FileOps
import com.ironkemal.caki.ViewerActivity
import com.ironkemal.caki.ui.Fmt
import com.ironkemal.caki.ui.ViewerScaffold
import com.ironkemal.caki.ui.iconFor
import com.ironkemal.caki.ui.rememberViewerController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipInputStream

private data class ZipEntryInfo(val name: String, val size: Long)

private fun readEntries(context: Context, doc: Doc, charset: Charset): List<ZipEntryInfo> {
    val list = mutableListOf<ZipEntryInfo>()
    ZipInputStream(FileOps.open(context, doc), charset).use { zin ->
        while (true) {
            val e = zin.nextEntry ?: break
            if (!e.isDirectory) list += ZipEntryInfo(e.name, e.size)
        }
    }
    return list
}

private fun extract(context: Context, doc: Doc, entryName: String): File {
    val dir = File(context.cacheDir, "zip/" + System.nanoTime()).apply { mkdirs() }
    for (cs in listOf(Charsets.UTF_8, Charset.forName("IBM857"))) {
        try {
            ZipInputStream(FileOps.open(context, doc), cs).use { zin ->
                while (true) {
                    val e = zin.nextEntry ?: break
                    if (e.name == entryName) {
                        val out = File(dir, FileOps.safeName(entryName.substringAfterLast('/')))
                        out.outputStream().use { zin.copyTo(it) }
                        return out
                    }
                }
            }
        } catch (_: IllegalArgumentException) {
        }
    }
    throw IllegalStateException("Dosya arşivde bulunamadı")
}

/** ZIP içeriğini listeler; dokunulan dosyayı çıkarıp uygulama içinde açar. */
@Composable
fun ZipViewer(doc: Doc, onBack: () -> Unit, onDocChanged: (Doc) -> Unit, onDeleted: () -> Unit) {
    val ctx = LocalContext.current
    val (controller, busy) = rememberViewerController()
    var entries by remember { mutableStateOf<List<ZipEntryInfo>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(doc.uri) {
        entries = withContext(Dispatchers.IO) {
            try {
                try {
                    readEntries(ctx, doc, Charsets.UTF_8)
                } catch (_: IllegalArgumentException) {
                    // Windows'ta Türkçe adlarla oluşturulmuş arşivler
                    readEntries(ctx, doc, Charset.forName("IBM857"))
                }
            } catch (e: Exception) {
                error = "Arşiv okunamadı: ${e.message}"
                emptyList()
            }
        }
    }

    ViewerScaffold(
        doc = doc, controller = controller, busy = busy,
        onBack = onBack, onDocChanged = onDocChanged, onDeleted = onDeleted,
    ) {
        val list = entries
        when {
            error != null -> Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) { Text(error!!) }
            list == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { Text("Okunuyor…") }
            list.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) { Text("Arşiv boş") }
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(list) { e ->
                    val fileName = e.name.substringAfterLast('/')
                    ListItem(
                        headlineContent = { Text(fileName) },
                        supportingContent = {
                            Text(e.name.substringBeforeLast('/', "").ifEmpty { "/" } +
                                if (e.size >= 0) " · " + Fmt.size(e.size) else "")
                        },
                        leadingContent = { Icon(iconFor(FileKind.detect(fileName, null)), null) },
                        modifier = Modifier.clickable {
                            controller.run("Açılamadı") {
                                val f = withContext(Dispatchers.IO) { extract(ctx, doc, e.name) }
                                ctx.startActivity(ViewerActivity.intentForFile(ctx, f))
                            }
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
