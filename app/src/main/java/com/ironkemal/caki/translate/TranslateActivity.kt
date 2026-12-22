@file:OptIn(ExperimentalMaterial3Api::class)

package com.ironkemal.caki.translate

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileKind
import com.ironkemal.caki.FileOps
import com.ironkemal.caki.R
import com.ironkemal.caki.ViewerActivity
import com.ironkemal.caki.pdf.PasswordDialog
import com.ironkemal.caki.pdf.PdfFiles
import com.ironkemal.caki.ui.App
import com.ironkemal.caki.ui.CakiTheme
import com.ironkemal.caki.ui.EmptyState
import com.ironkemal.caki.ui.LockGate
import com.ironkemal.caki.ui.SaveAsPicker
import com.ironkemal.caki.ui.ScreenGutter
import com.ironkemal.caki.ui.SearchField
import com.ironkemal.caki.ui.SegmentedControl
import com.ironkemal.caki.ui.copyToClipboard
import com.ironkemal.caki.ui.rememberSaveAs
import com.ironkemal.caki.ui.shareText
import com.ironkemal.caki.ui.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Belgeyi cihaz içinde çevirir: dili tanır, gerekirse dil paketini indirir, sonucu paragraf paragraf gösterir. */
class TranslateActivity : FragmentActivity() {

    companion object {
        private const val EXTRA_SOURCE = "source"
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_WORK = "work"

        /** [work]: kaydedilmemiş düzenlemeleri içeren geçici dosya (varsa metin ondan okunur). */
        fun intent(context: Context, doc: Doc, kind: FileKind = doc.kind, work: File? = null): Intent =
            Intent(context, TranslateActivity::class.java)
                .putExtra(EXTRA_SOURCE, doc.file?.absolutePath ?: doc.uri.toString())
                .putExtra(EXTRA_KIND, kind.name)
                .putExtra(EXTRA_WORK, work?.absolutePath)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private class Para(val page: Int, val text: String)

    private var doc by mutableStateOf<Doc?>(null)
    private var note by mutableStateOf<String?>(null)
    private var pageCount by mutableIntStateOf(0)
    private var paras by mutableStateOf<List<Para>>(emptyList())
    private val translated = mutableStateListOf<String>()
    private var source by mutableStateOf<String?>(null)
    private var target by mutableStateOf("tr")
    private var missing by mutableStateOf<List<String>>(emptyList())
    private var status by mutableStateOf<String?>("Belge açılıyor")
    private var error by mutableStateOf<String?>(null)
    private var showOriginal by mutableStateOf(false)
    private var passwordAsk by mutableStateOf<Triple<String, Boolean, CompletableDeferred<String?>>?>(null)
    private var job: Job? = null

    private val done get() = paras.isNotEmpty() && translated.size == paras.size

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        target = Translate.savedTarget(this)
        load()
        setContent { CakiTheme { LockGate { Screen() } } }
    }

    /** Uzun işi yürütür. Yenisi başlayınca eskisi iptal edilir; iptal edilen, yeninin durumunu bozmaz. */
    private fun work(prefix: String, block: suspend () -> Unit) {
        job?.cancel()
        error = null
        job = lifecycleScope.launch {
            try {
                block()
                status = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                status = null
                error = "Bellek yetmedi; dosya çok büyük"
            } catch (e: Exception) {
                status = null
                error = "$prefix: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    private fun load() = work("Belge okunamadı") {
        status = "Belge açılıyor"
        val d = withContext(Dispatchers.IO) { PdfFiles.docFromString(this@TranslateActivity, intent.getStringExtra(EXTRA_SOURCE)!!) }
        doc = d
        val kind = FileKind.valueOf(intent.getStringExtra(EXTRA_KIND) ?: d.kind.name)
        val src = TranslateSource.load(this, d, kind, intent.getStringExtra(EXTRA_WORK)?.let(::File), ::askPassword) { status = it }
        if (src == null) { finish(); return@work }
        note = src.note
        pageCount = src.pages.size
        paras = src.pages.flatMapIndexed { i, p -> p.map { Para(i, it) } }
        if (paras.isEmpty()) throw IllegalStateException("belgede okunabilir yazı bulunamadı")
        val sample = paras.map { it.text }.filter(TextFlow::isTranslatable).joinToString("\n").take(3000)
        source = if (sample.isEmpty()) null else Translate.detect(sample)
        if (source == target) target = if (source == "en") "tr" else "en"
        translateNow()
    }

    private fun restart() = work("Çevrilemedi") { translateNow() }

    private suspend fun translateNow() {
        translated.clear()
        missing = emptyList()
        val from = source ?: return
        if (from == target) return
        status = "Hazırlanıyor"
        missing = Translate.missing(from, target)
        if (missing.isNotEmpty()) return
        val translator = Translate.open(from, target)
        try {
            paras.forEachIndexed { i, p ->
                status = "Çevriliyor (%${i * 100 / paras.size})"
                translated.add(Translate.text(translator, p.text))
            }
        } finally {
            translator.close()
        }
    }

    private fun download() = work("Dil paketi indirilemedi") {
        val list = missing
        list.forEachIndexed { i, code ->
            status = "${Translate.name(code)} dil paketi indiriliyor (${i + 1}/${list.size})"
            Translate.download(this, code)
        }
        translateNow()
    }

    private suspend fun askPassword(name: String, wrong: Boolean): String? {
        val d = CompletableDeferred<String?>()
        passwordAsk = Triple(name, wrong, d)
        return d.await()
    }

    private fun resultText() = paras.indices.groupBy { paras[it].page }.entries.joinToString("\n\n") { (_, ix) ->
        ix.joinToString("\n") { translated[it] }
    }

    private fun savePdf(saveAs: SaveAsPicker) {
        val d = doc ?: return
        val from = source ?: return
        val base = PdfFiles.baseName(d.name)
        val pages = List(pageCount) { p -> paras.indices.filter { paras[it].page == p }.map { translated[it] } }
        val name = "$base (${Translate.name(target)}).pdf"
        lifecycleScope.launch {
            try {
                val tmp = FileOps.newTempFile(this@TranslateActivity, name)
                withContext(Dispatchers.IO) {
                    TranslatePdf.write(
                        this@TranslateActivity, tmp, base, pages,
                        "${Translate.name(from)} → ${Translate.name(target)} otomatik çeviri; resmî çeviri değildir. Geçerli olan özgün belgedir.",
                    )
                }
                val saved = saveAs.save(name, "application/pdf", tmp) {
                    FileOps.saveToDownloads(this@TranslateActivity, name, "application/pdf", tmp)
                } ?: return@launch
                toast(this@TranslateActivity, "PDF kaydedildi: ${saved.name}")
                startActivity(ViewerActivity.intentForDoc(this@TranslateActivity, saved))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(this@TranslateActivity, "PDF kaydedilemedi: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    @Composable
    private fun Screen() {
        val c = App.colors
        val saveAs = rememberSaveAs()
        var picking by remember { mutableStateOf<String?>(null) }
        var info by remember { mutableStateOf(false) }

        Scaffold(
            containerColor = c.groupedBackground,
            topBar = {
                Column {
                    CenterAlignedTopAppBar(
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = c.card, navigationIconContentColor = c.accent,
                            actionIconContentColor = c.accent, titleContentColor = c.label,
                        ),
                        navigationIcon = {
                            IconButton(onClick = { finish() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBackIos, "Geri") }
                        },
                        title = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Çeviri", style = MaterialTheme.typography.titleMedium)
                                Text(doc?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall, color = c.secondaryLabel)
                            }
                        },
                        actions = {
                            if (done) {
                                IconButton(onClick = { copyToClipboard(this@TranslateActivity, resultText(), "Çeviri") }) {
                                    Icon(Icons.Default.ContentCopy, "Kopyala")
                                }
                                IconButton(onClick = {
                                    shareText(this@TranslateActivity, resultText() + "\n\n(Google Translate ile otomatik çevrildi)")
                                }) { Icon(Icons.Default.Share, "Paylaş") }
                                IconButton(onClick = { savePdf(saveAs) }) { Icon(Icons.Default.PictureAsPdf, "PDF olarak kaydet") }
                            }
                        },
                    )
                    if (paras.isNotEmpty()) Row(
                        Modifier.fillMaxWidth().background(c.card).padding(horizontal = ScreenGutter).padding(bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LanguageButton(source?.let(Translate::name) ?: "Dil seçin", Modifier.weight(1f)) { picking = "source" }
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
                        LanguageButton(Translate.name(target), Modifier.weight(1f)) { picking = "target" }
                    }
                    if (status != null && translated.isNotEmpty()) LinearProgressIndicator(
                        progress = { translated.size / paras.size.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(2.dp), color = c.accent, trackColor = Color.Transparent,
                    )
                }
            },
            bottomBar = { if (translated.isNotEmpty()) Attribution { info = true } },
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                when {
                    translated.isNotEmpty() -> Result()
                    error != null -> EmptyState(
                        Icons.Rounded.Translate, "Çevrilemedi", error!!,
                        action = "Yeniden dene", onAction = { if (paras.isEmpty()) load() else restart() },
                    )
                    status != null -> Column(
                        Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(color = c.accent)
                        Spacer(Modifier.height(16.dp))
                        Text("$status…", color = c.secondaryLabel, textAlign = TextAlign.Center)
                    }
                    source == null -> EmptyState(
                        Icons.Rounded.Translate, "Belgenin dili anlaşılamadı", "Çevirmek için belgenin dilini seçin.",
                        action = "Dil seç", onAction = { picking = "source" },
                    )
                    source == target -> EmptyState(
                        Icons.Rounded.Translate, "Belge zaten ${Translate.name(target)}", "Çevirmek için başka bir dil seçin.",
                        action = "Dil seç", onAction = { picking = "target" },
                    )
                    missing.isNotEmpty() -> EmptyState(
                        Icons.Rounded.Download, "Dil paketi gerekli",
                        missing.joinToString(" ve ") { Translate.name(it) } +
                            " bir kez indirilecek (yaklaşık ${missing.size * 30} MB). Sonra internetsiz çalışır; belgeniz telefondan çıkmaz.",
                        action = "İndir ve çevir", onAction = { download() },
                    )
                }
            }
        }

        picking?.let { which ->
            LanguageDialog(
                title = if (which == "source") "Belgenin dili" else "Çevrilecek dil",
                selected = if (which == "source") source else target,
                onDismiss = { picking = null },
            ) { code ->
                picking = null
                if (which == "source") source = code
                else { target = code; Translate.saveTarget(this, code) }
                restart()
            }
        }
        if (info) AlertDialog(
            onDismissRequest = { info = false },
            confirmButton = { TextButton(onClick = { info = false }) { Text("Tamam") } },
            title = { Text("Çeviri hakkında") },
            text = {
                LazyColumn {
                    item {
                        Text(
                            "Çeviri Google Translate ile telefonunuzda yapılır; belgeniz gönderilmez. Metni anlamanız içindir, " +
                                "resmî ya da yeminli çeviri yerine geçmez. Tarih, tutar ve süreleri özgün belgeden denetleyin.\n\n" +
                                "Bu hizmet Google tarafından sağlanan çeviriler içerebilir. Google, çevirilerle ilgili doğruluk ve " +
                                "güvenilirlik dahil açık ya da zımni hiçbir garanti vermez.\n\n" +
                                "THIS SERVICE MAY CONTAIN TRANSLATIONS POWERED BY GOOGLE. GOOGLE DISCLAIMS ALL WARRANTIES RELATED TO " +
                                "THE TRANSLATIONS, EXPRESS OR IMPLIED, INCLUDING ANY WARRANTIES OF ACCURACY, RELIABILITY, AND ANY " +
                                "IMPLIED WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
        )
        passwordAsk?.let { (name, wrong, d) ->
            PasswordDialog(
                title = "Şifreli PDF", text = "\"$name\" şifreli. Açmak için şifreyi girin.", wrong = wrong,
                onDismiss = { passwordAsk = null; d.complete(null) },
            ) { pw -> passwordAsk = null; d.complete(pw) }
        }
    }

    @Composable
    private fun Result() {
        val c = App.colors
        SelectionContainer {
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    Column(Modifier.padding(horizontal = ScreenGutter, vertical = 12.dp)) {
                        SegmentedControl(listOf("Çeviri", "Özgün metin"), if (showOriginal) 1 else 0, { showOriginal = it == 1 })
                        val warn = error ?: note
                        if (warn != null) Text(warn, Modifier.padding(top = 10.dp),
                            style = MaterialTheme.typography.bodySmall, color = c.destructive)
                    }
                }
                itemsIndexed(paras) { i, p ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = ScreenGutter + 4.dp, vertical = 5.dp)) {
                        if (pageCount > 1 && (i == 0 || paras[i - 1].page != p.page)) Text(
                            "Sayfa ${p.page + 1}", Modifier.padding(top = 10.dp, bottom = 6.dp),
                            style = MaterialTheme.typography.titleSmall, color = c.secondaryLabel,
                        )
                        val t = translated.getOrNull(i)
                        Text(
                            if (showOriginal) p.text else t ?: p.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (showOriginal || t != null) c.label else c.tertiaryLabel,
                        )
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    /** Google'ın kuralı: çevirinin hemen yanında, değiştirilmemiş "powered by Google Translate" ibaresi. */
    @Composable
    private fun Attribution(onInfo: () -> Unit) {
        val c = App.colors
        Column(
            Modifier.fillMaxWidth().background(c.card).clickable(onClick = onInfo).navigationBarsPadding()
                .padding(horizontal = ScreenGutter, vertical = 10.dp),
        ) {
            Image(
                painterResource(if (c.dark) R.drawable.google_translate_white else R.drawable.google_translate_color),
                "powered by Google Translate", Modifier.height(16.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text("Otomatik çeviridir, resmî çeviri yerine geçmez. Ayrıntı için dokunun.",
                style = MaterialTheme.typography.labelSmall, color = c.secondaryLabel)
        }
    }
}

@Composable
private fun LanguageButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    val c = App.colors
    Row(
        modifier.height(40.dp).clip(RoundedCornerShape(11.dp)).background(c.fill).clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), color = c.accent, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium)
        Icon(Icons.Rounded.ExpandMore, null, tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun LanguageDialog(title: String, selected: String?, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val c = App.colors
    var query by remember { mutableStateOf("") }
    val list = Translate.languages.filter { Translate.name(it).contains(query.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
        title = { Text(title) },
        text = {
            Column {
                SearchField(query, { query = it }, "Dil ara")
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(list) { code ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(code) }.padding(horizontal = 4.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(Translate.name(code), Modifier.weight(1f), color = c.label, style = MaterialTheme.typography.bodyLarge)
                            if (code == selected) Icon(Icons.Rounded.Check, null, tint = c.accent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        },
    )
}
