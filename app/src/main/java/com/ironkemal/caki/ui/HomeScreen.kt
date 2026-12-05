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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Surface
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.ui.graphics.Color
import com.ironkemal.caki.Favorites
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
fun HomeScreen(request: androidx.compose.runtime.MutableState<com.ironkemal.caki.HomeRequest?>? = null) {
    val ctx = LocalContext.current
    var hasAccess by remember { mutableStateOf(Storage.hasAllFilesAccess(ctx)) }
    remember { Favorites.load(ctx) }
    // 0 = Belgeler, 1 = Son açılanlar, 2 = Klasörler
    var tab by rememberSaveable { mutableIntStateOf(if (hasAccess) 0 else 1) }
    var refresh by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var folderPath by rememberSaveable { mutableStateOf(Storage.root.absolutePath) }
    val selection = remember { SelectionState() }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing) {
        if (refreshing) { refresh++; kotlinx.coroutines.delay(600); refreshing = false }
    }
    LaunchedEffect(tab) { selection.clear() }
    var about by rememberSaveable { mutableStateOf(false) }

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
    actions.navigateTo = { dir -> folderPath = dir.absolutePath; tab = 2 }
    actions.clearSelection = { selection.clear() }
    val scanner = rememberScanner { refresh++ }
    var defaultsDialog by remember { mutableStateOf(false) }
    var topMenu by remember { mutableStateOf(false) }
    var showTrash by rememberSaveable { mutableStateOf(false) }
    var showStorage by rememberSaveable { mutableStateOf(false) }
    var showVault by remember { mutableStateOf(false) }
    var showRecorder by rememberSaveable { mutableStateOf(false) }
    val fragmentActivity = ctx as androidx.fragment.app.FragmentActivity
    var lockOn by remember { mutableStateOf(com.ironkemal.caki.AppLock.isEnabled(ctx)) }
    fun openVault() {
        val reason = com.ironkemal.caki.AppLock.unavailableReason(ctx)
        if (reason != null) { toast(ctx, "Gizli kasa için ekran kilidi gerekli. $reason"); return }
        com.ironkemal.caki.AppLock.authenticate(fragmentActivity, "Gizli kasa", "Kasayı açmak için kimliğinizi doğrulayın",
            onSuccess = { showVault = true })
    }
    actions.openVault = { openVault() }
    val qr = rememberQrScanner()

    // Kısayollardan / başka ekranlardan gelen istekler
    val req = request?.value
    LaunchedEffect(req) {
        when (req) {
            is com.ironkemal.caki.HomeRequest.OpenFolder -> { folderPath = req.path; tab = 2; showTrash = false }
            com.ironkemal.caki.HomeRequest.Scan -> scanner.start()
            com.ironkemal.caki.HomeRequest.Recents -> { tab = 1; showTrash = false }
            com.ironkemal.caki.HomeRequest.Trash -> showTrash = true
            com.ironkemal.caki.HomeRequest.Qr -> qr.start()
            null -> {}
        }
        if (req != null) request?.value = null
    }

    if (showTrash) {
        TrashScreen(onBack = { showTrash = false; refresh++ })
        return
    }
    if (showStorage) {
        StorageScreen(onBack = { showStorage = false; refresh++ })
        return
    }
    if (showVault) {
        VaultScreen(onBack = { showVault = false; refresh++ })
        return
    }
    if (showRecorder) {
        RecorderScreen(onBack = { showRecorder = false; refresh++ })
        return
    }

    Scaffold(
        topBar = {
            if (selection.active) SelectionBar(selection, actions, tab, hasAccess, onRecentsRemoved = { refresh++ })
            else Column {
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
                        Box {
                            IconButton(onClick = { topMenu = true }) { Icon(Icons.Default.MoreVert, "Diğer") }
                            DropdownMenu(expanded = topMenu, onDismissRequest = { topMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("QR / barkod okut") },
                                    leadingIcon = { Icon(Icons.Default.QrCodeScanner, null) },
                                    onClick = { topMenu = false; qr.start() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Depolama temizliği") },
                                    leadingIcon = { Icon(Icons.Default.CleaningServices, null) },
                                    onClick = { topMenu = false; showStorage = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("Gizli kasa") },
                                    leadingIcon = { Icon(Icons.Default.Lock, null) },
                                    onClick = { topMenu = false; openVault() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Ses kaydedici") },
                                    leadingIcon = { Icon(Icons.Default.Mic, null) },
                                    onClick = { topMenu = false; showRecorder = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("Uygulama kilidi: " + if (lockOn) "Açık" else "Kapalı") },
                                    leadingIcon = { Icon(Icons.Default.Fingerprint, null) },
                                    onClick = {
                                        topMenu = false
                                        val reason = com.ironkemal.caki.AppLock.unavailableReason(ctx)
                                        if (reason != null && !lockOn) {
                                            toast(ctx, reason)
                                        } else {
                                            com.ironkemal.caki.AppLock.authenticate(
                                                fragmentActivity,
                                                if (lockOn) "Uygulama kilidini kapat" else "Uygulama kilidini aç",
                                                if (lockOn) null else "Açıldığında uygulamaya girerken parmak izi / ekran kilidi istenir",
                                                onSuccess = {
                                                    lockOn = !lockOn
                                                    com.ironkemal.caki.AppLock.setEnabled(ctx, lockOn)
                                                    toast(ctx, if (lockOn) "Uygulama kilidi açıldı" else "Uygulama kilidi kapatıldı")
                                                },
                                            )
                                        }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Çöp kutusu") },
                                    leadingIcon = { Icon(Icons.Default.Delete, null) },
                                    onClick = { topMenu = false; showTrash = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("Varsayılan uygulama yap") },
                                    onClick = { topMenu = false; defaultsDialog = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("Hakkında") },
                                    leadingIcon = { Icon(Icons.Default.Info, null) },
                                    onClick = { topMenu = false; about = true },
                                )
                                // Google Play: gizlilik politikasına uygulamanın içinden de ulaşılabilmeli.
                                DropdownMenuItem(
                                    text = { Text("Gizlilik politikası") },
                                    onClick = {
                                        topMenu = false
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
            if (!selection.active && actions.clipboard == null) {
                ExtendedFloatingActionButton(
                    onClick = { scanner.start() },
                    icon = { Icon(Icons.Default.DocumentScanner, null) },
                    text = { Text("Tara") },
                )
            }
        },
        bottomBar = {
            actions.clipboard?.let { items ->
                PasteBar(items.size, actions.clipboardMove, canPaste = tab == 2 && hasAccess,
                    onCancel = { actions.clipboard = null },
                    onPaste = { actions.paste(File(folderPath)) })
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            DefaultAppBanner { defaultsDialog = true }
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = { refreshing = true },
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                when (tab) {
                    0 -> if (hasAccess) DocumentsTab(refresh, query, actions, selection) else PermissionCard()
                    1 -> RecentsTab(refresh, actions, selection) { refresh++ }
                    2 -> if (hasAccess) FoldersTab(refresh, query, actions, selection, folderPath) { folderPath = it } else PermissionCard()
                }
            }
        }
    }
    // Seçim açıkken geri tuşu önce seçimi kapatır.
    BackHandler(enabled = selection.active) { selection.clear() }
    FileActionsDialogs(actions)
    if (defaultsDialog) DefaultAppsDialog { defaultsDialog = false }
    if (about) AboutDialog { about = false }
}

@Composable
private fun SelectionBar(
    selection: SelectionState,
    actions: FileActions,
    tab: Int,
    hasAccess: Boolean,
    onRecentsRemoved: () -> Unit,
) {
    val ctx = LocalContext.current
    var more by remember { mutableStateOf(false) }
    val docs = selection.docs
    val onlyFiles = docs.none { it.file?.isDirectory == true }
    val favKeys = Favorites.keys.value
    val allStarred = docs.all { Favorites.keyOf(it) in favKeys }
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = { selection.clear() }) { Icon(Icons.Default.Close, "Seçimi kapat") }
        },
        title = { Text("${selection.count} seçildi") },
        actions = {
            IconButton(onClick = { selection.selectAll() }) {
                Icon(Icons.Default.SelectAll, if (selection.allSelected) "Seçimi kaldır" else "Tümünü seç")
            }
            if (onlyFiles) {
                IconButton(onClick = { actions.shareMany(docs) }) { Icon(Icons.Default.Share, "Paylaş") }
            }
            if (tab != 1) {
                IconButton(onClick = { actions.deleteManyTarget = docs }) { Icon(Icons.Default.Delete, "Sil") }
            }
            Box {
                IconButton(onClick = { more = true }) { Icon(Icons.Default.MoreVert, "Diğer") }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    if (onlyFiles) {
                        MenuItem(if (allStarred) "Yıldızı kaldır" else "Yıldızla",
                            if (allStarred) Icons.Outlined.StarBorder else Icons.Filled.Star) {
                            more = false; actions.setStarred(docs, !allStarred)
                        }
                    }
                    if (hasAccess) {
                        MenuItem("Kopyala…", Icons.Default.ContentCopy) { more = false; actions.startTransfer(docs, move = false) }
                        if (docs.all { it.file != null }) {
                            MenuItem("Taşı…", Icons.Default.DriveFileMove) { more = false; actions.startTransfer(docs, move = true) }
                        }
                    }
                    if (docs.isNotEmpty() && docs.all { it.kind == FileKind.PDF && it.file?.isDirectory != true }) {
                        MenuItem(if (docs.size > 1) "PDF'leri birleştir" else "PDF araçları", Icons.Default.MergeType) {
                            more = false; actions.pdfTools(docs)
                        }
                    }
                    MenuItem("ZIP olarak sıkıştır", Icons.Default.FolderZip) { more = false; actions.zipTarget = docs }
                    if (onlyFiles) {
                        MenuItem("Kasaya taşı", Icons.Default.Lock) { more = false; actions.vaultTarget = docs }
                    }
                    if (docs.all { it.kind == FileKind.IMAGE }) {
                        MenuItem("Resimleri PDF yap", Icons.Default.PictureAsPdf) { more = false; actions.imagesToPdf(docs) }
                    }
                    if (tab == 1) {
                        MenuItem("Listeden kaldır", Icons.Default.Clear) {
                            more = false
                            Recents.removeAll(ctx, selection.keys)
                            selection.clear()
                            onRecentsRemoved()
                        }
                    }
                    if (tab != 1 && docs.size == 1 && onlyFiles) {
                        MenuItem("Bilgi", Icons.Default.Info) { more = false; actions.infoTarget = docs[0] }
                    }
                }
            }
        },
    )
}

@Composable
private fun PasteBar(count: Int, move: Boolean, canPaste: Boolean, onCancel: () -> Unit, onPaste: () -> Unit) {
    Surface(tonalElevation = 3.dp, shadowElevation = 6.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                (if (move) "$count öğe taşınacak" else "$count öğe kopyalanacak") +
                    if (canPaste) "" else "\nKlasörler sekmesinde hedefi açın",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onCancel) { Text("Vazgeç") }
            Button(onClick = onPaste, enabled = canPaste) {
                Icon(Icons.Default.ContentPaste, null, Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Buraya yapıştır")
            }
        }
    }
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
    /** Çoklu seçim: basılı tutunca başlar. null ise satır seçilemez. */
    selectKey: String? = null,
    selectDoc: Doc? = null,
    selection: SelectionState? = null,
    /** Küçük resim için dosya (PDF/resim/video) */
    thumb: File? = null,
) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val starred = starKey != null && starKey in Favorites.keys.value
    val selectable = selection != null && selectKey != null && selectDoc != null
    val selectMode = selection?.active == true
    val selected = selectable && selection!!.isSelected(selectKey!!)
    ListItem(
        headlineContent = { Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(subtitle, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        leadingContent = {
            if (selected) Icon(Icons.Default.CheckCircle, "Seçili", tint = MaterialTheme.colorScheme.primary)
            else if (kind == null) Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.primary)
            else FileThumb(thumb, kind)
        },
        colors = if (selected) androidx.compose.material3.ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ) else androidx.compose.material3.ListItemDefaults.colors(),
        trailingContent = if ((menu == null && starKey == null) || selectMode) null else {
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
        modifier = Modifier.combinedClickable(
            onClick = {
                when {
                    selectMode && selectable -> selection!!.toggle(selectKey!!, selectDoc!!)
                    selectMode -> {} // seçilemeyen satır
                    else -> onClick()
                }
            },
            onLongClick = {
                if (selectable) selection!!.toggle(selectKey!!, selectDoc!!)
                else if (menu != null) open = true
            },
        ),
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
private fun RecentsTab(refresh: Int, actions: FileActions, selection: SelectionState, onChanged: () -> Unit) {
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
    LaunchedEffect(sorted) { selection.visible = sorted.distinctBy { it.uri }.map { it.uri to docOf(it) } }
    LazyColumn(Modifier.fillMaxSize()) {
        items(sorted, key = { it.uri + it.openedAt }) { item ->
            val itemDoc = remember(item) { docOf(item) }
            FileRow(
                starKey = keyOf(item),
                selectKey = item.uri,
                selectDoc = itemDoc,
                thumb = itemDoc.file,
                selection = selection,
                name = item.name,
                subtitle = Fmt.size(item.size) + " · " + Fmt.date(item.openedAt),
                kind = FileKind.detect(item.name, item.mime),
                onClick = { actions.open(itemDoc) },
                menu = { close ->
                    FileMenuItems(itemDoc, actions, close, showInFolder = true)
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
private fun DocumentsTab(refresh: Int, query: String, actions: FileActions, selection: SelectionState) {
    val ctx = LocalContext.current
    var category by rememberSaveable { mutableStateOf(Category.DOCS) }
    var sort by rememberSaveable { mutableStateOf(SortOrder.NEWEST) }
    var sortMenu by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<FileEntry>?>(null) }
    var counts by remember { mutableStateOf<Map<Category, Int>>(emptyMap()) }
    val searching = query.isNotBlank()
    var inContent by rememberSaveable { mutableStateOf(false) }
    val hits = remember { androidx.compose.runtime.mutableStateListOf<com.ironkemal.caki.ContentSearch.Hit>() }
    var contentProgress by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query, inContent, refresh) {
        hits.clear()
        contentProgress = null
        if (!searching || !inContent || query.trim().length < 2) return@LaunchedEffect
        kotlinx.coroutines.delay(500)
        val job = coroutineContext[kotlinx.coroutines.Job]
        withContext(Dispatchers.IO) {
            com.ironkemal.caki.ContentSearch.search(
                ctx, query,
                onProgress = { i, n -> contentProgress = "İçerik taranıyor: $i / $n" },
                onHit = { h -> kotlinx.coroutines.runBlocking(Dispatchers.Main) { hits += h } },
                isCancelled = { job?.isActive == false },
            )
        }
        contentProgress = null
    }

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
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    "Adlarda: " + (entries?.let { "${it.size} sonuç" } ?: "…") +
                        if (inContent) " · içerikte: ${hits.size}" else "",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                )
                FilterChip(selected = inContent, onClick = { inContent = !inContent },
                    label = { Text("İçerikte de ara") })
            }
            contentProgress?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, bottom = 4.dp))
            }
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
        LaunchedEffect(list, favKeys) {
            selection.visible = list?.starredFirst(favKeys)?.map { it.file.absolutePath to it.toDoc() } ?: emptyList()
        }
        when {
            list == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            list.isEmpty() && hits.isEmpty() && contentProgress == null -> EmptyMessage(
                when {
                    searching && inContent -> "\"${query.trim()}\" adlarda ve içeriklerde bulunamadı"
                    searching -> "\"${query.trim()}\" adında dosya bulunamadı.\n\nPDF, Word ve metinlerin içinde aramak için \"İçerikte de ara\"ya dokunun."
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
                        selectKey = e.file.absolutePath,
                        selectDoc = doc,
                        selection = selection,
                        thumb = e.file,
                        name = e.name,
                        subtitle = Fmt.size(e.size) + " · " + Fmt.date(e.modified) + " · " +
                            (e.file.parentFile?.name ?: ""),
                        kind = e.kind,
                        onClick = { actions.open(doc) },
                        menu = { close -> FileMenuItems(doc, actions, close, showInFolder = true) },
                    )
                }
                if (searching && inContent) {
                    val names = list.map { it.file.absolutePath }.toSet()
                    val extra = hits.filter { it.entry.file.absolutePath !in names }
                    if (extra.isNotEmpty()) item {
                        Text("İçeriğinde geçenler", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp))
                    }
                    items(extra, key = { "c:" + it.entry.file.absolutePath }) { h ->
                        val doc = h.entry.toDoc()
                        FileRow(
                            starKey = h.entry.file.absolutePath,
                            selectKey = h.entry.file.absolutePath,
                            selectDoc = doc,
                            selection = selection,
                            thumb = h.entry.file,
                            name = h.entry.name,
                            subtitle = h.snippet,
                            kind = h.entry.kind,
                            onClick = { actions.open(doc) },
                            menu = { close -> FileMenuItems(doc, actions, close, showInFolder = true) },
                        )
                    }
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

private enum class FolderSort(val label: String) { NAME("Ada göre"), NEWEST("En yeni"), OLDEST("En eski"), LARGEST("En büyük") }

@Composable
private fun FoldersTab(
    refresh: Int,
    query: String,
    actions: FileActions,
    selection: SelectionState,
    path: String,
    onPathChange: (String) -> Unit,
) {
    val root = Storage.root
    var showHidden by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf(FolderSort.NAME) }
    var sortMenu by remember { mutableStateOf(false) }
    val dir = File(path)
    var entries by remember { mutableStateOf<List<FileEntry>?>(null) }
    LaunchedEffect(path, refresh, showHidden) {
        entries = withContext(Dispatchers.IO) { FileQueries.listDir(dir, showHidden) }
    }
    LaunchedEffect(path) { selection.clear() }

    val shortcuts = remember { shortcutsFor(root) }
    val atRoot = dir.absolutePath == root.absolutePath || dir.parentFile == null
    BackHandler(enabled = !atRoot && !selection.active) { onPathChange(dir.parentFile?.absolutePath ?: root.absolutePath) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            shortcuts.forEach { s ->
                AssistChip(onClick = { onPathChange(s.dir.absolutePath) }, label = { Text(s.label) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, end = 4.dp)) {
            IconButton(onClick = { onPathChange(dir.parentFile?.absolutePath ?: path) }, enabled = !atRoot) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Üst klasör")
            }
            Text(
                dir.absolutePath.removePrefix(root.absolutePath).ifEmpty { "/" },
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { actions.newFolderParent = dir }, enabled = dir.canWrite()) {
                Icon(Icons.Default.CreateNewFolder, "Yeni klasör")
            }
            Box {
                IconButton(onClick = { sortMenu = true }) { Icon(Icons.Default.Sort, "Sırala") }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    FolderSort.entries.forEach { o ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text((if (o == sort) "✓ " else "") + o.label) },
                            onClick = { sort = o; sortMenu = false },
                        )
                    }
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text((if (showHidden) "✓ " else "") + "Gizli dosyaları göster") },
                        leadingIcon = { Icon(if (showHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff, null) },
                        onClick = { showHidden = !showHidden; sortMenu = false },
                    )
                }
            }
        }
        HorizontalDivider()
        val list = entries
        val favKeys = Favorites.keys.value
        val filtered = list?.let { l ->
            val q = query.trim()
            val base = if (q.isEmpty()) l else l.filter { it.name.contains(q, ignoreCase = true) }
            val sorted = when (sort) {
                FolderSort.NAME -> base
                FolderSort.NEWEST -> base.sortedByDescending { it.modified }
                FolderSort.OLDEST -> base.sortedBy { it.modified }
                FolderSort.LARGEST -> base.sortedByDescending { it.size }
            }
            sorted.sortedBy { if (it.isDir) 0 else if (it.file.absolutePath in favKeys) 1 else 2 }
        }
        LaunchedEffect(filtered) {
            selection.visible = filtered?.map { it.file.absolutePath to it.toDoc() } ?: emptyList()
        }
        when {
            filtered == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            filtered.isEmpty() -> EmptyMessage("Klasör boş")
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(filtered, key = { it.file.absolutePath }) { e ->
                    val doc = e.toDoc()
                    if (e.isDir) {
                        FileRow(
                            name = e.name,
                            subtitle = Fmt.date(e.modified),
                            kind = null,
                            onClick = { onPathChange(e.file.absolutePath) },
                            menu = { close -> FolderMenuItems(e.file, actions, close) },
                            selectKey = e.file.absolutePath,
                            selectDoc = doc,
                            selection = selection,
                        )
                    } else {
                        FileRow(
                            starKey = e.file.absolutePath,
                            selectKey = e.file.absolutePath,
                            selectDoc = doc,
                            selection = selection,
                            thumb = e.file,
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
