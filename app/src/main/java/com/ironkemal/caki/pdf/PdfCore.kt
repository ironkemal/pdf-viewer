package com.ironkemal.caki.pdf

import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.InputStream

/** Düzenleyicideki bir sayfa: [source] kaynak dosyanın sırası, [index] sayfa (0'dan), [rotate] ek döndürme. */
data class PageRef(val source: Int, val index: Int, val rotate: Int = 0)

/** OCR ile bulunan bir satır; koordinatlar sayfanın görünen yönünde, sol üstten, punto (pt) cinsinden. */
data class OcrLine(val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float)

class PdfPasswordException(message: String) : Exception(message)

enum class NumberPosition(val label: String) { BOTTOM_CENTER("Alt orta"), BOTTOM_RIGHT("Alt sağ"), TOP_RIGHT("Üst sağ") }

/**
 * Android'e bağımlı olmayan PDF işlemleri (PDFBox). Tüm işlemler dosyadan dosyaya çalışır;
 * kaynak dosyalar değiştirilmez.
 */
object PdfCore {

    fun load(file: File, password: String? = null): PDDocument = try {
        if (password.isNullOrEmpty()) PDDocument.load(file) else PDDocument.load(file, password)
    } catch (e: InvalidPasswordException) {
        throw PdfPasswordException(if (password.isNullOrEmpty()) "Bu PDF şifreli" else "Şifre yanlış")
    }

    /** Şifreyle (kullanıcı şifresi) korunuyor mu? Sahip şifresi olanlar şifresiz açılabildiği için false döner. */
    fun needsPassword(file: File): Boolean = try {
        PDDocument.load(file).close(); false
    } catch (_: InvalidPasswordException) {
        true
    }

    fun pageCount(file: File, password: String? = null): Int = load(file, password).use { it.numberOfPages }

    private fun norm(r: Int) = ((r % 360) + 360) % 360

    /**
     * Sayfaları yeniden düzenler: birleştirir, sıralar, döndürür, siler, çıkarır.
     * Kaynaklar önce sırayla birleştirilir (formlar korunur), sonra [refs] sırasına göre sayfa listesi kurulur.
     */
    fun organize(sources: List<File>, refs: List<PageRef>, out: File, passwords: Map<Int, String> = emptyMap()) {
        require(refs.isNotEmpty()) { "En az bir sayfa kalmalı" }
        val opened = sources.mapIndexed { i, f -> load(f, passwords[i]) }
        try {
            val dest = opened[0]
            val offsets = IntArray(sources.size)
            var total = dest.numberOfPages
            for (i in 1 until opened.size) {
                offsets[i] = total
                PDFMergerUtility().appendDocument(dest, opened[i])
                total += opened[i].numberOfPages
            }
            val all: List<PDPage> = dest.pages.toList()
            val baseRotation = all.map { it.rotation }
            for (p in all) dest.removePage(p)
            val used = HashSet<Int>()
            for (ref in refs) {
                val g = offsets[ref.source] + ref.index
                require(g in all.indices) { "Geçersiz sayfa" }
                val page = if (used.add(g)) all[g] else {
                    // Aynı sayfa ikinci kez: kopyasını oluştur
                    PDPage(com.tom_roush.pdfbox.cos.COSDictionary(all[g].cosObject))
                }
                page.rotation = norm(baseRotation[g] + ref.rotate)
                dest.addPage(page)
            }
            dest.isAllSecurityToBeRemoved = true
            dest.save(out)
        } finally {
            opened.forEach { it.close() }
        }
    }

    /** Her sayfayı ayrı PDF olarak [outDir] içine yazar: "ad - 1.pdf", "ad - 2.pdf"… */
    fun splitEach(src: File, outDir: File, baseName: String, password: String? = null): List<File> {
        val n = pageCount(src, password)
        val result = ArrayList<File>()
        val width = n.toString().length
        for (i in 0 until n) {
            val f = File(outDir, "$baseName - ${(i + 1).toString().padStart(width, '0')}.pdf")
            organize(listOf(src), listOf(PageRef(0, i)), f, if (password != null) mapOf(0 to password) else emptyMap())
            result += f
        }
        return result
    }

    /**
     * Sayfa içeriğine, sayfanın görünen (döndürülmüş) yönüne göre çizim yapar.
     * [draw] görünen genişlik/yükseklikle çağrılır; koordinatlar sol alttan.
     */
    private fun drawUpright(doc: PDDocument, page: PDPage, draw: (PDPageContentStream, Float, Float) -> Unit) {
        val box: PDRectangle = page.cropBox
        val rot = norm(page.rotation)
        val w = box.width
        val h = box.height
        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.saveGraphicsState()
            // Görünen koordinatlardan sayfa koordinatlarına dönüşüm
            val m = when (rot) {
                90 -> Matrix(0f, 1f, -1f, 0f, box.lowerLeftX + w, box.lowerLeftY)
                180 -> Matrix(-1f, 0f, 0f, -1f, box.lowerLeftX + w, box.lowerLeftY + h)
                270 -> Matrix(0f, -1f, 1f, 0f, box.lowerLeftX, box.lowerLeftY + h)
                else -> Matrix(1f, 0f, 0f, 1f, box.lowerLeftX, box.lowerLeftY)
            }
            cs.transform(m)
            if (rot == 90 || rot == 270) draw(cs, h, w) else draw(cs, w, h)
            cs.restoreGraphicsState()
        }
    }

    private fun text(cs: PDPageContentStream, font: PDFont, size: Float, x: Float, y: Float, s: String) {
        cs.beginText()
        cs.setFont(font, size)
        cs.newLineAtOffset(x, y)
        cs.showText(s)
        cs.endText()
    }

    /** Sayfa numarası ekler. [format]: "{n}" sayfa, "{t}" toplam (ör. "{n} / {t}"). */
    fun addPageNumbers(
        src: File, out: File, fontData: () -> InputStream,
        format: String = "{n} / {t}", position: NumberPosition = NumberPosition.BOTTOM_CENTER,
        startAt: Int = 1, password: String? = null,
    ) {
        load(src, password).use { doc ->
            val font = fontData().use { PDType0Font.load(doc, it) }
            val total = doc.numberOfPages
            doc.pages.forEachIndexed { i, page ->
                val label = format.replace("{n}", (i + startAt).toString()).replace("{t}", (total + startAt - 1).toString())
                drawUpright(doc, page) { cs, w, h ->
                    val size = (minOf(w, h) / 50f).coerceIn(8f, 14f)
                    val tw = font.getStringWidth(label) / 1000f * size
                    val margin = size * 2f
                    val (x, y) = when (position) {
                        NumberPosition.BOTTOM_CENTER -> (w - tw) / 2f to margin
                        NumberPosition.BOTTOM_RIGHT -> (w - tw - margin) to margin
                        NumberPosition.TOP_RIGHT -> (w - tw - margin) to (h - margin - size)
                    }
                    cs.setNonStrokingColor(0.15f, 0.15f, 0.15f)
                    text(cs, font, size, x, y, label)
                }
            }
            doc.isAllSecurityToBeRemoved = password != null
            doc.save(out)
        }
    }

    /** Her sayfanın ortasına çapraz, yarı saydam filigran yazar. */
    fun watermark(src: File, out: File, label: String, fontData: () -> InputStream, opacity: Float = 0.18f, password: String? = null) {
        require(label.isNotBlank()) { "Filigran yazısı boş" }
        load(src, password).use { doc ->
            val font = fontData().use { PDType0Font.load(doc, it) }
            val gs = PDExtendedGraphicsState().apply {
                nonStrokingAlphaConstant = opacity
                strokingAlphaConstant = opacity
            }
            for (page in doc.pages) {
                drawUpright(doc, page) { cs, w, h ->
                    val diag = kotlin.math.sqrt(w * w + h * h)
                    val unit = font.getStringWidth(label) / 1000f
                    val size = ((diag * 0.7f) / unit.coerceAtLeast(0.1f)).coerceIn(12f, 160f)
                    val angle = kotlin.math.atan2(h, w)
                    cs.setGraphicsStateParameters(gs)
                    cs.setNonStrokingColor(0.8f, 0.1f, 0.1f)
                    cs.beginText()
                    cs.setFont(font, size)
                    val tw = unit * size
                    // Ortaya, köşegen boyunca
                    val m = Matrix.getRotateInstance(angle.toDouble(), w / 2f, h / 2f)
                    m.translate(-tw / 2f, -size / 3f)
                    cs.setTextMatrix(m)
                    cs.showText(label)
                    cs.endText()
                }
            }
            doc.isAllSecurityToBeRemoved = password != null
            doc.save(out)
        }
    }

    /** Sayfada zaten seçilebilir metin var mı? (OCR gereksiz) */
    fun pageHasText(file: File, pageIndex: Int, minChars: Int = 20): Boolean = load(file).use { doc ->
        val st = com.tom_roush.pdfbox.text.PDFTextStripper()
        st.startPage = pageIndex + 1
        st.endPage = pageIndex + 1
        st.getText(doc).count { !it.isWhitespace() } >= minChars
    }

    /** Seçilebilir metni olan sayfaların sırası (0'dan). */
    fun pagesWithText(file: File, minChars: Int = 20): Set<Int> = load(file).use { doc ->
        val st = com.tom_roush.pdfbox.text.PDFTextStripper()
        (0 until doc.numberOfPages).filter { i ->
            st.startPage = i + 1
            st.endPage = i + 1
            try { st.getText(doc).count { !it.isWhitespace() } >= minChars } catch (_: Exception) { false }
        }.toSet()
    }

    /** Görünen sayfa boyutu (döndürme uygulanmış), punto. */
    fun visibleSizes(file: File): List<Pair<Float, Float>> = load(file).use { doc ->
        doc.pages.map { p ->
            val b = p.cropBox
            if (norm(p.rotation) % 180 == 90) b.height to b.width else b.width to b.height
        }
    }

    /**
     * Taranmış sayfalara görünmez (seçilebilir/aranabilir) metin katmanı ekler.
     * [lines]: sayfa sırası → satırlar.
     */
    fun addTextLayer(src: File, out: File, lines: Map<Int, List<OcrLine>>, fontData: () -> InputStream) {
        load(src).use { doc ->
            val font = fontData().use { PDType0Font.load(doc, it) }
            doc.pages.forEachIndexed { i, page ->
                val list = lines[i].orEmpty().filter { it.text.isNotBlank() }
                if (list.isEmpty()) return@forEachIndexed
                drawUpright(doc, page) { cs, _, h ->
                    cs.setRenderingMode(com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode.NEITHER)
                    for (ln in list) {
                        val text = ln.text.filter { ch -> ch >= ' ' }
                        val boxW = (ln.right - ln.left).coerceAtLeast(1f)
                        val boxH = (ln.bottom - ln.top).coerceAtLeast(1f)
                        val size = boxH * 0.85f
                        val unit = try { font.getStringWidth(text) / 1000f } catch (_: Exception) { continue }
                        if (unit <= 0f) continue
                        val natural = unit * size
                        cs.beginText()
                        cs.setFont(font, size)
                        cs.setHorizontalScaling((boxW / natural * 100f).coerceIn(10f, 1000f))
                        cs.newLineAtOffset(ln.left, h - ln.bottom + boxH * 0.2f)
                        try { cs.showText(text) } catch (_: Exception) {}
                        cs.endText()
                    }
                }
            }
            doc.save(out)
        }
    }

    /** PDF'teki tüm seçilebilir metin (sayfa ayraçlarıyla). */
    fun extractText(file: File): String = load(file).use { doc ->
        val st = com.tom_roush.pdfbox.text.PDFTextStripper()
        st.pageEnd = "\n\n"
        st.getText(doc)
    }

    /** Sayfa sayfa seçilebilir metin; paragraf aralarında boş satır. */
    fun extractPages(file: File): List<String> = load(file).use { doc ->
        val st = com.tom_roush.pdfbox.text.PDFTextStripper()
        st.paragraphStart = "\n"
        st.dropThreshold = 3.5f // varsayılan 2.5, 1,5 satır aralıklı mektupta her satırı paragraf sayıyor
        (1..doc.numberOfPages).map { n ->
            st.startPage = n
            st.endPage = n
            try { st.getText(doc) } catch (_: Exception) { "" }
        }
    }

    /** PDF'i açılış şifresiyle korur (AES-128). */
    fun encrypt(src: File, out: File, userPassword: String, currentPassword: String? = null) {
        require(userPassword.length >= 4) { "Şifre en az 4 karakter olmalı" }
        load(src, currentPassword).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            val policy = StandardProtectionPolicy(userPassword, userPassword, AccessPermission())
            policy.encryptionKeyLength = 128
            doc.protect(policy)
            doc.save(out)
        }
    }

    /** Şifreyi kaldırır (doğru şifre gerekir). */
    fun decrypt(src: File, out: File, password: String) {
        load(src, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            doc.save(out)
        }
    }
}
