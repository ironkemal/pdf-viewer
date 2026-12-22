package com.ironkemal.caki.translate

/** Çeviriden önce metni hazırlar: satırlara bölünmüş yazıyı paragraflara toplar, uzunları cümlelerden böler. */
object TextFlow {
    private val bullet = Regex("^[-–—•▪◦*·]\\s+.*")
    private val numbered = Regex("^(\\d{1,2}|[a-zA-Z])[.)]\\s+.*")
    private val sentenceEnd = Regex("(?<=[.!?…])\\s+")

    /**
     * [reflow] true ise (PDF, OCR) sayfa genişliğinde kırılmış satırlar birleştirilir; adres gibi kısa
     * satırlar ayrı kalır. false ise (Word) her satır zaten bir paragraftır.
     */
    fun paragraphs(text: String, reflow: Boolean): List<String> {
        val lines = text.lines().map { it.replace(Regex("[\\s\\u00A0]+"), " ").trim() }
        if (!reflow) return lines.filter { it.isNotEmpty() }
        val lengths = lines.filter { it.isNotEmpty() }.map { it.length }.sorted()
        if (lengths.isEmpty()) return emptyList()
        val full = maxOf(30, lengths[((lengths.size - 1) * 0.85).toInt()]) * 0.7
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var prev = ""
        var gap = false
        fun flush() {
            if (cur.isNotEmpty()) out += cur.toString()
            cur.clear()
        }
        for (ln in lines) {
            if (ln.isEmpty()) { gap = true; continue }
            when {
                cur.isEmpty() -> cur.append(ln)
                isHyphenated(prev, ln) -> { cur.setLength(cur.length - 1); cur.append(ln) }
                gap || prev.length < full || bullet.matches(ln) ||
                    (numbered.matches(ln) && prev.last() in ".:;!?") -> { flush(); cur.append(ln) }
                else -> cur.append(' ').append(ln)
            }
            prev = ln
            gap = false
        }
        flush()
        return out
    }

    /** "Verord-" + "nung" → birleşir; "Ein-" + "und Ausgang" birleşmez. */
    private fun isHyphenated(prev: String, next: String): Boolean {
        if (prev.length < 2) return false
        if (prev.last() == '\u00AD') return true
        return prev.last() == '-' && prev[prev.length - 2].isLetter() && next.first().isLowerCase() &&
            next.substringBefore(' ') !in setOf("und", "oder", "bzw.", "and", "or")
    }

    /** Sayı, IBAN, e-posta, web adresi gibi satırlar olduğu gibi kalır (çevrilirse bozulur). */
    fun isTranslatable(s: String): Boolean = s.split(' ').any { w ->
        '@' !in w && "://" !in w && !w.startsWith("www.", true) && w.none { it.isDigit() } && w.count { it.isLetter() } >= 2
    } && !iban.matches(s)

    private val iban = Regex("^(IBAN:?\\s*)?[A-Z]{2}\\d{2}[\\dA-Z ]{10,}$")

    /** Uzun paragrafı cümle sonlarından, en çok [max] harflik parçalara böler. */
    fun chunks(s: String, max: Int = 800): List<String> {
        if (s.length <= max) return listOf(s)
        val out = ArrayList<String>()
        val cur = StringBuilder()
        for (part in s.split(sentenceEnd)) {
            if (cur.isNotEmpty() && cur.length + part.length + 1 > max) { out += cur.toString(); cur.clear() }
            if (cur.isNotEmpty()) cur.append(' ')
            cur.append(part)
        }
        if (cur.isNotEmpty()) out += cur.toString()
        return out
    }
}
