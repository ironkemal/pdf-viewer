@file:OptIn(ExperimentalMaterial3Api::class)

package com.ironkemal.caki.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.ui.graphics.Color
import com.ironkemal.caki.Favorites
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileKind
import com.ironkemal.caki.RecentItem
import com.ironkemal.caki.Recents
import com.ironkemal.caki.Storage
import com.ironkemal.caki.ViewerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun HomeScreen() {
    val ctx = LocalContext.current
    var hasAccess by remember { mutableStateOf(Storage.hasAllFilesAccess(ctx)) }
    remember { Favorites.load(ctx) }
    // 0 = Belgeler, 1 = Son açılanlar, 2 = Klasörler
    var tab by rememberSaveable { mutableIntStateOf(if (hasAccess) 0 else 1) }
    var refresh by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                hasAccess = Storage.hasAllFilesAccess(ctx)
                refresh++
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            ctx.startActivity(ViewerActivity.intentForUri(ctx, uri))
        }
    }

    val actions = rememberFileActions { refresh++ }
    val scanner = rememberScanner { refresh++ }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(com.ironkemal.caki.AppInfo.NAME) },
                    actions = {
                        IconButton(onClick = { picker.launch(arrayOf("*/*")) }) {
                            Icon(Icons.Default.FolderOpen, "Dosya aç")
                        }
                        if (tab != 1) {
                            IconButton(onClick = {
                                searching = !searching
                                if (!searching) { query = "" }
                            }) {
                                Icon(if (searching) Icons.Default.Clear else Icons.Default.Search, "Ara")
                            }
                        }
                        // Google Play: gizlilik politikasına uygulamanın içinden de ulaşılabilmeli.
                        Box {
                            var menu by remember { mutableStateOf(false) }
                            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menü") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("Gizlilik politikası") },
                                    onClick = {
                                        menu = false
                                        val url = Uri.parse("https://infinitymade.de/infinity-file-gizlilik.html")
                                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, url)) }
                                    },
                                )
                            }
                        }
                    },
                )
                if (searching && tab != 1) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Dosya adında ara") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                TabRow(selectedTabIndex = tab) {
                    Tab(tab == 0, { tab = 0 }, text = { Text("Dosyalar") })
                    Tab(tab == 1, { tab = 1 }, text = { Text("Son açılanlar") })
                    Tab(tab == 2, { tab = 2 }, text = { Text("Klasörler") })
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { scanner.start() },
                icon = { Icon(Icons.Default.DocumentScanner, null) },
                text = { Text("Tara") },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> if (hasAccess) DocumentsTab(refresh, query, actions) else PermissionCard()
                1 -> RecentsTab(refresh, actions) { refresh++ }
                2 -> if (hasAccess) FoldersTab(refresh, query, actions) else PermissionCard()
            }
        }
    }
    FileActionsDialogs(actions)
}

@Composable
private fun PermissionCard() {
    val ctx = LocalContext.current
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Default.Folder, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Dosyalara erişim izni gerekiyor", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Telefondaki belgeleri listelemek, yeniden adlandırmak ve silmek için \"Tüm dosyalara erişim\" iznini açın. " +
                "İzin vermeseniz de üstteki klasör simgesiyle ya da başka uygulamalardan dosya açabilirsiniz.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = {
            val intent = Storage.allFilesAccessIntent(ctx)
            if (intent != null) {
                try {
                    ctx.startActivity(intent)
                } catch (_: Exception) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                }
            } else {
                legacy.launch(Storage.legacyPermissions)
            }
        }) { Text("İzin ver") }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    name: String,
    subtitle: String,
    kind: FileKind?,
    onClick: () -> Unit,
    menu: (@Composable androidx.compose.foundation.layout.ColumnScope.(close: () -> Unit) -> Unit)?,
    /** Yıldız anahtarı (dosya yolu ya da adres); null ise yıldız düğmesi gösterilmez. */
    starKey: String? = null,
) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val starred = starKey != null && starKey in Favorites.keys.value
    ListItem(
        headlineContent = { Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingContent = {
            if (kind == null) Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.primary)
            else Icon(iconFor(kind), null, tint = colorFor(kind))
        },
        trailingContent = if (menu == null && starKey == null) null else {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                if (starKey != null) {
                    IconButton(onClick = { Favorites.toggle(ctx, starKey) }) {
                        Icon(
                            if (starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            if (starred) "Yıldızı kaldır" else "Yıldızla",
                            tint = if (starred) Color(0xFFF2A33A) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (menu != null) Box {
                    IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "İşlemler") }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        menu { open = false }
                    }
                }
                }
            }
        },
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = { if (menu != null) { open = true } }),
    )
    HorizontalDivider()
}

@Composable
private fun EmptyMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RecentsTab(refresh: Int, actions: FileActions, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    var items by remember { mutableStateOf<List<RecentItem>>(emptyList()) }
    LaunchedEffect(refresh) { items = withContext(Dispatchers.IO) { Recents.list(ctx) } }
    var confirmClear by remember { mutableStateOf(false) }

    if (items.isEmpty()) {
        EmptyMessage(
            "Henüz açılmış dosya yok.\n\nWhatsApp, e-posta ya da dosya yöneticisinden bir dosyaya dokunup " +
                "\"${com.ironkemal.caki.AppInfo.NAME}\" ile açabilir veya üstteki klasör simgesiyle dosya seçebilirsiniz."
        )
        return
    }

    fun docOf(item: RecentItem): Doc = Recents.docOf(ctx, item)

    val favKeys = Favorites.keys.value
    fun keyOf(item: RecentItem) = item.path ?: item.uri
    val sorted = if (favKeys.isEmpty()) items else items.sortedBy { if (keyOf(it) in favKeys) 0 else 1 }
    LazyColumn(Modifier.fillMaxSize()) {
        items(sorted, key = { it.uri + it.openedAt }) { item ->
            FileRow(
                starKey = keyOf(item),
                name = item.name,
                subtitle = Fmt.size(item.size) + " · " + Fmt.date(item.openedAt),
                kind = FileKind.detect(item.name, item.mime),
                onClick = { actions.open(docOf(item)) },
                menu = { close ->
                    FileMenuItems(docOf(item), actions, close)
                    MenuItem("Listeden kaldır", Icons.Default.Clear) {
                        close()
                        Recents.remove(ctx, Uri.parse(item.uri))
                        onChanged()
                    }
                },
            )
        }
        item {
            Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
                TextButton(onClick = { confirmClear = true }) { Text("Listeyi temizle") }
            }
            Spacer(Modifier.height(72.dp))
        }
    }
    if (confirmClear) {
        ConfirmDialog("Liste temizlensin mi?", "Dosyalar silinmez, yalnızca bu liste boşaltılır.", "Temizle",
            onDismiss = { confirmClear = false }) {
            confirmClear = false
            Recents.clear(ctx)
            onChanged()
        }
    }
}

@Composable
private fun DocumentsTab(refresh: Int, query: String, actions: FileActions) {
    val ctx = LocalContext.current
    var category by rememberSaveable { mutableStateOf(Category.DOCS) }
    var sort by rememberSaveable { mutableStateOf(SortOrder.NEWEST) }
    var sortMenu by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<FileEntry>?>(null) }
    var counts by remember { mutableStateOf<Map<Category, Int>>(emptyMap()) }
    val searching = query.isNotBlank()

    val favKeys = Favorites.keys.value
    LaunchedEffect(refresh, favKeys) {
        counts = withContext(Dispatchers.IO) { FileQueries.counts(ctx) }
    }
    LaunchedEffect(category, sort, query, refresh, if (category == Category.STARRED) favKeys else null) {
        if (searching) kotlinx.coroutines.delay(250) // yazarken her harfte sorgu atma
        entries = withContext(Dispatchers.IO) {
            try {
                // Arama yapılırken tüm dosyalarda aranır.
                if (!searching && category == Category.STARRED) FileQueries.starred(ctx)
                else FileQueries.byCategory(ctx, if (searching) Category.ALL else category, query, sort)
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (searching) {
            Text(
                "Tüm dosyalarda aranıyor" + (entries?.let { " · ${it.size} sonuç" } ?: ""),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Category.entries.forEach { c ->
                        val n = counts[c]
                        FilterChip(
                            selected = c == category,
                            onClick = { category = c },
                            label = { Text(if (n != null) "${c.label} ($n)" else c.label) },
                        )
                    }
                }
                Box {
                    IconButton(onClick = { sortMenu = true }) { Icon(Icons.Default.Sort, "Sırala") }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        SortOrder.entries.forEach { o ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text((if (o == sort) "✓ " else "") + o.label) },
                                onClick = { sort = o; sortMenu = false },
                            )
                        }
                    }
                }
            }
        }
        val list = entries
        when {
            list == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            list.isEmpty() -> EmptyMessage(
                when {
                    searching -> "\"${query.trim()}\" adında dosya bulunamadı"
                    category == Category.STARRED -> "Henüz yıldızlı dosya yok.\n\nDosyaların yanındaki ☆ simgesine dokunarak yıldızlayabilirsiniz; yıldızlılar listelerde en üstte görünür."
                    category == Category.SCANS -> "Henüz tarama yok.\n\nSağ alttaki \"Tara\" düğmesiyle belge tarayabilirsiniz."
                    else -> "Dosya bulunamadı"
                }
            )
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(list.starredFirst(favKeys), key = { it.file.absolutePath }) { e ->
                    val doc = e.toDoc()
                    FileRow(
                        starKey = e.file.absolutePath,
                        name = e.name,
                        subtitle = Fmt.size(e.size) + " · " + Fmt.date(e.modified) + " · " +
                            (e.file.parentFile?.name ?: ""),
                        kind = e.kind,
                        onClick = { actions.open(doc) },
                        menu = { close -> FileMenuItems(doc, actions, close) },
                    )
                }
                item { Spacer(Modifier.height(88.dp)) }
            }
        }
    }
}

private data class Shortcut(val label: String, val dir: File)

@Suppress("DEPRECATION")
private fun shortcutsFor(root: File): List<Shortcut> = listOf(
    Shortcut("Ana bellek", root),
    Shortcut("İndirilenler", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)),
    Shortcut("Belgeler", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)),
    Shortcut("WhatsApp", File(root, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents")),
    Shortcut("WhatsApp", File(root, "WhatsApp/Media/WhatsApp Documents")),
    Shortcut("Kamera", File(root, "DCIM/Camera")),
    Shortcut("Ekran görüntüleri", File(root, "Pictures/Screenshots")),
    Shortcut("Ekran görüntüleri", File(root, "DCIM/Screenshots")),
).filter { it.dir.isDirectory }.distinctBy { it.label }

@Composable
private fun FoldersTab(refresh: Int, query: String, actions: FileActions) {
    val root = Storage.root
    var path by rememberSaveable { mutableStateOf(root.absolutePath) }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    val dir = File(path)
    var entries by remember { mutableStateOf<List<FileEntry>?>(null) }
    LaunchedEffect(path, refresh, showHidden) {
        entries = withContext(Dispatchers.IO) { FileQueries.listDir(dir, showHidden) }
    }

    val shortcuts = remember { shortcutsFor(root) }
    val atRoot = dir.absolutePath == root.absolutePath || dir.parentFile == null
    BackHandler(enabled = !atRoot) { path = dir.parentFile?.absolutePath ?: root.absolutePath }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            shortcuts.forEach { s ->
                AssistChip(onClick = { path = s.dir.absolutePath }, label = { Text(s.label) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, end = 4.dp)) {
            IconButton(onClick = { path = dir.parentFile?.absolutePath ?: path }, enabled = !atRoot) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Üst klasör")
            }
            Text(
                dir.absolutePath.removePrefix(root.absolutePath).ifEmpty { "/" },
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { showHidden = !showHidden }) {
                Icon(if (showHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff, "Gizli dosyalar")
            }
        }
        HorizontalDivider()
        val list = entries
        when {
            list == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            else -> {
                val favKeys = Favorites.keys.value
                val filtered = (if (query.isBlank()) list else list.filter { it.name.contains(query.trim(), ignoreCase = true) })
                    .sortedBy { if (it.isDir) 0 else if (it.file.absolutePath in favKeys) 1 else 2 }
                if (filtered.isEmpty()) EmptyMessage("Klasör boş")
                else LazyColumn(Modifier.fillMaxSize()) {
                    items(filtered, key = { it.file.absolutePath }) { e ->
                        if (e.isDir) {
                            FileRow(
                                name = e.name,
                                subtitle = Fmt.date(e.modified),
                                kind = null,
                                onClick = { path = e.file.absolutePath },
                                menu = null,
                            )
                        } else {
                            val doc = e.toDoc()
                            FileRow(
                                starKey = e.file.absolutePath,
                                name = e.name,
                                subtitle = Fmt.size(e.size) + " · " + Fmt.date(e.modified),
                                kind = e.kind,
                                onClick = { actions.open(doc) },
                                menu = { close -> FileMenuItems(doc, actions, close) },
                            )
                        }
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }
    }
}
