package archx.gui.ui.modules

import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.selected
import archx.gui.panel.Cue
import archx.gui.panel.Cuelist
import archx.gui.panel.FixtureGroup
import archx.gui.panel.Place
import archx.gui.panel.Pool
import archx.gui.panel.Programmer
import archx.gui.panel.Rgb
import archx.gui.panel.copy
import archx.gui.panel.move
import archx.gui.panel.movePreset
import archx.gui.panel.naming
import archx.gui.panel.slot
import archx.gui.ui.Verb
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.theme.Palette
import kotlin.math.pow

fun putOnFaders(ctx: ModuleContext) {
    val sel = ctx.selection.selected
    ctx.bank.add(sel)
    ctx.toasts.show("${sel.size} auf der Fader-Fläche")
}

/** Auswahl auf einen Gruppenplatz legen, ohne [slot] auf den nächsten freien. Überschreiben lässt sich zurücknehmen. */
fun saveAsGroup(ctx: ModuleContext, slot: Int = ctx.groups.freeSlot()) {
    val sel = ctx.selection.selected
    if (sel.isEmpty()) { ctx.toasts.show("Wähle zuerst Fixtures, dann den Platz", error = true); return }
    val old = ctx.groups.at(slot)
    val g = ctx.groups.save(sel, slot)
    if (old == null) ctx.toasts.show("${g.name} auf Platz $slot gespeichert")
    else undoable(ctx, "${g.name} überschrieben") { ctx.groups.at(slot)?.let { ctx.groups.setIds(it, old.ids) } }
}

fun deleteGroup(ctx: ModuleContext, g: FixtureGroup) {
    ctx.groups.remove(g)
    undoable(ctx, "${g.name} gelöscht") { if (ctx.groups.at(g.slot) == null) ctx.groups.groups += g }
}

/** Druck auf einen Gruppenplatz, im Pool wie in der Playback-Leiste: je nach Vorwahl aufnehmen, löschen oder auswählen. */
fun pressGroup(ctx: ModuleContext, slot: Int) {
    if (pressTransfer(ctx, Place(Pool.GROUP, slot))) return
    val g = ctx.groups.at(slot)
    val verb = ctx.console.verb
    when {
        verb == Verb.RECORD -> { saveAsGroup(ctx, slot); ctx.console.choose(null) }
        g == null -> ctx.toasts.show("Platz $slot ist frei. Mit Record belegst du ihn.")
        verb == Verb.DELETE -> { deleteGroup(ctx, g); ctx.console.choose(null) }
        // nochmal drücken nimmt die Gruppe wieder heraus
        ctx.selection.selected.containsAll(g.ids) -> ctx.selection.replace(ctx.selection.selected - g.ids)
        else -> ctx.selection.add(g.ids)
    }
}

fun groupEntries(ctx: ModuleContext, slot: Int): List<MenuEntry> {
    val sel = ctx.selection.selected
    val g = ctx.groups.at(slot) ?: return listOf(MenuEntry.Title("Platz $slot"), MenuEntry.Item("Auswahl hier speichern", enabled = sel.isNotEmpty()) { saveAsGroup(ctx, slot) })
    return listOf(
        MenuEntry.Title(g.name),
        MenuEntry.Item("Nur diese auswählen") { ctx.selection.replace(g.ids) },
        MenuEntry.Item("Auf Fader legen") { ctx.bank.add(g.ids); ctx.toasts.show("${g.ids.size} auf der Fader-Fläche") },
        MenuEntry.Item("Umbenennen …") { ctx.console.renameGroup = g },
        MenuEntry.Item("Mit Auswahl überschreiben", enabled = sel.isNotEmpty()) { saveAsGroup(ctx, slot) },
        *transferEntries(ctx, Place(Pool.GROUP, slot)).toTypedArray(),
        MenuEntry.Divider,
        MenuEntry.Item("Gruppe löschen", danger = true) { deleteGroup(ctx, g) },
    )
}

/** Das Rechtsklick-Menü für eine Fixture-Auswahl, überall gleich. [order] ist die sichtbare Reihenfolge. */
fun selectionEntries(ctx: ModuleContext, order: List<Int>): List<MenuEntry> {
    val sel = ctx.selection.selected
    val onBank = sel.filter { it in ctx.bank.ids }
    return buildList {
        add(MenuEntry.Title(if (sel.isEmpty()) "Keine Auswahl" else "${sel.size} gewählt"))
        add(MenuEntry.Item("Auf Fader legen", enabled = sel.isNotEmpty()) { putOnFaders(ctx) })
        if (onBank.isNotEmpty()) add(MenuEntry.Item("Von den Fadern nehmen") { ctx.bank.remove(onBank) })
        add(MenuEntry.Item("Als Gruppe speichern", enabled = sel.isNotEmpty()) { saveAsGroup(ctx) })
        add(MenuEntry.Item("Aus dem Programmer nehmen", enabled = sel.any { it in ctx.programmer.fixtures }) {
            ctx.programmer.release(sel, ctx.fixtures.filter { it.patchId in sel }.flatMapTo(HashSet()) { f -> f.attributes.map { it.name } })
        })
        add(MenuEntry.Divider)
        add(MenuEntry.Item("Alle auswählen", enabled = order.isNotEmpty()) { ctx.selection.replace(order) })
        add(MenuEntry.Item("Auswahl umkehren", enabled = order.isNotEmpty()) { ctx.selection.replace(order.filter { it !in sel }) })
        add(MenuEntry.Item("Auswahl aufheben", enabled = sel.isNotEmpty()) { ctx.selection.clear() })
    }
}

/** Patchen geht nur mit PatchService, mit echtem Master kommt der Patch von dort. */
fun noFixturesHint(ctx: ModuleContext): String =
    if (ctx.patch != null) "Lege in der Ansicht „Patch“ welche an." else "Der Master hat noch keine geschickt."

/** Lampenfarbe für den Schirm: Farbton bleibt, Helligkeit wird angehoben, weil 40 % Licht nicht wie 40 % Pixel aussehen. */
fun lampColor(c: Rgb?): Color {
    val max = if (c == null) 0f else maxOf(c.r, c.g, c.b)
    if (c == null || max <= 0f) return Palette.Track
    val gain = max.pow(0.45f) / max
    return lerp(Palette.Track, Color(c.r * gain, c.g * gain, c.b * gain), (max * 6f).coerceAtMost(1f))
}

/** Programmer als Cue aufnehmen. False, wenn es nichts aufzunehmen gibt. */
fun recordCue(ctx: ModuleContext, slot: Int, number: Float? = null): Boolean {
    val looks = ctx.programmer.looks()
    if (looks.isEmpty()) { ctx.toasts.show("Im Programmer steht nichts zum Aufnehmen", error = true); return false }
    val old = ctx.cues.at(slot)
    val (list, cue) = ctx.cues.record(slot, looks, number)
    ctx.console.cuelist = list.id
    ctx.console.groupMasters = false
    undoable(ctx, "${cue.name} in „${list.name}“ aufgenommen") { if (old == null) ctx.cues.remove(list) else ctx.cues.update(old.id) { old } }
    return true
}

/** Programmer in den laufenden Cue übernehmen. */
fun updateRunningCue(ctx: ModuleContext, list: Cuelist) {
    val cue = ctx.playback.run(list.id)?.cue
    val looks = ctx.programmer.looks()
    when {
        cue == null -> ctx.toasts.show("„${list.name}“ läuft gerade nicht", error = true)
        looks.isEmpty() -> ctx.toasts.show("Im Programmer steht nichts zum Übernehmen", error = true)
        else -> {
            val old = ctx.cues.byId(list.id) ?: return
            ctx.cues.updateCue(list.id, cue.id) { it.copy(looks = it.looks + looks) }
            undoable(ctx, "${cue.name} aktualisiert") { ctx.cues.update(old.id) { old } }
        }
    }
}

fun deleteCuelist(ctx: ModuleContext, list: Cuelist) {
    ctx.cues.remove(list)
    undoable(ctx, "${list.name} gelöscht") { if (ctx.cues.at(list.slot) == null) ctx.cues.lists += list }
}

/** Druck auf einen Cuelist-Platz, im Pool wie in der Playback-Leiste. */
fun pressCuelist(ctx: ModuleContext, slot: Int) {
    if (pressTransfer(ctx, Place(Pool.LIST, slot))) return
    val list = ctx.cues.at(slot)
    val verb = ctx.console.verb
    when {
        verb == Verb.RECORD -> { recordCue(ctx, slot); ctx.console.choose(null) }
        list == null -> ctx.toasts.show("Platz $slot ist frei. Mit Record nimmst du dort einen Cue auf.")
        verb == Verb.DELETE -> { deleteCuelist(ctx, list); ctx.console.choose(null) }
        else -> ctx.console.cuelist = list.id
    }
}

fun cuelistEntries(ctx: ModuleContext, slot: Int): List<MenuEntry> {
    val filled = ctx.programmer.size > 0
    val l = ctx.cues.at(slot) ?: return listOf(MenuEntry.Title("Platz $slot"), MenuEntry.Item("Programmer als Cue aufnehmen", enabled = filled) { recordCue(ctx, slot) })
    val run = ctx.playback.run(l.id)
    return listOf(
        MenuEntry.Title(l.name),
        MenuEntry.Item("Go") { ctx.playback.go(l.id) },
        MenuEntry.Item(if (run?.paused == true) "Weiter" else "Pause", enabled = run != null) { ctx.playback.pause(l.id) },
        MenuEntry.Item("Beenden", enabled = run != null) { ctx.playback.release(l.id) },
        MenuEntry.Divider,
        MenuEntry.Item("Nächsten Cue aufnehmen", enabled = filled) { recordCue(ctx, slot) },
        MenuEntry.Item("Laufenden Cue aktualisieren", enabled = filled && run?.cue != null) { updateRunningCue(ctx, l) },
        MenuEntry.Item("Nach dem letzten Cue von vorn", checked = l.loop) { ctx.cues.update(l.id) { it.copy(loop = !it.loop) } },
        MenuEntry.Item("Umbenennen …") { ctx.console.renameCuelist = l },
        MenuEntry.Item("Markierung ändern", hint = Palette.Marks.getOrNull(l.color)?.first ?: "keine") { ctx.cues.update(l.id) { it.copy(color = (it.color + 1).mod(Palette.Marks.size + 1)) } },
        *transferEntries(ctx, Place(Pool.LIST, slot)).toTypedArray(),
        MenuEntry.Divider,
        MenuEntry.Item("Cuelist löschen", danger = true) { deleteCuelist(ctx, l) },
    )
}

/** Name dessen, was auf [p] liegt, null bei einem freien Platz. */
fun nameAt(ctx: ModuleContext, p: Place): String? = when (p.pool) {
    Pool.GROUP -> ctx.groups.at(p.slot)?.name
    Pool.PRESET -> ctx.presets.at(p.param!!, p.slot)?.name
    Pool.LIST -> ctx.cues.at(p.slot)?.name
    Pool.MACRO -> ctx.macros.at(p.slot)?.name
}

/** Kopiert oder verschiebt von [a] nach [b] und sagt in einem Satz, was passiert ist. */
fun transfer(ctx: ModuleContext, a: Place, b: Place, move: Boolean): String {
    val name = nameAt(ctx, a).orEmpty()
    val there = nameAt(ctx, b)
    when (a.pool) {
        Pool.GROUP -> if (move) ctx.groups.move(a.slot, b.slot) else ctx.groups.copy(a.slot, b.slot)
        Pool.LIST -> if (move) ctx.cues.move(a.slot, b.slot) else ctx.cues.copy(a.slot, b.slot)
        Pool.MACRO -> if (move) ctx.macros.move(a.slot, b.slot) else ctx.macros.copy(a.slot, b.slot)
        Pool.PRESET -> if (move) movePreset(a.param!!, a.slot, b.slot, ctx.presets, ctx.cues, ctx.programmer, ctx.morph) else ctx.presets.copy(a.param!!, a.slot, b.slot)
    }
    // Makros sprechen Plätze mit Nummern an, umschreiben wäre geraten
    val stale = if (move) ctx.macros.naming(a.pool, setOf(a.slot, b.slot)) else emptyList()
    return when {
        move && there != null -> "„$name“ und „$there“ getauscht"
        move -> "„$name“ liegt jetzt auf Platz ${b.slot}"
        there != null -> "„$name“ kopiert, „$there“ überschrieben"
        else -> "„$name“ auf Platz ${b.slot} kopiert"
    } + when (stale.size) { 0 -> ""; 1 -> ". Makro „${stale[0].name}“ nennt noch die alte Nummer"; else -> ". ${stale.size} Makros nennen noch die alte Nummer" }
}

/** Druck auf einen Platz, solange Kopieren oder Verschieben vorgewählt ist. False heißt: nicht zuständig. */
fun pressTransfer(ctx: ModuleContext, p: Place): Boolean {
    val c = ctx.console
    if (c.verb != Verb.COPY && c.verb != Verb.MOVE) return false
    val from = c.source
    when {
        from == null -> if (nameAt(ctx, p) == null) ctx.toasts.show("Platz ${p.slot} ist frei. Tippe zuerst an, was du ${if (c.verb == Verb.COPY) "kopieren" else "verschieben"} willst.") else c.source = p
        from == p -> c.source = null
        !from.fits(p) -> ctx.toasts.show("Das geht nur innerhalb von ${from.param?.let { "Presets, ${it.label}" } ?: from.pool.many}", error = true)
        nameAt(ctx, from) == null -> c.choose(null)
        else -> { val move = c.verb == Verb.MOVE; c.choose(null); undoable(ctx, transfer(ctx, from, p, move)) }
    }
    return true
}

/**
 * Meldung mit Rückgängig für die eben gemachte Änderung. Kam danach noch etwas anderes, stellt [restore] nur diese eine wieder her;
 * das ist dann ein neuer Schritt.
 */
fun undoable(ctx: ModuleContext, text: String, restore: (() -> Unit)? = null) {
    ctx.history.note()
    val mark = ctx.history.mark
    ctx.toasts.show(text, action = "Rückgängig") { if (ctx.history.isLast(mark)) ctx.history.undo() else restore?.invoke() ?: ctx.toasts.show("Inzwischen kam etwas dazu. Mit Strg+Z geht es Schritt für Schritt zurück.") }
}

fun transferEntries(ctx: ModuleContext, p: Place): List<MenuEntry> = listOf(
    MenuEntry.Item("Kopieren nach …") { ctx.console.choose(Verb.COPY, p) },
    MenuEntry.Item("Verschieben nach …") { ctx.console.choose(Verb.MOVE, p) },
)

/** Strg+Z und Strg+Y. In der Patch-Ansicht gilt zuerst der Verlauf des Patches. */
fun undoStep(ctx: ModuleContext, patching: Boolean) {
    val svc = ctx.patch
    if (patching && svc?.canUndo == true) { svc.undo(); return }
    val what = ctx.history.undo()
    if (what == null) ctx.toasts.show("Nichts zum Zurücknehmen") else ctx.toasts.show("Zurückgenommen: $what", action = "Wiederholen") { redoStep(ctx) }
}

fun redoStep(ctx: ModuleContext) { ctx.toasts.show(ctx.history.redo()?.let { "Wiederholt: $it" } ?: "Nichts zum Wiederholen") }
