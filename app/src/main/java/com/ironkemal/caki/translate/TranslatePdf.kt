package com.ironkemal.caki.translate

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import com.ironkemal.caki.R
import java.io.File

/** Çeviriyi sade bir A4 PDF'e yazar. Android'in metin düzeni kullanılır: Arapça, Rusça, Çince de doğru çıkar. */
object TranslatePdf {
    private const val W = 595
    private const val H = 842
    private const val MARGIN = 54f
    private const val BOTTOM = H - 78f

    /** [pages]: özgün belgenin sayfaları → çevrilmiş paragraflar. */
    fun write(context: Context, out: File, title: String, pages: List<List<String>>, footer: String) {
        val pdf = PdfDocument()
        val body = paint(11f, Color.BLACK)
        val small = paint(8f, Color.GRAY)
        val head = paint(14f, Color.BLACK).apply { typeface = Typeface.DEFAULT_BOLD }
        val badge = BitmapFactory.decodeResource(
            context.resources, R.drawable.google_translate_color, BitmapFactory.Options().apply { inScaled = false }
        )
        var no = 0
        var page: PdfDocument.Page? = null
        var y = MARGIN

        fun finish() {
            val p = page ?: return
            val c = p.canvas
            val bw = 11f * badge.width / badge.height
            c.drawBitmap(badge, null, RectF(MARGIN, H - 60f, MARGIN + bw, H - 49f), Paint(Paint.FILTER_BITMAP_FLAG))
            c.drawText(footer, MARGIN, H - 38f, small)
            c.drawText("$no", W - MARGIN - small.measureText("$no"), H - 50f, small)
            pdf.finishPage(p)
            page = null
        }

        fun newPage() {
            finish()
            no++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(W, H, no).create())
            y = MARGIN
        }

        fun draw(text: String, paint: TextPaint, after: Float) {
            var rest = text
            while (rest.isNotEmpty()) {
                val layout = layout(rest, paint)
                val room = BOTTOM - y
                var fit = 0
                while (fit < layout.lineCount && layout.getLineBottom(fit) <= room) fit++
                if (fit == 0) { newPage(); continue }
                val cut = if (fit == layout.lineCount) rest.length else layout.getLineStart(fit)
                val part = if (cut == rest.length) layout else layout(rest.substring(0, cut).trimEnd(), paint)
                val c = page!!.canvas
                c.save()
                c.translate(MARGIN, y)
                part.draw(c)
                c.restore()
                y += part.height + after
                rest = rest.substring(cut)
                if (rest.isNotEmpty()) newPage()
            }
        }

        try {
            newPage()
            draw(title, head, 14f)
            pages.forEachIndexed { i, paragraphs ->
                if (pages.size > 1 && paragraphs.isNotEmpty()) {
                    if (i > 0) y += 8f
                    draw("Sayfa ${i + 1}", small, 6f)
                }
                paragraphs.filter { it.isNotBlank() }.forEach { draw(it, body, 7f) }
            }
            finish()
            out.outputStream().use { pdf.writeTo(it) }
        } finally {
            page?.let { pdf.finishPage(it) }
            pdf.close()
        }
    }

    private fun paint(size: Float, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        textSize = size
        this.color = color
    }

    private fun layout(text: String, paint: TextPaint): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, (W - 2 * MARGIN).toInt())
            .setLineSpacing(0f, 1.15f).setIncludePad(false).build()
}
