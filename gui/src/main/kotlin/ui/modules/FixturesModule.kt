package archx.gui.ui.modules

import androidx.compose.ui.graphics.Color
import archx.gui.panel.Rgb
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import archx.gui.guilink.FixtureView
import archx.gui.panel.GrandMaster
import archx.gui.panel.outputColor
import archx.gui.ui.components.EmptyState
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.PoolCell
import archx.gui.ui.components.PoolCellHeight
import archx.gui.ui.components.PoolGrid
import archx.gui.ui.components.PoolMin
import archx.gui.ui.components.PoolTab
import archx.gui.ui.components.PoolTabs
import archx.gui.ui.components.RightClickMenu
import archx.gui.ui.components.SlotGrid
import kotlin.math.roundToInt

/** Fixture-Pool. Tippen nimmt dazu oder heraus, jeder Typ beginnt eine neue Reihe. */
object FixturesModule : PanelModule {
    override val id = "fixtures"
    override val title = "Fixtures"

    private enum class Tab { ALL, TYPES, SELECTED }

    /** Fertige Auswahl, die sich aus dem Patch ergibt. */
    private class Auto(val label: String, val ids: List<Int>)

    @Composable
    override fun Content(ctx: ModuleContext) {
        var tab by remember { mutableStateOf(Tab.ALL) }
        val sel = ctx.selection.selected
        val kinds = remember(ctx.fixtures) { ctx.fixtures.groupBy { ctx.typeName(it) } }
        val autos = remember(ctx.fixtures) {
            val all = ctx.fixtures.map { it.patchId }
            if (all.isEmpty()) emptyList() else kinds.map { (k, l) -> Auto(k, l.map { it.patchId }) } + listOf(
                Auto("Alle", all), Auto("Ungerade", all.filter { ctx.number(it) % 2 == 1 }), Auto("Gerade", all.filter { ctx.number(it) % 2 == 0 }),
            ) + ctx.fixtures.filter { it.universe > 0 }.groupBy { it.universe }.toSortedMap().map { (u, l) -> Auto("Universe $u", l.map { it.patchId }) }
        }
        val order = kinds.values.flatten().map { it.patchId }

        PanelFrame(title, subtitle = if (sel.isEmpty()) null else "${sel.size} von ${ctx.fixtures.size}") {
            RightClickMenu(Modifier.fillMaxSize(), entries = { selectionEntries(ctx, order) }) {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) {
                        when {
                            ctx.fixtures.isEmpty() -> EmptyState("Keine Fixtures in der Show", noFixturesHint(ctx))
                            tab == Tab.TYPES -> SlotGrid(autos.size) { slot ->
                                val a = autos.getOrNull(slot - 1)
                                val lit = a != null && a.ids.isNotEmpty() && sel.containsAll(a.ids)
                                PoolCell(slot, a?.label, { if (a != null) if (lit) ctx.selection.replace(sel - a.ids.toSet()) else ctx.selection.add(a.ids) }, lit = lit, note = a?.ids?.size?.toString())
                            }
                            tab == Tab.SELECTED && sel.isEmpty() -> EmptyState("Nichts ausgewählt", "Hier stehen die gewählten Fixtures in der Reihenfolge der Auswahl.")
                            else -> Pool(ctx, if (tab == Tab.SELECTED) listOf(sel.mapNotNull { i -> ctx.fixtures.firstOrNull { it.patchId == i } }) else kinds.values.toList(), order)
                        }
                    }
                    PoolTabs(listOf(PoolTab(Tab.ALL, "Fixtures", ctx.fixtures.size), PoolTab(Tab.TYPES, "Automatisch", autos.size), PoolTab(Tab.SELECTED, "Gewählt", sel.size)), tab, { tab = it })
                }
            }
        }
    }

    @Composable
    private fun Pool(ctx: ModuleContext, blocks: List<List<FixtureView>>, order: List<Int>) {
        val sel = ctx.selection.selected
        val last = ctx.selection.last
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
            val cols = ((maxWidth + 5.dp) / (PoolMin + 5.dp)).toInt().coerceAtLeast(2)
            PoolGrid(cols) {
                for (block in blocks) {
                    items(block, key = { it.patchId }) { f ->
                        val on = f.patchId in sel
                        RightClickMenu(onOpen = { if (!on) ctx.selection.replace(listOf(f.patchId)) }, entries = { selectionEntries(ctx, order) }) {
                            val light = outputColor(f.attributes.associate { it.name to (ctx.values[f.patchId to it.name] ?: 0f) })
                            PoolCell(
                                ctx.number(f.patchId), f.name, { shift -> ctx.selection.press(f.patchId, order, shift) },
                                lit = on, strong = f.patchId == last, strip = lampColor(light),
                                note = if (ctx.has(f.patchId, GrandMaster.DIMMER)) "${(ctx.programmer.level(f.patchId, GrandMaster.DIMMER) * 100).roundToInt()} %" else null,
                            )
                        }
                    }
                    // Rest der Reihe bleibt frei, der nächste Typ beginnt links
                    val rest = (cols - block.size % cols) % cols
                    if (rest > 0) item(span = { GridItemSpan(rest) }) { Spacer(Modifier.height(PoolCellHeight)) }
                }
            }
        }
    }
}
