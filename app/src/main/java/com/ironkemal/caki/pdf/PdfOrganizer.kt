@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.ironkemal.caki.pdf

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ironkemal.caki.FileOps
import com.ironkemal.caki.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

private class OPage(val id: Long, val ref: PageRef)

/** Sayfa düzenleyici: küçük resimlerle sırala, döndür, sil, çıkar; başka PDF ekle; kaydet. */
@Composable
fun PdfOrganizer(activity: PdfToolsActivity, initial: List<PdfSource>, startWithAdd: Boolean = false, onBack: () -> Unit) {
    val ctx = activity
    val scope = rememberCoroutineScope()
    val sources = remember { mutableStateListOf<PdfSource>().apply { addAll(initial) } }
    val thumbs = remember { mutableStateListOf<PdfThumbs?>() }
    val pages = remember { mutableStateListOf<OPage>() }
    val selected = remember { mutableStateMapOf<Long, Boolean>() }
    val images = remember { mutableStateMapOf<Pair<Int, Int>, ImageBitmap>() }
    var nextId by remember { mutableStateOf(1L) }
    var changed by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    var saveChoice by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val renderDispatcher = remember { Executors.newSingleThreadExecutor().asCoroutineDispatcher() }

    fun addSourcePages(si: Int) {
        val t = thumbs.getOrNull(si) ?: return
        for (i in 0 until t.pageCount) pages += OPage(nextId++, PageRef(si, i))
    }

    suspend fun openThumbs(src: PdfSource): PdfThumbs? = withContext(renderDispatcher) {
        try { PdfThumbs(src.work) } catch (e: Exception) { null }
    }

    LaunchedEffect(Unit) {
        for (s in sources) {
            val t = openThumbs(s)
            thumbs += t
            if (t == null) toast(ctx, "\"${s.doc.name}\" önizlenemiyor")
            addSourcePages(thumbs.size - 1)
        }
        if (sources.size > 1) changed = true
    }
    DisposableEffect(Unit) {
        onDispose {
            thumbs.forEach { it?.close() }
            renderDispatcher.close()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            for (u in uris) {
                try {
                    val doc = withContext(Dispatchers.IO) { com.ironkemal.caki.Doc.resolve(ctx, u) }
                    val src = PdfFiles.prepare(ctx, doc, activity::askPassword) ?: continue
                    val t = openThumbs(src)
                    if (t == null) { toast(ctx, "\"${doc.name}\" açılamadı"); continue }
                    sources += src
                    thumbs += t
                    addSourcePages(sources.size - 1)
                    changed = true
                } catch (e: Exception) {
                    toast(ctx, "Eklenemedi: ${e.message}")
                }
            }
        }
    }
    LaunchedEffect(startWithAdd) { if (startWithAdd) picker.launch(arrayOf("application/pdf")) }

    val selCount = selected.size
    fun toggle(id: Long) {
        if (selected.containsKey(id)) selected.remove(id) else selected.put(id, true)
    }
    fun selIds() = selected.keys.toSet()

    fun moveSelected(dir: Int) {
        val ids = selIds()
        if (dir < 0) {
            for (i in 1 until pages.size) if (pages[i].id in ids && pages[i - 1].id !in ids) {
                val t = pages[i]; pages[i] = pages[i - 1]; pages[i - 1] = t
            }
        } else {
            for (i in pages.size - 2 downTo 0) if (pages[i].id in ids && pages[i + 1].id !in ids) {
                val t = pages[i]; pages[i] = pages[i + 1]; pages[i + 1] = t
            }
        }
        changed = true
    }

    fun moveToEdge(start: Boolean) {
        val ids = selIds()
        val sel = pages.filter { it.id in ids }
        val rest = pages.filter { it.id !in ids }
        pages.clear()
        pages.addAll(if (start) sel + rest else rest + sel)
        changed = true
    }

    fun rotateSelected() {
        val ids = selIds()
        for (i in pages.indices) if (pages[i].id in ids) {
            pages[i] = OPage(pages[i].id, pages[i].ref.copy(rotate = (pages[i].ref.rotate + 90) % 360))
        }
        changed = true
    }

    fun deleteSelected() {
        val ids = selIds()
        if (ids.size >= pages.size) { toast(ctx, "En az bir sayfa kalmalı"); return }
        pages.removeAll { it.id in ids }
        selected.clear()
        changed = true
    }

    fun duplicateSelected() {
        val ids = selIds()
        var i = 0
        while (i < pages.size) {
            if (pages[i].id in ids) { pages.add(i + 1, OPage(nextId++, pages[i].ref)); i++ }
            i++
        }
        changed = true
    }

    val firstName = PdfFiles.baseName(sources.firstOrNull()?.doc?.name ?: "Belge")

    fun save(refs: List<PageRef>, name: String, overwrite: Boolean, then: () -> Unit = {}) {
        activity.runTool("Kaydetme") {
            val out = File(PdfFiles.tempDir(ctx), "x.pdf")
            val srcFiles = sources.map { it.work }
            withContext(Dispatchers.IO) { PdfCore.organize(srcFiles, refs, out) }
            if (overwrite) {
                val doc = sources[0].doc
                if (!FileOps.overwrite(ctx, doc, out)) throw IllegalStateException("Özgün dosyaya yazılamıyor")
                changed = false
                toast(ctx, "Kaydedildi")
                then()
                null
            } else {
                changed = false
                PdfFiles.saveNew(ctx, sources[0].doc, out, name).also { then() }
            }
        }
    }

    BackHandler {
        when {
            selected.isNotEmpty() -> selected.clear()
            changed -> confirmExit = true
            else -> onBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { if (changed) confirmExit = true else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri")
                    }
                },
                title = {
                    Column {
                        Text(if (selCount > 0) "$selCount seçildi" else "Sayfaları düzenle", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${pages.size} sayfa" + if (sources.size > 1) " · ${sources.size} PDF" else "",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        if (selected.size == pages.size) selected.clear() else pages.forEach { selected[it.id] = true }
                    }) { Icon(Icons.Default.SelectAll, "Tümünü seç") }
                    IconButton(onClick = { picker.launch(arrayOf("application/pdf")) }) { Icon(Icons.Default.Add, "PDF ekle") }
                    IconButton(onClick = { saveChoice = true }, enabled = pages.isNotEmpty()) { Icon(Icons.Default.Save, "Kaydet") }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                if (selCount == 0) {
                    Text(
                        "Seçmek için sayfalara dokunun. Seçtiklerinizi taşıyabilir, döndürebilir, silebilir ya da ayrı PDF yapabilirsiniz. " +
                            "Sağ üstteki + ile başka PDF ekleyip birleştirebilirsiniz.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BarButton(Icons.Default.ChevronLeft, "Öne") { moveSelected(-1) }
                        BarButton(Icons.Default.ChevronRight, "Geriye") { moveSelected(1) }
                        BarButton(Icons.Default.RotateRight, "Döndür") { rotateSelected() }
                        BarButton(Icons.Default.Delete, "Sil") { deleteSelected() }
                        Box {
                            BarButton(Icons.Default.MoreVert, "Diğer") { menu = true }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Ayrı PDF olarak kaydet") }, onClick = {
                                    menu = false
                                    val ids = selIds()
                                    save(pages.filter { it.id in ids }.map { it.ref }, "$firstName (seçilen sayfalar).pdf", false)
                                })
                                DropdownMenuItem(text = { Text("Başa taşı") }, onClick = { menu = false; moveToEdge(true) })
                                DropdownMenuItem(text = { Text("Sona taşı") }, onClick = { menu = false; moveToEdge(false) })
                                DropdownMenuItem(text = { Text("Çoğalt") }, leadingIcon = { Icon(Icons.Default.FileCopy, null) },
                                    onClick = { menu = false; duplicateSelected() })
                                DropdownMenuItem(text = { Text("Seçimi kaldır") }, onClick = { menu = false; selected.clear() })
                            }
                        }
                    }
                }
            }
        },
    ) { pad ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(108.dp),
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(pages, key = { _, p -> p.id }) { index, p ->
                val key = p.ref.source to p.ref.index
                val img = images[key]
                LaunchedEffect(key) {
                    if (images[key] == null) {
                        val t = thumbs.getOrNull(p.ref.source) ?: return@LaunchedEffect
                        val bmp: Bitmap? = withContext(renderDispatcher) {
                            try { t.render(p.ref.index, 240) } catch (_: Throwable) { null }
                        }
                        if (bmp != null) images[key] = bmp.asImageBitmap()
                    }
                }
                val isSel = selected[p.id] == true
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    tonalElevation = if (isSel) 0.dp else 1.dp,
                    color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    border = if (isSel) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    modifier = Modifier.combinedClickable(
                        onClick = { toggle(p.id) },
                        onLongClick = { toggle(p.id) },
                    ),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(6.dp)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(0.8f), Alignment.Center) {
                            if (img != null) {
                                Image(img, null, contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize().rotate(p.ref.rotate.toFloat()))
                            } else {
                                Text("…", textAlign = TextAlign.Center)
                            }
                            if (isSel) Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.align(Alignment.TopEnd).size(22.dp))
                        }
                        Text(
                            "${index + 1}" + if (sources.size > 1) "  (${('A' + p.ref.source)}${p.ref.index + 1})" else "",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }

    if (saveChoice) {
        val canOverwrite = sources.size == 1 && FileOps.canEditFile(ctx, sources[0].doc) && !sources[0].wasEncrypted
        AlertDialog(
            onDismissRequest = { saveChoice = false },
            title = { Text("Kaydet") },
            text = {
                Text(
                    if (sources.size > 1) "Birleştirilen PDF yeni bir dosya olarak kaydedilecek."
                    else if (canOverwrite) "Yeni dosya olarak mı kaydedilsin, yoksa özgün dosyanın üzerine mi yazılsın?"
                    else "Yeni dosya olarak kaydedilecek (özgün dosya başka bir uygulamaya ait ya da şifreli)."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    saveChoice = false
                    val name = if (sources.size > 1) "$firstName (birleştirilmiş).pdf" else "$firstName (düzenlenmiş).pdf"
                    save(pages.map { it.ref }, name, false)
                }) { Text("Yeni dosya") }
            },
            dismissButton = {
                if (canOverwrite) TextButton(onClick = {
                    saveChoice = false
                    save(pages.map { it.ref }, sources[0].doc.name, true) { onBack() }
                }) { Text("Üzerine yaz") }
            },
        )
    }
    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("Değişiklikler kaydedilmedi") },
            text = { Text("Çıkarsanız yaptığınız düzenlemeler kaybolur.") },
            confirmButton = { TextButton(onClick = { confirmExit = false; saveChoice = true }) { Text("Kaydet") } },
            dismissButton = { TextButton(onClick = { confirmExit = false; onBack() }) { Text("Çık") } },
        )
    }
}

@Composable
private fun BarButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.combinedClickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Icon(icon, label)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}
