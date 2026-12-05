package com.ironkemal.caki.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.ironkemal.caki.AppInfo
import com.ironkemal.caki.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Marka renkleri (infinitymade.de ile aynı) */
private val Navy = Color(0xFF070B1F)
private val Indigo = Color(0xFF1A2B78)
private val brandBackground = Brush.linearGradient(listOf(Indigo, Navy))

/**
 * InfinityMade yazı logosu: "Infinity" + şerit işareti + "ade" — sitedeki lockup ile aynı oranlar
 * (işaret 1.9em × 1.347em, solda 0.1em boşluk).
 */
@Composable
fun InfinityMadeLockup(
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 22.sp,
    color: Color = Color.White,
) {
    val density = LocalDensity.current
    val markW = with(density) { (fontSize * 1.9f).toDp() }
    val markH = with(density) { (fontSize * 1.347f).toDp() }
    val gapStart = with(density) { (fontSize * 0.1f).toDp() }
    val gapEnd = with(density) { (fontSize * 0.02f).toDp() }
    Row(
        modifier.clearAndSetSemantics { contentDescription = AppInfo.COMPANY },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Infinity", color = color, fontSize = fontSize, fontWeight = FontWeight.Normal, letterSpacing = (-0.025).em, maxLines = 1)
        Image(
            painterResource(R.drawable.ic_infinitymade_mark),
            contentDescription = null,
            modifier = Modifier.padding(start = gapStart, end = gapEnd).size(markW, markH),
        )
        Text("ade", color = color, fontSize = fontSize, fontWeight = FontWeight.Bold, letterSpacing = (-0.025).em, maxLines = 1)
    }
}

/** Uygulama simgesi (uyarlanabilir simgenin ön ve arka katmanı, görünen orta bölge) */
@Composable
fun AppIcon(size: Dp, modifier: Modifier = Modifier) {
    // Uyarlanabilir simgede 108 birimin ortadaki 72'si görünür → katmanlar 1.5 kat çizilip kırpılır.
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.28f)), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.ic_launcher_bg), null, Modifier.requiredSize(size * 1.5f), contentScale = ContentScale.FillBounds)
        Image(painterResource(R.drawable.ic_launcher_fg), null, Modifier.requiredSize(size * 1.5f), contentScale = ContentScale.FillBounds)
    }
}

/** Açılış ekranı: uygulama simgesi + ad, altta "InfinityMade" imzası. Dokununca geçilir. */
@Composable
fun BrandSplash(onDone: () -> Unit) {
    val appear = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }

    // Koyu zemin üzerinde durum çubuğu simgeleri açık renk olsun; açılış bitince eski haline dön.
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val ctl = window?.let { WindowCompat.getInsetsController(it, view) }
        val light = ctl?.isAppearanceLightStatusBars
        ctl?.isAppearanceLightStatusBars = false
        ctl?.isAppearanceLightNavigationBars = false
        onDispose {
            if (ctl != null && light != null) {
                ctl.isAppearanceLightStatusBars = light
                ctl.isAppearanceLightNavigationBars = light
            }
        }
    }

    LaunchedEffect(Unit) {
        launch { appear.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
        delay(1400)
        fade.animateTo(0f, tween(350))
        onDone()
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fade.value }
            .background(brandBackground)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDone() },
    ) {
        Column(
            Modifier.align(Alignment.Center).graphicsLayer {
                alpha = appear.value
                val s = 0.88f + 0.12f * appear.value
                scaleX = s; scaleY = s
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppIcon(112.dp)
            Spacer(Modifier.height(20.dp))
            Text(AppInfo.NAME, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.01).em)
            Spacer(Modifier.height(6.dp))
            Text("Tüm dosyalarınız tek uygulamada", color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 40.dp)
                .graphicsLayer { alpha = appear.value; translationY = (1f - appear.value) * 24f },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("bir", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, letterSpacing = 0.2.em)
            Spacer(Modifier.height(4.dp))
            InfinityMadeLockup(fontSize = 22.sp)
            Spacer(Modifier.height(2.dp))
            Text("ürünüdür", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, letterSpacing = 0.2.em)
        }
    }
}

/** "Hakkında" penceresi: uygulama bilgisi + InfinityMade tanıtım kartı */
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val version = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppIcon(72.dp)
                Spacer(Modifier.height(12.dp))
                Text(AppInfo.NAME, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                if (version.isNotEmpty()) {
                    Text("Sürüm $version", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Reklamsız dosya açıcı: PDF (form, not, imza), Word, Excel/CSV, metin, resim, video/ses ve ZIP.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                CompanyCard()
            }
        },
    )
}

@Composable
private fun CompanyCard() {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(brandBackground).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("GELİŞTİREN", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp, letterSpacing = 0.18.em)
        Spacer(Modifier.height(8.dp))
        InfinityMadeLockup(fontSize = 24.sp)
        Spacer(Modifier.height(10.dp))
        Text(AppInfo.COMPANY_TAGLINE, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, textAlign = TextAlign.Center)
        Text(AppInfo.COMPANY_PLACE, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(AppInfo.COMPANY_URL))) },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Indigo),
            ) { Text(AppInfo.COMPANY_SITE) }
            OutlinedButton(
                onClick = {
                    open(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${AppInfo.COMPANY_MAIL}"))
                        .putExtra(Intent.EXTRA_SUBJECT, AppInfo.NAME))
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
            ) { Text("E-posta") }
        }
    }
}

private fun open(ctx: Context, intent: Intent) {
    try {
        ctx.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        toast(ctx, "Bunu açacak uygulama bulunamadı")
    }
}
