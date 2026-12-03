package archx.gui.panel

import androidx.compose.runtime.mutableStateListOf

/** Fixtures, die der Nutzer auf die Fader-Fläche gelegt hat (Reihenfolge bleibt). Nur in der GUI. */
class FaderBank {
    val ids = mutableStateListOf<Int>()

    fun add(new: Collection<Int>) { new.sorted().filter { it !in ids }.forEach { ids.add(it) } }
    fun remove(old: Collection<Int>) { ids.removeAll(old.toSet()) }
    fun clear() = ids.clear()
    fun retain(valid: Set<Int>) { ids.retainAll(valid) }
}
