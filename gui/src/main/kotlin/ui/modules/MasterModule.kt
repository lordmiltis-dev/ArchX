package archx.gui.ui.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import archx.gui.panel.GrandMaster
import archx.gui.panel.Tile
import archx.gui.panel.TileColor
import archx.gui.panel.TileKind
import archx.gui.panel.TileSize
import archx.gui.panel.patchConflicts
import archx.gui.panel.tapBpm
import archx.gui.ui.components.ClickMenu
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.PadButton
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.RightClickMenu
import archx.gui.ui.components.SmallButton
import archx.gui.ui.components.VerticalFader
import archx.gui.ui.theme.Palette
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Das Wichtigste auf einen Blick. Welche Kacheln da sind, bestimmt man per Rechtsklick oder über "+". */
object MasterModule : PanelModule {
    override val id = "master"
    override val title = "Master"

    private val started = System.currentTimeMillis()

    private fun TileColor.c(): Color = when (this) {
        TileColor.BRAND -> Palette.Brand
        TileColor.ACCENT -> Palette.Accent
        TileColor.WARN -> Palette.Warn
        TileColor.OK -> Palette.Ok
    }

    private fun TileSize.pad(): Dp = when (this) { TileSize.S -> 72.dp; TileSize.M -> 96.dp; TileSize.L -> 128.dp }
    private fun TileSize.fader(): Dp = when (this) { TileSize.S -> 180.dp; TileSize.M -> 260.dp; TileSize.L -> 340.dp }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun Content(ctx: ModuleContext) {
        val board = ctx.master
        PanelFrame(
            title,
            toolbar = {
                ClickMenu(entries = { addEntries(ctx) }) { open -> SmallButton("+ Kachel", open) }
            },
        ) {
            RightClickMenu(Modifier.fillMaxSize(), entries = {
                addEntries(ctx) + MenuEntry.Divider + MenuEntry.Item("Zurücksetzen", danger = true) { board.reset() }
            }) {
              Box(Modifier.fillMaxSize()) {
                FlowRow(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for (t in board.tiles) {
                        key(t.id) {
                            RightClickMenu(entries = { tileEntries(ctx, t) }) { TileView(ctx, t) }
                        }
                    }
                }
                if (board.tiles.isEmpty()) {
                    Text("Rechtsklick", color = Palette.TextLo, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center))
                }
              }
            }
        }
    }

    private fun addEntries(ctx: ModuleContext): List<MenuEntry> {
        val b = ctx.master
        val out = ArrayList<MenuEntry>()
        out += MenuEntry.Title("Kachel hinzufügen")
        for (k in TileKind.entries) if (k != TileKind.GROUP) out += MenuEntry.Item(k.label) { b.add(k) }
        out += MenuEntry.Divider
        out += MenuEntry.Title("Gruppen-Master")
        val names = ctx.groups.groups.map { it.name }
        if (names.isEmpty()) out += MenuEntry.Item("Keine Gruppen", enabled = false) {}
        for (n in names) out += MenuEntry.Item(n) { b.add(TileKind.GROUP, n) }
        return out
    }

    private fun tileEntries(ctx: ModuleContext, t: Tile): List<MenuEntry> {
        val b = ctx.master
        val out = ArrayList<MenuEntry>()
        out += MenuEntry.Title(if (t.kind == TileKind.GROUP) t.group.ifBlank { t.kind.label } else t.kind.label)
        for (s in TileSize.entries) out += MenuEntry.Item("Größe ${s.name}", checked = t.size == s) { b.update(t.id) { it.copy(size = s) } }
        out += MenuEntry.Divider
        for (c in TileColor.entries) out += MenuEntry.Item(c.name.lowercase().replaceFirstChar { it.uppercase() }, checked = t.color == c) { b.update(t.id) { it.copy(color = c) } }
        out += MenuEntry.Divider
        val i = b.tiles.indexOfFirst { it.id == t.id }
        out += MenuEntry.Item("Nach vorn", enabled = i > 0) { b.move(t.id, -1) }
        out += MenuEntry.Item("Nach hinten", enabled = i < b.tiles.lastIndex) { b.move(t.id, 1) }
        out += MenuEntry.Divider
        out += MenuEntry.Item("Entfernen", danger = true) { b.remove(t.id) }
        return out
    }

    @Composable
    private fun TileView(ctx: ModuleContext, t: Tile) {
        val gm = ctx.master.gm
        val color = t.color.c()
        val pad = t.size.pad()
        val on = ctx.connected
        val dimmers = ctx.fixtures.filter { f -> f.attributes.any { it.name == GrandMaster.DIMMER } }.map { it.patchId }
        when (t.kind) {
            TileKind.GRAND -> FaderTile("Grand") {
                VerticalFader("Grand", gm.level, on, t.size.fader()) { gm.changeLevel(it) }
            }
            TileKind.GROUP -> {
                val exists = ctx.groups.groups.any { it.name == t.group }
                FaderTile(t.group.ifBlank { "Gruppe" }) {
                    VerticalFader(t.group.ifBlank { "Gruppe" }, gm.groupLevel(t.group), on && exists, t.size.fader()) { gm.setGroupLevel(t.group, it) }
                }
            }
            TileKind.SELECTION -> {
                val picked = ctx.selection.selected.filter { it in dimmers }
                val avg = if (picked.isEmpty()) 0f else picked.map { gm.shown(it) }.average().toFloat()
                FaderTile("Auswahl") {
                    VerticalFader("Auswahl", avg, on && picked.isNotEmpty(), t.size.fader()) { gm.setBase(picked, it) }
                }
            }
            TileKind.BLACKOUT -> PadButton("Blackout", gm.blackout, { gm.changeBlackout(!gm.blackout) }, enabled = on, color = color, size = pad)
            TileKind.FULL -> PadButton("Voll", false, { gm.setBase(dimmers, 1f) }, enabled = on, color = color, size = pad)
            TileKind.CLEAR -> PadButton("Alles 0", false, {
                for (f in ctx.fixtures) for (a in f.attributes) {
                    if (a.name == GrandMaster.DIMMER) gm.setBase(listOf(f.patchId), 0f) else ctx.model.setValueFromUser(f.patchId, a.name, 0f)
                }
            }, enabled = on, color = color, size = pad)
            TileKind.TAP -> TapTile(color, pad)
            TileKind.CLOCK -> ClockTile(color, pad)
            TileKind.STATUS -> StatusTile(ctx, color, pad)
        }
    }

    @Composable
    private fun TapTile(color: Color, size: Dp) {
        val taps = remember { mutableStateListOf<Long>() }
        var bpm by remember { mutableStateOf<Int?>(null) }
        var lit by remember { mutableStateOf(false) }
        LaunchedEffect(bpm) {
            val b = bpm ?: return@LaunchedEffect
            val beat = 60000L / b
            while (true) {
                lit = true; delay(60)
                lit = false; delay((beat - 60).coerceAtLeast(10))
            }
        }
        PadButton("Tap\n${bpm ?: "–"}", lit, {
            val now = System.currentTimeMillis()
            if (taps.isNotEmpty() && now - taps.last() > 2500) taps.clear()
            taps += now
            tapBpm(taps.toList())?.let { bpm = it }
        }, color = color, size = size)
    }

    private val clockFmt = DateTimeFormatter.ofPattern("HH:mm:ss")

    @Composable
    private fun ClockTile(color: Color, size: Dp) {
        var now by remember { mutableStateOf(LocalTime.now()) }
        LaunchedEffect(Unit) { while (true) { now = LocalTime.now(); delay(500) } }
        val run = (System.currentTimeMillis() - started) / 1000
        val shape = RoundedCornerShape(6.dp)
        Column(
            Modifier.size(size * 2 + 12.dp, size).clip(shape).background(Palette.Strip).border(1.dp, Palette.Line, shape).padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(clockFmt.format(now), color = color, fontSize = 20.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
            Text("%d:%02d:%02d".format(run / 3600, run / 60 % 60, run % 60), color = Palette.TextLo, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        }
    }

    @Composable
    private fun StatusTile(ctx: ModuleContext, color: Color, size: Dp) {
        val conflicts = remember(ctx.fixtures) { patchConflicts(ctx.fixtures).size }
        val shape = RoundedCornerShape(6.dp)
        Column(
            Modifier.size(size * 2 + 12.dp, size).clip(shape).background(Palette.Strip).border(1.dp, Palette.Line, shape).padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(if (ctx.connected) "Verbunden" else "Getrennt", color = if (ctx.connected) Palette.Ok else Palette.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("${ctx.fixtures.size} Fixtures", color = Palette.TextHi, fontSize = 12.sp)
            Text(if (conflicts == 0) "Patch ok" else "$conflicts überlappen", color = if (conflicts == 0) Palette.TextLo else Palette.Accent, fontSize = 12.sp)
        }
    }
}

@Composable
private fun FaderTile(label: String, content: @Composable () -> Unit) {
    Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        content()
        Text(label, color = Palette.TextMid, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    }
}
