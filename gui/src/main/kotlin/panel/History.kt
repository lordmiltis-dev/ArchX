package archx.gui.panel

import androidx.compose.runtime.mutableStateListOf

/** Alles, was sich zurücknehmen lässt. Sortiert, damit es auf die Reihenfolge beim Anlegen nicht ankommt. */
data class ShowState(
    val groups: List<FixtureGroup>, val presets: List<Preset>, val lists: List<Cuelist>, val macros: List<Macro>,
    val spots: Map<Int, Spot>, val corners: List<MorphCorner?>, val midi: Map<MidiKey, ControlTarget>, val programmer: Map<Channel, Look>,
)

/**
 * Verlauf für Rückgängig und Wiederholen über die ganze Show, samt Programmer. Der Patch hat seinen eigenen ([PatchService]).
 *
 * Niemand muss hier etwas anmelden: [note] vergleicht den Stand mit dem letzten bekannten und legt einen Schritt an, wenn er sich
 * geändert hat. Ein Zug an einem Regler ist ein Schritt. Laufende Cues, Grand Master und Tempo gehören nicht dazu.
 */
class History(
    private val groups: GroupStore, private val presets: PresetStore, private val cues: CueStore, private val macros: MacroStore,
    private val stage: StageStore, private val morph: MorphPad, private val control: ControlHub, private val programmer: Programmer, private val gm: GrandMaster,
    private val fixtures: () -> Set<Int>, private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    /** [drag]: was sich beim Ziehen bewegt, null bei allem anderen. */
    private class Step(val before: ShowState, val after: ShowState, val drag: Set<Any>?, val at: Long)

    private val undo = mutableStateListOf<Step>()
    private val redo = mutableStateListOf<Step>()
    private var now = capture()

    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()

    /** Kennzeichen des letzten Schritts, siehe [isLast]. */
    val mark: Any? get() = undo.lastOrNull()?.after

    fun isLast(m: Any?): Boolean { note(); return m != null && undo.lastOrNull()?.after === m }

    /** Ändert sich mit jeder Änderung, die [note] sehen will, zum Beobachten. */
    fun probe(): Any = listOf(groups.groups.toList(), presets.presets.toList(), cues.lists.toList(), macros.macros.toList(), stage.placed.toMap(), morph.corners.toList(), control.map.toMap(), programmer.edits)

    private fun capture() = ShowState(
        groups.groups.sortedBy { it.slot }, presets.presets.sortedWith(compareBy({ it.group }, { it.slot })), cues.lists.sortedBy { it.slot }, macros.macros.sortedBy { it.slot },
        stage.placed.toMap(), morph.corners.toList(), control.map.toMap(), programmer.looks(),
    )

    /** Hat sich etwas geändert, wird daraus ein Schritt. */
    fun note() {
        val next = capture()
        // der wandernde Morph-Punkt bewegt den Programmer von selbst, das ist keine Handlung
        val prev = if (morph.drifting) now.copy(programmer = next.programmer) else now
        now = next
        if (next == prev) return
        val top = undo.lastOrNull()
        val t = clock()
        val drag = dragged(prev, next)
        val old = top?.drag
        redo.clear()
        if (drag != null && old != null && t - top.at < DRAG_MS && steady(prev, next) && (old.containsAll(drag) || drag.containsAll(old))) undo[undo.lastIndex] = Step(top.before, next, old + drag, t)
        else { undo += Step(prev, next, drag, t); if (undo.size > MAX) undo.removeAt(0) }
    }

    /** Der jetzige Stand gilt, ohne Schritt: nach einer Änderung, die niemand am Pult gemacht hat. */
    fun rebase() { now = capture() }

    /** Andere Show, der Verlauf gehört nicht zu ihr. */
    fun reset() { undo.clear(); redo.clear(); rebase() }

    /** Nimmt den letzten Schritt zurück und sagt, was es war. Null, wenn es nichts gibt. */
    fun undo(): String? { note(); return shift(undo, redo) { it.after to it.before } }

    fun redo(): String? { note(); return shift(redo, undo) { it.before to it.after } }

    private fun shift(from: MutableList<Step>, to: MutableList<Step>, way: (Step) -> Pair<ShowState, ShowState>): String? {
        val s = from.removeLastOrNull() ?: return null
        val (a, b) = way(s)
        apply(a, b)
        // danach beginnt auch derselbe Regler einen neuen Schritt
        to += Step(s.before, s.after, null, 0)
        rebase()
        return describe(s.before, s.after)
    }

    /** Nur die Teile, die sich unterscheiden, der Rest bleibt unberührt. */
    private fun apply(a: ShowState, b: ShowState) {
        if (a.groups != b.groups) {
            groups.groups.clear(); groups.groups += b.groups
            // Gruppen-Master hängen am Namen
            for (g in b.groups) a.groups.firstOrNull { it.slot == g.slot && it.name != g.name }?.let { old -> if (b.groups.none { it.name == old.name } && a.groups.none { it.name == g.name }) gm.renamed(old.name, g.name) }
            groups.retain(fixtures())
        }
        if (a.presets != b.presets) { presets.presets.clear(); presets.presets += b.presets }
        // Ids bleiben, laufende Listen laufen also weiter
        if (a.lists != b.lists) { cues.lists.clear(); cues.lists += b.lists }
        if (a.macros != b.macros) { macros.macros.clear(); macros.macros += b.macros }
        if (a.spots != b.spots) { stage.placed.clear(); stage.placed.putAll(b.spots) }
        if (a.corners != b.corners) for (i in b.corners.indices) morph.corners[i] = b.corners[i]
        if (a.midi != b.midi) { control.map.clear(); control.map.putAll(b.midi) }
        for (k in changed(a.programmer, b.programmer)) b.programmer[k]?.let { programmer.load(mapOf(k to it)) } ?: programmer.release(listOf(k.first), listOf(k.second))
    }

    private fun <K> changed(a: Map<K, *>, b: Map<K, *>): Set<K> = (a.keys + b.keys).filterTo(LinkedHashSet()) { a[it] != b[it] }

    private fun dragged(a: ShowState, b: ShowState): Set<Any>? = when {
        a.copy(programmer = b.programmer) == b -> changed(a.programmer, b.programmer).takeIf { s -> s.all { k -> b.programmer[k]?.let { it.ref == null && it.fx == a.programmer[k]?.fx } == true } }
        a.copy(spots = b.spots) == b -> changed(a.spots, b.spots).takeIf { s -> s.all { it in b.spots } }
        else -> null
    }

    /** Beim Ziehen kommt nach dem ersten Bild nichts mehr dazu und nichts weg. */
    private fun steady(a: ShowState, b: ShowState) = a.programmer.keys == b.programmer.keys && a.spots.keys == b.spots.keys

    companion object {
        private const val MAX = 100
        private const val DRAG_MS = 700

        fun describe(a: ShowState, b: ShowState): String {
            fun <T : Any> part(one: String, many: String, x: List<T>, y: List<T>, key: (T) -> Any, name: (T) -> String): String? {
                val before = x.associateBy(key)
                val after = y.associateBy(key)
                val all = (before.keys + after.keys).filter { before[it] != after[it] }
                val k = all.singleOrNull() ?: return if (all.isEmpty()) null else "${all.size} $many geändert"
                val old = before[k]
                val new = after[k]
                return "$one „${name(new ?: old!!)}“ " + if (new == null) "gelöscht" else if (old == null) "angelegt" else "geändert"
            }
            val parts = listOfNotNull(
                part("Gruppe", "Gruppen", a.groups, b.groups, { it.slot }) { it.name },
                part("Preset", "Presets", a.presets, b.presets, { PresetRef(it.group, it.slot) }) { it.name },
                part("Cuelist", "Cuelists", a.lists, b.lists, { it.id }) { it.name },
                part("Makro", "Makros", a.macros, b.macros, { it.slot }) { it.name },
                if (a.spots != b.spots) "Bühne" else null, if (a.corners != b.corners) "Morph-Ecken" else null, if (a.midi != b.midi) "MIDI-Zuordnung" else null,
                if (a.programmer == b.programmer) null else if (b.programmer.isEmpty()) "Programmer geleert" else "Werte im Programmer",
            )
            return parts.firstOrNull().orEmpty() + if (parts.size > 1) " und mehr" else ""
        }
    }
}
