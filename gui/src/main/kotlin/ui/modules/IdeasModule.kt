package archx.gui.ui.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.ColorIdea
import archx.gui.panel.ColorIdeas
import archx.gui.panel.ParamGroup
import archx.gui.panel.Preset
import archx.gui.panel.Rgb
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.PoolShape
import archx.gui.ui.components.Segmented
import archx.gui.ui.components.SmallButton
import archx.gui.ui.components.focusRing
import archx.gui.ui.components.hoverFill
import archx.gui.ui.theme.Palette
import kotlin.math.abs

/** Farbkombinationen für die Auswahl: abgeleitet aus der Farbe, die sie gerade hat, oder fertige Stimmungen. */
object IdeasModule : PanelModule {
    override val id = "ideas"
    override val title = "Farbideen"

    @Composable
    override fun Content(ctx: ModuleContext) {
        val prog = ctx.programmer
        val ids = ctx.selection.selected.filter { id -> listOf("Red", "Green", "Blue").all { ctx.has(id, it) } }
        var idea by remember { mutableStateOf<ColorIdea?>(null) }
        var blend by remember { mutableStateOf(true) }
        var shift by remember { mutableStateOf(0) }
        var base by remember { mutableStateOf(Rgb(0f, 0f, 0f)) }
        val first = ids.firstOrNull()?.let { Rgb(prog.level(it, "Red"), prog.level(it, "Green"), prog.level(it, "Blue")) }
        val mine = idea?.let { ColorIdeas.pick(it.colors, 0, ids.size, blend, shift) }
        fun same(a: Rgb, b: Rgb) = abs(a.r - b.r) < 0.02f && abs(a.g - b.g) < 0.02f && abs(a.b - b.b) < 0.02f
        // nach dem Verteilen bleibt der Ausgangston stehen, sonst sprängen die Vorschläge bei jedem Tippen
        val from = if (first == null || mine != null && same(first, mine)) base else first
        fun use(i: ColorIdea, b: Boolean = blend, s: Int = shift) {
            if (ids.isEmpty()) { ctx.toasts.show(if (ctx.selection.selected.isEmpty()) "Wähle zuerst Fixtures" else "Die Auswahl hat keine Farbe", error = ctx.selection.selected.isNotEmpty()); return }
            base = from; idea = i; blend = b; shift = s
            ColorIdeas.apply(prog, ids, i.colors, b, s)
            ctx.console.param = ParamGroup.COLOR
        }
        fun keep() {
            val slot = generateSequence(1) { it + 1 }.first { ctx.presets.at(ParamGroup.COLOR, it) == null }
            val p = ctx.presets.record(ParamGroup.COLOR, slot, ctx.model, prog) ?: return
            ctx.presets.put(p.copy(name = idea?.name ?: p.name))
            undoable(ctx, "Als Farb-Preset $slot gespeichert") { ctx.presets.remove(p) }
        }

        PanelFrame(title, actions = {
            SmallButton("Weiterdrehen", { idea?.let { use(it, s = shift + 1) } }, enabled = idea != null && ids.size > 1)
            SmallButton("Als Preset", ::keep, enabled = idea != null && ids.isNotEmpty())
        }) {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Tiles("Passend zur Auswahl", ColorIdeas.harmonies(from), idea) { use(it) }
                    Tiles("Stimmungen", ColorIdeas.moods, idea) { use(it) }
                }
                Row(Modifier.padding(10.dp)) { Segmented(listOf(true to "Verlauf", false to "Abwechselnd"), blend, { b -> blend = b; idea?.let { use(it, b = b) } }) }
            }
        }
    }

    @Composable
    private fun Tiles(title: String, ideas: List<ColorIdea>, current: ColorIdea?, onPick: (ColorIdea) -> Unit) {
        Text(title, color = Palette.TextMid, fontSize = 12.sp, modifier = Modifier.padding(start = 3.dp, top = 4.dp))
        BoxWithConstraints {
            val cols = (maxWidth / 118.dp).toInt().coerceIn(2, 6)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (row in ideas.chunked(cols)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in row) {
                        val on = current?.name == i.name
                        Column(
                            Modifier.weight(1f).focusRing(PoolShape).clip(PoolShape).hoverFill(if (on) Palette.LineStrong else Palette.Strip, Palette.Hover).border(1.dp, if (on) Palette.Primary else Color.Transparent, PoolShape)
                                .semantics { selected = on; contentDescription = i.name }.clickable(role = Role.Button) { onPick(i) },
                        ) {
                            Row(Modifier.fillMaxWidth().height(28.dp)) { for (c in i.colors) Box(Modifier.weight(1f).fillMaxHeight().background(Color(c.r, c.g, c.b))) }
                            Text(i.name, color = Palette.TextHi, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                        }
                    }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
