package com.ironkemal.caki.viewer

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * Sesli okuma (Android TextToSpeech, Türkçe). Metin cümle cümle okunur; bir parça bitince
 * [onFinished] çağrılır (ör. sonraki sayfaya geçmek için).
 */
class ReadAloud(context: Context) {
    private val main = Handler(Looper.getMainLooper())
    var active by mutableStateOf(false)
        private set
    var paused by mutableStateOf(false)
        private set
    /** Okunan sayfa (bilgi için) */
    var label by mutableStateOf("")
    var rate by mutableStateOf(1.0f)
        private set

    private var ready = false
    private var failed: String? = null
    private var pending: (() -> Unit)? = null
    private var chunks: List<String> = emptyList()
    private var index = 0
    var onFinished: (() -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        main.post {
            if (status == TextToSpeech.SUCCESS) {
                val r = tts.setLanguage(Locale("tr", "TR"))
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.getDefault())
                }
                ready = true
                pending?.invoke(); pending = null
            } else {
                failed = "Sesli okuma motoru başlatılamadı (Ayarlar > Metin okuma çıkışı)"
                onError?.invoke(failed!!)
            }
        }
    }.apply {
        setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                main.post {
                    if (!active || paused) return@post
                    index++
                    if (index < chunks.size) speakCurrent() else onFinished?.invoke()
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                main.post { onError?.invoke("Okunamadı") }
            }
        })
    }

    private fun split(text: String): List<String> {
        val parts = ArrayList<String>()
        val sb = StringBuilder()
        for (sentence in text.replace(Regex("\\s+"), " ").split(Regex("(?<=[.!?;:])\\s"))) {
            if (sb.length + sentence.length > 350 && sb.isNotEmpty()) { parts += sb.toString(); sb.clear() }
            sb.append(sentence).append(' ')
        }
        if (sb.isNotBlank()) parts += sb.toString()
        return parts.filter { it.isNotBlank() }
    }

    private fun speakCurrent() {
        val p = Bundle()
        tts.speak(chunks[index], TextToSpeech.QUEUE_FLUSH, p, "caki-$index")
    }

    /** Okuma oturumunu başlatır (metin gelmeden önce). */
    fun begin() {
        active = true
        paused = false
    }

    /** Verilen metni baştan okur. Boşsa hemen [onFinished]. */
    fun speak(text: String) {
        failed?.let { onError?.invoke(it); return }
        active = true
        paused = false
        chunks = split(text)
        index = 0
        val go: () -> Unit = {
            if (chunks.isEmpty()) { onFinished?.invoke() } else { speakCurrent() }
        }
        if (ready) go() else pending = go
    }

    fun pause() {
        if (!active) return
        paused = true
        tts.stop()
    }

    fun resume() {
        if (!active || !paused) return
        paused = false
        if (index < chunks.size) speakCurrent() else onFinished?.invoke()
    }

    fun setSpeed(r: Float) {
        rate = r
        tts.setSpeechRate(r)
        if (active && !paused && index < chunks.size) speakCurrent()
    }

    fun stop() {
        active = false
        paused = false
        pending = null
        tts.stop()
    }

    fun shutdown() {
        stop()
        tts.shutdown()
    }
}
