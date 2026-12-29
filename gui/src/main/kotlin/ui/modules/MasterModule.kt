package archx.gui.ui.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.GrandMaster
import archx.gui.panel.Tile
import archx.gui.panel.TileColor
import archx.gui.panel.TileKind
import archx.gui.panel.TileSize
import archx.gui.panel.patchConflicts
import archx.gui.ui.components.ClickMenu
import archx.gui.ui.components.EmptyState
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.IconButton
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.NameTag
import archx.gui.ui.components.PadButton
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.RightClickMenu
import archx.gui.ui.components.VerticalFader
import archx.gui.ui.theme.Geist
import archx.gui.ui.theme.InnerShape
import archx.gui.ui.theme.Palette
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/** Eigene Kacheln für den Betrieb. Grand Master und Blackout stehen immer in der Kopfzeile. Welche Kacheln da sind, bestimmt man per Rechtsklick oder über "+". */
object MasterModule : PanelModule {
    override val id = "master"
    override val title = "Schnellzugriff"

    private val started = System.currentTimeMillis()

    private fun TileColor.c(): Color = when (this) {
        TileColor.BRAND -> Palette.Brand
        TileColor.ACCENT -> Palette.Danger
        TileColor.WARN -> Palette.Warn
        TileColor.OK -> Palette.Ok
    }

    private fun TileSize.pad(): Dp = when (this) { TileSize.S -> 88.dp; TileSize.M -> 96.dp; TileSize.L -> 128.dp }
    private fun TileSize.fader(): Dp = when (this) { TileSize.S -> 180.dp; TileSize.M -> 260.dp; TileSize.L -> 340.dp }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun Content(ctx: ModuleContext) {
        val board = ctx.master
        PanelFrame(
            title,
            actions = {
                ClickMenu(entries = { addEntries(ctx) }) { open -> IconButton(Glyph.Plus, "Kachel hinzufügen", open, filled = true) }
            },
        ) {
            RightClickMenu(Modifier.fillMaxSize(), entries = {
                addEntries(ctx) + MenuEntry.Divider + MenuEntry.Item("Zurücksetzen", danger = true) { board.reset() }
            }) {
              Box(Modifier.fillMaxSize()) {
                FlowRow(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val anyFader = board.tiles.any { it.kind.fader }
                    for (run in tileRuns(board.tiles)) {
                        if (!anyFader || run.first().kind.fader) {
                            for (t in run) key(t.id) { RightClickMenu(entries = { tileEntries(ctx, t) }) { TileView(ctx, t) } }
                        } else key(run.first().id) {
                            // Tasten neben Fadern stapeln sich, statt eine lange Zeile mit Loch darunter zu bilden
                            FlowRow(
                                Modifier.widthIn(max = stackWidth(run)),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                for (t in run) key(t.id) { RightClickMenu(entries = { tileEntries(ctx, t) }) { TileView(ctx, t) } }
                            }
                        }
                    }
                }
                if (board.tiles.isEmpty()) {
                    EmptyState("Keine Kacheln", "Füge über das Plus oben Fader, Tasten oder die Uhr hinzu.", Glyph.Plus)
                }
              }
            }
        }
    }

    /** Aufeinanderfolgende Kacheln gleicher Art (Fader oder Taste) zusammen, die Reihenfolge bleibt. */
    private fun tileRuns(tiles: List<Tile>): List<List<Tile>> {
        val out = ArrayList<MutableList<Tile>>()
        for (t in tiles) {
            if (out.lastOrNull()?.last()?.kind?.fader == t.kind.fader) out.last() += t else out += mutableListOf(t)
        }
        return out
    }

    /** Breite für höchstens drei Reihen, aber mindestens zwei Tasten nebeneinander. */
    private fun stackWidth(run: List<Tile>): Dp {
        val unit = run.maxOf { it.size.pad() } + 8.dp
        val units = run.sumOf { t -> if (t.kind == TileKind.CLOCK || t.kind == TileKind.STATUS) 2 else 1 }
        return unit * maxOf(2, (units + 2) / 3) - 8.dp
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
                VerticalFader("Grand", gm.level, on, t.size.fader(), width = TileWidth) { gm.changeLevel(it) }
            }
            TileKind.GROUP -> {
                val exists = ctx.groups.groups.any { it.name == t.group }
                FaderTile(t.group.ifBlank { "Gruppe" }) {
                    VerticalFader(t.group.ifBlank { "Gruppe" }, gm.groupLevel(t.group), on && exists, t.size.fader(), width = TileWidth) { gm.setGroupLevel(t.group, it) }
                }
            }
            TileKind.SELECTION -> {
                val picked = ctx.selection.selected.filter { it in dimmers }
                val avg = if (picked.isEmpty()) 0f else picked.map { gm.shown(it) }.average().toFloat()
                FaderTile("Auswahl") {
                    VerticalFader("Auswahl", avg, on && picked.isNotEmpty(), t.size.fader(), width = TileWidth) { v -> picked.forEach { ctx.programmer.set(it, GrandMaster.DIMMER, v) } }
                }
            }
            TileKind.BLACKOUT -> PadButton("Blackout", gm.blackout, { gm.changeBlackout(!gm.blackout) }, enabled = on, color = color, size = pad)
            TileKind.FULL -> PadButton("Voll", false, { dimmers.forEach { ctx.programmer.set(it, GrandMaster.DIMMER, 1f) } }, enabled = on, color = color, size = pad)
            TileKind.CLEAR -> PadButton("Alles 0", false, {
                for (f in ctx.fixtures) for (a in f.attributes) {
                    ctx.programmer.set(f.patchId, a.name, 0f)
                }
            }, enabled = on, color = color, size = pad)
            TileKind.TAP -> TapTile(ctx, color, pad)
            TileKind.CLOCK -> ClockTile(color, pad)
            TileKind.STATUS -> StatusTile(ctx, color, pad)
        }
    }

    @Composable
    private fun TapTile(ctx: ModuleContext, color: Color, size: Dp) {
        val bpm = ctx.playback.bpm
        var lit by remember { mutableStateOf(false) }
        LaunchedEffect(bpm) {
            val beat = 60000L / bpm
            while (true) {
                lit = true; delay(60)
                lit = false; delay((beat - 60).coerceAtLeast(10))
            }
        }
        PadButton("Tap\n$bpm", lit, { ctx.playback.tap(System.currentTimeMillis()) }, color = color, size = size)
    }

    private val clockFmt = DateTimeFormatter.ofPattern("HH:mm:ss")

    @Composable
    private fun ClockTile(color: Color, size: Dp) {
        var now by remember { mutableStateOf(LocalTime.now()) }
        LaunchedEffect(Unit) { while (true) { now = LocalTime.now(); delay(500) } }
        val run = (System.currentTimeMillis() - started) / 1000
        val shape = InnerShape
        Column(
            Modifier.size(size * 2 + 8.dp, size).clip(shape).background(Palette.Strip).padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(clockFmt.format(now), color = color, fontSize = 28.sp, fontWeight = FontWeight.Medium)
            Text("%d:%02d:%02d".format(run / 3600, run / 60 % 60, run % 60), color = Palette.TextLo, fontSize = 12.sp, fontFamily = Geist)
        }
    }

    @Composable
    private fun StatusTile(ctx: ModuleContext, color: Color, size: Dp) {
        val conflicts = remember(ctx.fixtures) { patchConflicts(ctx.fixtures).size }
        val shape = InnerShape
        Column(
            Modifier.size(size * 2 + 8.dp, size).clip(shape).background(Palette.Strip).padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(if (ctx.connected) "Verbunden" else "Getrennt", color = if (ctx.connected) Palette.Ok else Palette.Danger, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text("${ctx.fixtures.size} Fixtures", color = Palette.TextHi, fontSize = 12.sp)
            Text(if (conflicts == 0) "Patch ok" else "$conflicts überlappen", color = if (conflicts == 0) Palette.TextLo else Palette.Danger, fontSize = 12.sp)
        }
    }
}

private val TileWidth = 88.dp

@Composable
private fun FaderTile(label: String, content: @Composable () -> Unit) {
    Column(Modifier.width(TileWidth), horizontalAlignment = Alignment.CenterHorizontally) {
        content()
        Spacer(Modifier.height(6.dp))
        NameTag(label, false, Modifier.fillMaxWidth())
    }
}
