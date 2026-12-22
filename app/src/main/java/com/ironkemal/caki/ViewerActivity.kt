package com.ironkemal.caki

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import com.ironkemal.caki.ui.CakiTheme
import com.ironkemal.caki.viewer.ImageViewer
import com.ironkemal.caki.viewer.MediaViewer
import com.ironkemal.caki.viewer.OtherViewer
import com.ironkemal.caki.viewer.PdfViewer
import com.ironkemal.caki.viewer.WebDocViewer
import com.ironkemal.caki.viewer.ZipViewer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Her tür dosyayı açan görüntüleyici. Diğer uygulamalardan "Birlikte aç / Paylaş" ile de gelir. */
class ViewerActivity : FragmentActivity() {

    private val docState = mutableStateOf<Doc?>(null)
    private val errorState = mutableStateOf<String?>(null)
    private val kindOverride = mutableStateOf<FileKind?>(null)

    companion object {
        private const val EXTRA_PATH = "com.ironkemal.caki.PATH"
        /** Uygulama içinden açıldı (kilit uygulanır) */
        const val EXTRA_INTERNAL = "com.ironkemal.caki.INTERNAL"
        /** Son açılanlara eklenmesin (ör. gizli kasadan açılan geçici dosya) */
        const val EXTRA_NO_RECENT = "com.ironkemal.caki.NO_RECENT"

        fun intentForFile(context: Context, file: File): Intent =
            Intent(context, ViewerActivity::class.java)
                .putExtra(EXTRA_PATH, file.absolutePath)
                .putExtra(EXTRA_INTERNAL, true)

        fun intentForUri(context: Context, uri: Uri): Intent =
            Intent(context, ViewerActivity::class.java)
                .setData(uri)
                .putExtra(EXTRA_INTERNAL, true)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)

        fun intentForDoc(context: Context, doc: Doc): Intent {
            val f = doc.file
            return if (f != null && f.exists()) intentForFile(context, f) else intentForUri(context, doc.uri)
        }
    }

    // Uygulamayı hep "Birlikte aç" ile kullanan ana ekranı hiç görmez; güncelleme burada da sorulur.
    private var update: AppUpdate? = null

    override fun onResume() {
        super.onResume()
        update?.check()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (DefaultApps.isProbe(this, intent)) {
            DefaultApps.onProbeOpened(this, intent); finish(); return
        }
        update = AppUpdate(this)
        enableEdgeToEdge()
        AppLock.init(this)
        Favorites.load(this)
        load(intent)
        setContent {
            CakiTheme { com.ironkemal.caki.ui.LockGate(enabled = intent.getBooleanExtra(EXTRA_INTERNAL, false)) { Content() } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (DefaultApps.isProbe(this, intent)) {
            DefaultApps.onProbeOpened(this, intent); return
        }
        setIntent(intent)
        docState.value = null
        kindOverride.value = null
        load(intent)
    }

    private fun load(intent: Intent) {
        errorState.value = null
        lifecycleScope.launch {
            try {
                val doc = withContext(Dispatchers.IO) {
                    val d = resolve(intent) ?: throw IllegalArgumentException("Açılacak dosya bulunamadı")
                    if (!intent.getBooleanExtra(EXTRA_NO_RECENT, false)) Recents.add(this@ViewerActivity, d)
                    d
                }
                docState.value = doc
            } catch (e: SecurityException) {
                errorState.value = "Bu dosyaya erişim izni yok. Dosyayı gönderen uygulamadan yeniden açmayı deneyin."
            } catch (e: Exception) {
                errorState.value = "Dosya açılamadı: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    private fun resolve(intent: Intent): Doc? {
        intent.getStringExtra(EXTRA_PATH)?.let { return Doc.fromFile(File(it)) }
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            else -> intent.data
        }
        uri ?: return null
        val doc = Doc.resolve(this, uri, intent.type)
        // erişimi şimdiden dene ki anlaşılır bir hata gösterelim
        contentResolver.openInputStream(doc.uri)?.close()
        return doc
    }

    @Composable
    private fun Content() {
        val doc = docState.value
        val error = errorState.value
        val back: () -> Unit = { finish() }
        val changed: (Doc) -> Unit = { docState.value = it }
        when {
            error != null -> Message(error, showClose = true)
            doc == null -> Message(null, showClose = false)
            else -> when (kindOverride.value ?: doc.kind) {
                FileKind.PDF -> PdfViewer(doc, back, changed, back)
                FileKind.WORD, FileKind.SHEET, FileKind.TEXT, FileKind.HTML ->
                    WebDocViewer(doc, kindOverride.value ?: doc.kind, back, changed, back)
                FileKind.IMAGE -> ImageViewer(doc, back, changed, back)
                FileKind.VIDEO, FileKind.AUDIO -> MediaViewer(doc, back, changed, back)
                FileKind.ARCHIVE -> ZipViewer(doc, back, changed, back)
                FileKind.SLIDES, FileKind.OTHER ->
                    OtherViewer(doc, back, changed, back) { kindOverride.value = FileKind.TEXT }
            }
        }
    }

    @Composable
    private fun Message(text: String?, showClose: Boolean) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (text == null) {
                    CircularProgressIndicator()
                } else {
                    Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                }
                if (showClose) {
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { finish() }) { Text("Kapat") }
                }
            }
        }
    }
}
