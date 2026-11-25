package com.ironkemal.caki

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import java.io.File

/**
 * "Varsayılan uygulama" yardımcısı.
 *
 * Android, yeni kurulan bir uygulamayı "Birlikte aç" penceresinde kendiliğinden öne çıkarmaz:
 * öneriler kullanım sıklığına göre sıralanır ve daha önce "Her zaman" seçilmiş bir uygulama varsa
 * pencere hiç açılmaz. Uygulamanın kendini varsayılan yapması da yasak. Yapılabilecek olan:
 *  - Varsayılan yoksa: o türde boş bir deneme dosyası açıp sistemin seçim penceresini göstermek;
 *    kullanıcı "Infinity File → Her zaman" der ve tür kalıcı olarak bize bağlanır.
 *  - Başka uygulama varsayılansa: o uygulamanın "Varsayılan olarak aç" ayarını açıp temizletmek.
 */
object DefaultApps {
    data class FileType(val label: String, val mime: String, val ext: String)

    val types = listOf(
        FileType("PDF", "application/pdf", "pdf"),
        FileType("Word", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx"),
        FileType("Excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx"),
        FileType("Metin", "text/plain", "txt"),
        FileType("ZIP", "application/zip", "zip"),
    )

    sealed class Handler {
        /** Bu tür Infinity File ile açılıyor. */
        data object Us : Handler()
        /** Varsayılan yok: her açılışta seçim penceresi çıkıyor. */
        data object None : Handler()
        data class Other(val packageName: String, val label: String) : Handler()
    }

    private const val PROBE_DIR = "default-probe"

    private fun probeFile(context: Context, type: FileType): File =
        File(File(context.cacheDir, PROBE_DIR), "Infinity File deneme.${type.ext}")

    private fun probeIntent(context: Context, type: FileType): Intent {
        val f = probeFile(context, type)
        f.parentFile?.mkdirs()
        if (!f.exists()) f.writeBytes(ByteArray(0))
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(FileOps.providerUri(context, f), type.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    @Suppress("DEPRECATION")
    fun handler(context: Context, type: FileType): Handler {
        val pm = context.packageManager
        val intent = probeIntent(context, type)
        val resolved = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
            ?: return Handler.None
        val candidates = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.toSet()
        // Varsayılan yoksa sistemin seçim penceresi (ResolverActivity) döner; o aday listesinde yoktur.
        if (resolved.packageName !in candidates) return Handler.None
        if (resolved.packageName == context.packageName) return Handler.Us
        val label = try {
            pm.getApplicationLabel(pm.getApplicationInfo(resolved.packageName, 0)).toString()
        } catch (_: Exception) {
            resolved.packageName
        }
        return Handler.Other(resolved.packageName, label)
    }

    fun isDefaultFor(context: Context, type: FileType) = handler(context, type) == Handler.Us

    /** Sistem seçim penceresini açar; kullanıcı "Infinity File" + "Her zaman" seçmeli. */
    fun askSystem(context: Context, type: FileType) {
        try {
            context.startActivity(probeIntent(context, type))
        } catch (e: Exception) {
            Toast.makeText(context, "Seçim penceresi açılamadı: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    /** Başka bir uygulamanın "Varsayılan olarak aç" / uygulama bilgisi ekranı. */
    fun openAppDefaults(context: Context, packageName: String) {
        val uri = Uri.parse("package:$packageName")
        val intents = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, uri))
            }
            add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
        }
        for (i in intents) {
            try {
                context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return
            } catch (_: Exception) {
            }
        }
        Toast.makeText(context, "Ayar ekranı açılamadı", Toast.LENGTH_LONG).show()
    }

    /** ViewerActivity'ye gelen deneme dosyası mı? (Görüntülenmez, yalnızca sonuç bildirilir.) */
    fun isProbe(context: Context, intent: Intent?): Boolean {
        val uri = intent?.data ?: return false
        return uri.authority == FileOps.authority(context) && PROBE_DIR in uri.pathSegments
    }

    fun onProbeOpened(context: Context, intent: Intent) {
        val type = types.firstOrNull { it.mime == intent.type } ?: types.first()
        val msg = if (isDefaultFor(context, type)) {
            "${type.label} dosyaları artık doğrudan ${AppInfo.NAME} ile açılacak ✓"
        } else {
            "${AppInfo.NAME} seçildi ama \"Her zaman\" denmedi; bir dahaki sefere yine sorulacak"
        }
        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
    }

    // İlk açılıştaki bilgilendirme kartı kapatıldı mı?
    private const val PREFS = "default-apps"

    fun bannerDismissed(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("dismissed", false)

    fun dismissBanner(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("dismissed", true).apply()
    }
}
