@file:OptIn(ExperimentalMaterial3Api::class)

package com.ironkemal.caki.viewer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileOps
import com.ironkemal.caki.ui.rememberSaveAs
import com.ironkemal.caki.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.Charset

/** Metin dosyası okuma: UTF-8 değilse Türkçe Windows kodlaması (1254) denenir. */
private fun decode(bytes: ByteArray): Pair<String, Charset> {
    val utf8 = Charsets.UTF_8.newDecoder()
    return try {
        utf8.decode(java.nio.ByteBuffer.wrap(bytes)).toString().removePrefix("﻿") to Charsets.UTF_8
    } catch (_: java.nio.charset.CharacterCodingException) {
        val cs = Charset.forName("windows-1254")
        String(bytes, cs) to cs
    }
}

/** Basit metin düzenleyici (txt, md, json, log…). Kaydet: özgün dosyaya, olmazsa konum sorulur. */
@Composable
fun TextEditor(doc: Doc, onClose: (saved: Doc?) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val saveAs = rememberSaveAs()
    var value by remember { mutableStateOf<TextFieldValue?>(null) }
    var original by remember { mutableStateOf("") }
    var charset by remember { mutableStateOf<Charset>(Charsets.UTF_8) }
    var wrap by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var askExit by remember { mutableStateOf(false) }
    var savedDoc by remember { mutableStateOf<Doc?>(null) }

    LaunchedEffect(Unit) {
        try {
            val bytes = withContext(Dispatchers.IO) { FileOps.open(ctx, doc).use { it.readBytes() } }
            if (bytes.size > 3 * 1024 * 1024) { toast(ctx, "Dosya düzenlemek için çok büyük (3 MB üstü)"); onClose(null); return@LaunchedEffect }
            val (text, cs) = decode(bytes)
            charset = cs
            original = text
            value = TextFieldValue(text)
        } catch (e: Exception) {
            toast(ctx, "Açılamadı: ${e.message}"); onClose(null)
        }
    }
    val changed = value != null && value!!.text != original

    fun save(then: () -> Unit = {}) {
        val text = value?.text ?: return
        scope.launch {
            saving = true
            try {
                val tmp = FileOps.newTempFile(ctx, doc.name)
                withContext(Dispatchers.IO) { tmp.writeText(text, charset) }
                if (FileOps.overwrite(ctx, doc, tmp)) {
                    original = text
                    savedDoc = doc.copy(size = tmp.length(), lastModified = System.currentTimeMillis())
                    toast(ctx, "Kaydedildi")
                    then()
                } else {
                    toast(ctx, "Özgün dosyaya yazılamıyor; kaydedilecek yeri seçin")
                    val d = saveAs.save(doc.name, doc.mime ?: "text/plain", tmp) {
                        FileOps.saveToDownloads(ctx, doc.name, doc.mime ?: "text/plain", tmp)
                    }
                    if (d != null) { original = text; toast(ctx, "Kaydedildi: ${d.name}"); then() }
                }
            } catch (e: Exception) {
                toast(ctx, "Kaydedilemedi: ${e.message}")
            } finally {
                saving = false
            }
        }
    }

    BackHandler { if (changed) askExit = true else onClose(savedDoc) }

    Scaffold(topBar = {
        Column {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { if (changed) askExit = true else onClose(savedDoc) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri")
                    }
                },
                title = {
                    Column {
                        Text((if (changed) "• " else "") + doc.name, maxLines = 1, style = MaterialTheme.typography.titleMedium)
                        Text("Düzenleniyor · ${charset.displayName()}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    IconButton(onClick = { wrap = !wrap }) {
                        Icon(Icons.AutoMirrored.Filled.WrapText, if (wrap) "Satır kaydırmayı kapat" else "Satır kaydır")
                    }
                    IconButton(onClick = { save() }, enabled = changed && !saving) { Icon(Icons.Default.Save, "Kaydet") }
                },
            )
            if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }) { pad ->
        val v = value
        Box(Modifier.fillMaxSize().padding(pad).imePadding()) {
            if (v != null) {
                val scroll = rememberScrollState()
                val hScroll = rememberScrollState()
                var mod = Modifier.fillMaxSize().verticalScroll(scroll)
                if (!wrap) mod = mod.horizontalScroll(hScroll)
                BasicTextField(
                    value = v,
                    onValueChange = { value = it },
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    softWrap = wrap,
                    modifier = mod.padding(12.dp),
                )
            }
        }
    }

    if (askExit) {
        AlertDialog(
            onDismissRequest = { askExit = false },
            title = { Text("Değişiklikler kaydedilsin mi?") },
            confirmButton = { TextButton(onClick = { askExit = false; save { onClose(savedDoc ?: doc) } }) { Text("Kaydet") } },
            dismissButton = { TextButton(onClick = { askExit = false; onClose(savedDoc) }) { Text("Kaydetme") } },
        )
    }
}
