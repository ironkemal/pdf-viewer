package com.ironkemal.caki

import org.junit.Assert.assertEquals
import org.junit.Test

class FileKindTest {
    @Test
    fun byExtension() {
        assertEquals(FileKind.PDF, FileKind.detect("Fatura.PDF", null))
        assertEquals(FileKind.WORD, FileKind.detect("dilekce.docx", "application/octet-stream"))
        assertEquals(FileKind.SHEET, FileKind.detect("liste.xlsx", null))
        assertEquals(FileKind.SHEET, FileKind.detect("veri.csv", "text/plain"))
        assertEquals(FileKind.IMAGE, FileKind.detect("IMG_001.jpeg", null))
        assertEquals(FileKind.TEXT, FileKind.detect("notlar.txt", null))
        assertEquals(FileKind.ARCHIVE, FileKind.detect("arsiv.zip", null))
        assertEquals(FileKind.SLIDES, FileKind.detect("sunum.pptx", null))
        assertEquals(FileKind.OTHER, FileKind.detect("eski.doc", null))
    }

    @Test
    fun byMimeWhenNoExtension() {
        assertEquals(FileKind.PDF, FileKind.detect("1234", "application/pdf"))
        assertEquals(FileKind.IMAGE, FileKind.detect("photo", "image/png"))
        assertEquals(FileKind.TEXT, FileKind.detect("x", "text/plain; charset=utf-8"))
        assertEquals(FileKind.OTHER, FileKind.detect("x", null))
    }

    @Test
    fun typescriptVsVideoTs() {
        assertEquals(FileKind.TEXT, FileKind.detect("app.ts", "text/x-typescript"))
        assertEquals(FileKind.VIDEO, FileKind.detect("film.ts", "video/mp2t"))
    }
}
