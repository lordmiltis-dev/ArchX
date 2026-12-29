package archx.gui.ui.modules

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.selected
import archx.gui.panel.Cue
import archx.gui.panel.GrandMaster
import archx.gui.panel.ParamGroup
import archx.gui.panel.Preset
import archx.gui.panel.PresetRef
import archx.gui.panel.Programmer
import archx.gui.panel.slot
import archx.gui.panel.Place
import archx.gui.panel.Pool
import archx.gui.ui.Verb
import archx.gui.ui.components.FormDialog
import archx.gui.ui.components.FormField
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.PoolCell
import archx.gui.ui.components.PoolTab
import archx.gui.ui.components.PoolTabs
import archx.gui.ui.components.RightClickMenu
import archx.gui.ui.components.SlotGrid
import archx.gui.ui.theme.Palette

/** Presets auf festen Plätzen, je Parametergruppe ein Reiter. Der Reiter und die Regler rechts gehören zusammen. */
object PresetsModule : PanelModule {
    override val id = "presets"
    override val title = "Presets"

    @Composable
    override fun Content(ctx: ModuleContext) {
        val c = ctx.console
        val store = ctx.presets
        val sel = ctx.selection.selected
        var renaming by remember { mutableStateOf<Preset?>(null) }

        fun record(slot: Int) {
            val p = store.record(c.param, slot, ctx.model, ctx.programmer)
            if (p == null) { ctx.toasts.show("Im Programmer steht nichts für ${c.param.label}", error = true); return }
            val old = store.put(p)
            val uses = ctx.cues.lists.sumOf { l -> l.cues.count { q -> q.looks.values.any { it.ref == PresetRef(p.group, p.slot) } } }
            undoable(ctx, "${p.name} gespeichert" + if (uses > 0) ", ${if (uses == 1) "1 Cue zieht" else "$uses Cues ziehen"} mit" else "") { if (old != null) store.put(old) else store.remove(p) }
        }
        fun delete(p: Preset) { store.remove(p); undoable(ctx, "${p.name} gelöscht") { if (store.at(p.group, p.slot) == null) store.put(p) } }
        fun press(slot: Int) {
            if (pressTransfer(ctx, Place(Pool.PRESET, slot, c.param))) return
            val p = store.at(c.param, slot)
            when {
                c.verb == Verb.RECORD -> { record(slot); c.choose(null) }
                p == null -> ctx.toasts.show("Platz $slot ist frei. Mit Record belegst du ihn.")
                c.verb == Verb.DELETE -> { delete(p); c.choose(null) }
                sel.isEmpty() -> ctx.toasts.show("Wähle zuerst Fixtures")
                else -> store.apply(p, sel, ctx.programmer)
            }
        }

        PanelFrame(title) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    // eigene Identität pro Reiter, damit jeder oben anfängt
                    key(c.param) {
                        SlotGrid(store.presets.filter { it.group == c.param }.maxOfOrNull { it.slot } ?: 0) { slot ->
                            val p = store.at(c.param, slot)
                            RightClickMenu(entries = {
                                if (p == null) listOf(MenuEntry.Title("Platz $slot"), MenuEntry.Item("Programmer hier speichern") { record(slot) })
                                else listOf(
                                    MenuEntry.Title(p.name),
                                    MenuEntry.Item("Umbenennen …") { renaming = p },
                                    MenuEntry.Item("Mit Programmer überschreiben") { record(slot) },
                                    *transferEntries(ctx, Place(Pool.PRESET, slot, c.param)).toTypedArray(),
                                    MenuEntry.Divider,
                                    MenuEntry.Item("Preset löschen", danger = true) { delete(p) },
                                )
                            }) {
                                PoolCell(
                                    slot, p?.name, { press(slot) },
                                    strong = c.source == Place(Pool.PRESET, slot, c.param),
                                    lit = p != null && sel.isNotEmpty() && store.matches(p, sel, ctx.model, ctx.programmer),
                                    strip = p?.let(::stripOf),
                                    armed = if (c.armed(Place(Pool.PRESET, slot, c.param), p != null)) Palette.Warn else null,
                                )
                            }
                        }
                    }
                }
                PoolTabs(ParamGroup.entries.map { PoolTab(it, it.label, store.count(it), it.letter, color = Palette.group(it)) }, c.param, { c.param = it })
            }
        }
        renaming?.let { p ->
            FormDialog("Umbenennen", listOf(FormField("Name", p.name)), "Übernehmen", { renaming = null }, onOk = { v ->
                val name = v[0].trim().take(24)
                if (name.isEmpty()) "Name fehlt" else { store.at(p.group, p.slot)?.let { store.put(it.copy(name = name)) }; renaming = null; null }
            })
        }
    }

    /** Streifen in dem Licht, das das Preset macht. */
    private fun stripOf(p: Preset): Color? = when (p.group) {
        ParamGroup.INTENSITY -> lerp(Palette.Track, Palette.group(p.group), p.values[GrandMaster.DIMMER] ?: 0f)
        ParamGroup.COLOR -> if ("Red" in p.values || "Green" in p.values || "Blue" in p.values) Color(p.values["Red"] ?: 0f, p.values["Green"] ?: 0f, p.values["Blue"] ?: 0f) else null
        else -> null
    }
}
