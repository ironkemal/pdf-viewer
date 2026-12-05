@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.ironkemal.caki.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ironkemal.caki.FileKind
import com.ironkemal.caki.Storage
import com.ironkemal.caki.Trash
import com.ironkemal.caki.TrashItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Çöp kutusu: geri yükle, kalıcı sil, boşalt. Basılı tutarak çoklu seçim. */
@Composable
fun TrashScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<TrashItem>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val selected = remember { mutableStateMapOf<String, TrashItem>() }
    var confirm by remember { mutableStateOf<List<TrashItem>?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    LaunchedEffect(reload) { items = withContext(Dispatchers.IO) { Trash.list(ctx) } }

    fun restore(list: List<TrashItem>) = scope.launch {
        var ok = 0
        for (it in list) try { Trash.restore(ctx, it); ok++ } catch (e: Exception) { toast(ctx, "Geri yüklenemedi: ${e.message}") }
        if (ok > 0) toast(ctx, if (ok == 1) "Geri yüklendi" else "$ok öğe geri yüklendi")
        selected.clear(); reload++
    }

    fun toggle(it: TrashItem) {
        if (selected.containsKey(it.id)) selected.remove(it.id) else selected.put(it.id, it)
    }

    BackHandler { if (selected.isNotEmpty()) selected.clear() else onBack() }

    Scaffold(topBar = {
        TopAppBar(
            navigationIcon = {
                IconButton(onClick = { if (selected.isNotEmpty()) selected.clear() else onBack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri")
                }
            },
            title = {
                Column {
                    Text(if (selected.isNotEmpty()) "${selected.size} seçildi" else "Çöp kutusu")
                    items?.let {
                        Text("${it.size} öğe · ${Fmt.size(Trash.totalSize(it))} · ${Trash.KEEP_DAYS} gün sonra kendiliğinden silinir",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            actions = {
                if (selected.isNotEmpty()) {
                    IconButton(onClick = { restore(selected.values.toList()) }) { Icon(Icons.Default.Restore, "Geri yükle") }
                    IconButton(onClick = { confirm = selected.values.toList() }) { Icon(Icons.Default.DeleteForever, "Kalıcı sil") }
                } else if (!items.isNullOrEmpty()) {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Diğer") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            MenuItem("Tümünü geri yükle", Icons.Default.Restore) { menu = false; restore(items!!) }
                            MenuItem("Çöp kutusunu boşalt", Icons.Default.DeleteForever) { menu = false; confirmEmpty = true }
                        }
                    }
                }
            },
        )
    }) { pad ->
        val list = items
        Box(Modifier.fillMaxSize().padding(pad)) {
            when {
                list == null -> {}
                !Storage.hasAllFilesAccess(ctx) -> Empty("Çöp kutusu için \"Tüm dosyalara erişim\" izni gerekiyor. İzin yokken silinen dosyalar doğrudan silinir.")
                list.isEmpty() -> Empty("Çöp kutusu boş.\n\nSildiğiniz dosyalar ${Trash.KEEP_DAYS} gün boyunca burada durur; bu sürede geri yükleyebilirsiniz.")
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(list, key = { it.id }) { item ->
                        val sel = selected.containsKey(item.id)
                        var rowMenu by remember { mutableStateOf(false) }
                        ListItem(
                            headlineContent = { Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(
                                    (if (item.isDir) "Klasör" else Fmt.size(item.size)) + " · " + Fmt.date(item.deletedAt) +
                                        " · ${item.daysLeft} gün kaldı\n" +
                                        item.path.removePrefix(Storage.root.absolutePath).substringBeforeLast('/').ifEmpty { "/" },
                                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingContent = {
                                when {
                                    sel -> Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                                    item.isDir -> Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.primary)
                                    else -> FileKind.detect(item.name, null).let { k -> Icon(iconFor(k), null, tint = colorFor(k)) }
                                }
                            },
                            trailingContent = if (selected.isNotEmpty()) null else {
                                {
                                    Box {
                                        IconButton(onClick = { rowMenu = true }) { Icon(Icons.Default.MoreVert, "İşlemler") }
                                        DropdownMenu(expanded = rowMenu, onDismissRequest = { rowMenu = false }) {
                                            MenuItem("Geri yükle", Icons.Default.Restore) { rowMenu = false; restore(listOf(item)) }
                                            MenuItem("Kalıcı sil", Icons.Default.DeleteForever) { rowMenu = false; confirm = listOf(item) }
                                        }
                                    }
                                }
                            },
                            colors = if (sel) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                            else ListItemDefaults.colors(),
                            modifier = Modifier.combinedClickable(
                                onClick = { if (selected.isNotEmpty()) { toggle(item) } else { rowMenu = true } },
                                onLongClick = { toggle(item) },
                            ),
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    confirm?.let { list ->
        ConfirmDialog(
            title = if (list.size == 1) "Kalıcı olarak silinsin mi?" else "${list.size} öğe kalıcı olarak silinsin mi?",
            text = "Bu işlem geri alınamaz.",
            confirm = "Kalıcı sil",
            onDismiss = { confirm = null },
        ) {
            confirm = null
            scope.launch { Trash.deleteForever(ctx, list); selected.clear(); reload++ }
        }
    }
    if (confirmEmpty) {
        ConfirmDialog("Çöp kutusu boşaltılsın mı?", "İçindeki her şey kalıcı olarak silinir. Bu işlem geri alınamaz.", "Boşalt",
            onDismiss = { confirmEmpty = false }) {
            confirmEmpty = false
            scope.launch { Trash.empty(ctx); reload++ }
        }
    }
}

@Composable
private fun Empty(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
