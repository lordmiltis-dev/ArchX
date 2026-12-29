package archx.gui.ui.modules

import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import archx.gui.panel.Macro
import archx.gui.panel.MacroStore
import archx.gui.panel.slot
import archx.gui.panel.Place
import archx.gui.panel.Pool
import archx.gui.ui.Verb
import archx.gui.ui.components.FormDialog
import archx.gui.ui.components.FormField
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.PoolCell
import archx.gui.ui.components.RightClickMenu
import archx.gui.ui.components.SlotGrid
import archx.gui.ui.runMacro
import archx.gui.ui.theme.Palette

/** Mehrere Befehle auf einer Taste, auf Wunsch täglich zu einer Uhrzeit. */
object MacrosModule : PanelModule {
    override val id = "macros"
    override val title = "Makros"

    @Composable
    override fun Content(ctx: ModuleContext) {
        val store = ctx.macros
        val verb = ctx.console.verb
        var editing by remember { mutableStateOf<Int?>(null) }
        fun delete(m: Macro) { store.remove(m); undoable(ctx, "${m.name} gelöscht") { if (store.at(m.slot) == null) store.put(m) } }
        PanelFrame(title) {
            Box(Modifier.fillMaxSize().padding(bottom = 10.dp)) {
                SlotGrid(store.macros.maxOfOrNull { it.slot } ?: 0) { slot ->
                    val m = store.at(slot)
                    RightClickMenu(entries = {
                        if (m == null) listOf(MenuEntry.Title("Platz $slot"), MenuEntry.Item("Neues Makro …") { editing = slot })
                        else listOf(MenuEntry.Title(m.name), MenuEntry.Item("Starten") { runMacro(ctx, m) }, MenuEntry.Item("Bearbeiten …") { editing = slot }, *transferEntries(ctx, Place(Pool.MACRO, slot)).toTypedArray(), MenuEntry.Divider, MenuEntry.Item("Makro löschen", danger = true) { delete(m) })
                    }) {
                        PoolCell(slot, m?.name, {
                            if (!pressTransfer(ctx, Place(Pool.MACRO, slot))) when {
                                m == null || verb == Verb.RECORD -> { editing = slot; ctx.console.choose(null) }
                                verb == Verb.DELETE -> { delete(m); ctx.console.choose(null) }
                                else -> runMacro(ctx, m)
                            }
                        }, note = m?.at?.let(MacroStore::time), strong = ctx.console.source == Place(Pool.MACRO, slot), armed = if (ctx.console.armed(Place(Pool.MACRO, slot), m != null)) Palette.Warn else null)
                    }
                }
            }
        }
        editing?.let { slot ->
            val m = store.at(slot)
            FormDialog(
                if (m == null) "Neues Makro" else "Makro bearbeiten",
                listOf(FormField("Name", m?.name ?: "Makro $slot"), FormField("Täglich um (optional)", m?.at?.let(MacroStore::time) ?: ""), FormField("Befehle, mit ; getrennt", m?.lines?.joinToString("; ") ?: "")),
                "Speichern", { editing = null },
                preview = { "Zum Beispiel: go 1; grand 80; group 2; @ 50" },
                onOk = { v ->
                    val lines = v[2].split(';').map { it.trim() }.filter { it.isNotEmpty() }
                    val at = MacroStore.parseTime(v[1])
                    when {
                        v[0].isBlank() -> "Name fehlt"
                        lines.isEmpty() -> "Mindestens ein Befehl fehlt"
                        v[1].isNotBlank() && at == null -> "Uhrzeit bitte als 19:30"
                        else -> { store.put(Macro(slot, v[0].trim().take(24), lines, at)); editing = null; null }
                    }
                },
            )
        }
    }
}
