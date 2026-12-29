package archx.gui.ui.modules

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.Cue
import archx.gui.panel.Cuelist
import archx.gui.panel.Programmer
import archx.gui.panel.SelectionModel
import archx.gui.panel.cueNumber
import archx.gui.panel.paramGroup
import archx.gui.panel.slot
import archx.gui.panel.CueClip
import archx.gui.panel.Place
import archx.gui.panel.Pool
import archx.gui.panel.paste
import androidx.compose.ui.input.key.Key
import archx.gui.ui.components.DataGrid
import archx.gui.ui.components.EmptyState
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.GridCell
import archx.gui.ui.components.GridCol
import archx.gui.ui.components.Hint
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.MiniStage
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.PoolCell
import archx.gui.ui.components.RightClickMenu
import archx.gui.ui.components.SlotGrid
import archx.gui.ui.components.SmallButton
import archx.gui.ui.theme.Palette
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Cuelists auf festen Plätzen. Der Streifen zeigt, welche laufen. */
object CuelistsModule : PanelModule {
    override val id = "cuelists"
    override val title = "Cuelists"

    @Composable
    override fun Content(ctx: ModuleContext) {
        PanelFrame(title, actions = { SmallButton("Alle beenden", { ctx.playback.releaseAll() }, enabled = ctx.playback.running) }) {
            Box(Modifier.fillMaxSize().padding(bottom = 10.dp)) {
                SlotGrid(ctx.cues.lists.maxOfOrNull { it.slot } ?: 0) { slot ->
                    val l = ctx.cues.at(slot)
                    val run = l?.let { ctx.playback.run(it.id) }
                    RightClickMenu(entries = { cuelistEntries(ctx, slot) }) {
                        PoolCell(
                            slot, l?.name, { pressCuelist(ctx, slot) }, strong = ctx.console.source == Place(Pool.LIST, slot), lit = l != null && l.id == ctx.mainList?.id, strip = if (run != null) Palette.Ok else null, mark = l?.let { Palette.mark(it.color) },
                            note = l?.let { run?.cue?.let { c -> "Cue ${cueNumber(c.number)}" } ?: "${it.cues.size}" },
                            armed = if (ctx.console.armed(Place(Pool.LIST, slot), l != null)) Palette.Warn else null,
                        )
                    }
                }
            }
        }
    }
}

/** Die Cues der gewählten Liste. Zeiten und Namen werden direkt in der Tabelle geändert. */
object CuesModule : PanelModule {
    override val id = "cues"
    override val title = "Cues"

    @Composable
    override fun Content(ctx: ModuleContext) {
        val list = ctx.mainList
        if (list == null) {
            PanelFrame(title) { EmptyState("Noch keine Cuelist", "Stelle ein Bild ein, drücke Record und tippe auf einen freien Platz.", Glyph.Cues) }
            return
        }
        key(list.id) { Cues(ctx, list) }
    }

    @Composable
    private fun Cues(ctx: ModuleContext, list: Cuelist) {
        val picked = remember { SelectionModel() }
        val run = ctx.playback.run(list.id)
        val store = ctx.cues
        fun change(text: String, change: () -> Unit) { val old = store.byId(list.id) ?: return; change(); undoable(ctx, text) { store.update(old.id) { old } } }
        fun delete(ids: Set<Int>) { if (ids.isNotEmpty()) change(if (ids.size == 1) "Cue gelöscht" else "${ids.size} Cues gelöscht") { store.update(list.id) { l -> l.copy(cues = l.cues.filter { it.id !in ids }) } } }
        fun seconds(v: Float) = if (v == v.toInt().toFloat()) "${v.toInt()}" else "$v".replace('.', ',')
        fun time(name: String, read: (Cue) -> Float?) = GridCol<Cue>(name, 56.dp, end = true, band = "Zeiten in s", edit = { read(it)?.let(::seconds).orEmpty() }) { c -> GridCell(read(c)?.let(::seconds) ?: "Go", if ((read(c) ?: 0f) > 0f) Palette.TextHi else Palette.TextLo) }

        fun copy(cut: Boolean, whole: Boolean = false) {
            val rows = list.cues.filter { it.id in picked.selected }
            if (rows.isEmpty()) return
            ctx.console.clip = CueClip(list.id, if (whole) rows.map { it.copy(looks = list.state(it)) } else rows, cut)
            ctx.toasts.show((if (rows.size == 1) rows[0].name else "${rows.size} Cues") + (if (cut) " ausgeschnitten" else " kopiert") + ". Einfügen mit Strg+V, auch in einer anderen Cuelist")
        }
        fun paste() {
            val clip = ctx.console.clip ?: return ctx.toasts.show("Noch keine Cues kopiert")
            // was seit dem Ausschneiden gelöscht wurde, taucht nicht wieder auf; geändert zählt der neue Stand
            val here = if (clip.cut) CueClip(clip.list, store.byId(clip.list)?.cues.orEmpty().filter { c -> clip.cues.any { it.id == c.id } }, true) else clip
            if (here.cues.isEmpty()) { ctx.console.clip = null; return ctx.toasts.show("Die ausgeschnittenen Cues gibt es nicht mehr", error = true) }
            val after = (list.cues.lastOrNull { it.id in picked.selected } ?: list.cues.lastOrNull())?.number ?: 0f
            val fresh = store.paste(here, list.id, after) ?: return ctx.toasts.show("Hinter Cue ${cueNumber(after)} sind nicht genug Nummern frei", error = true)
            if (clip.cut) ctx.console.clip = null
            picked.replace(fresh.map { it.id })
            undoable(ctx, (if (fresh.size == 1) "Cue ${cueNumber(fresh[0].number)}" else "Cue ${cueNumber(fresh[0].number)} bis ${cueNumber(fresh.last().number)}") + " eingefügt")
        }

        val pictures = cuePictures(ctx, list)
        val cols = listOf<GridCol<Cue>>(
            GridCol("Nr", 44.dp, end = true, edit = { cueNumber(it.number) }) { GridCell(cueNumber(it.number), Palette.TextMid) },
            GridCol("Name", 110.dp, grow = true, numeric = false, edit = { it.name }) { GridCell(it.name) },
            GridCol("Status", 72.dp) { c ->
                if (run?.cue?.id != c.id) null
                else GridCell(if (run.paused) "Pause" else if (run.progress < 1f) "blendet" else "aktiv", if (run.paused) Palette.Warn else Palette.Ok, run.progress, if (run.paused) Palette.Warn else Palette.Ok)
            },
            GridCol("Licht", 100.dp) { GridCell("", swatches = fromLeft(ctx, pictures[it.id].orEmpty())) },
            time("Fade") { it.fade }, time("Delay") { it.delay }, time("Auto") { it.auto },
            GridCol("Inhalt", 130.dp) { c ->
                // Verweise zeigen den Namen des Presets, der Rest nur die Parametergruppe
                val groups = c.looks.entries.groupBy({ paramGroup(it.key.second) }) { it.value.ref }.toSortedMap().entries.joinToString(", ") { (g, refs) ->
                    refs.filterNotNull().distinct().mapNotNull { ctx.presets.at(it.group, it.slot)?.name }.ifEmpty { listOf(g.label) }.joinToString(", ")
                }
                GridCell(groups + if (c.looks.values.any { it.fx != null }) ", Effekt" else "", Palette.TextMid)
            },
        )
        fun edit(rows: List<Cue>, columns: List<GridCol<Cue>>, text: String) {
            val v = text.replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() && it in 0f..9999f }
            for (name in columns.map { it.title }) {
                val change: (Cue) -> Cue = when (name) {
                    "Nr" -> {
                        val n = v?.let { (it * 100).roundToInt() / 100f }
                        if (n == null || n <= 0f) { ctx.toasts.show("„$text“ ist keine Cue-Nummer", error = true); return }
                        if (rows.size > 1 || list.cues.any { it.number == n && it.id != rows[0].id }) { ctx.toasts.show("Jede Nummer gibt es nur einmal", error = true); return }
                        ({ it.copy(number = n) })
                    }
                    "Name" -> { if (text.isBlank()) return; { it.copy(name = text.take(40)) } }
                    "Auto" -> { if (v == null && text.isNotBlank() && !text.equals("go", true)) { ctx.toasts.show("„$text“ ist keine Zeit", error = true); return }; { it.copy(auto = v) } }
                    "Fade", "Delay" -> { if (v == null) { ctx.toasts.show("„$text“ ist keine Zeit", error = true); return }; { if (name == "Fade") it.copy(fade = v) else it.copy(delay = v) } }
                    else -> continue
                }
                rows.forEach { store.updateCue(list.id, it.id, change) }
            }
        }
        fun menu(): List<MenuEntry> {
            val one = list.cues.singleOrNull { it.id in picked.selected }
            return listOf(
                MenuEntry.Title(one?.name ?: "${picked.selected.size} Cues"),
                MenuEntry.Item("Diesen Cue starten", enabled = one != null) { ctx.playback.goTo(list.id, one!!.id) },
                MenuEntry.Item("In den Programmer laden", enabled = one != null) { ctx.programmer.load(one!!.looks); ctx.selection.replace(one.looks.keys.map { it.first }.distinct()) },
                MenuEntry.Item("Mit Programmer überschreiben", enabled = one != null && ctx.programmer.size > 0) { change("${one!!.name} überschrieben") { store.updateCue(list.id, one.id) { it.copy(looks = ctx.programmer.looks()) } } },
                MenuEntry.Divider,
                MenuEntry.Item("Kopieren", hint = "Strg+C", enabled = picked.selected.isNotEmpty()) { copy(false) },
                MenuEntry.Item("Ganzes Bild kopieren", hint = "mit allem davor", enabled = picked.selected.isNotEmpty()) { copy(false, whole = true) },
                MenuEntry.Item("Ausschneiden", hint = "Strg+X", enabled = picked.selected.isNotEmpty()) { copy(true) },
                MenuEntry.Item(if (picked.selected.isEmpty()) "Am Ende einfügen" else "Dahinter einfügen", hint = "Strg+V", enabled = ctx.console.clip != null) { paste() },
                MenuEntry.Divider,
                MenuEntry.Item("Löschen", enabled = picked.selected.isNotEmpty(), danger = true) { delete(picked.selected) },
            )
        }

        PanelFrame(list.name, subtitle = if (list.cues.size == 1) "1 Cue" else "${list.cues.size} Cues", actions = {
            Hint("Nach dem letzten Cue beim ersten weitermachen") { SmallButton("Von vorn", { store.update(list.id) { it.copy(loop = !it.loop) } }, active = list.loop) }
        }) {
            Column(Modifier.fillMaxSize()) {
                BoxWithConstraints(Modifier.weight(1f)) { val roomy = maxHeight > 330.dp; Column { Box(Modifier.weight(1f)) {
                    DataGrid(picked, list.cues, { it.id }, cols, ::menu, ::edit, onDelete = { rows, _ -> delete(rows.map { it.id }.toSet()) },
                        onShortcut = { k -> when (k) { Key.C -> copy(false); Key.X -> copy(true); Key.V -> paste(); else -> return@DataGrid false }; true })
                    if (list.cues.isEmpty()) EmptyState("Keine Cues", "Stelle ein Bild ein und nimm es unten auf.", Glyph.Cues)
                }
                // sehen, was kommt, bevor es auf der Bühne steht
                val next = list.cues.singleOrNull { it.id in picked.selected } ?: list.after(run?.cue?.number)
                if (roomy && list.cues.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((label, cue) in listOf("Läuft" to run?.cue, (if (next != null && next.id in picked.selected) "Gewählt" else "Als Nächstes") to next)) Column(Modifier.weight(1f)) {
                        MiniStage(ctx.spots, cue?.let { pictures[it.id] }.orEmpty(), Modifier.fillMaxWidth().height(132.dp).semantics { contentDescription = "Vorschau $label" })
                        Text(cue?.let { "$label: ${it.name}" } ?: "$label: nichts", color = if (cue == null) Palette.TextLo else Palette.TextMid, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 3.dp, top = 4.dp))
                    }
                }
                } }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallButton("Go", { ctx.playback.go(list.id) }, active = true, enabled = list.cues.isNotEmpty() && ctx.connected, icon = Glyph.Play)
                    SmallButton("Zurück", { ctx.playback.back(list.id) }, enabled = run?.cue?.let { list.before(it.number) } != null)
                    SmallButton(if (run?.paused == true) "Weiter" else "Pause", { ctx.playback.pause(list.id) }, enabled = run?.cue != null && (run.paused || run.progress < 1f || list.cues.any { it.auto != null }))
                    SmallButton("Beenden", { ctx.playback.release(list.id) }, enabled = run?.cue != null)
                    Spacer(Modifier.width(10.dp))
                    SmallButton("Cue aufnehmen", { recordCue(ctx, list.slot) }, enabled = ctx.programmer.size > 0, icon = Glyph.Record)
                    SmallButton("Aktualisieren", { updateRunningCue(ctx, list) }, enabled = ctx.programmer.size > 0 && run?.cue != null)
                }
            }
        }
    }
}
