package archx.gui.panel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Welche Fixtures gerade angewählt sind. Alle Module teilen sich eine Instanz. */
class SelectionModel {
    var selected: Set<Int> by mutableStateOf(emptySet())
        private set

    // Startpunkt für Shift-Klick
    private var anchor: Int? = null

    fun replace(ids: Collection<Int>) {
        selected = ids.toSet()
        anchor = ids.lastOrNull()
    }

    fun clear() = replace(emptyList())

    fun add(ids: Collection<Int>) {
        selected = selected + ids
        anchor = ids.lastOrNull() ?: anchor
    }

    fun toggle(id: Int) {
        selected = if (id in selected) selected - id else selected + id
        anchor = id
    }

    /** Klick auf eine Fixture. [order] ist die Reihenfolge, wie sie gerade angezeigt wird. */
    fun click(id: Int, order: List<Int>, ctrl: Boolean, shift: Boolean) {
        val from = anchor?.let { order.indexOf(it) } ?: -1
        val to = order.indexOf(id)
        when {
            shift && from >= 0 && to >= 0 -> {
                val range = order.subList(minOf(from, to), maxOf(from, to) + 1)
                if (ctrl) selected = selected + range else selected = range.toSet()
            }
            ctrl -> toggle(id)
            else -> replace(listOf(id))
        }
    }

    /** Nach einer neuen Show: Ids, die es nicht mehr gibt, rauswerfen. */
    fun retain(valid: Set<Int>) {
        if (selected.any { it !in valid }) selected = selected.filterTo(HashSet()) { it in valid }
        if (anchor !in valid) anchor = null
    }
}
