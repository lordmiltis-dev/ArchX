package archx.gui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.Cue
import archx.gui.panel.Slot
import archx.gui.panel.cueNumber
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.Icon
import archx.gui.ui.components.IconButton
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.PoolShape
import archx.gui.ui.components.RightClickMenu
import archx.gui.ui.components.Swatches
import archx.gui.ui.components.VerticalFader
import archx.gui.ui.components.card
import archx.gui.ui.components.clickWithModifiers
import archx.gui.ui.components.focusRing
import archx.gui.ui.components.hold
import archx.gui.ui.components.hoverFill
import archx.gui.panel.Place
import archx.gui.panel.Pool
import archx.gui.ui.modules.ModuleContext
import archx.gui.ui.modules.cuePictures
import archx.gui.ui.modules.cuelistEntries
import archx.gui.ui.modules.fromLeft
import archx.gui.ui.modules.groupEntries
import archx.gui.ui.modules.lampColor
import archx.gui.ui.modules.pressCuelist
import archx.gui.ui.modules.pressGroup
import archx.gui.ui.theme.Palette
import kotlin.math.roundToInt

private const val PerBank = 10

/** Zehn Plätze je Bank, entweder Cuelists oder Gruppen-Master. Es sind dieselben Plätze wie in den Pools. */
@Composable
fun PlaybackBar(ctx: ModuleContext, tall: Boolean, modifier: Modifier = Modifier) {
    val c = ctx.console
    var bank by remember(c.groupMasters) { mutableIntStateOf(0) }
    val last = (if (c.groupMasters) ctx.groups.groups.maxOfOrNull { it.slot } else ctx.cues.lists.maxOfOrNull { it.slot }) ?: 0
    val banks = maxOf((last + PerBank - 1) / PerBank + 1, 2)
    Row(modifier.fillMaxHeight().card().padding(7.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        val tabs: @Composable (Modifier) -> Unit = { m ->
            for ((label, groups) in listOf("Cues" to false, "Gruppen" to true)) {
                val on = c.groupMasters == groups
                Box(
                    m.fillMaxWidth().focusRing(PoolShape).clip(PoolShape).hoverFill(if (on) Palette.Raised else Color.Transparent, if (on) Palette.Raised else Palette.Hover)
                        .semantics { selected = on; contentDescription = if (groups) "Gruppen-Master zeigen" else "Cuelists zeigen" }.clickable(role = Role.Tab) { c.groupMasters = groups },
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = if (on) Palette.TextHi else Palette.TextMid, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
            }
        }
        if (!tall) Column(Modifier.width(64.dp).fillMaxHeight()) { tabs(Modifier.weight(1f)) }
        Column(Modifier.width(70.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = if (tall) Arrangement.spacedBy(5.dp) else Arrangement.Center) {
            if (tall) { tabs(Modifier.height(36.dp)); Spacer(Modifier.weight(1f)) }
            Text("Bank ${bank + 1}", color = Palette.TextHi, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Row {
                IconButton(Glyph.ChevronLeft, "Vorige Bank", { bank-- }, enabled = bank > 0)
                IconButton(Glyph.ChevronRight, "Nächste Bank", { bank++ }, enabled = bank < banks - 1)
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val w = maxOf((maxWidth - 5.dp * (PerBank - 1)) / PerBank, if (tall) 108.dp else 88.dp)
            Row(Modifier.fillMaxHeight().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (i in 1..PerBank) {
                    val slot = bank * PerBank + i
                    key(slot, c.groupMasters) { if (c.groupMasters) GroupMaster(ctx, slot, tall, Modifier.width(w)) else ListPlayback(ctx, slot, tall, Modifier.width(w)) }
                }
            }
        }
    }
}

/** Rahmen eines Platzes: Kopf zum Antippen, darunter ausgeklappt [body], sonst nur der Pegel. */
@Composable
private fun Slot(ctx: ModuleContext, pool: Pool, slot: Int, name: String?, note: String?, level: Float, lit: Boolean, live: Boolean, tall: Boolean, modifier: Modifier, mark: Color?, art: List<Color>?, menu: () -> List<MenuEntry>, onPress: () -> Unit, body: @Composable RowScope.() -> Unit) {
    val armed = ctx.console.armed(Place(pool, slot), name != null)
    val source = ctx.console.source == Place(pool, slot)
    RightClickMenu(modifier, entries = menu) {
        Column(
            Modifier.fillMaxSize().clip(PoolShape).background(if (source) Palette.LineStrong else if (name == null) Color.Transparent else Palette.Inset)
                .border(1.dp, if (armed) Palette.Warn else if (lit || source) Palette.Primary else if (name == null) Palette.Line else Color.Transparent, PoolShape),
        ) {
            Column(
                Modifier.fillMaxWidth().then(if (tall && name != null) Modifier else Modifier.weight(1f))
                    .semantics { role = Role.Button; selected = lit; contentDescription = "Playback $slot ${name ?: "frei"}" }
                    .clickWithModifiers { _, _ -> onPress() }.padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("$slot", color = mark ?: Palette.TextLo, fontSize = 12.sp, lineHeight = 15.sp)
                    Spacer(Modifier.weight(1f))
                    if (note != null) Text(note, color = if (live) Palette.Ok else Palette.TextMid, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (name != null) Text(name, color = Palette.TextHi, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (name == null) return@Column
            if (!tall) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(Palette.Strip)) { Box(Modifier.fillMaxHeight().fillMaxWidth(level).background(if (live) Palette.Ok else Palette.Primary)) }
                return@Column
            }
            if (art != null) Swatches(art, Modifier.fillMaxWidth().padding(horizontal = 7.dp).padding(bottom = 5.dp).height(6.dp))
            Row(Modifier.weight(1f).fillMaxWidth().padding(start = 7.dp, end = 7.dp, bottom = 7.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), content = body)
        }
    }
}

@Composable
private fun RowScope.Master(name: String, level: Float, enabled: Boolean, onChange: (Float) -> Unit) {
    BoxWithConstraints(Modifier.weight(1f)) { VerticalFader("Master $name", level, enabled, maxHeight, width = maxWidth, shape = PoolShape, onValueChange = onChange) }
}

@Composable
private fun ListPlayback(ctx: ModuleContext, slot: Int, tall: Boolean, modifier: Modifier) {
    val l = ctx.cues.at(slot)
    val engine = ctx.playback
    val run = l?.let { engine.run(it.id) }
    val level = l?.let { engine.level(it.id) } ?: 0f
    val pictures = cuePictures(ctx, l)
    // die Farbfelder zeigen, was der nächste Go bringt; zugeklappt zeigt der Balken die Blende, sonst gäbe es dort nichts zu sehen
    Slot(
        ctx, Pool.LIST, slot, l?.name, run?.cue?.let { "Cue ${cueNumber(it.number)}" } ?: if (run != null) "endet" else null, if (run != null) run.progress else 0f,
        l != null && l.id == ctx.mainList?.id, run != null, tall, modifier, l?.let { Palette.mark(it.color) }, if (l == null || l.cues.isEmpty()) null else fromLeft(ctx, pictures[(l.after(run?.cue?.number) ?: run?.cue ?: l.cues.first()).id].orEmpty()), { cuelistEntries(ctx, slot) }, { pressCuelist(ctx, slot) },
    ) {
        if (l == null) return@Slot
        Master(l.name, level, ctx.connected) { engine.setLevel(l.id, it) }
        Column(Modifier.weight(0.9f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            val next = l.after(run?.cue?.number)
            Column(
                Modifier.fillMaxWidth().weight(1.5f).focusRing(PoolShape).clip(PoolShape).hoverFill(if (run?.cue != null) Palette.Ok else Palette.Strip, if (run?.cue != null) Palette.Ok else Palette.Hover)
                    .semantics { contentDescription = "Go ${l.name}" }.clickable(enabled = ctx.connected && (next != null || run?.paused == true), role = Role.Button) { engine.go(l.id) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                val ink = if (run?.cue != null) Palette.Ink else Palette.TextHi
                Text(if (run?.paused == true) "Weiter" else "Go", color = ink, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            for ((label, on, act) in listOf(Triple("Zurück", run?.cue?.let { l.before(it.number) } != null) { engine.back(l.id) }, Triple("Stopp", run?.cue != null) { engine.release(l.id) })) Box(
                Modifier.fillMaxWidth().weight(1f).focusRing(PoolShape).clip(PoolShape).hoverFill(Palette.Strip, if (on) Palette.Hover else Palette.Strip)
                    .semantics { contentDescription = "$label ${l.name}" }.clickable(enabled = on, role = Role.Button, onClick = act),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (on) Palette.TextHi else Palette.TextLo, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
        }
    }
}

@Composable
private fun GroupMaster(ctx: ModuleContext, slot: Int, tall: Boolean, modifier: Modifier) {
    val g = ctx.groups.at(slot)
    val gm = ctx.master.gm
    val level = if (g == null) 0f else gm.groupLevel(g.name)
    Slot(
        ctx, Pool.GROUP, slot, g?.name, if (g != null && !tall) "${(level * 100).roundToInt()} %" else null, level,
        g != null && g.ids.isNotEmpty() && ctx.selection.selected.containsAll(g.ids), false, tall, modifier, null, g?.ids?.map { lampColor(ctx.lights[it]) }?.ifEmpty { null }, { groupEntries(ctx, slot) }, { pressGroup(ctx, slot) },
    ) {
        if (g == null) return@Slot
        Master(g.name, level, ctx.connected) { gm.setGroupLevel(g.name, it) }
        val on = g.name in gm.flashing
        Column(
            Modifier.weight(0.8f).fillMaxHeight().clip(PoolShape).hoverFill(if (on) Palette.Warn else Palette.Strip, if (on) Palette.Warn else Palette.Hover)
                .hold("Flash ${g.name}", on, ctx.connected, { gm.flash(g.name, true) }, { gm.flash(g.name, false) }),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            val ink = if (on) Palette.Ink else Palette.TextHi
            Icon(Glyph.Bolt, ink, size = 15.dp)
            Text("Flash", color = ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}
