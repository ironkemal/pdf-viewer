@file:OptIn(ExperimentalMaterial3Api::class)

package com.ironkemal.caki.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ironkemal.caki.BulkOps
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileKind
import com.ironkemal.caki.FileOps
import com.ironkemal.caki.Storage
import com.ironkemal.caki.StorageScan
import com.ironkemal.caki.ViewerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Cleanup(val title: String, val desc: String, val icon: ImageVector, val preselect: Boolean) {
    LARGE("Büyük dosyalar", "50 MB ve üstü", Icons.Default.SdStorage, false),
    DUPES("Kopya dosyalar", "İçeriği aynı olan dosyalar (her gruptan biri korunur)", Icons.Default.ContentCopy, true),
    WHATSAPP("Eski WhatsApp medyası", "90 günden eski fotoğraf, video, belge, ses kayıtları", Icons.Default.Forum, false),
    APK("Kurulum dosyaları (APK)", "Uygulama kurulduktan sonra genellikle gereksizdir", Icons.Default.Android, true),
    DOWNLOADS("Eski indirilenler", "İndirilenler'de 90 günden eski dosyalar", Icons.Default.Download, false),
}

/** Depolama temizliği: yer kaplayan dosyaları bulup toplu silme. */
@Composable
fun StorageScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var space by remember { mutableStateOf(StorageScan.space()) }
    val results = remember { mutableStateMapOf<Cleanup, List<StorageScan.Item>>() }
    val dupGroups = remember { mutableStateOf<List<List<StorageScan.Item>>?>(null) }
    var open by remember { mutableStateOf<Cleanup?>(null) }
    var scanningDupes by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        space = withContext(Dispatchers.IO) { StorageScan.space() }
        if (!Storage.hasAllFilesAccess(ctx)) return@LaunchedEffect
        results[Cleanup.LARGE] = withContext(Dispatchers.IO) { StorageScan.largeFiles(ctx) }
        results[Cleanup.WHATSAPP] = withContext(Dispatchers.IO) { StorageScan.oldWhatsApp(ctx) }
        results[Cleanup.APK] = withContext(Dispatchers.IO) { StorageScan.apkFiles(ctx) }
        results[Cleanup.DOWNLOADS] = withContext(Dispatchers.IO) { StorageScan.oldDownloads(ctx) }
        if (dupGroups.value != null) {
            // silme sonrası gruplardan kaybolanları ayıkla
            dupGroups.value = dupGroups.value!!.map { g -> g.filter { it.file.exists() } }.filter { it.size > 1 }
            results[Cleanup.DUPES] = dupGroups.value!!.flatten()
        }
    }

    fun scanDupes() {
        scope.launch {
            scanningDupes = "Taranıyor…"
            val g = withContext(Dispatchers.IO) {
                StorageScan.duplicates(ctx) { d, t -> scanningDupes = "Karşılaştırılıyor ($d/$t)" }
            }
            dupGroups.value = g
            results[Cleanup.DUPES] = g.flatten()
            scanningDupes = null
            open = Cleanup.DUPES
        }
    }

    val current = open
    if (current != null) {
        CleanupList(
            current,
            items = results[current].orEmpty(),
            groups = if (current == Cleanup.DUPES) dupGroups.value else null,
            onBack = { open = null },
            onDeleted = { reload++ },
        )
        return
    }

    BackHandler { onBack() }
    Scaffold(topBar = {
        TopAppBar(
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
            title = { Text("Depolama temizliği") },
        )
    }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            item {
                Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        val used = space.total - space.free
                        Text("Telefon belleği", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { if (space.total > 0) used.toFloat() / space.total else 0f },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("${Fmt.size(used)} kullanılıyor · ${Fmt.size(space.free)} boş · toplam ${Fmt.size(space.total)}",
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (!Storage.hasAllFilesAccess(ctx)) {
                item { Text("Dosyaları taramak için \"Tüm dosyalara erişim\" izni gerekiyor.", Modifier.padding(8.dp)) }
            } else {
                items(Cleanup.entries.toList()) { c ->
                    val list = results[c]
                    val size = list?.let { l ->
                        if (c == Cleanup.DUPES) dupGroups.value.orEmpty().sumOf { g -> g.drop(1).sumOf { it.size } }
                        else l.sumOf { it.size }
                    }
                    Card(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable {
                            if (c == Cleanup.DUPES && dupGroups.value == null) scanDupes() else if (list != null) open = c
                        },
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(c.icon, null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                                Text(c.title, style = MaterialTheme.typography.titleSmall)
                                Text(c.desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    when {
                                        c == Cleanup.DUPES && scanningDupes != null -> scanningDupes!!
                                        c == Cleanup.DUPES && dupGroups.value == null -> "Taramak için dokunun (biraz sürebilir)"
                                        list == null -> "Taranıyor…"
                                        list.isEmpty() -> "Bulunamadı"
                                        c == Cleanup.DUPES -> "${dupGroups.value!!.size} grup · ${Fmt.size(size ?: 0)} kazanılabilir"
                                        else -> "${list.size} dosya · ${Fmt.size(size ?: 0)}"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
                item {
                    Text(
                        "Not: Çöp kutusuna taşınan dosyalar yer kaplamaya devam eder. Yer açmak için \"Kalıcı sil\" seçin " +
                            "ya da çöp kutusunu boşaltın.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CleanupList(
    c: Cleanup,
    items: List<StorageScan.Item>,
    groups: List<List<StorageScan.Item>>?,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val selected = remember(items) {
        mutableStateMapOf<String, StorageScan.Item>().apply {
            if (c.preselect) {
                if (groups != null) groups.forEach { g -> g.drop(1).forEach { put(it.file.absolutePath, it) } }
                else items.forEach { put(it.file.absolutePath, it) }
            }
        }
    }
    var confirm by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    val selSize = selected.values.sumOf { it.size }

    BackHandler { onBack() }
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
                    title = { Text(c.title) },
                    actions = {
                        TextButton(onClick = {
                            if (selected.size == items.size) selected.clear()
                            else items.forEach { selected[it.file.absolutePath] = it }
                        }) { Text(if (selected.size == items.size) "Hiçbiri" else "Tümü") }
                    },
                )
                if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${selected.size} seçili · ${Fmt.size(selSize)}", Modifier.weight(1f))
                    Button(onClick = { confirm = true }, enabled = selected.isNotEmpty() && !working) {
                        Icon(Icons.Default.Delete, null); Spacer(Modifier.padding(3.dp)); Text("Sil")
                    }
                }
            }
        },
    ) { pad ->
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad), Alignment.Center) { Text("Bulunamadı") }
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(pad)) {
            if (groups != null) {
                groups.forEachIndexed { gi, g ->
                    item(key = "h$gi") {
                        Text("${g.size} aynı dosya · ${Fmt.size(g[0].size)} her biri",
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
                    }
                    items(g, key = { "g$gi:" + it.file.absolutePath }) { it -> CleanupRow(it, selected) }
                }
            } else {
                items(items, key = { it.file.absolutePath }) { CleanupRow(it, selected) }
            }
        }
    }

    if (confirm) {
        val docs = selected.values.map { Doc.fromFile(it.file) }
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("${docs.size} dosya silinsin mi?") },
            text = { Text("Kalıcı silme ${Fmt.size(selSize)} yer açar ve geri alınamaz. Çöp kutusuna taşırsanız ${com.ironkemal.caki.Trash.KEEP_DAYS} gün geri alabilirsiniz ama yer açılmaz.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    scope.launch {
                        working = true
                        var failed = 0
                        withContext(Dispatchers.IO) {
                            for (d in docs) try { FileOps.delete(ctx, d) } catch (_: Exception) { failed++ }
                        }
                        working = false
                        toast(ctx, "${docs.size - failed} dosya kalıcı silindi" + if (failed > 0) ", $failed silinemedi" else "")
                        selected.clear(); onDeleted()
                    }
                }) { Text("Kalıcı sil") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        confirm = false
                        scope.launch {
                            working = true
                            val failed = BulkOps.delete(ctx, docs)
                            working = false
                            toast(ctx, "${docs.size - failed} dosya çöp kutusuna taşındı")
                            selected.clear(); onDeleted()
                        }
                    }) { Text("Çöp kutusuna") }
                    TextButton(onClick = { confirm = false }) { Text("Vazgeç") }
                }
            },
        )
    }
}

@Composable
private fun CleanupRow(item: StorageScan.Item, selected: MutableMap<String, StorageScan.Item>) {
    val ctx = LocalContext.current
    val key = item.file.absolutePath
    val sel = selected.containsKey(key)
    val kind = FileKind.detect(item.file.name, null)
    ListItem(
        headlineContent = { Text(item.file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(Fmt.size(item.size) + " · " + Fmt.date(item.modified) + "\n" +
                item.file.parent.orEmpty().removePrefix(Storage.root.absolutePath).ifEmpty { "/" },
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        leadingContent = { FileThumb(item.file, kind) },
        trailingContent = {
            Checkbox(checked = sel, onCheckedChange = { if (it) { selected[key] = item } else { selected.remove(key) } })
        },
        modifier = Modifier.clickable { ctx.startActivity(ViewerActivity.intentForFile(ctx, item.file)) },
    )
    HorizontalDivider()
}
