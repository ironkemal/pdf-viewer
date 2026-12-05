@file:OptIn(ExperimentalMaterial3Api::class)

package com.ironkemal.caki.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileKind
import com.ironkemal.caki.FileOps
import com.ironkemal.caki.Vault
import com.ironkemal.caki.VaultItem
import com.ironkemal.caki.ViewerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Gizli kasa: şifreli dosyalar. Açmak için kimlik doğrulaması HomeScreen'de yapılır. */
@Composable
fun VaultScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<VaultItem>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var working by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf<VaultItem?>(null) }

    LaunchedEffect(reload) {
        if (reload == 0) withContext(Dispatchers.IO) { Vault.cleanTemp(ctx) }
        items = withContext(Dispatchers.IO) { Vault.list(ctx) }
    }

    fun run(label: String, block: suspend () -> Unit) = scope.launch {
        working = label
        try { block() } catch (e: Exception) { toast(ctx, "$label başarısız: ${e.message ?: e.javaClass.simpleName}") }
        working = null
        reload++
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) run("Kasaya ekleme") {
            var kept = 0
            for (u in uris) {
                val doc = withContext(Dispatchers.IO) { Doc.resolve(ctx, u) }
                Vault.add(ctx, doc, removeOriginal = true)
                val stillThere = withContext(Dispatchers.IO) {
                    try { ctx.contentResolver.openInputStream(u)?.close(); true } catch (_: Exception) { false }
                }
                if (stillThere) kept++
            }
            toast(ctx, if (kept > 0) "${uris.size} dosya kasaya eklendi. $kept dosyanın aslı silinemedi; isterseniz kendiniz silin."
            else "${uris.size} dosya kasaya taşındı")
        }
    }

    BackHandler { onBack() }
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
                    title = {
                        Column {
                            Text("Gizli kasa")
                            Text("Şifreli · yalnızca bu uygulamadan açılır", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                )
                working?.let {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("$it…", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { picker.launch(arrayOf("*/*")) },
                icon = { Icon(Icons.Default.Add, null) }, text = { Text("Dosya ekle") })
        },
    ) { pad ->
        val list = items
        Box(Modifier.fillMaxSize().padding(pad)) {
            when {
                list == null -> {}
                list.isEmpty() -> Text(
                    "Kasa boş.\n\nKimlik, tapu, sözleşme gibi gizli dosyaları buraya ekleyin: şifrelenir, galeride ve " +
                        "diğer uygulamalarda görünmez. Dosyalardaki çoklu seçimden \"Kasaya taşı\" ile de ekleyebilirsiniz.\n\n" +
                        "Önemli: Uygulama kaldırılırsa ya da verileri silinirse kasadakiler de silinir. Önemli belgelerin yedeğini tutun.",
                    textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(list, key = { it.id }) { item ->
                        var menu by remember { mutableStateOf(false) }
                        val kind = FileKind.detect(item.name, null)
                        ListItem(
                            headlineContent = { Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(Fmt.size(item.size) + " · eklendi " + Fmt.date(item.addedAt)) },
                            leadingContent = { Icon(iconFor(kind), null, tint = colorFor(kind)) },
                            trailingContent = {
                                Box {
                                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "İşlemler") }
                                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                        MenuItem("Paylaş", Icons.Default.Share) {
                                            menu = false
                                            run("Paylaşma") {
                                                val f = Vault.openTemp(ctx, item)
                                                FileOps.share(ctx, FileOps.providerUri(ctx, f), Doc.mimeForName(item.name), item.name)
                                            }
                                        }
                                        MenuItem("Kasadan çıkar", Icons.Default.LockOpen) {
                                            menu = false
                                            run("Kasadan çıkarma") {
                                                val d = Vault.export(ctx, item)
                                                toast(ctx, "Çıkarıldı: ${d.name} (${d.file?.parentFile?.name ?: "İndirilenler"})")
                                            }
                                        }
                                        MenuItem("Kalıcı sil", Icons.Default.DeleteForever) { menu = false; confirmDelete = item }
                                    }
                                }
                            },
                            modifier = Modifier.clickable {
                                run("Açma") {
                                    val f = Vault.openTemp(ctx, item)
                                    ctx.startActivity(ViewerActivity.intentForFile(ctx, f).putExtra(ViewerActivity.EXTRA_NO_RECENT, true))
                                }
                            },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    confirmDelete?.let { item ->
        ConfirmDialog("Kalıcı olarak silinsin mi?", "\"${item.name}\" kasadan silinecek. Bu işlem geri alınamaz.", "Sil",
            onDismiss = { confirmDelete = null }) {
            confirmDelete = null
            run("Silme") { Vault.delete(ctx, listOf(item)) }
        }
    }
}
