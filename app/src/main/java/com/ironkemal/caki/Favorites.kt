package com.ironkemal.caki

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * Yıldızlı dosyalar. Anahtar: dosya yolu biliniyorsa yol, değilse content:// adresi.
 * Compose durumu olarak tutulur; listeler yıldız değişince kendiliğinden yenilenir.
 */
object Favorites {
    private const val PREFS = "favorites"
    private const val KEY = "keys"

    val keys = mutableStateOf<Set<String>>(emptySet())
    private var loaded = false

    fun keyOf(doc: Doc): String = doc.file?.absolutePath ?: doc.uri.toString()

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        keys.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY, emptySet())?.toSet() ?: emptySet()
        loaded = true
    }

    private fun save(context: Context, set: Set<String>) {
        keys.value = set
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(KEY, set).apply()
    }

    fun isStarred(key: String) = key in keys.value

    @Synchronized
    fun toggle(context: Context, key: String) {
        load(context)
        save(context, if (key in keys.value) keys.value - key else keys.value + key)
    }

    /** Yeniden adlandırmada yıldız yeni ada taşınır. */
    @Synchronized
    fun move(context: Context, oldKey: String, newKey: String) {
        load(context)
        if (oldKey in keys.value) save(context, keys.value - oldKey + newKey)
    }

    @Synchronized
    fun remove(context: Context, key: String) {
        load(context)
        if (key in keys.value) save(context, keys.value - key)
    }
}
