package archx.gui.ui

import androidx.compose.foundation.layout.heightIn
import archx.gui.panel.Channel
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.FxEditor
import archx.gui.panel.FxTemplate
import archx.gui.panel.ParamGroup
import archx.gui.panel.Wave
import archx.gui.panel.paramGroup
import archx.gui.ui.components.Hint
import archx.gui.ui.components.PoolShape
import archx.gui.ui.components.SmallButton
import archx.gui.ui.components.VerticalFader
import archx.gui.ui.components.focusRing
import archx.gui.ui.components.hoverFill
import archx.gui.ui.components.laneShape
import archx.gui.ui.modules.ModuleContext
import archx.gui.ui.modules.lampColor
import archx.gui.ui.theme.Palette
import kotlin.math.roundToInt

/** Effekte für die Auswahl im rechten Feld: Vorlage antippen, dann Größe, Tempo und Versatz ziehen. */
@Composable
fun FxBelts(ctx: ModuleContext, ids: List<Int>, attributes: List<String>, modifier: Modifier = Modifier) {
    val fx = ctx.fx
    val group = ctx.console.param
    val color = Palette.Primary
    val moving = ctx.programmer.moving(ids, group)
    val templates = FxTemplate.of(group, attributes)
    LaunchedEffect(ids, group) { fx.follow(ids, group) }
    Column(modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.heightIn(max = 168.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (row in templates.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (t in row) {
                    val on = fx.template?.name == t.name && moving.isNotEmpty()
                    Row(
                        Modifier.weight(1f).height(38.dp).focusRing(PoolShape).clip(PoolShape).hoverFill(if (on) color else Palette.Strip, if (on) color else Palette.Hover)
                            .semantics { selected = on; contentDescription = "FX ${t.name}" }.clickable(enabled = ctx.connected, role = Role.Button) { fx.start(t, ids) }.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        WaveIcon(t, if (on) Palette.Ink else Palette.TextMid)
                        Text(t.name, color = if (on) Palette.Ink else Palette.TextHi, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        FxPreview(ctx, moving, Modifier.fillMaxWidth().height(34.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val steps = FxEditor.beatSteps
            val live = ctx.connected && moving.isNotEmpty()
            val lanes = listOf(
                Lane("Größe", fx.size, null) { fx.change(ids, group, size = it) },
                Lane("Tempo", steps.indexOfFirst { fx.beats >= it }.coerceAtLeast(0) / (steps.size - 1f), beatLabel(fx.beats)) { fx.change(ids, group, beats = steps[(it * (steps.size - 1)).roundToInt()]) },
                Lane("Versatz", fx.spread, null, fx.template != null) { fx.change(ids, group, spread = it) },
            )
            lanes.forEachIndexed { i, l ->
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    BoxWithConstraints(Modifier.weight(1f)) { VerticalFader("FX ${l.name}", l.value, live && l.enabled, maxHeight, if (live && l.enabled) Palette.group(group) else Palette.Mixed, width = maxWidth, shape = laneShape(i, lanes.size), text = l.text, onValueChange = l.set) }
                    Text(l.name, color = Palette.TextMid, fontSize = 12.sp, lineHeight = 14.sp, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            val key = Modifier.weight(1f)
            SmallButton("Tap ${ctx.playback.bpm}", { ctx.playback.tap(System.currentTimeMillis()) }, key)
            Hint("Laufrichtung umkehren") { SmallButton("Rück", { fx.change(ids, group, backwards = !fx.backwards) }, active = fx.backwards, activeColor = color, enabled = fx.template != null) }
            SmallButton("Stopp", { fx.stop(ids, group) }, key, enabled = moving.isNotEmpty())
        }
    }
}

private class Lane(val name: String, val value: Float, val text: String?, val enabled: Boolean = true, val set: (Float) -> Unit)

fun beatLabel(b: Float) = when (b) { 0.5f -> "½"; 0.25f -> "¼"; else -> if (b == b.roundToInt().toFloat()) "${b.roundToInt()}" else "%.1f".format(b) }

/** Die Form der Schwingung als kleines Bild. */
@Composable
fun WaveIcon(t: FxTemplate, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(22.dp, 14.dp)) {
        val pen = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val steps = 40
        // Kreis und Acht sind Wege, alles andere eine Kurve über die Zeit
        val flat = t.parts.size == 2
        val path = androidx.compose.ui.graphics.Path()
        for (i in 0..steps) {
            val p = i.toDouble() / steps
            val x = if (flat) (t.parts[0].wave.at(p * t.parts[0].speed + t.parts[0].phase) + 1) / 2 else p.toFloat()
            val y = (1 - (t.parts.last().let { if (flat) it.wave.at(p * it.speed + it.phase) else t.parts[0].wave.at(p * if (t.parts[0].wave == Wave.RANDOM) 4 else 1) })) / 2
            if (i == 0) path.moveTo(x * size.width, y * size.height) else path.lineTo(x * size.width, y * size.height)
        }
        drawPath(path, color, style = pen)
    }
}

/** Ein Balken je Fixture, so läuft der Effekt gerade über die Auswahl. */
@Composable
fun FxPreview(ctx: ModuleContext, moving: List<Channel>, modifier: Modifier = Modifier) {
    val attribute = moving.firstOrNull()?.second
    val levels = moving.filter { it.second == attribute }.map { ctx.values[it] ?: 0f }
    // die Farbe selbst, auch wenn der Dimmer unten ist
    val lamps = moving.map { it.first }.distinct().map { id -> listOf("Red", "Green", "Blue").map { ctx.values[id to it] ?: 0f }.let { (r, g, b) -> Color(r, g, b) } }
    Canvas(modifier) {
        if (levels.isEmpty()) { drawRoundRect(Palette.Inset, cornerRadius = CornerRadius(4.dp.toPx())); return@Canvas }
        val gap = 3.dp.toPx()
        val w = (size.width - gap * (levels.size - 1)) / levels.size
        levels.forEachIndexed { i, v ->
            val x = i * (w + gap)
            drawRoundRect(Palette.Strip, Offset(x, 0f), Size(w, size.height), CornerRadius(4.dp.toPx()))
            val h = (size.height * v).coerceAtLeast(2.dp.toPx())
            // Farbeffekte zeigen die Farbe selbst
            val c = if (paramGroup(attribute!!) == ParamGroup.COLOR) lamps.getOrElse(i) { Palette.Track } else Palette.attribute(attribute)
            drawRoundRect(c, Offset(x, if (paramGroup(attribute) == ParamGroup.COLOR) 0f else size.height - h), Size(w, if (paramGroup(attribute) == ParamGroup.COLOR) size.height else h), CornerRadius(4.dp.toPx()))
        }
    }
}
