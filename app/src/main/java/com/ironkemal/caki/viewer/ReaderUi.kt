package com.ironkemal.caki.viewer

import android.webkit.WebView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.json.JSONArray

/** pdf.js'ten bu belgenin yer imlerini okur: (sayfa, etiket). */
suspend fun loadBookmarks(webView: WebView?): List<Pair<Int, String>> {
    val raw = webView?.evalJs("caki.reader.bookmarks()") ?: return emptyList()
    return try {
        // evaluateJavascript dizeyi JSON dizesi olarak döndürür
        val json = org.json.JSONTokener(raw).nextValue() as? String ?: return emptyList()
        val arr = JSONArray(json)
        (0 until arr.length()).map { i -> arr.getJSONObject(i).let { it.getInt("page") to it.optString("label", "Sayfa ${it.getInt("page")}") } }
    } catch (_: Exception) {
        emptyList()
    }
}

@Composable
fun BookmarksDialog(list: List<Pair<Int, String>>, onGo: (Int) -> Unit, onDelete: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yer imleri") },
        text = {
            if (list.isEmpty()) {
                Text("Bu belgede yer imi yok.\n\nMenüdeki \"Bu sayfaya yer imi ekle\" ile ekleyebilirsiniz.")
            } else {
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    items(list) { (page, label) ->
                        ListItem(
                            headlineContent = { Text(label) },
                            supportingContent = { Text("Sayfa $page") },
                            trailingContent = {
                                IconButton(onClick = { onDelete(page) }) { Icon(Icons.Default.Delete, "Sil") }
                            },
                            modifier = Modifier.clickable { onGo(page) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
    )
}

@Composable
fun ReadAloudBar(reader: ReadAloud, onStop: () -> Unit, onPrev: () -> Unit, onNext: () -> Unit) {
    Surface(tonalElevation = 3.dp, shadowElevation = 4.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.padding(start = 8.dp).weight(1f)) {
                Text("Sesli okuma", style = MaterialTheme.typography.labelLarge)
                Text(reader.label + " · hız ${reader.rate}x", style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onPrev) { Icon(Icons.Default.SkipPrevious, "Önceki sayfa") }
            IconButton(onClick = { if (reader.paused) reader.resume() else reader.pause() }) {
                Icon(if (reader.paused) Icons.Default.PlayArrow else Icons.Default.Pause, if (reader.paused) "Devam" else "Duraklat")
            }
            IconButton(onClick = onNext) { Icon(Icons.Default.SkipNext, "Sonraki sayfa") }
            TextButton(onClick = {
                val speeds = listOf(0.8f, 1.0f, 1.25f, 1.5f)
                reader.setSpeed(speeds[(speeds.indexOfFirst { it >= reader.rate - 0.01f } + 1) % speeds.size])
            }) { Text("Hız") }
            IconButton(onClick = onStop) { Icon(Icons.Default.Close, "Durdur") }
        }
    }
}

@Composable
fun FullscreenExitButton(onClick: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.TopEnd) {
        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.35f), contentColor = Color.White) {
            IconButton(onClick = onClick) { Icon(Icons.Default.FullscreenExit, "Tam ekrandan çık") }
        }
    }
}

/** Resim küçültme seçenekleri: en uzun kenar ve JPEG kalitesi. */
@Composable
fun ResizeDialog(width: Int, height: Int, onDismiss: () -> Unit, onConfirm: (maxSide: Int, quality: Int) -> Unit) {
    val options = listOf(
        Triple(2560, 88, "Büyük"), Triple(1600, 82, "Orta (önerilen)"),
        Triple(1024, 78, "Küçük"), Triple(640, 75, "Çok küçük"),
    )
    var sel by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(1) }
    val longest = maxOf(width, height).coerceAtLeast(1)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Boyutlandır / küçült") },
        text = {
            Column {
                Text("Şu an: ${width} × ${height}. Küçültülmüş kopya JPEG olarak aynı klasöre kaydedilir.",
                    style = MaterialTheme.typography.bodySmall)
                options.forEachIndexed { i, (side, _, label) ->
                    val s = minOf(1f, side.toFloat() / longest)
                    Row(Modifier.fillMaxWidth().clickable { sel = i }, verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.RadioButton(selected = sel == i, onClick = { sel = i })
                        Text("$label — ${(width * s).toInt()} × ${(height * s).toInt()}")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { val o = options[sel]; onConfirm(o.first, o.second) }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
