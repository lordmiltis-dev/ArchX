package archx.gui.ui

/**
 * Ein Layout ist nur Daten: ein Modul oder eine Teilung in zwei Hälften.
 * Der Pfad zeigt mit 0/1 in die Teilungen, leer ist die Wurzel.
 */
sealed interface Layout {
    data class Leaf(val moduleId: String) : Layout

    data class Split(
        val horizontal: Boolean,
        val first: Layout,
        val second: Layout,
        val fraction: Float = 0.5f,
    ) : Layout
}

data class WorkspaceDef(val name: String, val layout: Layout)

typealias Path = List<Int>

private fun Layout.mapAt(path: Path, f: (Layout) -> Layout?): Layout? {
    if (path.isEmpty()) return f(this)
    val s = this as? Layout.Split ?: return this
    return if (path[0] == 0) {
        val n = s.first.mapAt(path.drop(1), f) ?: return s.second
        s.copy(first = n)
    } else {
        val n = s.second.mapAt(path.drop(1), f) ?: return s.first
        s.copy(second = n)
    }
}

fun Layout.setModule(path: Path, id: String): Layout = mapAt(path) { Layout.Leaf(id) }!!

fun Layout.splitAt(path: Path, horizontal: Boolean, newId: String): Layout =
    mapAt(path) { Layout.Split(horizontal, it, Layout.Leaf(newId)) }!!

fun Layout.setFraction(path: Path, fraction: Float): Layout =
    mapAt(path) { (it as? Layout.Split)?.copy(fraction = fraction) ?: it }!!

/** Wirft das Feld raus, die Schwester rückt nach. Null, wenn die Wurzel selbst weg ist. */
fun Layout.removeAt(path: Path): Layout? = mapAt(path) { null }

fun Layout.leafAt(path: Path): Layout.Leaf? {
    var cur: Layout = this
    for (i in path) cur = (cur as? Layout.Split)?.let { if (i == 0) it.first else it.second } ?: return null
    return cur as? Layout.Leaf
}

/**
 * Verschiebt das Feld [src] zum Feld [dst]. Mitte tauscht die beiden Module,
 * an den Rändern wird [dst] geteilt und [src] dort eingefügt (und an der alten Stelle entfernt).
 */
fun Layout.moveLeaf(src: Path, dst: Path, zone: DockZone): Layout {
    if (src == dst) return this
    val a = leafAt(src) ?: return this
    val b = leafAt(dst) ?: return this
    if (zone == DockZone.Center) return setModule(src, b.moduleId).setModule(dst, a.moduleId)
    val horizontal = zone == DockZone.Left || zone == DockZone.Right
    val pair = if (zone == DockZone.Left || zone == DockZone.Top) Layout.Split(horizontal, a, b) else Layout.Split(horizontal, b, a)
    // der Pfad von src bleibt gültig, weil dst ein Blatt ist und nur durch das Paar ersetzt wird
    return mapAt(dst) { pair }!!.removeAt(src) ?: this
}

fun Layout.moduleIds(): List<String> = when (this) {
    is Layout.Leaf -> listOf(moduleId)
    is Layout.Split -> first.moduleIds() + second.moduleIds()
}

object DefaultWorkspaces {
    fun create() = listOf(
        WorkspaceDef("Fader", Layout.Leaf("faders")),
        WorkspaceDef(
            "Programmer",
            Layout.Split(
                horizontal = true,
                first = Layout.Split(false, Layout.Leaf("fixtures"), Layout.Leaf("groups"), 0.62f),
                second = Layout.Leaf("programmer"),
                fraction = 0.46f,
            ),
        ),
        WorkspaceDef("Playback", Layout.Split(false, Layout.Leaf("executors"), Layout.Leaf("faders"), 0.3f)),
        WorkspaceDef("Tabelle", Layout.Split(true, Layout.Leaf("sheet"), Layout.Leaf("programmer"), 0.62f)),
        WorkspaceDef("Master", Layout.Split(true, Layout.Leaf("master"), Layout.Split(false, Layout.Leaf("groups"), Layout.Leaf("executors")), 0.4f)),
        WorkspaceDef("Patch", Layout.Split(true, Layout.Leaf("patch"), Layout.Leaf("fixtures"), 0.55f)),
    )
}
