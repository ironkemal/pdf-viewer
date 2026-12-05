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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.ironkemal.caki.AppLock
import com.ironkemal.caki.ContentSearch
import com.ironkemal.caki.Doc
import com.ironkemal.caki.Favorites
import com.ironkemal.caki.FileKind
import com.ironkemal.caki.HomeRequest
import com.ironkemal.caki.RecentItem
import com.ironkemal.caki.Recents
import com.ironkemal.caki.Storage
import com.ironkemal.caki.ViewerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.util.Locale

private const val PRIVACY_URL = "https://infinitymade.de/infinity-file-gizlilik.html"

@Composable
fun HomeScreen(request: androidx.compose.runtime.MutableState<HomeRequest?>? = null) {
    val ctx = LocalContext.current
    var hasAccess by remember { mutableStateOf(Storage.hasAllFilesAccess(ctx)) }
    remember { Favorites.load(ctx) }
    // 0 = Dosyalar, 1 = Son açılanlar, 2 = Klasörler
    var tab by rememberSaveable { mutableIntStateOf(if (hasAccess) 0 else 1) }
    var refresh by remember { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var folderPath by rememberSaveable { mutableStateOf(Storage.root.absolutePath) }
    val selection = remember { SelectionState() }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing) {
        if (refreshing) { refresh++; kotlinx.coroutines.delay(600); refreshing = false }
    }
    LaunchedEffect(tab) { selection.clear() }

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
    var about by rememberSaveable { mutableStateOf(false) }
    var showTrash by rememberSaveable { mutableStateOf(false) }
    var showStorage by rememberSaveable { mutableStateOf(false) }
    var showVault by remember { mutableStateOf(false) }
    var showRecorder by rememberSaveable { mutableStateOf(false) }
    val fragmentActivity = ctx as androidx.fragment.app.FragmentActivity
    var lockOn by remember { mutableStateOf(AppLock.isEnabled(ctx)) }
    fun openVault() {
        val reason = AppLock.unavailableReason(ctx)
        if (reason != null) { toast(ctx, "Gizli kasa için ekran kilidi gerekli. $reason"); return }
        AppLock.authenticate(
            fragmentActivity, "Gizli kasa", "Kasayı açmak için kimliğinizi doğrulayın",
            onSuccess = { showVault = true },
        )
    }
    fun toggleLock() {
        val reason = AppLock.unavailableReason(ctx)
        if (reason != null && !lockOn) { toast(ctx, reason); return }
        AppLock.authenticate(
            fragmentActivity,
            if (lockOn) "Uygulama kilidini kapat" else "Uygulama kilidini aç",
            if (lockOn) null else "Açıldığında uygulamaya girerken parmak izi / ekran kilidi istenir",
            onSuccess = {
                lockOn = !lockOn
                AppLock.setEnabled(ctx, lockOn)
                toast(ctx, if (lockOn) "Uygulama kilidi açıldı" else "Uygulama kilidi kapatıldı")
            },
        )
    }
    actions.openVault = { openVault() }
    val qr = rememberQrScanner()

    // Kısayollardan / başka ekranlardan gelen istekler
    val req = request?.value
    LaunchedEffect(req) {
        when (req) {
            is HomeRequest.OpenFolder -> { folderPath = req.path; tab = 2; showTrash = false }
            HomeRequest.Scan -> scanner.start()
            HomeRequest.Recents -> { tab = 1; showTrash = false }
            HomeRequest.Trash -> showTrash = true
            HomeRequest.Qr -> qr.start()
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

    val c = App.colors
    Scaffold(
        containerColor = c.groupedBackground,
        topBar = {
            if (selection.active) SelectionBar(selection, actions, tab, hasAccess, onRecentsRemoved = { refresh++ })
        },
        floatingActionButton = {
            if (!selection.active && actions.clipboard == null) {
                ExtendedFloatingActionButton(
                    onClick = { scanner.start() },
                    icon = { Icon(Icons.Rounded.DocumentScanner, null) },
                    text = { Text("Tara", style = MaterialTheme.typography.labelLarge) },
                    shape = CircleShape,
                    containerColor = c.accent,
                    contentColor = Color.White,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp, pressedElevation = 1.dp),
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
        Column(
            Modifier.fillMaxSize().padding(
                top = padding.calculateTopPadding(),
                bottom = if (actions.clipboard != null) padding.calculateBottomPadding() else 0.dp,
            )
        ) {
            if (!selection.active) {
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
                    Spacer(Modifier.width(10.dp))
                    Box {
                        var menu by remember { mutableStateOf(false) }
                        CircleIconButton(Icons.Rounded.MoreHoriz, "Diğer", onClick = { menu = true })
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            MenuItem("QR / barkod okut", Icons.Rounded.QrCodeScanner) { menu = false; qr.start() }
                            MenuItem("Depolama temizliği", Icons.Rounded.CleaningServices) { menu = false; showStorage = true }
                            MenuItem("Gizli kasa", Icons.Rounded.Lock) { menu = false; openVault() }
                            MenuItem("Ses kaydedici", Icons.Rounded.Mic) { menu = false; showRecorder = true }
                            MenuItem("Uygulama kilidi: " + if (lockOn) "Açık" else "Kapalı", Icons.Rounded.Fingerprint) {
                                menu = false; toggleLock()
                            }
                            MenuItem("Çöp kutusu", Icons.Rounded.Delete) { menu = false; showTrash = true }
                            MenuItem("Varsayılan uygulama yap", Icons.Rounded.OpenInNew) { menu = false; defaultsDialog = true }
                            MenuItem("Hakkında", Icons.Rounded.Info) { menu = false; about = true }
                            // Google Play: gizlilik politikasına uygulamanın içinden de ulaşılabilmeli.
                            MenuItem("Gizlilik politikası", Icons.Rounded.PrivacyTip) {
                                menu = false
                                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL))) }
                            }
                        }
                    }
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
                DefaultAppBanner { defaultsDialog = true }
            }
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = { refreshing = true },
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                when (tab) {
                    0 -> if (hasAccess) DocumentsTab(refresh, query, actions, selection) else PermissionCard()
                    1 -> RecentsTab(refresh, actions, selection, onPick = { picker.launch(arrayOf("*/*")) }) { refresh++ }
                    2 -> if (hasAccess) {
                        FoldersTab(refresh, query, actions, selection, folderPath) { folderPath = it }
                    } else PermissionCard()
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
    val c = App.colors
    var more by remember { mutableStateOf(false) }
    val docs = selection.docs
    val onlyFiles = docs.none { it.file?.isDirectory == true }
    val favKeys = Favorites.keys.value
    val allStarred = docs.all { Favorites.keyOf(it) in favKeys }
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = c.card,
            navigationIconContentColor = c.accent,
            actionIconContentColor = c.accent,
            titleContentColor = c.label,
        ),
        navigationIcon = {
            IconButton(onClick = { selection.clear() }) { Icon(Icons.Rounded.Close, "Seçimi kapat") }
        },
        title = { Text("${selection.count} seçildi", style = MaterialTheme.typography.titleLarge) },
        actions = {
            IconButton(onClick = { selection.selectAll() }) {
                Icon(Icons.Rounded.SelectAll, if (selection.allSelected) "Seçimi kaldır" else "Tümünü seç")
            }
            if (onlyFiles) {
                IconButton(onClick = { actions.shareMany(docs) }) { Icon(Icons.Rounded.Share, "Paylaş") }
            }
            if (tab != 1) {
                IconButton(onClick = { actions.deleteManyTarget = docs }) { Icon(Icons.Rounded.Delete, "Sil") }
            }
            Box {
                IconButton(onClick = { more = true }) { Icon(Icons.Rounded.MoreHoriz, "Diğer") }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    if (onlyFiles) {
                        MenuItem(
                            if (allStarred) "Yıldızı kaldır" else "Yıldızla",
                            if (allStarred) Icons.Rounded.StarOutline else Icons.Rounded.Star,
                        ) { more = false; actions.setStarred(docs, !allStarred) }
                    }
                    if (hasAccess) {
                        MenuItem("Kopyala…", Icons.Rounded.ContentCopy) { more = false; actions.startTransfer(docs, move = false) }
                        if (docs.all { it.file != null }) {
                            MenuItem("Taşı…", Icons.Rounded.DriveFileMove) { more = false; actions.startTransfer(docs, move = true) }
                        }
                    }
                    if (docs.isNotEmpty() && docs.all { it.kind == FileKind.PDF && it.file?.isDirectory != true }) {
                        MenuItem(if (docs.size > 1) "PDF'leri birleştir" else "PDF araçları", Icons.Rounded.MergeType) {
                            more = false; actions.pdfTools(docs)
                        }
                    }
                    MenuItem("ZIP olarak sıkıştır", Icons.Rounded.FolderZip) { more = false; actions.zipTarget = docs }
                    if (onlyFiles) {
                        MenuItem("Kasaya taşı", Icons.Rounded.Lock) { more = false; actions.vaultTarget = docs }
                    }
                    if (docs.all { it.kind == FileKind.IMAGE }) {
                        MenuItem("Resimleri PDF yap", Icons.Rounded.PictureAsPdf) { more = false; actions.imagesToPdf(docs) }
                    }
                    if (tab == 1) {
                        MenuItem("Listeden kaldır", Icons.Rounded.Clear) {
                            more = false
                            Recents.removeAll(ctx, selection.keys)
                            selection.clear()
                            onRecentsRemoved()
                        }
                    }
                    if (tab != 1 && docs.size == 1 && onlyFiles) {
                        MenuItem("Bilgi", Icons.Rounded.Info) { more = false; actions.infoTarget = docs[0] }
                    }
                }
            }
        },
    )
}

@Composable
private fun PasteBar(count: Int, move: Boolean, canPaste: Boolean, onCancel: () -> Unit, onPaste: () -> Unit) {
    val c = App.colors
    Surface(color = c.card, shadowElevation = 6.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                (if (move) "$count öğe taşınacak" else "$count öğe kopyalanacak") +
                    if (canPaste) "" else "\nKlasörler sekmesinde hedefi açın",
                style = MaterialTheme.typography.bodyMedium,
                color = c.label,
                modifier = Modifier.weight(1f),
            )
            PlainButton("Vazgeç", onClick = onCancel)
            if (canPaste) PlainButton("Buraya yapıştır", onClick = onPaste, leadingIcon = Icons.Rounded.ContentPaste)
        }
    }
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
    /** Çoklu seçim: basılı tutunca başlar. null ise satır seçilemez. */
    selectKey: String? = null,
    selectDoc: Doc? = null,
    selection: SelectionState? = null,
    /** Küçük resim için dosya (PDF/resim/video) */
    thumb: File? = null,
) {
    val ctx = LocalContext.current
    val c = App.colors
    var open by remember { mutableStateOf(false) }
    val starred = starKey != null && starKey in Favorites.keys.value
    val selectable = selection != null && selectKey != null && selectDoc != null
    val selectMode = selection?.active == true
    val selected = selectable && selection!!.isSelected(selectKey!!)
    GroupedRow(index, count) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (selected) c.accent.copy(alpha = 0.14f) else Color.Transparent)
                .combinedClickable(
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
                )
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                selected -> IconTile(Icons.Rounded.CheckCircle, c.accent)
                kind == null -> IconTile(folderIcon, SystemColors.blue)
                thumb != null && Thumbnails.supports(kind) -> FileThumb(thumb, kind)
                else -> IconTile(iconFor(kind), colorFor(kind))
            }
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
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (selectMode) {
                Spacer(Modifier.height(40.dp))
            } else {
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
private fun RecentsTab(
    refresh: Int,
    actions: FileActions,
    selection: SelectionState,
    onPick: () -> Unit,
    onChanged: () -> Unit,
) {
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
    LaunchedEffect(sorted) { selection.visible = sorted.distinctBy { it.uri }.map { it.uri to docOf(it) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = listBottomPadding) {
        item {
            SectionHeader("${fmtCount(sorted.size)} dosya") {
                PlainButton("Temizle", onClick = { confirmClear = true })
            }
        }
        itemsIndexed(sorted, key = { _, r -> r.uri + r.openedAt }) { i, item ->
            val itemDoc = remember(item) { docOf(item) }
            FileRow(
                index = i,
                count = sorted.size,
                starKey = keyOf(item),
                selectKey = item.uri,
                selectDoc = itemDoc,
                selection = selection,
                thumb = itemDoc.file,
                name = item.name,
                subtitle = Fmt.size(item.size) + " · " + Fmt.date(item.openedAt),
                kind = FileKind.detect(item.name, item.mime),
                onClick = { actions.open(itemDoc) },
                menu = { close ->
                    FileMenuItems(itemDoc, actions, close, showInFolder = true)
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
private fun DocumentsTab(refresh: Int, query: String, actions: FileActions, selection: SelectionState) {
    val ctx = LocalContext.current
    var category by rememberSaveable { mutableStateOf(Category.DOCS) }
    var sort by rememberSaveable { mutableStateOf(SortOrder.NEWEST) }
    var sortMenu by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<FileEntry>?>(null) }
    var counts by remember { mutableStateOf<Map<Category, Int>>(emptyMap()) }
    val searching = query.isNotBlank()
    var inContent by rememberSaveable { mutableStateOf(false) }
    val hits = remember { mutableStateListOf<ContentSearch.Hit>() }
    var contentProgress by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query, inContent, refresh) {
        hits.clear()
        contentProgress = null
        if (!searching || !inContent || query.trim().length < 2) return@LaunchedEffect
        kotlinx.coroutines.delay(500)
        val job = coroutineContext[kotlinx.coroutines.Job]
        withContext(Dispatchers.IO) {
            ContentSearch.search(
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
    val list = entries?.starredFirst(favKeys)
    LaunchedEffect(list) {
        selection.visible = list?.map { it.file.absolutePath to it.toDoc() } ?: emptyList()
    }
    val extra = if (searching && inContent && list != null) {
        val names = list.map { it.file.absolutePath }.toSet()
        hits.filter { it.entry.file.absolutePath !in names }
    } else emptyList()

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
                if (searching) {
                    PlainButton(
                        "İçerikte de ara",
                        onClick = { inContent = !inContent },
                        leadingIcon = if (inContent) Icons.Rounded.Check else null,
                    )
                }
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
        contentProgress?.let { progress ->
            item(key = "progress") { SectionHeader(progress) }
        }
        when {
            list == null -> item { Loading() }
            list.isEmpty() && extra.isEmpty() && contentProgress == null -> item {
                Box(Modifier.height(360.dp)) {
                    when {
                        searching -> EmptyState(
                            Icons.Rounded.SearchOff, "Sonuç yok",
                            if (inContent) "\"${query.trim()}\" adlarda ve içeriklerde bulunamadı."
                            else "\"${query.trim()}\" adında dosya bulunamadı. İçlerinde aramak için \"İçerikte de ara\"ya dokunun.",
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
                    selectKey = e.file.absolutePath,
                    selectDoc = doc,
                    selection = selection,
                    thumb = e.file,
                    name = e.name,
                    subtitle = Fmt.size(e.size) + " · " + Fmt.date(e.modified) +
                        (e.file.parentFile?.name?.let { " · $it" } ?: ""),
                    kind = e.kind,
                    onClick = { actions.open(doc) },
                    menu = { close -> FileMenuItems(doc, actions, close, showInFolder = true) },
                )
            }
        }
        if (extra.isNotEmpty()) {
            item(key = "contentHeader") { SectionHeader("İçeriğinde geçenler · ${fmtCount(extra.size)}") }
            itemsIndexed(extra, key = { _, h -> "c:" + h.entry.file.absolutePath }) { i, h ->
                val doc = h.entry.toDoc()
                FileRow(
                    index = i,
                    count = extra.size,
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

private enum class FolderSort(val label: String) { NAME("Ada göre"), NEWEST("En yeni"), OLDEST("En eski"), LARGEST("En büyük") }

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
private fun FoldersTab(
    refresh: Int,
    query: String,
    actions: FileActions,
    selection: SelectionState,
    path: String,
    onPathChange: (String) -> Unit,
) {
    val root = Storage.root
    val c = App.colors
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
    LazyColumn(Modifier.fillMaxSize(), contentPadding = listBottomPadding) {
        item(key = "shortcuts") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = ScreenGutter),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 14.dp),
            ) {
                items(shortcuts, key = { it.label }) { s ->
                    ShortcutPill(s, s.dir.absolutePath == dir.absolutePath) { onPathChange(s.dir.absolutePath) }
                }
            }
        }
        item(key = "path") {
            Column {
                if (!atRoot) {
                    PlainButton(
                        dir.parentFile?.name?.takeIf { dir.parentFile?.absolutePath != root.absolutePath } ?: "Ana bellek",
                        onClick = { onPathChange(dir.parentFile?.absolutePath ?: path) },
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
                    IconButton(onClick = { actions.newFolderParent = dir }, enabled = dir.canWrite()) {
                        Icon(Icons.Rounded.CreateNewFolder, "Yeni klasör", tint = c.accent)
                    }
                    Box {
                        IconButton(onClick = { sortMenu = true }) { Icon(Icons.Rounded.Sort, "Sırala", tint = c.accent) }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            FolderSort.entries.forEach { o ->
                                DropdownMenuItem(
                                    text = { Text(o.label) },
                                    trailingIcon = { if (o == sort) Icon(Icons.Rounded.Check, null, tint = c.accent) },
                                    onClick = { sort = o; sortMenu = false },
                                )
                            }
                            MenuItem(
                                if (showHidden) "Gizli dosyaları sakla" else "Gizli dosyaları göster",
                                if (showHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            ) { showHidden = !showHidden; sortMenu = false }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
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
                val doc = e.toDoc()
                if (e.isDir) {
                    FileRow(
                        index = i,
                        count = filtered.size,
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
                        index = i,
                        count = filtered.size,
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
        }
    }
}
