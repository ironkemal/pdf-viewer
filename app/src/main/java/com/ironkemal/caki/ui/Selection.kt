package com.ironkemal.caki.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ironkemal.caki.Doc

/**
 * Çoklu seçim: bir satıra basılı tutunca başlar; sonra dokunulan her satır seçime eklenir/çıkar.
 * Anahtar: dosya yolu (son açılanlarda kayıt adresi).
 */
class SelectionState {
    private val map = mutableStateMapOf<String, Doc>()
    /** Etkin sekmede görünen öğeler ("Tümünü seç" için). Sekmeler kendisi günceller. */
    var visible by mutableStateOf<List<Pair<String, Doc>>>(emptyList())

    val active: Boolean get() = map.isNotEmpty()
    val count: Int get() = map.size
    val docs: List<Doc> get() = map.values.toList()
    val keys: Set<String> get() = map.keys.toSet()

    fun isSelected(key: String) = key in map

    fun toggle(key: String, doc: Doc) {
        if (key in map) map.remove(key) else map[key] = doc
    }

    fun select(key: String, doc: Doc) { map[key] = doc }

    val allSelected: Boolean get() = visible.isNotEmpty() && visible.all { it.first in map }

    fun selectAll() {
        if (allSelected) map.clear() else visible.forEach { (k, d) -> map[k] = d }
    }

    fun clear() = map.clear()
}
