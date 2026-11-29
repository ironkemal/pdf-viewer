@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.ironkemal.caki.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ironkemal.caki.AppInfo
import com.ironkemal.caki.Doc
import com.ironkemal.caki.Favorites
import com.ironkemal.caki.FileKind
import com.ironkemal.caki.RecentItem
import com.ironkemal.caki.Recents
import com.ironkemal.caki.Storage
import com.ironkemal.caki.ViewerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.util.Locale

@Composable
fun HomeScreen() {
    val ctx = LocalContext.current
    var hasAccess by remember { mutableStateOf(Storage.hasAllFilesAccess(ctx)) }
    remember { Favorites.load(ctx) }
    // 0 = Dosyalar, 1 = Son açılanlar, 2 = Klasörler
    var tab by rememberSaveable { mutableIntStateOf(if (hasAccess) 0 else 1) }
    var refresh by remember { mutableIntStateOf(0) }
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
    val c = App.colors

    Scaffold(
        containerColor = c.groupedBackground,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { scanner.start() },
                icon = { Icon(Icons.Rounded.DocumentScanner, null) },
                text = { Text("Tara", style = MaterialTheme.typography.labelLarge) },
                shape = CircleShape,
                containerColor = c.accent,
                contentColor = Color.White,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp, pressedElevation = 1.dp),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            // Büyük başlık
            Row(
                Modifier.fillMaxWidth().padding(start = ScreenGutter + 4.dp, end = ScreenGutter, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    AppInfo.NAME,
                    style = MaterialTheme.typography.displaySmall,
                    color = c.label,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                CircleIconButton(Icons.Rounded.FolderOpen, "Dosya aç", onClick = { picker.launch(arrayOf("*/*")) })
            }
            SegmentedControl(
                options = listOf("Dosyalar", "Son açılanlar", "Klasörler"),
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.padding(start = ScreenGutter, end = ScreenGutter, top = 14.dp),
            )
            AnimatedVisibility(visible = tab != 1 && hasAccess) {
                SearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = if (tab == 0) "Tüm dosyalarda ara" else "Bu klasörde ara",
                    modifier = Modifier.padding(start = ScreenGutter, end = ScreenGutter, top = 10.dp),
                )
            }
            Box(Modifier.fillMaxSize()) {
                when (tab) {
                    0 -> if (hasAccess) DocumentsTab(refresh, query, actions) else PermissionCard()
                    1 -> RecentsTab(refresh, actions, onPick = { picker.launch(arrayOf("*/*")) }) { refresh++ }
                    2 -> if (hasAccess) FoldersTab(refresh, query, actions) else PermissionCard()
                }
            }
        }
    }
    FileActionsDialogs(actions)
}

@Composable
private fun PermissionCard() {
    val ctx = LocalContext.current
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    EmptyState(
        icon = Icons.Rounded.Folder,
        title = "Dosyalarınıza erişin",
        message = "Belgeleri listelemek, yeniden adlandırmak ve silmek için \"Tüm dosyalara erişim\" iznini açın. " +
            "İzin vermeden de sağ üstteki klasör düğmesiyle dosya açabilirsiniz.",
        action = "İzin ver",
        onAction = {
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
        },
    )
}

/** Gruplu kart içindeki dosya / klasör satırı. */
@Composable
private fun FileRow(
    index: Int,
    count: Int,
    name: String,
    subtitle: String,
    kind: FileKind?,
    onClick: () -> Unit,
    menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)?,
    /** Yıldız anahtarı (dosya yolu ya da adres); null ise yıldız düğmesi gösterilmez. */
    starKey: String? = null,
) {
    val ctx = LocalContext.current
    val c = App.colors
    var open by remember { mutableStateOf(false) }
    val starred = starKey != null && starKey in Favorites.keys.value
    GroupedRow(index, count) {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = { if (menu != null) open = true })
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (kind == null) IconTile(folderIcon, SystemColors.blue)
            else IconTile(iconFor(kind), colorFor(kind))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).padding(vertical = 2.dp)) {
                Text(
                    name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = c.label,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (starKey != null) {
                IconButton(onClick = { Favorites.toggle(ctx, starKey) }, modifier = Modifier.size(40.dp)) {
                    Icon(
                        if (starred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        if (starred) "Yıldızı kaldır" else "Yıldızla",
                        tint = if (starred) c.star else c.tertiaryLabel,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            if (menu != null) {
                Box {
                    IconButton(onClick = { open = true }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.MoreHoriz, "İşlemler", tint = c.secondaryLabel)
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        menu { open = false }
                    }
                }
            } else if (kind == null) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight, null,
                    tint = c.tertiaryLabel,
                    modifier = Modifier.padding(end = 8.dp).size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) {
        CircularProgressIndicator(color = App.colors.secondaryLabel, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
    }
}

private val listBottomPadding = PaddingValues(bottom = 104.dp)

private fun fmtCount(n: Int): String = NumberFormat.getIntegerInstance(Locale("tr")).format(n)

@Composable
private fun RecentsTab(refresh: Int, actions: FileActions, onPick: () -> Unit, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    var items by remember { mutableStateOf<List<RecentItem>?>(null) }
    LaunchedEffect(refresh) { items = withContext(Dispatchers.IO) { Recents.list(ctx) } }
    var confirmClear by remember { mutableStateOf(false) }

    val loaded = items
    if (loaded == null) { Loading(); return }
    if (loaded.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.History,
            title = "Henüz bir şey açılmadı",
            message = "WhatsApp, e-posta ya da dosya yöneticisinden bir dosyaya dokunup \"${AppInfo.NAME}\" ile açın; " +
                "burada listelenir.",
            action = "Dosya seç",
            onAction = onPick,
        )
        return
    }

    fun docOf(item: RecentItem): Doc = Recents.docOf(ctx, item)

    val favKeys = Favorites.keys.value
    fun keyOf(item: RecentItem) = item.path ?: item.uri
    val sorted = if (favKeys.isEmpty()) loaded else loaded.sortedBy { if (keyOf(it) in favKeys) 0 else 1 }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = listBottomPadding) {
        item {
            SectionHeader("${fmtCount(sorted.size)} dosya") {
                PlainButton("Temizle", onClick = { confirmClear = true })
            }
        }
        itemsIndexed(sorted, key = { _, r -> r.uri + r.openedAt }) { i, item ->
            FileRow(
                index = i,
                count = sorted.size,
                starKey = keyOf(item),
                name = item.name,
                subtitle = Fmt.size(item.size) + " · " + Fmt.date(item.openedAt),
                kind = FileKind.detect(item.name, item.mime),
                onClick = { actions.open(docOf(item)) },
                menu = { close ->
                    FileMenuItems(docOf(item), actions, close)
                    MenuItem("Listeden kaldır", Icons.Rounded.Clear) {
                        close()
                        Recents.remove(ctx, Uri.parse(item.uri))
                        onChanged()
                    }
                },
            )
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            "Liste temizlensin mi?", "Dosyalar silinmez, yalnızca bu liste boşaltılır.", "Temizle",
            destructive = true,
            onDismiss = { confirmClear = false },
        ) {
            confirmClear = false
            Recents.clear(ctx)
            onChanged()
        }
    }
}

/** Kategori karosu: renkli simge, sayı ve ad (Hatırlatıcılar'daki gibi). */
@Composable
private fun CategoryTile(category: Category, count: Int?, selected: Boolean, onClick: () -> Unit) {
    val c = App.colors
    val tint = colorFor(category)
    Column(
        Modifier
            .width(112.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) c.accent else c.card)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(if (selected) Color.White else tint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    iconFor(category), null,
                    tint = if (selected) tint else Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                count?.let { fmtCount(it) } ?: "",
                style = MaterialTheme.typography.titleLarge,
                color = if (selected) Color.White else c.label,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            category.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White.copy(alpha = 0.9f) else c.secondaryLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
    val list = entries?.starredFirst(favKeys)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = listBottomPadding) {
        if (!searching) {
            item(key = "categories") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = ScreenGutter),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 14.dp),
                ) {
                    items(Category.entries, key = { it.name }) { cat ->
                        CategoryTile(cat, counts[cat], cat == category) { category = cat }
                    }
                }
            }
        }
        item(key = "header") {
            SectionHeader(
                if (searching) "Sonuçlar" + (list?.let { " · ${fmtCount(it.size)}" } ?: "")
                else category.label + (list?.let { " · ${fmtCount(it.size)}" } ?: ""),
            ) {
                Box {
                    PlainButton(sort.label, onClick = { sortMenu = true }, icon = Icons.Rounded.KeyboardArrowDown)
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        SortOrder.entries.forEach { o ->
                            DropdownMenuItem(
                                text = { Text(o.label) },
                                trailingIcon = {
                                    if (o == sort) Icon(Icons.Rounded.Check, null, tint = App.colors.accent)
                                },
                                onClick = { sort = o; sortMenu = false },
                            )
                        }
                    }
                }
            }
        }
        when {
            list == null -> item { Loading() }
            list.isEmpty() -> item {
                Box(Modifier.height(360.dp)) {
                    when {
                        searching -> EmptyState(
                            Icons.Rounded.SearchOff, "Sonuç yok",
                            "\"${query.trim()}\" adında dosya bulunamadı.",
                        )
                        category == Category.STARRED -> EmptyState(
                            Icons.Rounded.StarOutline, "Yıldızlı dosya yok",
                            "Bir dosyanın yanındaki yıldıza dokunun; yıldızlılar listelerin en üstünde durur.",
                        )
                        category == Category.SCANS -> EmptyState(
                            Icons.Rounded.DocumentScanner, "Henüz tarama yok",
                            "Sağ alttaki \"Tara\" düğmesiyle kâğıt belgeleri PDF'e çevirin.",
                        )
                        else -> EmptyState(iconFor(category), "Dosya yok", "Bu kategoride dosya bulunamadı.")
                    }
                }
            }
            else -> itemsIndexed(list, key = { _, e -> e.file.absolutePath }) { i, e ->
                val doc = e.toDoc()
                FileRow(
                    index = i,
                    count = list.size,
                    starKey = e.file.absolutePath,
                    name = e.name,
                    subtitle = Fmt.size(e.size) + " · " + Fmt.date(e.modified) +
                        (e.file.parentFile?.name?.let { " · $it" } ?: ""),
                    kind = e.kind,
                    onClick = { actions.open(doc) },
                    menu = { close -> FileMenuItems(doc, actions, close) },
                )
            }
        }
    }
}

private data class Shortcut(val label: String, val icon: ImageVector, val dir: File)

@Suppress("DEPRECATION")
private fun shortcutsFor(root: File): List<Shortcut> = listOf(
    Shortcut("Ana bellek", Icons.Rounded.PhoneAndroid, root),
    Shortcut("İndirilenler", Icons.Rounded.Download, Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)),
    Shortcut("Belgeler", Icons.Rounded.Description, Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)),
    Shortcut("WhatsApp", Icons.AutoMirrored.Rounded.Chat, File(root, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents")),
    Shortcut("WhatsApp", Icons.AutoMirrored.Rounded.Chat, File(root, "WhatsApp/Media/WhatsApp Documents")),
    Shortcut("Kamera", Icons.Rounded.PhotoCamera, File(root, "DCIM/Camera")),
    Shortcut("Ekran görüntüleri", Icons.Rounded.Screenshot, File(root, "Pictures/Screenshots")),
    Shortcut("Ekran görüntüleri", Icons.Rounded.Screenshot, File(root, "DCIM/Screenshots")),
).filter { it.dir.isDirectory }.distinctBy { it.label }

@Composable
private fun ShortcutPill(s: Shortcut, selected: Boolean, onClick: () -> Unit) {
    val c = App.colors
    Row(
        Modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(if (selected) c.accent else c.card)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(s.icon, null, tint = if (selected) Color.White else c.accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(s.label, style = MaterialTheme.typography.labelMedium, color = if (selected) Color.White else c.label)
    }
}

@Composable
private fun FoldersTab(refresh: Int, query: String, actions: FileActions) {
    val root = Storage.root
    val c = App.colors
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

    val list = entries
    val favKeys = Favorites.keys.value
    val filtered = list?.let {
        (if (query.isBlank()) it else it.filter { e -> e.name.contains(query.trim(), ignoreCase = true) })
            .sortedBy { e -> if (e.isDir) 0 else if (e.file.absolutePath in favKeys) 1 else 2 }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = listBottomPadding) {
        item(key = "shortcuts") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = ScreenGutter),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 14.dp),
            ) {
                items(shortcuts, key = { it.label }) { s ->
                    ShortcutPill(s, s.dir.absolutePath == dir.absolutePath) { path = s.dir.absolutePath }
                }
            }
        }
        item(key = "path") { Column {
            if (!atRoot) {
                PlainButton(
                    dir.parentFile?.name?.takeIf { dir.parentFile?.absolutePath != root.absolutePath } ?: "Ana bellek",
                    onClick = { path = dir.parentFile?.absolutePath ?: path },
                    modifier = Modifier.padding(start = ScreenGutter - 4.dp, top = 10.dp),
                    leadingIcon = Icons.AutoMirrored.Rounded.ArrowBackIos,
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(start = ScreenGutter + 4.dp, end = ScreenGutter - 8.dp, top = if (atRoot) 14.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (atRoot) "Ana bellek" else dir.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        (if (atRoot) "" else dir.absolutePath.removePrefix(root.absolutePath) + " · ") +
                            (filtered?.let { "${fmtCount(it.size)} öge" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                IconButton(onClick = { showHidden = !showHidden }) {
                    Icon(
                        if (showHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        if (showHidden) "Gizli dosyaları sakla" else "Gizli dosyaları göster",
                        tint = if (showHidden) c.accent else c.secondaryLabel,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        } }
        when {
            filtered == null -> item { Loading() }
            filtered.isEmpty() -> item {
                Box(Modifier.height(320.dp)) {
                    EmptyState(
                        Icons.Rounded.Folder,
                        if (query.isBlank()) "Klasör boş" else "Sonuç yok",
                        if (query.isBlank()) "Bu klasörde gösterilecek bir şey yok." else "\"${query.trim()}\" bu klasörde bulunamadı.",
                    )
                }
            }
            else -> itemsIndexed(filtered, key = { _, e -> e.file.absolutePath }) { i, e ->
                if (e.isDir) {
                    FileRow(
                        index = i,
                        count = filtered.size,
                        name = e.name,
                        subtitle = Fmt.date(e.modified),
                        kind = null,
                        onClick = { path = e.file.absolutePath },
                        menu = null,
                    )
                } else {
                    val doc = e.toDoc()
                    FileRow(
                        index = i,
                        count = filtered.size,
                        starKey = e.file.absolutePath,
                        name = e.name,
                        subtitle = Fmt.size(e.size) + " · " + Fmt.date(e.modified),
                        kind = e.kind,
                        onClick = { actions.open(doc) },
                        menu = { close -> FileMenuItems(doc, actions, close) },
                    )
                }
            }
        }
    }
}
