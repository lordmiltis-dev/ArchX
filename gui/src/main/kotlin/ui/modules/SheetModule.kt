package archx.gui.ui.modules

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import archx.gui.guilink.FixtureView
import archx.gui.panel.Programmer
import archx.gui.panel.paramGroup
import archx.gui.panel.parsePercent
import archx.gui.ui.components.DataGrid
import archx.gui.ui.components.EmptyState
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.GridCell
import archx.gui.ui.components.GridCol
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.PoolTab
import archx.gui.ui.components.PoolTabs
import archx.gui.ui.components.SearchField
import archx.gui.ui.theme.Palette
import kotlin.math.roundToInt

/** Alle Werte als Tabelle. Zellen aufziehen und tippen setzt die Werte, Entf gibt sie wieder frei. */
object SheetModule : PanelModule {
    override val id = "sheet"
    override val title = "Tabelle"

    private enum class Tab { ALL, PROGRAMMED, SELECTED }

    @Composable
    override fun Content(ctx: ModuleContext) {
        var tab by remember { mutableStateOf(Tab.ALL) }
        var query by remember { mutableStateOf("") }
        val prog = ctx.programmer
        val sel = ctx.selection.selected
        val touched = prog.fixtures
        // beim Reiter "Gewählt" bleibt die Liste stehen, sonst verschwänden Zeilen unter dem Zeiger
        var frozen by remember { mutableStateOf(emptySet<Int>()) }
        val rows = ctx.fixtures.filter { f ->
            (query.isBlank() || f.name.contains(query.trim(), true) || ctx.number(f.patchId).toString() == query.trim()) &&
                when (tab) { Tab.ALL -> true; Tab.PROGRAMMED -> f.patchId in touched; Tab.SELECTED -> f.patchId in frozen }
        }.sortedBy { ctx.number(it.patchId) }
        val attrs = LinkedHashSet<String>().also { s -> ctx.fixtures.forEach { f -> f.attributes.forEach { s += it.name } } }.sortedBy { paramGroup(it).ordinal }

        val cols = listOf<GridCol<FixtureView>>(
            GridCol("Nr", 48.dp, end = true, sort = compareBy { ctx.number(it.patchId) }) { GridCell("${ctx.number(it.patchId)}", Palette.TextMid) },
            GridCol("Name", 128.dp, grow = true, sort = compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }) { GridCell(it.name) },
            GridCol("Typ", 112.dp, sort = compareBy { ctx.typeName(it) }) { GridCell(ctx.typeName(it), Palette.TextMid) },
        ) + attrs.map { a ->
            GridCol(
                a, 74.dp, band = paramGroup(a).label, end = true, sort = compareBy { if (ctx.has(it.patchId, a)) prog.level(it.patchId, a) else -1f },
                edit = { f -> if (ctx.connected && ctx.has(f.patchId, a)) "${(prog.level(f.patchId, a) * 100).roundToInt()}" else null },
            ) { f ->
                if (!ctx.has(f.patchId, a)) null
                else prog.level(f.patchId, a).let { v -> GridCell("${(v * 100).roundToInt()}" + if (prog.fx(f.patchId, a) != null) " ~" else "", if (v > 0f) Palette.TextHi else Palette.TextLo, v, Palette.attribute(a), prog.has(f.patchId, a)) }
            }
        }

        PanelFrame(title, subtitle = "Zellen aufziehen, Wert tippen, Enter", actions = { SearchField(query, { query = it }, Modifier.width(200.dp), "Name oder Nummer") }) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    DataGrid(
                        ctx.selection, rows, { it.patchId }, cols, menu = { selectionEntries(ctx, rows.map { it.patchId }) },
                        onEdit = { targets, columns, text ->
                            // "0 thru 100" verteilt über die gewählten Zeilen
                            val parts = text.lowercase().split(Regex("thru|bis|>")).map(::parsePercent)
                            if (parts.any { it == null } || parts.size > 2) ctx.toasts.show("„$text“ ist kein Wert von 0 bis 100", error = true)
                            else for (c in columns.map { it.title }.filter { it in attrs }) {
                                val ids = targets.map { it.patchId }.filter { ctx.has(it, c) }
                                prog.spread(ids, c, parts.first()!!, parts.last()!!)
                            }
                        },
                        onDelete = { targets, columns -> prog.release(targets.map { it.patchId }, columns.map { it.title }) },
                        onColumn = { c -> if (c.title in attrs) ctx.console.param = paramGroup(c.title) },
                    )
                    if (rows.isEmpty()) when {
                        ctx.fixtures.isEmpty() -> EmptyState("Keine Fixtures in der Show", noFixturesHint(ctx), Glyph.Table)
                        query.isNotBlank() -> EmptyState("Nichts gefunden", "Gesucht wird nach Name oder Nummer.", Glyph.Search)
                        tab == Tab.PROGRAMMED -> EmptyState("Der Programmer ist leer", "Hier stehen die Fixtures, deren Werte du gerade geändert hast.", Glyph.Table)
                        else -> EmptyState("Nichts ausgewählt", null, Glyph.Table)
                    }
                }
                PoolTabs(listOf(PoolTab(Tab.ALL, "Fixtures", ctx.fixtures.size), PoolTab(Tab.PROGRAMMED, "Im Programmer", touched.size), PoolTab(Tab.SELECTED, "Gewählt", sel.size)), tab, { tab = it; frozen = sel })
            }
        }
    }
}
