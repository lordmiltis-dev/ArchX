package archx.gui.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

enum class DockZone { Left, Right, Top, Bottom, Center }

/** Wohin beim Loslassen: Mitte tauscht, die Ränder teilen das Zielfeld. */
fun zoneOf(r: Rect, p: Offset): DockZone {
    val nx = ((p.x - r.left) / r.width).coerceIn(0f, 1f)
    val ny = ((p.y - r.top) / r.height).coerceIn(0f, 1f)
    if (nx in 0.28f..0.72f && ny in 0.28f..0.72f) return DockZone.Center
    val d = listOf(DockZone.Left to nx, DockZone.Right to 1 - nx, DockZone.Top to ny, DockZone.Bottom to 1 - ny)
    return d.minBy { it.second }.first
}

/** Die Hälfte des Feldes, die beim Ablegen belegt wird. */
fun zoneRect(r: Rect, z: DockZone): Rect = when (z) {
    DockZone.Center -> r
    DockZone.Left -> Rect(r.topLeft, Size(r.width / 2, r.height))
    DockZone.Right -> Rect(Offset(r.left + r.width / 2, r.top), Size(r.width / 2, r.height))
    DockZone.Top -> Rect(r.topLeft, Size(r.width, r.height / 2))
    DockZone.Bottom -> Rect(Offset(r.left, r.top + r.height / 2), Size(r.width, r.height / 2))
}

/** Hält fest, wo die Felder gerade liegen und was gerade gezogen wird. */
class DockState {
    class Slot { var rect: Rect = Rect.Zero }

    private val slots = HashMap<Path, Slot>()
    var onDrop: (src: Path, dst: Path, zone: DockZone) -> Unit = { _, _, _ -> }

    var source by mutableStateOf<Path?>(null); private set
    var title by mutableStateOf(""); private set
    var pointer by mutableStateOf(Offset.Zero); private set

    fun register(path: Path, slot: Slot) { slots[path] = slot }
    fun unregister(path: Path, slot: Slot) { if (slots[path] === slot) slots.remove(path) }

    fun start(path: Path, title: String, p: Offset) { source = path; this.title = title; pointer = p }
    fun move(p: Offset) { pointer = p }
    fun cancel() { source = null }

    fun finish() {
        val t = target
        val s = source
        source = null
        if (s != null && t != null) onDrop(s, t.first, t.second)
    }

    /** Feld unter dem Zeiger samt Zone, das eigene Feld zählt nicht. */
    val target: Pair<Path, DockZone>?
        get() {
            val s = source ?: return null
            val hit = slots.entries.firstOrNull { it.key != s && it.value.rect.contains(pointer) } ?: return null
            return hit.key to zoneOf(hit.value.rect, pointer)
        }

    fun rectOf(path: Path): Rect? = slots[path]?.rect
}
