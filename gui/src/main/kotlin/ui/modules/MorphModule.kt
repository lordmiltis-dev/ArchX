package archx.gui.ui.modules

import archx.gui.panel.Look
import archx.gui.panel.Channel
import archx.gui.panel.GrandMaster
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.Fx
import archx.gui.panel.MorphCorner
import archx.gui.panel.Programmer
import archx.gui.panel.Rgb
import archx.gui.panel.picture
import archx.gui.ui.components.ClickMenu
import archx.gui.ui.components.Hint
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.PoolShape
import archx.gui.ui.components.SmallButton
import archx.gui.ui.components.XYPad
import archx.gui.ui.components.focusRing
import archx.gui.ui.components.hoverFill
import archx.gui.ui.theme.InnerShape
import archx.gui.ui.theme.Palette

/** Vier Bilder in den Ecken, mit dem Finger stufenlos dazwischen. */
object MorphModule : PanelModule {
    override val id = "morph"
    override val title = "Morph"
    private val names = listOf("Links oben", "Rechts oben", "Links unten", "Rechts unten")

    @Composable
    override fun Content(ctx: ModuleContext) {
        val m = ctx.morph
        val presets = ctx.presets.presets.toList()
        val colors = m.corners.map { c -> remember(c, presets, ctx.fixtures) { c?.let { tone(picture(lit(ctx, it.looks), ctx.fixtures, ctx.presets::resolve).values) } ?: Color(0xFF141516) } }
        PanelFrame(title, subtitle = if (m.ready) null else "Belege mindestens zwei Ecken", actions = {
            Hint("Der Punkt wandert im Takt von selbst") { SmallButton("Treiben lassen", { m.drifting = !m.drifting }, active = m.drifting, enabled = m.ready && ctx.connected, activeColor = Palette.Ok) }
        }) {
            Column(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Corners(ctx, 0, colors)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Canvas(Modifier.fillMaxSize().clip(InnerShape)) {
                        val rows = 48
                        for (r in 0 until rows) {
                            val t = (r + 0.5f) / rows
                            drawRect(Brush.horizontalGradient(listOf(lerp(colors[0], colors[2], t), lerp(colors[1], colors[3], t))), Offset(0f, size.height * r / rows), Size(size.width, size.height / rows + 1f))
                        }
                    }
                    XYPad("Morph-Fläche", m.x, m.y, { x, y -> m.drifting = false; m.move(x, y) }, Modifier.fillMaxSize(), enabled = m.ready && ctx.connected)
                }
                Corners(ctx, 2, colors)
            }
        }
    }

    @Composable
    private fun Corners(ctx: ModuleContext, from: Int, colors: List<Color>) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in from..from + 1) ClickMenu({ entries(ctx, i) }, Modifier.weight(1f)) { open ->
            val c = ctx.morph.corners[i]
            Row(
                Modifier.fillMaxWidth().height(34.dp).focusRing(PoolShape).clip(PoolShape).hoverFill(if (c == null) Palette.Inset else Palette.Strip, Palette.Hover)
                    .semantics { contentDescription = "Ecke ${names[i]}" }.clickable(role = Role.Button, onClick = open).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(12.dp).background(colors[i], CircleShape).border(1.dp, Palette.LineStrong, CircleShape))
                Text(c?.name ?: names[i], color = if (c == null) Palette.TextLo else Palette.TextHi, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    private fun entries(ctx: ModuleContext, i: Int): List<MenuEntry> = buildList {
        val m = ctx.morph
        add(MenuEntry.Title(names[i]))
        add(MenuEntry.Item("Programmer merken", enabled = ctx.programmer.size > 0) { m.corners[i] = MorphCorner("Bild ${i + 1}", ctx.programmer.looks()) })
        val list = ctx.mainList
        if (list != null && list.cues.isNotEmpty()) {
            add(MenuEntry.Title("Cues aus ${list.name}"))
            for (c in list.cues.take(10)) add(MenuEntry.Item(c.name) { m.corners[i] = MorphCorner(c.name, list.state(c)) })
        }
        if (m.corners[i] != null) { add(MenuEntry.Divider); add(MenuEntry.Item("Ecke leeren") { m.corners[i] = null }) }
    }
}

/** Bilder ohne Dimmerwert zeigen ihre Farbe trotzdem, sonst wäre die Ecke schwarz. */
private fun lit(ctx: ModuleContext, looks: Map<Channel, Look>): Map<Channel, Look> =
    looks.keys.map { it.first to GrandMaster.DIMMER }.filter { it !in looks && ctx.has(it.first, it.second) }.associateWith { Look(1f) } + looks

/** Eine Farbe für viele Lampen, helle zählen mehr. */
fun tone(lights: Collection<Rgb>): Color {
    val power = lights.sumOf { maxOf(it.r, it.g, it.b).toDouble() }.toFloat()
    if (power <= 0.01f) return Palette.Track
    fun mean(f: (Rgb) -> Float) = lights.sumOf { f(it).toDouble() }.toFloat() / power
    return lampColor(Rgb(mean { it.r }, mean { it.g }, mean { it.b }).let { c -> val k = power / lights.size; Rgb(c.r * k, c.g * k, c.b * k) })
}
