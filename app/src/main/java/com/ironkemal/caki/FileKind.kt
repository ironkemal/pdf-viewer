package com.ironkemal.caki

/** Uygulamanın gösterebildiği dosya aileleri. */
enum class FileKind(val label: String) {
    PDF("PDF"),
    WORD("Word belgesi"),
    SHEET("Tablo"),
    SLIDES("Sunum"),
    TEXT("Metin"),
    HTML("Web sayfası"),
    IMAGE("Resim"),
    VIDEO("Video"),
    AUDIO("Ses"),
    ARCHIVE("Arşiv"),
    OTHER("Dosya");

    /** Uygulama içinde görüntülenebilir mi (değilse başka uygulamaya yönlendirilir). */
    val viewable: Boolean get() = this != SLIDES && this != OTHER

    companion object {
        private val text = setOf(
            "txt", "log", "md", "markdown", "json", "xml", "yml", "yaml", "ini", "cfg", "conf",
            "properties", "kt", "kts", "java", "js", "mjs", "ts", "py", "c", "h", "cpp", "hpp", "cs",
            "go", "rs", "rb", "php", "sh", "bat", "ps1", "sql", "gradle", "toml", "srt", "vtt",
            "vcf", "ics", "tex", "css", "rtf", "eml", "nfo", "gpx", "kml"
        )
        private val images = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "ico", "wbmp")
        private val video = setOf("mp4", "m4v", "3gp", "3g2", "mkv", "webm", "mov", "avi", "ts", "mpg", "mpeg")
        private val audio = setOf("mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "flac", "amr", "mid", "midi", "wma")

        fun extensionOf(name: String): String =
            name.substringAfterLast('/', name).substringAfterLast('.', "").lowercase()

        fun detect(name: String, mime: String?): FileKind {
            val m = mime?.lowercase()?.substringBefore(';')?.trim().orEmpty()
            when (extensionOf(name)) {
                "pdf" -> return PDF
                "docx", "docm", "dotx", "dotm" -> return WORD
                "xlsx", "xlsm", "xls", "xlsb", "ods", "csv", "tsv", "numbers" -> return SHEET
                "doc", "odt", "pages", "wps" -> return OTHER
                "ppt", "pptx", "pps", "ppsx", "odp", "key" -> return SLIDES
                "html", "htm", "xhtml", "svg", "mht", "mhtml" -> return HTML
                "zip", "jar", "apk", "cbz", "epub" -> return ARCHIVE
                in images -> return IMAGE
                in video -> if (m.startsWith("text/")) return TEXT else return VIDEO
                in audio -> return AUDIO
                in text -> return TEXT
            }
            return when {
                m == "application/pdf" -> PDF
                m == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> WORD
                m == "application/vnd.ms-excel" ||
                    m == "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" ||
                    m == "application/vnd.oasis.opendocument.spreadsheet" ||
                    m == "text/csv" || m == "text/comma-separated-values" -> SHEET
                m.contains("presentation") || m.contains("powerpoint") -> SLIDES
                m == "text/html" || m == "image/svg+xml" -> HTML
                m == "application/zip" || m == "application/x-zip-compressed" -> ARCHIVE
                m.startsWith("image/") -> IMAGE
                m.startsWith("video/") -> VIDEO
                m.startsWith("audio/") -> AUDIO
                m.startsWith("text/") || m == "application/json" || m == "application/xml" ||
                    m == "application/javascript" -> TEXT
                else -> OTHER
            }
        }

        /** MimeTypeMap'in bilmediği yaygın uzantılar için yedek. */
        fun fallbackMime(name: String): String? = when (extensionOf(name)) {
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "doc" -> "application/msword"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "xls" -> "application/vnd.ms-excel"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "ppt" -> "application/vnd.ms-powerpoint"
            "odt" -> "application/vnd.oasis.opendocument.text"
            "ods" -> "application/vnd.oasis.opendocument.spreadsheet"
            "csv" -> "text/csv"
            "txt", "log", "md" -> "text/plain"
            "json" -> "application/json"
            "html", "htm" -> "text/html"
            "svg" -> "image/svg+xml"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "heic" -> "image/heic"
            "mp4" -> "video/mp4"
            "mp3" -> "audio/mpeg"
            "zip" -> "application/zip"
            "apk" -> "application/vnd.android.package-archive"
            else -> null
        }
    }
}
