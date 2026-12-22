@file:OptIn(ExperimentalMaterial3Api::class)

package com.ironkemal.caki.pdf

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileOps
import com.ironkemal.caki.ViewerActivity
import com.ironkemal.caki.ui.CakiTheme
import com.ironkemal.caki.ui.Fmt
import com.ironkemal.caki.ui.toast
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * PDF araçları: sayfa düzenleyici (birleştir / sırala / döndür / sil / çıkar), böl, sayfa numarası,
 * filigran, şifre koy/kaldır, küçült, resimlere çevir. Sonuçlar yeni dosya olarak kaydedilir.
 */
class PdfToolsActivity : FragmentActivity() {

    companion object {
        private const val EXTRA_SOURCES = "sources"
        private const val EXTRA_ORGANIZE = "organize"

        /** [docs]: işlenecek PDF'ler. [organize] true ise doğrudan sayfa düzenleyici açılır (birleştirme). */
        fun intent(context: Context, docs: List<Doc>, organize: Boolean = false): Intent =
            Intent(context, PdfToolsActivity::class.java)
                .putStringArrayListExtra(EXTRA_SOURCES, ArrayList(docs.map { it.file?.absolutePath ?: it.uri.toString() }))
                .putExtra(EXTRA_ORGANIZE, organize || docs.size > 1)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        /** Görüntüleyiciden: düzenlenmiş geçici dosyayı [work] olarak, özgün belgeyi konum için verir. */
        fun intentForWork(context: Context, original: Doc, work: File): Intent =
            intent(context, listOf(original)).putExtra("work", work.absolutePath)
    }

    private val sources = mutableStateListOf<PdfSource>()
    private var loading by mutableStateOf(true)
    private var error by mutableStateOf<String?>(null)
    private var screen by mutableStateOf("menu")
    private var organizeAdd by mutableStateOf(false)
    var busy by mutableStateOf<String?>(null)
    private var result by mutableStateOf<PdfResult?>(null)
    private var resultNote by mutableStateOf<String?>(null)
    private var extracted by mutableStateOf<String?>(null)
    private var showResultText by mutableStateOf(false)
    private var passwordAsk by mutableStateOf<Triple<String, Boolean, CompletableDeferred<String?>>?>(null)

    suspend fun askPassword(name: String, wrong: Boolean): String? {
        val d = CompletableDeferred<String?>()
        passwordAsk = Triple(name, wrong, d)
        return d.await()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PdfAndroid.init(this)
        val list = intent.getStringArrayListExtra(EXTRA_SOURCES) ?: arrayListOf()
        val work = intent.getStringExtra("work")
        if (intent.getBooleanExtra(EXTRA_ORGANIZE, false)) screen = "organize"
        lifecycleScope.launch {
            try {
                for (s in list) {
                    val doc = withContext(Dispatchers.IO) { PdfFiles.docFromString(this@PdfToolsActivity, s) }
                    val src = if (work != null && list.size == 1) PdfSource(doc, File(work), false)
                    else PdfFiles.prepare(this@PdfToolsActivity, doc, ::askPassword)
                    if (src == null) { finish(); return@launch }
                    sources += src
                }
                if (sources.isEmpty()) error = "PDF bulunamadı"
            } catch (e: SecurityException) {
                error = "Dosyaya erişim izni yok"
            } catch (e: Exception) {
                error = "PDF açılamadı: ${e.message ?: e.javaClass.simpleName}"
            }
            loading = false
        }
        setContent { CakiTheme { com.ironkemal.caki.ui.LockGate { Root() } } }
    }

    /** Uzun süren bir işlemi yürütür; sonucu gösterir. */
    fun runTool(label: String, block: suspend () -> PdfResult?) {
        lifecycleScope.launch {
            busy = label
            try {
                val r = block()
                if (r != null) result = r
            } catch (e: Ocr.NotReady) {
                toast(this@PdfToolsActivity, e.message ?: "")
            } catch (e: PdfPasswordException) {
                toast(this@PdfToolsActivity, e.message ?: "Şifre hatası")
            } catch (e: OutOfMemoryError) {
                toast(this@PdfToolsActivity, "Bellek yetmedi; dosya çok büyük")
            } catch (e: Exception) {
                toast(this@PdfToolsActivity, "$label başarısız: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                busy = null
            }
        }
    }

    @Composable
    private fun Root() {
        when {
            error != null -> Message(error!!)
            loading || sources.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            screen == "organize" -> PdfOrganizer(
                activity = this,
                initial = sources.toList(),
                startWithAdd = organizeAdd,
                onBack = {
                    organizeAdd = false
                    if (intent.getBooleanExtra(EXTRA_ORGANIZE, false)) { finish() } else { screen = "menu" }
                },
            )
            else -> ToolsMenu()
        }
        passwordAsk?.let { (name, wrong, d) ->
            PasswordDialog(
                title = "Şifreli PDF", text = "\"$name\" şifreli. Açmak için şifreyi girin.", wrong = wrong,
                onDismiss = { passwordAsk = null; d.complete(null) },
            ) { pw -> passwordAsk = null; d.complete(pw) }
        }
        busy?.let { BusyDialog(it) }
        result?.let { r ->
            if (showResultText && r.text != null) {
                com.ironkemal.caki.ui.TextResultDialog("Tanınan metin", r.text, onDismiss = { showResultText = false })
            } else ResultDialog(r, resultNote, onDismiss = { result = null; resultNote = null })
        }
        extracted?.let { t ->
            com.ironkemal.caki.ui.TextResultDialog("Metin", t, onDismiss = { extracted = null },
                extraLabel = "TXT kaydet", onExtra = {
                    val base = sources.first().doc
                    extracted = null
                    runTool("Kaydetme") {
                        val f = File(PdfFiles.tempDir(this@PdfToolsActivity), "x.txt").apply { writeText(t) }
                        PdfFiles.saveNew(this@PdfToolsActivity, base, f, PdfFiles.baseName(base.name) + ".txt")
                    }
                })
        }
    }

    @Composable
    private fun Message(text: String) {
        Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = { finish() }) { Text("Kapat") }
            }
        }
    }

    @Composable
    private fun ToolsMenu() {
        val src = sources.first()
        val base = src.doc
        val name = PdfFiles.baseName(base.name)
        var dialog by remember { mutableStateOf<String?>(null) }
        val pages = remember(src.work) { try { PdfCore.pageCount(src.work) } catch (_: Exception) { -1 } }

        Scaffold(topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = { finish() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
                title = {
                    Column {
                        Text("PDF araçları", style = MaterialTheme.typography.titleMedium)
                        Text(base.name + (if (pages > 0) " · $pages sayfa" else ""), maxLines = 1,
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
            )
        }) { pad ->
            LazyColumn(Modifier.fillMaxSize().padding(pad)) {
                val tools = buildList {
                    add(Tool("organize", "Sayfaları düzenle", "Sırala, döndür, sil, seçilenleri ayrı PDF yap", Icons.Default.ViewModule))
                    add(Tool("merge", "Başka PDF ile birleştir", "Sona başka PDF'ler ekleyip tek dosya yap", Icons.Default.MergeType))
                    add(Tool("split", "Her sayfayı ayrı PDF yap", "Sayfalar bir klasöre ayrı dosyalar olarak kaydedilir", Icons.Default.CallSplit))
                    add(Tool("numbers", "Sayfa numarası ekle", "Altta ya da üstte \"1 / 5\" gibi", Icons.Default.FormatListNumbered))
                    add(Tool("watermark", "Filigran ekle", "Her sayfaya çapraz, soluk yazı (ör. KOPYA)", Icons.Default.WaterDrop))
                    add(Tool("ocr", "Metni tanı (taranmış PDF)", "Taranmış sayfalardaki yazıyı okur; aranabilir, kopyalanabilir PDF yapar", Icons.Default.DocumentScanner))
                    add(Tool("text", "Metni çıkar", "Tüm yazıyı kopyalanabilir metin olarak gösterir", Icons.Default.TextSnippet))
                    add(Tool("translate", "Google ile çevir", "Almanca, İngilizce ve 50'den fazla dil; belge telefondan çıkmaz", Icons.Default.Translate))
                    add(Tool("compress", "Küçült", "Resimleri sıkıştırarak dosya boyutunu azalt", Icons.Default.Compress))
                    add(Tool("images", "Resimlere çevir (JPG)", "Her sayfa ayrı resim olarak kaydedilir", Icons.Default.Image))
                    if (src.wasEncrypted) add(Tool("unlock", "Şifreyi kaldır", "Şifresiz bir kopya kaydedilir", Icons.Default.LockOpen))
                    else add(Tool("lock", "Şifre koy", "Açılırken şifre sorulan bir kopya kaydedilir", Icons.Default.Lock))
                }
                items(tools) { t ->
                    ListItem(
                        headlineContent = { Text(t.title) },
                        supportingContent = { Text(t.desc) },
                        leadingContent = { Icon(t.icon, null, tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.clickable {
                            when (t.id) {
                                "organize" -> screen = "organize"
                                "translate" -> startActivity(com.ironkemal.caki.translate.TranslateActivity.intent(
                                    this@PdfToolsActivity, base, com.ironkemal.caki.FileKind.PDF, src.work))
                                "merge" -> { organizeAdd = true; screen = "organize" }
                                "split" -> runTool("Bölme") {
                                    val dir = PdfFiles.tempDir(this@PdfToolsActivity)
                                    val files = withContext(Dispatchers.IO) { PdfCore.splitEach(src.work, dir, name) }
                                    PdfFiles.saveMany(this@PdfToolsActivity, base, files, "$name (sayfalar)")
                                }
                                "compress", "numbers", "watermark", "lock" -> dialog = t.id
                                "ocr" -> runTool("Metin tanıma") {
                                    val out = File(PdfFiles.tempDir(this@PdfToolsActivity), "x.pdf")
                                    val (n, text) = Ocr.makeSearchable(this@PdfToolsActivity, src.work, out) { i, total ->
                                        busy = "Metin tanınıyor ($i/$total)"
                                    }
                                    if (n == 0) {
                                        toast(this@PdfToolsActivity, "Tanınacak taranmış sayfa yok; bu PDF'in metni zaten seçilebilir. \"Metni çıkar\"ı deneyin.")
                                        null
                                    } else {
                                        resultNote = "$n sayfada metin tanındı. Artık PDF'te arama yapabilir, yazıyı seçip kopyalayabilirsiniz."
                                        val r = PdfFiles.saveNew(this@PdfToolsActivity, base, out, "$name (aranabilir).pdf")
                                        PdfResult(r.docs, r.where, r.folder, text)
                                    }
                                }
                                "text" -> runTool("Metin çıkarma") {
                                    val t = withContext(Dispatchers.IO) { PdfCore.extractText(src.work) }.trim()
                                    if (t.isEmpty()) toast(this@PdfToolsActivity, "Seçilebilir metin yok; taranmış bir PDF olabilir. \"Metni tanı\"yı deneyin.")
                                    else extracted = t
                                    null
                                }
                                "images" -> runTool("Resimlere çevirme") {
                                    val dir = PdfFiles.tempDir(this@PdfToolsActivity)
                                    val files = withContext(Dispatchers.IO) { PdfAndroid.toImages(src.work, dir, name) }
                                    PdfFiles.saveMany(this@PdfToolsActivity, base, files, "$name (resimler)")
                                }
                                "unlock" -> runTool("Şifre kaldırma") {
                                    val out = File(PdfFiles.tempDir(this@PdfToolsActivity), "x.pdf")
                                    withContext(Dispatchers.IO) { src.work.copyTo(out) } // çalışma kopyası zaten şifresiz
                                    PdfFiles.saveNew(this@PdfToolsActivity, base, out, "$name (şifresiz).pdf")
                                }
                            }
                        },
                    )
                    HorizontalDivider()
                }
            }
        }

        when (dialog) {
            "numbers" -> NumbersDialog(onDismiss = { dialog = null }) { format, pos ->
                dialog = null
                runTool("Sayfa numarası") {
                    val out = File(PdfFiles.tempDir(this@PdfToolsActivity), "x.pdf")
                    withContext(Dispatchers.IO) {
                        PdfCore.addPageNumbers(src.work, out, PdfAndroid.font(this@PdfToolsActivity), format, pos)
                    }
                    PdfFiles.saveNew(this@PdfToolsActivity, base, out, "$name (numaralı).pdf")
                }
            }
            "watermark" -> TextInputDialog("Filigran ekle", "Yazı", "KOPYA", onDismiss = { dialog = null }) { text ->
                dialog = null
                runTool("Filigran") {
                    val out = File(PdfFiles.tempDir(this@PdfToolsActivity), "x.pdf")
                    withContext(Dispatchers.IO) { PdfCore.watermark(src.work, out, text, PdfAndroid.font(this@PdfToolsActivity)) }
                    PdfFiles.saveNew(this@PdfToolsActivity, base, out, "$name (filigranlı).pdf")
                }
            }
            "lock" -> PasswordDialog(
                title = "Şifre koy", text = "Bu şifreyi unutursanız dosya açılamaz. Özgün dosya değişmez; şifreli bir kopya kaydedilir.",
                wrong = false, confirmTwice = true, onDismiss = { dialog = null },
            ) { pw ->
                dialog = null
                runTool("Şifreleme") {
                    val out = File(PdfFiles.tempDir(this@PdfToolsActivity), "x.pdf")
                    withContext(Dispatchers.IO) { PdfCore.encrypt(src.work, out, pw) }
                    PdfFiles.saveNew(this@PdfToolsActivity, base, out, "$name (şifreli).pdf")
                }
            }
            "compress" -> CompressDialog(onDismiss = { dialog = null }) { quality, maxSide ->
                dialog = null
                runTool("Küçültme") {
                    val out = File(PdfFiles.tempDir(this@PdfToolsActivity), "x.pdf")
                    val before = src.work.length()
                    withContext(Dispatchers.IO) { PdfAndroid.compress(this@PdfToolsActivity, src.work, out, quality, maxSide) }
                    val after = out.length()
                    if (after >= before * 0.97) {
                        toast(this@PdfToolsActivity, "Bu PDF daha fazla küçültülemiyor (resim içeriği az ya da zaten sıkıştırılmış)")
                        null
                    } else {
                        resultNote = "${Fmt.size(before)} → ${Fmt.size(after)} (%${100 - after * 100 / before} küçüldü)"
                        PdfFiles.saveNew(this@PdfToolsActivity, base, out, "$name (küçük).pdf")
                    }
                }
            }
        }
    }

    private class Tool(val id: String, val title: String, val desc: String, val icon: ImageVector)

    @Composable
    private fun ResultDialog(r: PdfResult, note: String?, onDismiss: () -> Unit) {
        val first = r.docs.firstOrNull()
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(if (r.docs.size == 1) "Kaydedildi" else "${r.docs.size} dosya kaydedildi") },
            text = {
                Column {
                    if (r.docs.size == 1) Text(first!!.name, style = MaterialTheme.typography.bodyLarge)
                    Text("Konum: ${r.where}", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (note != null) { Spacer(Modifier.height(6.dp)); Text(note) }
                    if (r.text != null) {
                        TextButton(onClick = { showResultText = true }) { Text("Tanınan metni göster / kopyala") }
                    }
                }
            },
            confirmButton = {
                if (r.docs.size == 1 && first != null) {
                    TextButton(onClick = { onDismiss(); startActivity(ViewerActivity.intentForDoc(this, first)) }) { Text("Aç") }
                } else if (r.folder != null) {
                    TextButton(onClick = {
                        onDismiss()
                        startActivity(Intent(this, com.ironkemal.caki.MainActivity::class.java)
                            .putExtra(com.ironkemal.caki.MainActivity.EXTRA_OPEN_FOLDER, r.folder.absolutePath)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                    }) { Text("Klasörü aç") }
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        lifecycleScope.launch {
                            try { com.ironkemal.caki.BulkOps.share(this@PdfToolsActivity, r.docs) }
                            catch (e: Exception) { toast(this@PdfToolsActivity, "Paylaşılamadı: ${e.message}") }
                        }
                    }) { Text("Paylaş") }
                    TextButton(onClick = onDismiss) { Text("Tamam") }
                }
            },
        )
    }
}

@Composable
fun BusyDialog(label: String) {
    AlertDialog(
        onDismissRequest = {},
        confirmButton = {},
        title = { Text("$label…") },
        text = {
            Column {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("Büyük dosyalarda biraz sürebilir.", style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}

@Composable
fun PasswordDialog(
    title: String, text: String, wrong: Boolean, confirmTwice: Boolean = false,
    onDismiss: () -> Unit, onConfirm: (String) -> Unit,
) {
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    val mismatch = confirmTwice && pw2.isNotEmpty() && pw != pw2
    val ok = pw.length >= (if (confirmTwice) 4 else 1) && (!confirmTwice || pw == pw2)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(text)
                if (wrong) Text("Şifre yanlış, tekrar deneyin.", color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(pw, { pw = it }, label = { Text("Şifre") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                if (confirmTwice) {
                    OutlinedTextField(pw2, { pw2 = it }, label = { Text("Şifre (tekrar)") }, singleLine = true,
                        isError = mismatch,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    Text("En az 4 karakter", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(pw) }, enabled = ok) { Text("Tamam") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
fun TextInputDialog(title: String, label: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var v by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(v, { v = it }, label = { Text(label) }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onConfirm(v.trim()) }, enabled = v.isNotBlank()) { Text("Tamam") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
private fun <T> Choice(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column {
        options.forEach { (v, label) ->
            Row(Modifier.fillMaxWidth().clickable { onSelect(v) }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = v == selected, onClick = { onSelect(v) })
                Text(label)
            }
        }
    }
}

@Composable
private fun NumbersDialog(onDismiss: () -> Unit, onConfirm: (String, NumberPosition) -> Unit) {
    var format by remember { mutableStateOf("{n} / {t}") }
    var pos by remember { mutableStateOf(NumberPosition.BOTTOM_CENTER) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sayfa numarası") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Biçim", style = MaterialTheme.typography.labelLarge)
                Choice(listOf("{n} / {t}" to "1 / 5", "{n}" to "1", "Sayfa {n}" to "Sayfa 1", "Sayfa {n} / {t}" to "Sayfa 1 / 5"), format) { format = it }
                Spacer(Modifier.height(8.dp))
                Text("Konum", style = MaterialTheme.typography.labelLarge)
                Choice(NumberPosition.entries.map { it to it.label }, pos) { pos = it }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(format, pos) }) { Text("Ekle") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
private fun CompressDialog(onDismiss: () -> Unit, onConfirm: (Float, Int) -> Unit) {
    var level by remember { mutableStateOf(1) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("PDF'i küçült") },
        text = {
            Column {
                Text("Resimler yeniden sıkıştırılır; yazılar etkilenmez. Özgün dosya değişmez.")
                Spacer(Modifier.height(8.dp))
                Choice(
                    listOf(0 to "Az (yüksek kalite)", 1 to "Orta (önerilen)", 2 to "Çok (e-posta / e-Devlet için)"),
                    level,
                ) { level = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when (level) {
                    0 -> onConfirm(0.8f, 2400)
                    1 -> onConfirm(0.6f, 1600)
                    else -> onConfirm(0.45f, 1100)
                }
            }) { Text("Küçült") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
