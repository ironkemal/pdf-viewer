package com.ironkemal.caki.viewer

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ironkemal.caki.Doc
import com.ironkemal.caki.FileOps
import com.ironkemal.caki.Printing
import com.ironkemal.caki.ViewerActivity
import com.ironkemal.caki.ui.MenuItem
import com.ironkemal.caki.ui.ViewerScaffold
import com.ironkemal.caki.ui.rememberSaveAs
import com.ironkemal.caki.ui.rememberViewerController
import com.ironkemal.caki.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private enum class EditMode { VIEW, CROP, DRAW, TEXT }

/** Resim koordinatlarında bir kalem darbesi. */
private class InkStroke(val points: List<Offset>, val color: Color, val width: Float)

private enum class CropHandle { TL, TR, BL, BR, MOVE }

private val palette = listOf(
    Color(0xFFE53935), Color(0xFF1E88E5), Color(0xFF000000), Color(0xFFFFFFFF),
    Color(0xFF43A047), Color(0xFFFDD835), Color(0xFFFB8C00), Color(0xFF8E24AA),
)

@Composable
fun ImageViewer(doc: Doc, onBack: () -> Unit, onDocChanged: (Doc) -> Unit, onDeleted: () -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx as Activity
    val density = LocalDensity.current.density
    val (controller, busy) = rememberViewerController()
    val saveAs = rememberSaveAs()

    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    val history = remember { mutableStateListOf<Bitmap>() }
    var edited by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(EditMode.VIEW) }
    var askUnsaved by remember { mutableStateOf(false) }
    var askSave by remember { mutableStateOf(false) }
    var ocrText by remember { mutableStateOf<String?>(null) }
    var resizing by remember { mutableStateOf(false) }

    // Çizim
    val strokes = remember { mutableStateListOf<InkStroke>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var drawColor by remember { mutableStateOf(palette[0]) }
    var drawWidthDp by remember { mutableFloatStateOf(4f) }

    // Yazı
    var pendingText by remember { mutableStateOf<String?>(null) }
    var textPos by remember { mutableStateOf(Offset.Zero) }
    var textColor by remember { mutableStateOf(palette[2]) }
    var textSizeDp by remember { mutableFloatStateOf(24f) }
    var textBox by remember { mutableStateOf(false) }
    var editingText by remember { mutableStateOf(false) }

    // Kırpma
    var cropRect by remember { mutableStateOf(Rect.Zero) }

    // Görünüm
    var box by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(doc.uri) {
        try {
            bitmap = withContext(Dispatchers.IO) { ImageIO.load(ctx, doc) }
        } catch (e: Throwable) {
            loadError = "Resim açılamadı: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    val bmp = bitmap
    val fit = if (bmp != null && box.width > 0) min(box.width / bmp.width.toFloat(), box.height / bmp.height.toFloat()) else 1f
    val ox = if (bmp != null) (box.width - bmp.width * fit) / 2f else 0f
    val oy = if (bmp != null) (box.height - bmp.height * fit) / 2f else 0f
    fun toBmp(p: Offset) = Offset((p.x - ox) / fit, (p.y - oy) / fit)
    fun toScreen(p: Offset) = Offset(p.x * fit + ox, p.y * fit + oy)

    fun push(newBitmap: Bitmap) {
        bitmap?.let { history.add(it) }
        while (history.size > 3) history.removeAt(0)
        bitmap = newBitmap
        edited = true
    }

    fun textPaint(sizePx: Float, color: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        textSize = sizePx
    }

    /** Bekleyen çizim ve yazıyı resme işler. */
    fun flatten() {
        val src = bitmap ?: return
        val text = pendingText
        if (strokes.isEmpty() && text.isNullOrEmpty()) {
            pendingText = null
            return
        }
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        val c = android.graphics.Canvas(out)
        for (s in strokes) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = s.color.toArgb(); strokeWidth = s.width
                style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            }
            if (s.points.size == 1) {
                p.style = Paint.Style.FILL
                c.drawCircle(s.points[0].x, s.points[0].y, s.width / 2, p)
            } else {
                val path = android.graphics.Path()
                path.moveTo(s.points[0].x, s.points[0].y)
                for (i in 1 until s.points.size) path.lineTo(s.points[i].x, s.points[i].y)
                c.drawPath(path, p)
            }
        }
        if (!text.isNullOrEmpty()) {
            val sizePx = textSizeDp * density / fit
            drawTextBlock(c, text, textPos, textPaint(sizePx, textColor), textBox)
        }
        strokes.clear()
        pendingText = null
        push(out)
    }

    fun switchMode(m: EditMode) {
        flatten()
        zoom = 1f; pan = Offset.Zero
        val b = bitmap
        if (m == EditMode.CROP && b != null) {
            cropRect = Rect(0f, 0f, b.width.toFloat(), b.height.toFloat())
        }
        mode = if (mode == m) EditMode.VIEW else m
    }

    fun undo() {
        when {
            mode == EditMode.DRAW && strokes.isNotEmpty() -> strokes.removeAt(strokes.lastIndex)
            mode == EditMode.TEXT && pendingText != null -> pendingText = null
            history.isNotEmpty() -> {
                bitmap = history.removeAt(history.lastIndex)
                if (history.isEmpty()) edited = false
            }
        }
    }

    fun rotate(deg: Float) {
        flatten()
        val src = bitmap ?: return
        val m = android.graphics.Matrix().apply { postRotate(deg) }
        push(Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true))
    }

    fun hasChanges() = edited || strokes.isNotEmpty() || !pendingText.isNullOrEmpty()

    suspend fun currentFile(): File {
        flatten()
        val b = bitmap
        return if (edited && b != null) withContext(Dispatchers.IO) { ImageIO.writeTemp(ctx, b, doc.name) }
        else doc.file?.takeIf { it.canRead() } ?: FileOps.cacheCopy(ctx, doc)
    }

    suspend fun saveCopyImpl(): Doc? {
        flatten()
        val b = bitmap ?: throw IllegalStateException("Resim yok")
        val f = withContext(Dispatchers.IO) { ImageIO.writeTemp(ctx, b, doc.name) }
        val base = doc.name.substringBeforeLast('.')
        val ext = f.name.substringAfterLast('.', "jpg")
        val name = "$base (düzenlendi).$ext"
        val mime = Doc.mimeForName(f.name)
        val saved = saveAs.save(name, mime, f) { FileOps.saveToDownloads(ctx, name, mime, f) } ?: return null
        edited = false; history.clear()
        return saved
    }

    suspend fun saveOverwrite() {
        flatten()
        val b = bitmap ?: return
        val f = withContext(Dispatchers.IO) { ImageIO.writeTemp(ctx, b, doc.name) }
        if (f.name == FileOps.safeName(doc.name) && FileOps.overwrite(ctx, doc, f)) {
            edited = false; history.clear()
            toast(ctx, "Kaydedildi")
            onDocChanged(doc.copy(size = f.length(), lastModified = System.currentTimeMillis()))
        } else {
            toast(ctx, "Özgün dosyaya yazılamıyor; kaydedilecek yeri seçin")
            val saved = saveCopyImpl() ?: return
            toast(ctx, "Kaydedildi: ${saved.name}")
        }
    }

    BackHandler {
        if (mode != EditMode.VIEW && !hasChanges()) {
            mode = EditMode.VIEW
        } else if (hasChanges()) {
            askUnsaved = true
        } else {
            onBack()
        }
    }

    ViewerScaffold(
        doc = doc,
        controller = controller,
        busy = busy,
        onBack = { if (hasChanges()) { askUnsaved = true } else { onBack() } },
        onDocChanged = onDocChanged,
        onDeleted = onDeleted,
        share = {
            val f = currentFile()
            FileOps.share(ctx, FileOps.providerUri(ctx, f), Doc.mimeForName(f.name) ?: doc.mime, f.name)
        },
        print = {
            flatten()
            bitmap?.let { Printing.printBitmap(activity, it, doc.name) }
        },
        copySource = { currentFile() },
        topActions = {
            if (hasChanges()) {
                IconButton(onClick = { askSave = true }) { Icon(Icons.Default.Save, "Kaydet") }
            }
        },
        extraMenu = { close ->
            MenuItem("Metni tanı (OCR)", Icons.Default.TextSnippet) {
                close()
                controller.run("Metin tanınamadı") {
                    flatten()
                    val b = bitmap ?: return@run
                    ocrText = com.ironkemal.caki.pdf.Ocr.recognize(b)
                }
            }
            MenuItem("Google ile çevir", Icons.Default.Translate) {
                close()
                controller.run("Açılamadı") {
                    val f = currentFile()
                    ctx.startActivity(com.ironkemal.caki.translate.TranslateActivity.intent(
                        ctx, doc, com.ironkemal.caki.FileKind.IMAGE, f.takeIf { edited }))
                }
            }
            MenuItem("Boyutlandır / küçült", Icons.Default.PhotoSizeSelectLarge) { close(); resizing = true }
            MenuItem("PDF'e dönüştür", Icons.Default.PictureAsPdf) {
                close()
                controller.run("PDF oluşturulamadı") {
                    flatten()
                    val b = bitmap ?: return@run
                    val pdf = withContext(Dispatchers.IO) { ImageIO.toPdf(ctx, b, doc.name) }
                    val saved = saveAs.save(pdf.name, "application/pdf", pdf) {
                        FileOps.saveToDownloads(ctx, pdf.name, "application/pdf", pdf)
                    } ?: return@run
                    toast(ctx, "PDF kaydedildi: ${saved.name}")
                    ctx.startActivity(ViewerActivity.intentForDoc(ctx, saved))
                }
            }
        },
        bottomBar = {
            if (bmp != null) {
                EditorBar(
                    mode = mode,
                    canUndo = history.isNotEmpty() || strokes.isNotEmpty() || pendingText != null,
                    onMode = { switchMode(it) },
                    onRotateLeft = { rotate(-90f) },
                    onRotateRight = { rotate(90f) },
                    onUndo = { undo() },
                ) {
                    when (mode) {
                        EditMode.DRAW -> {
                            ColorRow(drawColor) { drawColor = it }
                            LabeledSlider("Kalınlık", drawWidthDp, 1f..30f) { drawWidthDp = it }
                        }
                        EditMode.TEXT -> {
                            if (pendingText == null) {
                                Text(
                                    "Yazı eklemek için resimde bir yere dokunun.",
                                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            } else {
                                ColorRow(textColor) { textColor = it }
                                LabeledSlider("Boyut", textSizeDp, 10f..96f) { textSizeDp = it }
                                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = { textBox = !textBox }) { Text(if (textBox) "Arka plan: açık" else "Arka plan: kapalı") }
                                    TextButton(onClick = { editingText = true }) { Text("Düzenle") }
                                    TextButton(onClick = { flatten() }) { Text("Uygula") }
                                }
                            }
                        }
                        EditMode.CROP -> {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = {
                                    cropRect = Rect(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat())
                                }) { Text("Tamamı") }
                                TextButton(onClick = { mode = EditMode.VIEW }) { Text("Vazgeç") }
                                TextButton(onClick = {
                                    val r = cropRect
                                    val l = r.left.roundToInt().coerceIn(0, bmp.width - 1)
                                    val t = r.top.roundToInt().coerceIn(0, bmp.height - 1)
                                    val w = r.width.roundToInt().coerceIn(1, bmp.width - l)
                                    val h = r.height.roundToInt().coerceIn(1, bmp.height - t)
                                    if (w < bmp.width || h < bmp.height) push(Bitmap.createBitmap(bmp, l, t, w, h))
                                    mode = EditMode.VIEW
                                }) { Text("Kırp") }
                            }
                        }
                        EditMode.VIEW -> {}
                    }
                }
            }
        },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF121212))
                .onSizeChanged { box = it },
        ) {
            when {
                loadError != null -> Text(loadError!!, Modifier.align(Alignment.Center).padding(24.dp), color = Color.White)
                bmp == null -> Text("Yükleniyor…", Modifier.align(Alignment.Center), color = Color.White)
                else -> {
                    val img = remember(bmp) { bmp.asImageBitmap() }
                    val handleRadius = 28.dp.value * density
                    val gestures = when (mode) {
                        EditMode.VIEW -> Modifier
                            .pointerInput(Unit) {
                                detectTransformGestures { _, panChange, zoomChange, _ ->
                                    zoom = (zoom * zoomChange).coerceIn(1f, 8f)
                                    pan = if (zoom <= 1f) Offset.Zero else pan + panChange
                                }
                            }
                            .pointerInput(Unit) {
                                detectTapGestures(onDoubleTap = {
                                    zoom = if (zoom > 1f) 1f else 2.5f
                                    pan = Offset.Zero
                                })
                            }
                        EditMode.DRAW -> Modifier.pointerInput(mode, fit, ox, oy) {
                            detectDragGestures(
                                onDragStart = { current = listOf(toBmp(it)) },
                                onDrag = { change, _ -> current = current + toBmp(change.position) },
                                onDragEnd = {
                                    if (current.isNotEmpty()) strokes.add(InkStroke(current, drawColor, drawWidthDp * density / fit))
                                    current = emptyList()
                                },
                                onDragCancel = { current = emptyList() },
                            )
                        }.pointerInput(mode, fit, ox, oy) {
                            detectTapGestures { strokes.add(InkStroke(listOf(toBmp(it)), drawColor, drawWidthDp * density / fit)) }
                        }
                        EditMode.TEXT -> Modifier.pointerInput(mode, fit, ox, oy) {
                            detectTapGestures { p ->
                                if (pendingText == null) {
                                    textPos = toBmp(p); editingText = true
                                } else {
                                    textPos = toBmp(p)
                                }
                            }
                        }.pointerInput(mode, fit, ox, oy) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                if (pendingText != null) textPos += drag / fit
                            }
                        }
                        EditMode.CROP -> Modifier.pointerInput(mode, fit, ox, oy) {
                            var handle: CropHandle? = null
                            detectDragGestures(
                                onDragStart = { p ->
                                    val r = cropRect
                                    val corners = listOf(
                                        CropHandle.TL to toScreen(r.topLeft), CropHandle.TR to toScreen(r.topRight),
                                        CropHandle.BL to toScreen(r.bottomLeft), CropHandle.BR to toScreen(r.bottomRight),
                                    )
                                    val nearest = corners.minByOrNull { hypot(it.second.x - p.x, it.second.y - p.y) }
                                    handle = if (nearest != null && hypot(nearest.second.x - p.x, nearest.second.y - p.y) < handleRadius * 1.6f) nearest.first
                                    else if (r.contains(toBmp(p))) CropHandle.MOVE else null
                                },
                                onDrag = { change, drag ->
                                    change.consume()
                                    val d = drag / fit
                                    val r = cropRect
                                    val minSide = 32f
                                    val bw = bmp.width.toFloat()
                                    val bh = bmp.height.toFloat()
                                    cropRect = when (handle) {
                                        CropHandle.TL -> Rect(
                                            (r.left + d.x).coerceIn(0f, r.right - minSide),
                                            (r.top + d.y).coerceIn(0f, r.bottom - minSide), r.right, r.bottom)
                                        CropHandle.TR -> Rect(r.left, (r.top + d.y).coerceIn(0f, r.bottom - minSide),
                                            (r.right + d.x).coerceIn(r.left + minSide, bw), r.bottom)
                                        CropHandle.BL -> Rect((r.left + d.x).coerceIn(0f, r.right - minSide), r.top,
                                            r.right, (r.bottom + d.y).coerceIn(r.top + minSide, bh))
                                        CropHandle.BR -> Rect(r.left, r.top,
                                            (r.right + d.x).coerceIn(r.left + minSide, bw),
                                            (r.bottom + d.y).coerceIn(r.top + minSide, bh))
                                        CropHandle.MOVE -> {
                                            val dx = d.x.coerceIn(-r.left, bw - r.right)
                                            val dy = d.y.coerceIn(-r.top, bh - r.bottom)
                                            r.translate(dx, dy)
                                        }
                                        null -> r
                                    }
                                },
                                onDragEnd = { handle = null },
                            )
                        }
                    }

                    Canvas(
                        Modifier
                            .fillMaxSize()
                            .then(gestures)
                            .graphicsLayer {
                                scaleX = zoom; scaleY = zoom
                                translationX = pan.x; translationY = pan.y
                            },
                    ) {
                        drawImage(
                            img,
                            dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
                            dstSize = IntSize((bmp.width * fit).roundToInt(), (bmp.height * fit).roundToInt()),
                            filterQuality = FilterQuality.Medium,
                        )
                        // çizimler
                        val all = strokes.map { Triple(it.points, it.color, it.width) } +
                            if (current.isNotEmpty()) listOf(Triple(current, drawColor, drawWidthDp * density / fit)) else emptyList()
                        for ((pts, color, width) in all) {
                            if (pts.size == 1) {
                                drawCircle(color, width * fit / 2, toScreen(pts[0]))
                            } else {
                                val path = Path()
                                val first = toScreen(pts[0])
                                path.moveTo(first.x, first.y)
                                for (i in 1 until pts.size) {
                                    val sp = toScreen(pts[i]); path.lineTo(sp.x, sp.y)
                                }
                                drawPath(path, color, style = Stroke(width * fit, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            }
                        }
                        // bekleyen yazı
                        val text = pendingText
                        if (!text.isNullOrEmpty()) {
                            val sp = toScreen(textPos)
                            drawIntoCanvas { canvas ->
                                drawTextBlock(canvas.nativeCanvas, text, sp, textPaint(textSizeDp * density, textColor), textBox)
                            }
                        }
                        // kırpma çerçevesi
                        if (mode == EditMode.CROP) {
                            val tl = toScreen(cropRect.topLeft)
                            val br = toScreen(cropRect.bottomRight)
                            val dim = Color.Black.copy(alpha = 0.55f)
                            drawRect(dim, Offset(0f, 0f), Size(size.width, tl.y))
                            drawRect(dim, Offset(0f, br.y), Size(size.width, size.height - br.y))
                            drawRect(dim, Offset(0f, tl.y), Size(tl.x, br.y - tl.y))
                            drawRect(dim, Offset(br.x, tl.y), Size(size.width - br.x, br.y - tl.y))
                            val w = br.x - tl.x
                            val h = br.y - tl.y
                            for (i in 1..2) {
                                drawLine(Color.White.copy(alpha = 0.5f), Offset(tl.x + w * i / 3, tl.y), Offset(tl.x + w * i / 3, br.y), 1f)
                                drawLine(Color.White.copy(alpha = 0.5f), Offset(tl.x, tl.y + h * i / 3), Offset(br.x, tl.y + h * i / 3), 1f)
                            }
                            drawRect(Color.White, tl, Size(w, h), style = Stroke(2.dp.toPx()))
                            for (c in listOf(tl, Offset(br.x, tl.y), Offset(tl.x, br.y), br)) {
                                drawCircle(Color.White, 9.dp.toPx(), c)
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingText) {
        var value by remember { mutableStateOf(pendingText ?: "") }
        AlertDialog(
            onDismissRequest = { editingText = false },
            title = { Text("Yazı") },
            text = { OutlinedTextField(value = value, onValueChange = { value = it }, minLines = 2) },
            confirmButton = {
                TextButton(onClick = {
                    editingText = false
                    pendingText = value.ifBlank { null }
                }) { Text("Tamam") }
            },
            dismissButton = { TextButton(onClick = { editingText = false }) { Text("Vazgeç") } },
        )
    }

    ocrText?.let { t ->
        com.ironkemal.caki.ui.TextResultDialog("Tanınan metin", t, onDismiss = { ocrText = null })
    }
    if (resizing) {
        val b = bitmap
        ResizeDialog(b?.width ?: 0, b?.height ?: 0, onDismiss = { resizing = false }) { maxSide, quality ->
            resizing = false
            controller.run("Küçültülemedi") {
                flatten()
                val src = bitmap ?: return@run
                val out = withContext(Dispatchers.IO) { ImageIO.resizedJpeg(ctx, src, maxSide, quality, doc.name) }
                val saved = com.ironkemal.caki.pdf.PdfFiles.saveNew(ctx, doc, out, out.name)
                toast(ctx, "Kaydedildi: ${saved.docs[0].name} (${com.ironkemal.caki.ui.Fmt.size(out.length())}, ${saved.where})")
            }
        }
    }
    if (askSave) {
        AlertDialog(
            onDismissRequest = { askSave = false },
            title = { Text("Kaydet") },
            text = { Text("Düzenlenmiş resim özgün dosyanın üzerine mi yazılsın, yoksa seçeceğiniz bir yere kopya olarak mı kaydedilsin?") },
            confirmButton = {
                TextButton(onClick = {
                    askSave = false
                    controller.run("Kaydedilemedi") { saveOverwrite() }
                }) { Text("Üzerine yaz") }
            },
            dismissButton = {
                TextButton(onClick = {
                    askSave = false
                    controller.run("Kaydedilemedi") {
                        val saved = saveCopyImpl() ?: return@run
                        toast(ctx, "Kaydedildi: ${saved.name}")
                    }
                }) { Text("Farklı kaydet…") }
            },
        )
    }

    if (askUnsaved) {
        AlertDialog(
            onDismissRequest = { askUnsaved = false },
            title = { Text("Değişiklikler kaydedilsin mi?") },
            text = { Text("Resimde kaydedilmemiş değişiklikler var.") },
            confirmButton = {
                TextButton(onClick = { askUnsaved = false; askSave = true }) { Text("Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { askUnsaved = false; onBack() }) { Text("Kaydetme") }
            },
        )
    }
}

/** Çok satırlı yazıyı (isteğe bağlı beyaz kutuyla) çizer; [topLeft] ilk satırın sol üstüdür. */
private fun drawTextBlock(canvas: android.graphics.Canvas, text: String, topLeft: Offset, paint: Paint, withBox: Boolean) {
    val lines = text.split('\n')
    val lineH = paint.textSize * 1.25f
    if (withBox) {
        val pad = paint.textSize * 0.3f
        val w = lines.maxOf { paint.measureText(it) }
        val bg = Paint().apply { color = android.graphics.Color.WHITE }
        canvas.drawRect(topLeft.x - pad, topLeft.y - pad, topLeft.x + w + pad, topLeft.y + lineH * lines.size + pad, bg)
    }
    lines.forEachIndexed { i, line ->
        canvas.drawText(line, topLeft.x, topLeft.y + paint.textSize + i * lineH, paint)
    }
}

@Composable
private fun EditorBar(
    mode: EditMode,
    canUndo: Boolean,
    onMode: (EditMode) -> Unit,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onUndo: () -> Unit,
    panel: @Composable () -> Unit,
) {
    Surface(tonalElevation = 3.dp) {
        Column(Modifier.navigationBarsPadding()) {
            panel()
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ToolButton("Kırp", Icons.Default.Crop, mode == EditMode.CROP) { onMode(EditMode.CROP) }
                ToolButton("Çiz", Icons.Default.Draw, mode == EditMode.DRAW) { onMode(EditMode.DRAW) }
                ToolButton("Yazı", Icons.Default.TextFields, mode == EditMode.TEXT) { onMode(EditMode.TEXT) }
                ToolButton("Sola", Icons.Default.RotateLeft, false, onClick = onRotateLeft)
                ToolButton("Sağa", Icons.Default.RotateRight, false, onClick = onRotateRight)
                ToolButton("Geri al", Icons.AutoMirrored.Filled.Undo, false, enabled = canUndo, onClick = onUndo)
            }
        }
    }
}

@Composable
private fun ToolButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        Modifier
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = tint)
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
private fun ColorRow(selected: Color, onSelect: (Color) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for (c in palette) {
            Box(
                Modifier
                    .size(32.dp)
                    .background(c, CircleShape)
                    .border(
                        if (c == selected) 3.dp else 1.dp,
                        if (c == selected) MaterialTheme.colorScheme.primary else Color.Gray,
                        CircleShape,
                    )
                    .clickable { onSelect(c) },
            )
        }
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(64.dp))
        Slider(value = value, onValueChange = onChange, valueRange = range, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(value.roundToInt().toString(), style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(28.dp))
    }
}
