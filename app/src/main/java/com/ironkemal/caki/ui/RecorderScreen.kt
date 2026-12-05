@file:OptIn(ExperimentalMaterial3Api::class)

package com.ironkemal.caki.ui

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileKind
import com.ironkemal.caki.FileOps
import com.ironkemal.caki.Storage
import com.ironkemal.caki.ViewerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val REC_FOLDER = "Infinity File Kayıtlar"

@Suppress("DEPRECATION")
private fun recordingsDir(): File = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), REC_FOLDER)

/** Kaydı kalıcı yere taşır: izin varsa Müzik/Infinity File Kayıtlar, yoksa MediaStore ile aynı klasöre. */
private suspend fun persist(context: Context, tmp: File): Doc = withContext(Dispatchers.IO) {
    if (Storage.hasAllFilesAccess(context)) {
        val dir = recordingsDir().apply { mkdirs() }
        val target = com.ironkemal.caki.BulkOps.uniqueTarget(dir, tmp.name)
        tmp.copyTo(target); tmp.delete()
        android.media.MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf("audio/mp4"), null)
        Doc.fromFile(target)
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, tmp.name)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/" + REC_FOLDER)
        }
        val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Kaydedilemedi")
        context.contentResolver.openOutputStream(uri)!!.use { o -> tmp.inputStream().use { it.copyTo(o) } }
        tmp.delete()
        Doc.resolve(context, uri)
    } else {
        FileOps.saveToDownloads(context, tmp.name, "audio/mp4", tmp)
    }
}

/** Ses kaydedici: kaydet / duraklat / bitir; kayıtlar Müzik/Infinity File Kayıtlar klasörüne. */
@Composable
fun RecorderScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx as Activity
    // Ekrandan çıkılırken de kayıt kaydedilebilsin diye ekrana bağlı olmayan kapsam
    val scope = remember { kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var file by remember { mutableStateOf<File?>(null) }
    var paused by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var level by remember { mutableIntStateOf(0) }
    var list by remember { mutableStateOf<List<File>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        list = withContext(Dispatchers.IO) {
            recordingsDir().listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()
        }
    }

    fun start() {
        val name = "Kayıt " + SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale("tr")).format(Date()) + ".m4a"
        val f = File(ctx.cacheDir, "rec").apply { mkdirs() }.let { File(it, name) }
        try {
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(128_000)
            r.setAudioSamplingRate(44_100)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            recorder = r; file = f; paused = false; elapsed = 0
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } catch (e: Exception) {
            toast(ctx, "Kayıt başlatılamadı: ${e.message}")
        }
    }

    fun stop(save: Boolean) {
        val r = recorder ?: return
        val f = file
        recorder = null; file = null
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val ok = try { r.stop(); true } catch (_: Exception) { false } finally { r.release() }
        if (!save || !ok || f == null) { f?.delete(); if (save && !ok) toast(ctx, "Kayıt çok kısa"); return }
        scope.launch {
            try {
                val d = persist(ctx, f)
                toast(ctx, "Kaydedildi: ${d.name}")
                reload++
            } catch (e: Exception) {
                toast(ctx, "Kaydedilemedi: ${e.message}")
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else toast(ctx, "Mikrofon izni verilmedi")
    }

    LaunchedEffect(recorder, paused) {
        while (recorder != null && !paused) {
            delay(200)
            elapsed += 200
            level = try { recorder?.maxAmplitude ?: 0 } catch (_: Exception) { 0 }
        }
    }
    DisposableEffect(Unit) { onDispose { stop(save = true) } }
    BackHandler { if (recorder != null) stop(save = true); onBack() }

    Scaffold(topBar = {
        TopAppBar(
            navigationIcon = {
                IconButton(onClick = { if (recorder != null) stop(save = true); onBack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri")
                }
            },
            title = { Text("Ses kaydedici") },
        )
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Column(
                Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val s = elapsed / 1000
                Text("%02d:%02d".format(s / 60, s % 60), fontSize = 48.sp, style = MaterialTheme.typography.displayMedium)
                Spacer(Modifier.height(8.dp))
                // Basit ses seviyesi göstergesi
                Box(Modifier.fillMaxWidth(0.7f).height(8.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)) {
                    Box(Modifier.fillMaxWidth((level / 20000f).coerceIn(0f, 1f)).height(8.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape))
                }
                Spacer(Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (recorder != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        IconButton(onClick = {
                            try {
                                if (paused) { recorder?.resume(); paused = false } else { recorder?.pause(); paused = true }
                            } catch (_: Exception) {}
                        }) { Icon(if (paused) Icons.Default.PlayArrow else Icons.Default.Pause, if (paused) "Devam" else "Duraklat") }
                    }
                    Box(
                        Modifier.size(84.dp).background(if (recorder != null) Color(0xFFD32F2F) else MaterialTheme.colorScheme.primary, CircleShape)
                            .clickable {
                                if (recorder != null) stop(save = true)
                                else if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
                                else permission.launch(Manifest.permission.RECORD_AUDIO)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (recorder != null) Icons.Default.Stop else Icons.Default.Mic,
                            if (recorder != null) "Bitir ve kaydet" else "Kaydı başlat", tint = Color.White, modifier = Modifier.size(40.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    when {
                        recorder == null -> "Kaydetmek için dokunun. Kayıt sırasında ekran açık kalır."
                        paused -> "Duraklatıldı"
                        else -> "Kaydediliyor… Bitirmek için kare düğmeye dokunun."
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider()
            Text("Kayıtlar (Müzik/$REC_FOLDER)", style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(16.dp))
            LazyColumn(Modifier.fillMaxSize()) {
                items(list, key = { it.absolutePath }) { f ->
                    ListItem(
                        headlineContent = { Text(f.name) },
                        supportingContent = { Text(Fmt.size(f.length()) + " · " + Fmt.date(f.lastModified())) },
                        leadingContent = { Icon(iconFor(FileKind.AUDIO), null, tint = colorFor(FileKind.AUDIO)) },
                        modifier = Modifier.clickable { ctx.startActivity(ViewerActivity.intentForFile(ctx, f)) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
