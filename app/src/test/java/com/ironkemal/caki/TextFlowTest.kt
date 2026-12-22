package com.ironkemal.caki

import com.ironkemal.caki.translate.TextFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextFlowTest {
    private val letter = """
        Stadt Musterhausen
        Rathausplatz 1
        12345 Musterhausen

        Sehr geehrte Damen und Herren,
        hiermit teilen wir Ihnen mit, dass Ihr Antrag nach der geltenden Verord-
        nung geprüft wurde und dass weitere Unterlagen bis spätestens zum
        15. Januar bei uns eingereicht werden müssen.
        - Kopie des Ausweises
        - Mietvertrag
    """.trimIndent()

    @Test
    fun joinsWrappedLinesAndKeepsShortOnes() {
        assertEquals(
            listOf(
                "Stadt Musterhausen", "Rathausplatz 1", "12345 Musterhausen", "Sehr geehrte Damen und Herren,",
                "hiermit teilen wir Ihnen mit, dass Ihr Antrag nach der geltenden Verordnung geprüft wurde und dass " +
                    "weitere Unterlagen bis spätestens zum 15. Januar bei uns eingereicht werden müssen.",
                "- Kopie des Ausweises", "- Mietvertrag",
            ),
            TextFlow.paragraphs(letter, reflow = true),
        )
    }

    @Test
    fun hyphenatedWordJoinsAcrossGap() =
        assertEquals(listOf("nach der Verordnung geprüft"), TextFlow.paragraphs("nach der Verord-\n\nnung geprüft", reflow = true))

    @Test
    fun wordParagraphsStayAsTheyAre() =
        assertEquals(listOf("Bir", "İki"), TextFlow.paragraphs("Bir\n\n  İki \n", reflow = false))

    @Test
    fun leavesNumbersAndAddressesAlone() {
        for (s in listOf("123,45 €", "DE89 3704 0044 0532 0130 00", "IBAN: DE89370400440532013000", "info@example.com", "www.example.com", "—"))
            assertFalse(s, TextFlow.isTranslatable(s))
        assertTrue(TextFlow.isTranslatable("Betrag: 123,45 €"))
    }

    @Test
    fun chunksLoseNothing() {
        val s = (1..60).joinToString(" ") { "Das ist der Satz Nummer $it." }
        val parts = TextFlow.chunks(s, 200)
        assertTrue(parts.size > 1 && parts.all { it.length <= 200 })
        assertEquals(s, parts.joinToString(" "))
    }
}
