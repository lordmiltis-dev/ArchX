package archx.gui.panel

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Welche Fixtures gerade angewählt sind, in der Reihenfolge der Anwahl. Alle Module teilen sich eine Instanz. */
class SelectionModel {
    var selected: Set<Int> by mutableStateOf(emptySet())
        private set

    // Startpunkt für Shift-Klick
    private var anchor: Int? by mutableStateOf(null)

    /** Zuletzt angewählt, wird in den Pools hervorgehoben. */
    val last: Int? get() = anchor?.takeIf { it in selected }

    // Auswahl, durch die [step] gerade blättert
    private var stepping: List<Int> = emptyList()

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

    /** Tippen im Pool: nimmt dazu oder wieder heraus, Shift nimmt den ganzen Bereich dazu. */
    fun press(id: Int, order: List<Int>, shift: Boolean) {
        if (shift && anchor != null) click(id, order, ctrl = true, shift = true) else toggle(id)
    }

    /** Einzeln durch die Auswahl blättern, ohne Auswahl durch [all]. Nach dem letzten ist wieder alles gewählt. */
    fun step(by: Int, all: List<Int>) {
        val now = selected.toList()
        if (now.size != 1 || now[0] !in stepping) stepping = if (now.size > 1) now else all
        if (stepping.isEmpty()) return
        // Platz 0 ist die ganze Auswahl, danach die einzelnen Fixtures
        val at = if (now.size == 1) stepping.indexOf(now[0]) + 1 else 0
        val next = (at + by).mod(stepping.size + 1)
        if (next == 0) selected = stepping.toSet() else replace(listOf(stepping[next - 1]))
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
        if (selected.any { it !in valid }) selected = selected.filterTo(LinkedHashSet()) { it in valid }
        if (anchor !in valid) anchor = null
    }
}
