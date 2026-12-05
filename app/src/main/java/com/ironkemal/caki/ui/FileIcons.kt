package com.ironkemal.caki.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.ironkemal.caki.FileKind

/** Apple sistem renkleri (açık tema değerleri; simge zemininde iki temada da okunur). */
object SystemColors {
    val red = Color(0xFFFF3B30)
    val orange = Color(0xFFFF9500)
    val yellow = Color(0xFFFFCC00)
    val green = Color(0xFF34C759)
    val mint = Color(0xFF00C7BE)
    val teal = Color(0xFF30B0C7)
    val blue = Color(0xFF007AFF)
    val indigo = Color(0xFF5856D6)
    val purple = Color(0xFFAF52DE)
    val pink = Color(0xFFFF2D55)
    val brown = Color(0xFFA2845E)
    val gray = Color(0xFF8E8E93)
}

@Suppress("DEPRECATION")
fun iconFor(kind: FileKind): ImageVector = when (kind) {
    FileKind.PDF -> Icons.Rounded.PictureAsPdf
    FileKind.WORD -> Icons.Rounded.Description
    FileKind.SHEET -> Icons.Rounded.TableChart
    FileKind.SLIDES -> Icons.Rounded.Slideshow
    FileKind.TEXT -> Icons.Rounded.TextFields
    FileKind.HTML -> Icons.Rounded.Code
    FileKind.IMAGE -> Icons.Rounded.Image
    FileKind.VIDEO -> Icons.Rounded.Movie
    FileKind.AUDIO -> Icons.Rounded.AudioFile
    FileKind.ARCHIVE -> Icons.Rounded.FolderZip
    FileKind.OTHER -> Icons.Rounded.InsertDriveFile
}

fun colorFor(kind: FileKind): Color = when (kind) {
    FileKind.PDF -> SystemColors.red
    FileKind.WORD -> SystemColors.blue
    FileKind.SHEET -> SystemColors.green
    FileKind.SLIDES -> SystemColors.orange
    FileKind.TEXT -> SystemColors.gray
    FileKind.HTML -> SystemColors.teal
    FileKind.IMAGE -> SystemColors.purple
    FileKind.VIDEO -> SystemColors.pink
    FileKind.AUDIO -> SystemColors.pink
    FileKind.ARCHIVE -> SystemColors.brown
    FileKind.OTHER -> SystemColors.gray
}

val folderIcon: ImageVector get() = Icons.Rounded.Folder

@Suppress("DEPRECATION")
fun iconFor(c: Category): ImageVector = when (c) {
    Category.STARRED -> Icons.Rounded.Star
    Category.DOCS -> Icons.AutoMirrored.Rounded.Article
    Category.PDF -> Icons.Rounded.PictureAsPdf
    Category.SCANS -> Icons.Rounded.DocumentScanner
    Category.WORD -> Icons.Rounded.Description
    Category.EXCEL -> Icons.Rounded.TableChart
    Category.SLIDES -> Icons.Rounded.Slideshow
    Category.IMAGES -> Icons.Rounded.Image
    Category.VIDEO -> Icons.Rounded.Movie
    Category.AUDIO -> Icons.Rounded.MusicNote
    Category.ARCHIVES -> Icons.Rounded.FolderZip
    Category.ALL -> Icons.Rounded.GridView
}

fun colorFor(c: Category): Color = when (c) {
    Category.STARRED -> SystemColors.orange
    Category.DOCS -> SystemColors.blue
    Category.PDF -> SystemColors.red
    Category.SCANS -> SystemColors.indigo
    Category.WORD -> SystemColors.blue
    Category.EXCEL -> SystemColors.green
    Category.SLIDES -> SystemColors.orange
    Category.IMAGES -> SystemColors.purple
    Category.VIDEO -> SystemColors.pink
    Category.AUDIO -> SystemColors.red
    Category.ARCHIVES -> SystemColors.brown
    Category.ALL -> SystemColors.gray
}
