package com.ironkemal.caki.translate

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.text.Collator
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Cihaz içinde çeviri (Google ML Kit). Metin telefondan çıkmaz; yalnız dil paketleri bir kez iner. */
object Translate {
    private val tr = Locale("tr")
    private const val PREFS = "translate"

    /** Dil kodları: sık kullanılanlar önce, gerisi Türkçe adına göre. */
    val languages: List<String> by lazy {
        val first = listOf("tr", "de", "en", "ar", "ru", "uk", "fr", "es", "it", "nl", "pl")
        val all = TranslateLanguage.getAllLanguages()
        val collator = Collator.getInstance(tr)
        first.filter { it in all } + (all - first.toSet()).sortedWith { a, b -> collator.compare(name(a), name(b)) }
    }

    fun name(code: String): String =
        Locale.forLanguageTag(code).getDisplayLanguage(tr).replaceFirstChar { it.titlecase(tr) }

    fun savedTarget(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("target", null)?.takeIf { it in languages } ?: "tr"

    fun saveTarget(context: Context, code: String) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("target", code).apply()

    /** Metnin dili; anlaşılamadıysa ya da çeviri desteklemiyorsa null. */
    suspend fun detect(sample: String): String? {
        val client = LanguageIdentification.getClient()
        return try {
            TranslateLanguage.fromLanguageTag(client.identifyLanguage(sample).await())
        } finally {
            client.close()
        }
    }

    private fun model(code: String) = TranslateRemoteModel.Builder(code).build()

    /** İnmesi gereken dil paketleri. İngilizce uygulamayla birlikte gelir. */
    suspend fun missing(vararg codes: String): List<String> {
        val manager = RemoteModelManager.getInstance()
        return codes.distinct().filter { it != "en" && !manager.isModelDownloaded(model(it)).await() }
    }

    suspend fun download(context: Context, code: String) {
        if (!online(context)) throw IllegalStateException("İnternet bağlantısı yok. Dil paketi bir kez indirilmeli.")
        withTimeoutOrNull(10 * 60_000L) {
            RemoteModelManager.getInstance().download(model(code), DownloadConditions.Builder().build()).await()
            true
        } ?: throw IllegalStateException("İndirme çok uzun sürdü. Bağlantıyı denetleyip yeniden deneyin.")
    }

    private fun online(context: Context): Boolean = try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    } catch (_: SecurityException) {
        true
    }

    fun open(source: String, target: String): Translator = Translation.getClient(
        TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build()
    )

    suspend fun text(translator: Translator, paragraph: String): String {
        if (!TextFlow.isTranslatable(paragraph)) return paragraph
        return TextFlow.chunks(paragraph).map { translator.translate(it).await() }.joinToString(" ")
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnCompleteListener { t ->
            if (!c.isActive) return@addOnCompleteListener
            val e = t.exception
            when {
                t.isCanceled -> c.cancel()
                e != null -> c.resumeWithException(e)
                else -> c.resume(t.result)
            }
        }
    }
}
