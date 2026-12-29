package archx.gui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.Fx
import archx.gui.panel.ParamGroup
import archx.gui.panel.Wave
import archx.gui.panel.paramGroup
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.Hint
import archx.gui.ui.components.Icon
import archx.gui.ui.components.LaneWidth
import archx.gui.ui.components.PoolShape
import archx.gui.ui.components.SmallButton
import archx.gui.ui.components.VerticalFader
import archx.gui.ui.components.card
import archx.gui.ui.components.focusRing
import archx.gui.ui.components.hoverFill
import archx.gui.ui.components.laneShape
import archx.gui.ui.modules.ModuleContext
import archx.gui.ui.theme.Palette
import kotlin.math.roundToInt

/**
 * Regler für die Auswahl, nach Parametergruppen sortiert. Ziehen verschiebt alle gemeinsam und lässt Unterschiede stehen,
 * eine getippte Zahl und die Tasten darunter setzen alle auf denselben Wert.
 */
@Composable
fun Belts(ctx: ModuleContext) {
    val c = ctx.console
    val picked = ctx.selection.selected.toList()
    val byId = ctx.fixtures.associateBy { it.patchId }
    val chosen = picked.mapNotNull { byId[it] }
    val attrs = LinkedHashSet<String>().also { s -> chosen.forEach { f -> f.attributes.forEach { s += it.name } } }.groupBy(::paramGroup)
    val prog = ctx.programmer

    Column(Modifier.width(BeltsWidth).fillMaxHeight().card().padding(9.dp)) {
        Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 5.dp)) {
                Text(
                    when (chosen.size) { 0 -> if (c.fxBelts) "Effekte" else "Regler"; 1 -> chosen[0].name; else -> "${chosen.size} Fixtures" },
                    color = Palette.TextHi, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            // nimmt nur die sichtbaren Werte der Auswahl aus dem Programmer
            val mine = attrs[c.param].orEmpty()
            val held = chosen.any { f -> mine.any { prog.has(f.patchId, it) } }
            SmallButton("Freigeben", { prog.release(picked, mine) }, enabled = held)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Column(Modifier.width(80.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                for (g in ParamGroup.entries) {
                    val on = g == c.param
                    val usable = g in attrs
                    val touched = chosen.any { f -> attrs[g].orEmpty().any { prog.has(f.patchId, it) } }
                    val color = Palette.group(g)
                    val fxHere = c.fxBelts && prog.moving(picked, g).isNotEmpty()
                    Box(
                        Modifier.fillMaxWidth().height(44.dp).focusRing(PoolShape).clip(PoolShape)
                            .hoverFill(if (on) Palette.Primary else if (usable || chosen.isEmpty()) Palette.Strip else Palette.Inset, if (on) Palette.Primary else Palette.Hover)
                            .semantics { selected = on }.clickable(role = Role.Tab) { c.param = g },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(g.label, color = if (on) Palette.Ink else if (usable || chosen.isEmpty()) Palette.TextHi else Palette.TextLo, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        if (touched || fxHere) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(6.dp).background(if (on) Palette.Ink else color, CircleShape))
                    }
                }
                Hint("Werte oder Effekte der Auswahl") {
                    Row(
                        Modifier.padding(top = 5.dp).fillMaxWidth().height(44.dp).focusRing(PoolShape).clip(PoolShape).hoverFill(if (c.fxBelts) Palette.Primary else Palette.Strip, if (c.fxBelts) Palette.Primary else Palette.Hover)
                            .semantics { selected = c.fxBelts; contentDescription = "FX" }.clickable(role = Role.Switch) { c.fxBelts = !c.fxBelts },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                    ) {
                        val ink = if (c.fxBelts) Palette.Ink else Palette.TextHi
                        Icon(Glyph.Wave, ink, size = 15.dp)
                        Text("FX", color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.weight(1f))
                for ((label, on, flip) in listOf(Triple("Fächern", c.fan) { c.fan = !c.fan }, Triple("Highlight", c.highlight) { c.highlight = !c.highlight })) {
                    Hint(if (label == "Fächern") "Regler ziehen die Auswahl auseinander" else "Gewählte Fixtures hell und weiß zeigen") {
                        Box(
                            Modifier.fillMaxWidth().height(34.dp).focusRing(PoolShape).clip(PoolShape).hoverFill(if (on) Palette.Warn else Palette.Strip, if (on) Palette.Warn else Palette.Hover)
                                .semantics { selected = on }.clickable(role = Role.Switch, onClick = flip),
                            contentAlignment = Alignment.Center,
                        ) { Text(label, color = if (on) Palette.Ink else Palette.TextHi, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
                    }
                }
            }
            val shown = attrs[c.param].orEmpty()
            if (shown.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Text(
                        if (chosen.isEmpty()) "Wähle Fixtures oder eine Gruppe, dann stehen hier ihre Regler." else "${c.param.label} gibt es bei dieser Auswahl nicht.",
                        color = Palette.TextLo, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
                return@Row
            }
            if (c.fxBelts) { FxBelts(ctx, picked, shown, Modifier.weight(1f)); return@Row }
            Row(Modifier.weight(1f).fillMaxHeight().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                shown.forEachIndexed { i, name -> Belt(ctx, name, chosen.filter { f -> f.attributes.any { it.name == name } }.map { it.patchId }, laneShape(i, shown.size)) }
            }
        }
    }
}

val BeltsWidth = 356.dp

@Composable
private fun Belt(ctx: ModuleContext, name: String, ids: List<Int>, shape: Shape) {
    val prog = ctx.programmer
    val values = ids.map { prog.level(it, name) }
    val low = values.min()
    val high = values.max()
    val mixed = high - low > 0.005f
    // beim Fächern folgt der Griff der letzten Fixture
    val fan = ctx.console.fan && ids.size > 1
    fun all(v: Float) = ids.forEach { prog.set(it, name, v) }
    Column(Modifier.width(LaneWidth).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        BoxWithConstraints(Modifier.weight(1f)) {
            VerticalFader(
                name, if (fan) values.last() else values.average().toFloat(), ctx.connected, maxHeight, Palette.attribute(name), shape = shape,
                text = if (mixed) "${(low * 100).roundToInt()}–${(high * 100).roundToInt()}" else null,
                onType = ::all,
            ) { v ->
                if (fan) { prog.fan(ids, name, v - prog.level(ids.last(), name)); return@VerticalFader }
                // frisch gelesen: zwischen zwei Bildern können mehrere Bewegungen ankommen
                val now = ids.map { prog.level(it, name) }
                if (now.max() - now.min() > 0.005f) prog.move(ids, name, v - now.average().toFloat()) else all(v)
            }
        }
        Text(name, color = if (ids.any { prog.has(it, name) }) Palette.TextHi else Palette.TextMid, fontSize = 12.sp, lineHeight = 14.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
        for ((label, v) in listOf("Voll" to 1f, "Mitte" to 0.5f, "Null" to 0f)) Box(
            Modifier.fillMaxWidth().height(28.dp).focusRing(PoolShape).clip(PoolShape).hoverFill(Palette.Strip, Palette.Hover)
                .semantics { contentDescription = "$name $label" }.clickable(enabled = ctx.connected, role = Role.Button) { all(v) },
            contentAlignment = Alignment.Center,
        ) { Text(label, color = Palette.TextHi, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
    }
}
