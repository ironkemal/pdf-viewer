package com.ironkemal.caki.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Apple tarzı sade tema (bkz. skills/premium-arayuz): tek vurgu rengi, gruplu arka plan + beyaz kartlar,
 * neredeyse gölgesiz yüzeyler. Material You dinamik rengi bilinçli olarak kapalı.
 */
@Immutable
data class AppColors(
    val groupedBackground: Color,
    val card: Color,
    val card2: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val separator: Color,
    val fill: Color,
    val accent: Color,
    val destructive: Color,
    val star: Color,
    val dark: Boolean,
)

private val LightApp = AppColors(
    groupedBackground = Color(0xFFF2F2F7),
    card = Color.White,
    card2 = Color(0xFFF2F2F7),
    label = Color.Black,
    secondaryLabel = Color(0x993C3C43),
    tertiaryLabel = Color(0x4D3C3C43),
    separator = Color(0x2E3C3C43),
    fill = Color(0x1F767680),
    accent = Color(0xFF007AFF),
    destructive = Color(0xFFFF3B30),
    star = Color(0xFFFF9500),
    dark = false,
)

private val DarkApp = AppColors(
    groupedBackground = Color.Black,
    card = Color(0xFF1C1C1E),
    card2 = Color(0xFF2C2C2E),
    label = Color.White,
    secondaryLabel = Color(0x99EBEBF5),
    tertiaryLabel = Color(0x4DEBEBF5),
    separator = Color(0x66545458),
    fill = Color(0x3D767680),
    accent = Color(0xFF0A84FF),
    destructive = Color(0xFFFF453A),
    star = Color(0xFFFF9F0A),
    dark = true,
)

val LocalAppColors = staticCompositionLocalOf { LightApp }

/** Ekran kodunda `App.colors.card` gibi kullanılır. */
object App {
    val colors: AppColors
        @Composable @ReadOnlyComposable get() = LocalAppColors.current
}

private fun schemeFor(c: AppColors) = if (c.dark) darkColorScheme(
    primary = c.accent, onPrimary = Color.White,
    primaryContainer = Color(0xFF0A3A70), onPrimaryContainer = Color.White,
    secondary = c.accent, onSecondary = Color.White,
    secondaryContainer = Color(0xFF203A5C), onSecondaryContainer = Color.White,
    tertiary = c.star,
    background = c.groupedBackground, onBackground = c.label,
    surface = c.groupedBackground, onSurface = c.label,
    surfaceVariant = c.card2, onSurfaceVariant = c.secondaryLabel,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = c.card, surfaceContainer = c.card,
    surfaceContainerHigh = c.card2, surfaceContainerHighest = Color(0xFF3A3A3C),
    outline = c.separator, outlineVariant = c.separator,
    error = c.destructive, onError = Color.White,
    errorContainer = Color(0xFF5C1A16), onErrorContainer = Color.White,
) else lightColorScheme(
    primary = c.accent, onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E8FF), onPrimaryContainer = Color(0xFF00305F),
    secondary = c.accent, onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EEFF), onSecondaryContainer = Color(0xFF00305F),
    tertiary = c.star,
    background = c.groupedBackground, onBackground = c.label,
    surface = c.groupedBackground, onSurface = c.label,
    surfaceVariant = c.card2, onSurfaceVariant = Color(0xFF6C6C70),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE5E5EA),
    outline = Color(0xFFC6C6C8), outlineVariant = Color(0xFFE5E5EA),
    error = c.destructive, onError = Color.White,
    errorContainer = Color(0xFFFFE5E3), onErrorContainer = Color(0xFF5C1A16),
)

private fun appTypography(): Typography {
    val base = Typography()
    fun t(size: Int, weight: FontWeight, line: Int, spacing: Double = 0.0) = TextStyle(
        fontSize = size.sp, fontWeight = weight, lineHeight = line.sp, letterSpacing = spacing.sp,
    )
    return base.copy(
        displaySmall = t(34, FontWeight.Bold, 41, -0.4),
        headlineMedium = t(28, FontWeight.Bold, 34, -0.3),
        headlineSmall = t(22, FontWeight.Bold, 28, -0.2),
        titleLarge = t(20, FontWeight.SemiBold, 25, -0.2),
        titleMedium = t(17, FontWeight.SemiBold, 22, -0.2),
        titleSmall = t(15, FontWeight.SemiBold, 20, -0.1),
        bodyLarge = t(17, FontWeight.Normal, 22, -0.2),
        bodyMedium = t(15, FontWeight.Normal, 20, -0.1),
        bodySmall = t(13, FontWeight.Normal, 18),
        labelLarge = t(15, FontWeight.SemiBold, 20, -0.1),
        labelMedium = t(13, FontWeight.Medium, 18),
        labelSmall = t(11, FontWeight.Medium, 13, 0.1),
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun CakiTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) DarkApp else LightApp
    CompositionLocalProvider(LocalAppColors provides colors) {
        MaterialTheme(
            colorScheme = schemeFor(colors),
            typography = appTypography(),
            shapes = AppShapes,
            content = content,
        )
    }
}

object Fmt {
    fun size(bytes: Long): String {
        if (bytes < 0) return "?"
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale("tr"), "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale("tr"), "%.1f MB", mb)
        return String.format(Locale("tr"), "%.2f GB", mb / 1024.0)
    }

    fun date(millis: Long): String =
        if (millis <= 0) "" else SimpleDateFormat("d MMM yyyy HH:mm", Locale("tr")).format(Date(millis))
}

fun toast(context: Context, msg: String) {
    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
}
