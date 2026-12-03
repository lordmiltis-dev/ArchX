package archx.gui.ui.modules

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.guilink.FixtureView
import archx.gui.panel.AddRequest
import archx.gui.panel.DMX_SIZE
import archx.gui.panel.FlagChange
import archx.gui.panel.PatchMeta
import archx.gui.panel.PatchResult
import archx.gui.panel.Slot
import archx.gui.panel.channels
import archx.gui.panel.lastAddress
import archx.gui.panel.patchConflicts
import archx.gui.panel.planAddresses
import archx.gui.panel.slot
import archx.gui.ui.components.CellEdit
import archx.gui.ui.components.FormDialog
import archx.gui.ui.components.FormField
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.RightClickMenu
import archx.gui.ui.components.SearchField
import archx.gui.ui.components.SmallButton
import archx.gui.ui.components.hoverFill
import archx.gui.ui.theme.Palette

/** Patch: Liste mit Direktbearbeitung, Gerätedialog und 512er-Raster. Ohne PatchService nur Anzeige. */
object PatchModule : PanelModule {
    override val id = "patch"
    override val title = "Patch"

    private enum class Col { NR, NAME, TYP, MODE, UNI, ADR, KAN, FLAGS }

    private val W = mapOf(Col.NR to 52.dp, Col.TYP to 120.dp, Col.MODE to 52.dp, Col.UNI to 44.dp, Col.ADR to 104.dp, Col.KAN to 52.dp, Col.FLAGS to 56.dp)
    private val RIGHT = listOf(Col.TYP, Col.MODE, Col.UNI, Col.ADR, Col.KAN, Col.FLAGS)
    private val PAD = 12.dp

    private sealed interface Line {
        data class Head(val uni: Int, val used: Int, val count: Int) : Line
        data class Item(val f: FixtureView) : Line
    }

    @Composable
    override fun Content(ctx: ModuleContext) {
        val svc = ctx.patch
        var query by remember { mutableStateOf("") }
        var grid by remember { mutableStateOf(false) }
        var dialog by remember { mutableStateOf<String?>(null) }
        var dialogIds by remember { mutableStateOf<List<Int>>(emptyList()) }
        var editing by remember { mutableStateOf<Pair<Int, Col>?>(null) }
        val closed = remember { androidx.compose.runtime.mutableStateListOf<Int>() }

        val q = query.trim()
        val conflicts = remember(ctx.fixtures) { patchConflicts(ctx.fixtures) }
        fun num(f: FixtureView) = svc?.meta(f.patchId)?.number ?: f.patchId
        val lines = remember(ctx.fixtures, q, closed.toList()) {
            val shown = ctx.fixtures.filter { q.isEmpty() || it.name.contains(q, true) || num(it).toString() == q }
            val out = ArrayList<Line>()
            val patched = shown.filter { it.slot() != null }.groupBy { it.universe }.toSortedMap()
            for ((u, list) in patched) {
                val sorted = list.sortedWith(compareBy({ it.address }, { it.patchId }))
                out += Line.Head(u, sorted.sumOf { it.channels() }, sorted.size)
                if (u !in closed) sorted.forEach { out += Line.Item(it) }
            }
            val free = shown.filter { it.slot() == null }.sortedBy { num(it) }
            if (free.isNotEmpty()) {
                out += Line.Head(0, 0, free.size)
                if (0 !in closed) free.forEach { out += Line.Item(it) }
            }
            out
        }
        val order = lines.filterIsInstance<Line.Item>().map { it.f.patchId }
        val sel = ctx.selection.selected

        fun report(r: PatchResult): String? = when (r) {
            is PatchResult.Ok -> { r.text?.let { ctx.toasts.show(it) }; null }
            is PatchResult.Fail -> { ctx.toasts.show(r.text, error = true); r.text }
        }

        fun openFor(kind: String) { dialogIds = order.filter { it in sel }; dialog = kind }

        fun menu(): List<MenuEntry> {
            val s = svc
            val ids = order.filter { it in sel }
            val out = ArrayList<MenuEntry>()
            if (s == null) return selectionEntries(ctx, order)
            val has = ids.isNotEmpty()
            out += MenuEntry.Item("Patchen …") { openFor("add") }
            out += MenuEntry.Divider
            out += MenuEntry.Item("Neu adressieren …", enabled = has) { openFor("readdress") }
            out += MenuEntry.Item("Neu nummerieren …", enabled = has) { openFor("renumber") }
            out += MenuEntry.Item("Umbenennen …", enabled = has) { openFor("rename") }
            val metas = ids.mapNotNull { s.meta(it) }
            val type = metas.map { it.typeId }.distinct().singleOrNull()?.let { t -> s.types.firstOrNull { it.id == t } }
            if (type != null && type.modes.size > 1) {
                for (m in type.modes) out += MenuEntry.Item("Mode ${m.name}", checked = metas.all { it.mode == m.name }) { report(s.setMode(ids, m.name)) }
            }
            if (has && metas.isNotEmpty()) {
                fun flag(label: String, get: (PatchMeta) -> Boolean, change: (Boolean) -> FlagChange) {
                    val all = metas.all(get)
                    out += MenuEntry.Item(label, checked = all) { report(s.setFlags(ids, change(!all))) }
                }
                flag("Invert Pan", { it.invertPan }) { FlagChange(invertPan = it) }
                flag("Invert Tilt", { it.invertTilt }) { FlagChange(invertTilt = it) }
                flag("Virtual Dimmer", { it.virtualDimmer }) { FlagChange(virtualDimmer = it) }
            }
            out += MenuEntry.Divider
            out += MenuEntry.Item("Entpatchen", enabled = has) { report(s.unpatch(ids)) }
            out += MenuEntry.Item("Duplizieren", enabled = has) { report(s.duplicate(ids)) }
            out += MenuEntry.Item("Löschen", danger = true, enabled = has) { report(s.remove(ids)); ctx.selection.clear() }
            out += MenuEntry.Divider
            out += MenuEntry.Item("Rückgängig", enabled = s.canUndo) { report(s.undo()) }
            out += MenuEntry.Divider
            out += selectionEntries(ctx, order)
            return out
        }

        fun commitEdit(f: FixtureView, col: Col, text: String) {
            val s = svc ?: return
            val n = text.toIntOrNull()
            val r = when (col) {
                Col.NAME -> s.rename(listOf(f.patchId), text)
                Col.NR -> if (n == null) PatchResult.Fail("Zahl erwartet") else s.setNumber(f.patchId, n)
                Col.UNI -> if (n == null) PatchResult.Fail("Zahl erwartet") else if (n == 0) s.setAddress(f.patchId, 0, 0) else s.setAddress(f.patchId, n, f.address.takeIf { it > 0 } ?: 1)
                Col.ADR -> if (n == null) PatchResult.Fail("Zahl erwartet") else if (n == 0) s.setAddress(f.patchId, 0, 0) else s.setAddress(f.patchId, f.universe.takeIf { it > 0 } ?: 1, n)
                else -> return
            }
            report(r)
        }

        PanelFrame(
            title,
            toolbar = {
                if (svc != null) {
                    SmallButton("+ Patchen", { openFor("add") })
                    SmallButton("Zurück", { report(svc.undo()) }, enabled = svc.canUndo)
                }
                SmallButton("Liste", { grid = false }, active = !grid)
                SmallButton("Raster", { grid = true }, active = grid)
                Spacer(Modifier.weight(1f))
                SearchField(query, { query = it }, Modifier.widthIn(min = 100.dp, max = 180.dp).weight(1f, fill = false), "Filtern")
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                RightClickMenu(Modifier.fillMaxSize(), entries = { menu() }) {
                    Box(Modifier.fillMaxSize()) {
                        if (grid) {
                            UniverseGrid(ctx, conflicts)
                        } else {
                            LazyColumn(Modifier.fillMaxSize()) {
                                item {
                                    Row(Modifier.fillMaxWidth().height(30.dp).background(Palette.Strip).padding(horizontal = PAD), verticalAlignment = Alignment.CenterVertically) {
                                        Head("Nr", W[Col.NR])
                                        Head("Name", null)
                                        Head("Typ", W[Col.TYP]); Head("Mode", W[Col.MODE]); Head("Uni", W[Col.UNI])
                                        Head("Adresse", W[Col.ADR]); Head("Kan.", W[Col.KAN]); Head("Flags", W[Col.FLAGS])
                                    }
                                }
                                items(lines, key = { if (it is Line.Head) "h${it.uni}" else "f${(it as Line.Item).f.patchId}" }) { line ->
                                    when (line) {
                                        is Line.Head -> GroupHead(line, line.uni in closed) { if (line.uni in closed) closed.remove(line.uni) else closed.add(line.uni) }
                                        is Line.Item -> {
                                            val f = line.f
                                            RightClickMenu(
                                                Modifier.fillMaxWidth(),
                                                onOpen = { if (f.patchId !in sel) ctx.selection.click(f.patchId, order, false, false) },
                                                entries = { menu() },
                                            ) {
                                                PatchRow(ctx, f, num(f), f.patchId in sel, f.patchId in conflicts, editing?.takeIf { it.first == f.patchId }?.second, svc?.meta(f.patchId)?.let { m -> svc.types.firstOrNull { it.id == m.typeId }?.label to m },
                                                    onClick = { c, s -> ctx.selection.click(f.patchId, order, c, s) },
                                                    onEdit = { col -> if (svc != null && col in listOf(Col.NR, Col.NAME, Col.UNI, Col.ADR)) editing = f.patchId to col },
                                                    onDone = { col, text -> editing = null; if (text != null) commitEdit(f, col, text) })
                                            }
                                        }
                                    }
                                }
                            }
                            if (lines.isEmpty()) Text("Leer", color = Palette.TextLo, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center))
                        }
                        if (conflicts.isNotEmpty()) {
                            Text(
                                "${conflicts.size} überlappen", color = Palette.Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                            )
                        }
                    }
                }
                val s = svc
                if (s != null) when (dialog) {
                    "add" -> AddDialog(ctx, { dialog = null }, ::report)
                    "readdress" -> FormDialog(
                        "Neu adressieren", listOf(
                            FormField("Universe", dialogIds.firstOrNull()?.let { id -> ctx.fixtures.firstOrNull { it.patchId == id }?.universe?.takeIf { it > 0 } }?.toString() ?: "1"),
                            FormField("Adresse", "1"), FormField("Lücke", "0"),
                        ), "Übernehmen", { dialog = null },
                        onOk = { v ->
                            val u = v[0].toIntOrNull(); val a = v[1].toIntOrNull(); val g = v[2].toIntOrNull()
                            if (u == null || a == null || g == null) "Zahlen erwartet"
                            else report(s.readdress(dialogIds, u, a, g)).also { if (it == null) dialog = null }
                        },
                    )
                    "renumber" -> FormDialog(
                        "Neu nummerieren", listOf(FormField("Ab Nr.", "1")), "Übernehmen", { dialog = null },
                        onOk = { v -> v[0].toIntOrNull()?.let { n -> report(s.renumber(dialogIds, n)).also { if (it == null) dialog = null } } ?: "Zahl erwartet" },
                    )
                    "rename" -> FormDialog(
                        "Umbenennen", listOf(FormField("Name", "Spot #")), "Übernehmen", { dialog = null },
                        preview = { v -> if (v[0].isBlank()) null else dialogIds.take(3).indices.joinToString(", ") { archx.gui.panel.nameFor(v[0], it, dialogIds.size) } },
                        onOk = { v -> report(s.rename(dialogIds, v[0])).also { if (it == null) dialog = null } },
                    )
                }
            }
        }
    }

    @Composable
    private fun AddDialog(ctx: ModuleContext, onClose: () -> Unit, report: (PatchResult) -> String?) {
        val s = ctx.patch ?: return
        val taken = ctx.fixtures.mapNotNull { it.slot() }
        val nextFree = remember {
            planAddresses(taken, 1, 1, 1, 1, 0)?.firstOrNull()
        }
        val maxNr = ctx.fixtures.maxOfOrNull { s.meta(it.patchId)?.number ?: it.patchId } ?: 0
        val labels = s.types.associateBy { it.label }
        fun modes(v: List<String>) = (labels[v[0]] ?: s.types.first()).modes.map { it.name }
        fun channels(v: List<String>): Int {
            val t = labels[v[0]] ?: s.types.first()
            return (t.modes.firstOrNull { it.name == v[1] } ?: t.modes.first()).attributes.size
        }
        FormDialog(
            "Patchen",
            listOf(
                FormField("Typ", s.types.first().label) { s.types.map { it.label } },
                FormField("Mode", "") { v -> modes(v) },
                FormField("Anzahl", "1"),
                FormField("Nr. ab", "${maxNr + 1}"),
                FormField("Name", s.types.first().name + " #"),
                FormField("Universe", "${nextFree?.universe ?: 1}"),
                FormField("Adresse", "${nextFree?.first ?: 1}"),
                FormField("Lücke", "0"),
            ),
            "Patchen", onClose,
            preview = { v ->
                val n = v[2].toIntOrNull(); val u = v[5].toIntOrNull(); val a = v[6].toIntOrNull(); val g = v[7].toIntOrNull()
                if (n == null || u == null || a == null || g == null) null
                else {
                    val plan = planAddresses(taken, channels(v), n, u, a, g)
                    if (plan == null) "Kein Platz" else {
                        val first = plan.first(); val last = plan.last()
                        "U${first.universe}.${first.first} – U${last.universe}.${last.last}"
                    }
                }
            },
            onOk = { v ->
                val n = v[2].toIntOrNull(); val nr = v[3].toIntOrNull(); val u = v[5].toIntOrNull(); val a = v[6].toIntOrNull(); val g = v[7].toIntOrNull()
                if (n == null || nr == null || u == null || a == null || g == null) "Zahlen erwartet"
                else {
                    val t = labels[v[0]] ?: s.types.first()
                    report(s.add(AddRequest(t.id, v[1], n, nr, v[4], u, a, g))).also { if (it == null) onClose() }
                }
            },
        )
    }

    @Composable
    private fun GroupHead(h: Line.Head, closed: Boolean, toggle: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().height(26.dp).hoverFill(Palette.Strip, Palette.Hover)
                .pointerInput(Unit) { detectTapGestures { toggle() } }.padding(horizontal = PAD),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (closed) "▸" else "▾", color = Palette.TextLo, fontSize = 11.sp, modifier = Modifier.width(16.dp))
            Text(if (h.uni == 0) "Ungepatcht" else "Universe ${h.uni}", color = if (h.uni == 0) Palette.TextLo else Palette.TextHi, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(if (h.uni == 0) "${h.count}" else "${h.used}/$DMX_SIZE · ${h.count}", color = Palette.TextLo, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
    }

    @Composable
    private fun PatchRow(
        ctx: ModuleContext,
        f: FixtureView,
        number: Int,
        on: Boolean,
        bad: Boolean,
        editCol: Col?,
        info: Pair<String?, PatchMeta>?,
        onClick: (Boolean, Boolean) -> Unit,
        onEdit: (Col) -> Unit,
        onDone: (Col, String?) -> Unit,
    ) {
        val dens = LocalDensity.current
        var width by remember { mutableIntStateOf(0) }
        val patched = f.slot() != null
        val base = if (on) Palette.Select.copy(alpha = 0.26f) else Color.Transparent
        val hover = if (on) Palette.Select.copy(alpha = 0.36f) else Palette.Hover
        val dim = if (patched) Palette.TextHi else Palette.TextLo

        fun colAt(x: Float): Col {
            with(dens) {
                val left = (PAD + W.getValue(Col.NR)).toPx()
                if (x < left) return Col.NR
                var edge = width - PAD.toPx() - RIGHT.sumOf { W.getValue(it).toPx().toDouble() }.toFloat()
                if (x < edge) return Col.NAME
                for (c in RIGHT) { edge += W.getValue(c).toPx(); if (x < edge) return c }
            }
            return Col.FLAGS
        }

        Row(
            Modifier.fillMaxWidth().height(30.dp).hoverFill(base, hover).onSizeChanged { width = it.width }
                .rowTaps(onClick) { x -> onEdit(colAt(x)) }
                .padding(horizontal = PAD),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cell(Col.NR, "$number", Palette.TextLo, true, editCol, onDone)
            Cell(Col.NAME, f.name, dim, false, editCol, onDone, bold = true)
            Cell(Col.TYP, info?.first ?: "–", Palette.TextLo, false, editCol, onDone)
            Cell(Col.MODE, info?.second?.mode ?: "–", Palette.TextLo, true, editCol, onDone)
            Cell(Col.UNI, if (patched) "${f.universe}" else "–", Palette.TextLo, true, editCol, onDone)
            Cell(
                Col.ADR, if (patched) "${f.address.toString().padStart(3, '0')}–${f.lastAddress().toString().padStart(3, '0')}" else "–",
                if (bad) Palette.Accent else dim, true, editCol, onDone, editText = if (patched) "${f.address}" else "0",
            )
            Cell(Col.KAN, "${f.channels()}", Palette.TextLo, true, editCol, onDone)
            val m = info?.second
            val flags = listOfNotNull("P".takeIf { m?.invertPan == true }, "T".takeIf { m?.invertTilt == true }, "V".takeIf { m?.virtualDimmer == true }).joinToString(" ")
            Cell(Col.FLAGS, flags, Palette.Brand, true, editCol, onDone)
        }
    }

    @Composable
    private fun RowScope.Cell(
        col: Col,
        text: String,
        color: Color,
        mono: Boolean,
        editCol: Col?,
        onDone: (Col, String?) -> Unit,
        bold: Boolean = false,
        editText: String = text,
    ) {
        val w = W[col]
        val mod = if (w == null) Modifier.weight(1f) else Modifier.width(w)
        if (editCol == col) {
            Box(mod.padding(end = 6.dp)) { CellEdit(editText, mono = mono) { onDone(col, it) } }
        } else {
            Text(
                text, color = color, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontFamily = if (mono) FontFamily.Monospace else null,
                fontWeight = if (bold) FontWeight.SemiBold else null,
                modifier = mod,
            )
        }
    }

    @Composable
    private fun RowScope.Head(label: String, width: Dp?) {
        Text(
            label.uppercase(), color = Palette.TextLo, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp,
            modifier = if (width == null) Modifier.weight(1f) else Modifier.width(width),
        )
    }

    /** Klick mit Strg/Shift, zweiter Klick innerhalb von 350 ms meldet die Position für die Direktbearbeitung. */
    private fun Modifier.rowTaps(onClick: (Boolean, Boolean) -> Unit, onDouble: (Float) -> Unit): Modifier = composed {
        val click by rememberUpdatedState(onClick)
        val dbl by rememberUpdatedState(onDouble)
        var last by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
        pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val m = currentEvent.keyboardModifiers
                if (currentEvent.buttons.isSecondaryPressed) return@awaitEachGesture
                val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                up.consume()
                val now = System.currentTimeMillis()
                if (now - last < 350) { last = 0; dbl(down.position.x) } else { last = now; click(m.isCtrlPressed, m.isShiftPressed) }
            }
        }
    }

    @Composable
    private fun UniverseGrid(ctx: ModuleContext, conflicts: Set<Int>) {
        val unis = remember(ctx.fixtures) { (ctx.fixtures.mapNotNull { it.slot()?.universe } + 1).distinct().sorted() }
        val sel = ctx.selection.selected
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            for (u in unis) {
                val here = ctx.fixtures.filter { it.slot()?.universe == u }
                val owner = arrayOfNulls<FixtureView>(DMX_SIZE + 1)
                val clash = BooleanArray(DMX_SIZE + 1)
                for (f in here.sortedBy { it.address }) {
                    val s = f.slot() ?: continue
                    for (a in s.first..minOf(s.last, DMX_SIZE)) { if (owner[a] != null) clash[a] = true else owner[a] = f }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row {
                        Text("Universe $u", color = Palette.TextHi, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("${owner.count { it != null }}/$DMX_SIZE", color = Palette.TextLo, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                    Canvas(
                        Modifier.fillMaxWidth().aspectRatio(32f / 16f).pointerInput(owner) {
                            detectTapGestures { p ->
                                val cell = size.width / 32f
                                val a = (p.y / cell).toInt() * 32 + (p.x / cell).toInt() + 1
                                val hit = owner.getOrNull(a)
                                if (hit != null) ctx.selection.replace(listOf(hit.patchId))
                            }
                        },
                    ) {
                        val cell = size.width / 32f
                        for (a in 1..DMX_SIZE) {
                            val i = a - 1
                            val o = owner[a]
                            val c = when {
                                clash[a] -> Palette.Accent
                                o == null -> Palette.Inset
                                else -> Color.hsv((o.patchId * 47 % 360).toFloat(), 0.45f, if (o.patchId in sel) 1f else 0.7f)
                            }
                            drawRect(c, Offset((i % 32) * cell + 1f, (i / 32) * cell + 1f), Size(cell - 2f, cell - 2f))
                        }
                    }
                }
            }
        }
    }
}
