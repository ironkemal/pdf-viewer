package com.ironkemal.caki.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.ironkemal.caki.FileKind

@Suppress("DEPRECATION")
fun iconFor(kind: FileKind): ImageVector = when (kind) {
    FileKind.PDF -> Icons.Default.PictureAsPdf
    FileKind.WORD -> Icons.Default.Description
    FileKind.SHEET -> Icons.Default.TableChart
    FileKind.SLIDES -> Icons.Default.Slideshow
    FileKind.TEXT -> Icons.Default.TextFields
    FileKind.HTML -> Icons.Default.Code
    FileKind.IMAGE -> Icons.Default.Image
    FileKind.VIDEO -> Icons.Default.Movie
    FileKind.AUDIO -> Icons.Default.AudioFile
    FileKind.ARCHIVE -> Icons.Default.FolderZip
    FileKind.OTHER -> Icons.Default.InsertDriveFile
}

fun colorFor(kind: FileKind): Color = when (kind) {
    FileKind.PDF -> Color(0xFFD93025)
    FileKind.WORD -> Color(0xFF2B579A)
    FileKind.SHEET -> Color(0xFF217346)
    FileKind.SLIDES -> Color(0xFFD24726)
    FileKind.IMAGE -> Color(0xFF8E44AD)
    FileKind.VIDEO, FileKind.AUDIO -> Color(0xFFE67E22)
    FileKind.ARCHIVE -> Color(0xFF795548)
    else -> Color(0xFF607D8B)
}
