package archx.gui.ui.modules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import archx.gui.panel.slot
import archx.gui.panel.Place
import archx.gui.panel.Pool
import archx.gui.ui.components.EmptyState
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.PadButton
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.PoolCell
import archx.gui.ui.components.RightClickMenu
import archx.gui.ui.components.SlotGrid
import archx.gui.ui.theme.Palette

/** Gruppen auf festen Plätzen. Sie sind nur in der GUI, der Master kennt sie (noch) nicht. */
object GroupsModule : PanelModule {
    override val id = "groups"
    override val title = "Gruppen"

    @Composable
    override fun Content(ctx: ModuleContext) {
        val sel = ctx.selection.selected
        PanelFrame(title) {
            Box(Modifier.fillMaxSize().padding(bottom = 10.dp)) {
                SlotGrid(ctx.groups.groups.maxOfOrNull { it.slot } ?: 0) { slot ->
                    val g = ctx.groups.at(slot)
                    RightClickMenu(entries = { groupEntries(ctx, slot) }) {
                        PoolCell(
                            slot, g?.name, { pressGroup(ctx, slot) },
                            strong = ctx.console.source == Place(Pool.GROUP, slot),
                            lit = g != null && g.ids.isNotEmpty() && sel.containsAll(g.ids), note = g?.ids?.size?.toString(),
                            strip = g?.let { x -> x.ids.mapNotNull { ctx.lights[it] }.takeIf { it.isNotEmpty() }?.let(::tone) },
                            armed = if (ctx.console.armed(Place(Pool.GROUP, slot), g != null)) Palette.Warn else null,
                        )
                    }
                }
            }
        }
    }
}

/** Große Flash-Tasten, eine pro Gruppe: gedrückt halten für volle Helligkeit. */
@OptIn(ExperimentalLayoutApi::class)
object ExecutorsModule : PanelModule {
    override val id = "executors"
    override val title = "Flash-Tasten"

    @Composable
    override fun Content(ctx: ModuleContext) {
        val gm = ctx.master.gm
        PanelFrame(title, subtitle = "Halten für volle Helligkeit") {
            if (ctx.groups.groups.isEmpty()) EmptyState("Keine Flash-Tasten", "Jede gespeicherte Gruppe bekommt hier automatisch eine.", Glyph.Group)
            FlowRow(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (g in ctx.groups.groups.sortedBy { it.slot }) key(g.slot) {
                    PadButton("${g.name}\nFlash", g.name in gm.flashing, { gm.flash(g.name, true) }, onRelease = { gm.flash(g.name, false) }, enabled = ctx.connected)
                }
            }
        }
    }
}
