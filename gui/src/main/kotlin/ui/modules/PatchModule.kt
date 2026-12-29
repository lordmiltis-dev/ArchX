package archx.gui.ui.modules

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.guilink.FixtureView
import archx.gui.panel.DMX_SIZE
import archx.gui.panel.FlagChange
import archx.gui.panel.PatchMeta
import archx.gui.panel.PatchResult
import archx.gui.panel.PatchService
import archx.gui.panel.channels
import archx.gui.panel.lastAddress
import archx.gui.panel.nameFor
import archx.gui.panel.patchConflicts
import archx.gui.panel.slot
import archx.gui.ui.components.DataGrid
import archx.gui.ui.components.EmptyState
import archx.gui.ui.components.FormDialog
import archx.gui.ui.components.FormField
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.GridCell
import archx.gui.ui.components.GridCol
import archx.gui.ui.components.Icon
import archx.gui.ui.components.IconButton
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.PoolShape
import archx.gui.ui.components.PoolTab
import archx.gui.ui.components.PoolTabs
import archx.gui.ui.components.RightClickMenu
import archx.gui.ui.components.SearchField
import archx.gui.ui.components.SmallButton
import archx.gui.ui.components.focusRing
import archx.gui.ui.components.hoverFill
import archx.gui.ui.theme.Geist
import archx.gui.ui.theme.Palette

/** Patch als Tabelle mit Direktbearbeitung, daneben die Aktionen für die Auswahl. Ohne PatchService nur Anzeige. */
object PatchModule : PanelModule {
    override val id = "patch"
    override val title = "Patch"

    private enum class Tab { ALL, PATCHED, FREE, DMX }

    @Composable
    override fun Content(ctx: ModuleContext) {
        val svc = ctx.patch
        var query by remember { mutableStateOf("") }
        var tab by remember { mutableStateOf(Tab.ALL) }
        var kind by remember { mutableStateOf<String?>(null) }
        var dialog by remember { mutableStateOf<String?>(null) }
        var dialogIds by remember { mutableStateOf<List<Int>>(emptyList()) }

        val conflicts = remember(ctx.fixtures) { patchConflicts(ctx.fixtures) }
        val kinds = ctx.fixtures.groupingBy { ctx.typeName(it) }.eachCount()
        // gibt es den gefilterten Typ nicht mehr, gilt der Filter nicht mehr
        val filter = kind?.takeIf { it in kinds }
        val q = query.trim()
        val (patched, free) = ctx.fixtures.partition { it.slot() != null }
        val rows = when (tab) { Tab.PATCHED -> patched; Tab.FREE -> free; else -> ctx.fixtures }
            .filter { (filter == null || ctx.typeName(it) == filter) && (q.isEmpty() || it.name.contains(q, true) || ctx.number(it.patchId).toString() == q) }
            .sortedBy { ctx.number(it.patchId) }
        val order = rows.map { it.patchId }
        val sel = ctx.selection.selected

        fun report(r: PatchResult): String? = when (r) {
            is PatchResult.Ok -> { r.text?.let { ctx.toasts.show(it) }; null }
            is PatchResult.Fail -> { ctx.toasts.show(r.text, error = true); r.text }
        }

        // Auswahl hier immer frisch lesen: ein Rechtsklick ändert sie, bevor neu gezeichnet wurde
        fun picked() = ctx.selection.selected.filter { it in order }
        fun openFor(kind: String) { dialogIds = picked(); dialog = kind }

        /** Was man mit der Auswahl tun kann. Dieselbe Liste steht rechts als Tasten und im Rechtsklick-Menü. */
        fun actions(s: PatchService): List<MenuEntry> {
            val ids = picked()
            val has = ids.isNotEmpty()
            val metas = ids.mapNotNull { s.meta(it) }
            fun flag(label: String, get: (PatchMeta) -> Boolean, change: (Boolean) -> FlagChange): MenuEntry {
                val all = metas.isNotEmpty() && metas.all(get)
                return MenuEntry.Item(label, checked = all, enabled = metas.isNotEmpty()) { report(s.setFlags(ids, change(!all))) }
            }
            return listOf(
                MenuEntry.Item("Adressieren …", enabled = has) { openFor("readdress") },
                MenuEntry.Item("Nummerieren …", enabled = has) { openFor("renumber") },
                MenuEntry.Item("Umbenennen …", enabled = has) { openFor("rename") },
                MenuEntry.Item("Duplizieren", enabled = has) { report(s.duplicate(ids)) },
                MenuEntry.Divider,
                flag("Pan umkehren", { it.invertPan }) { FlagChange(invertPan = it) },
                flag("Tilt umkehren", { it.invertTilt }) { FlagChange(invertTilt = it) },
                flag("Virtueller Dimmer", { it.virtualDimmer }) { FlagChange(virtualDimmer = it) },
                MenuEntry.Divider,
                MenuEntry.Item("Entpatchen", enabled = has) { report(s.unpatch(ids)) },
                MenuEntry.Item("Löschen", danger = true, enabled = has) { report(s.remove(ids)); ctx.selection.clear() },
            )
        }
        fun modes(s: PatchService): List<MenuEntry> {
            val ids = picked()
            val metas = ids.mapNotNull { s.meta(it) }
            val type = metas.map { it.typeId }.distinct().singleOrNull()?.let { t -> s.types.firstOrNull { it.id == t } } ?: return emptyList()
            return type.modes.map { m -> MenuEntry.Item("Mode ${m.name}, ${m.attributes.size} Kanäle", checked = metas.all { it.mode == m.name }) { report(s.setMode(ids, m.name)) } }
        }

        fun commit(targets: List<FixtureView>, col: String, text: String) {
            val s = svc ?: return
            val ids = targets.map { it.patchId }
            if (col == "Name") { report(s.rename(ids, text)); return }
            val n = text.toIntOrNull()
            if (n == null) { ctx.toasts.show("Zahl erwartet", error = true); return }
            when (col) {
                "Nr" -> report(if (ids.size == 1) s.setNumber(ids[0], n) else s.renumber(ids, n))
                "Uni" -> if (n == 0) report(s.unpatch(ids)) else for (f in targets) if (report(s.setAddress(f.patchId, n, f.address.takeIf { it > 0 } ?: 1)) != null) return
                "Adresse" -> {
                    val u = targets.first().universe.takeIf { it > 0 } ?: 1
                    report(if (n == 0) s.unpatch(ids) else if (ids.size == 1) s.setAddress(ids[0], u, n) else s.readdress(ids, u, n, 0))
                }
            }
        }

        fun meta(f: FixtureView) = svc?.meta(f.patchId)
        fun whenEditable(text: (FixtureView) -> String): (FixtureView) -> String? = { f -> if (svc == null) null else text(f) }
        fun yes(on: Boolean?) = if (on == true) GridCell("Ja") else null
        val cols = listOf<GridCol<FixtureView>>(
            GridCol("Nr", 56.dp, end = true, sort = compareBy { ctx.number(it.patchId) }, edit = whenEditable { "${ctx.number(it.patchId)}" }) { GridCell("${ctx.number(it.patchId)}", Palette.TextMid) },
            GridCol("Name", 160.dp, grow = true, numeric = false, sort = compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }, edit = whenEditable { it.name }) { GridCell(it.name) },
            GridCol("Typ", 150.dp, sort = compareBy { ctx.typeName(it) }) { GridCell(ctx.typeName(it), Palette.TextMid) },
            GridCol("Mode", 64.dp, sort = compareBy { meta(it)?.mode.orEmpty() }) { f -> meta(f)?.let { GridCell(it.mode, Palette.TextMid) } },
            GridCol("Uni", 56.dp, end = true, sort = compareBy({ it.universe }, { it.address }), edit = whenEditable { "${it.universe}" }) { f -> if (f.slot() == null) GridCell("–", Palette.TextLo) else GridCell("${f.universe}") },
            GridCol("Adresse", 80.dp, end = true, sort = compareBy({ it.universe }, { it.address }), edit = whenEditable { "${it.address}" }) { f ->
                if (f.slot() == null) GridCell("–", Palette.TextLo) else GridCell("${f.address}", if (f.patchId in conflicts) Palette.Danger else Palette.TextHi)
            },
            GridCol("Bis", 56.dp, end = true) { f -> if (f.slot() == null) null else GridCell("${f.lastAddress()}", Palette.TextLo) },
            GridCol("Kanäle", 66.dp, end = true, sort = compareBy { it.channels() }) { GridCell("${it.channels()}", Palette.TextMid) },
            GridCol("Pan", 56.dp, band = "Umgekehrt") { yes(meta(it)?.invertPan) },
            GridCol("Tilt", 56.dp, band = "Umgekehrt") { yes(meta(it)?.invertTilt) },
            GridCol("V-Dim", 60.dp) { yes(meta(it)?.virtualDimmer) },
        )

        PanelFrame(
            title,
            subtitle = if (conflicts.isEmpty()) null else "${conflicts.size} Fixtures überlappen",
            actions = {
                SearchField(query, { query = it }, Modifier.weight(1f, fill = false).width(200.dp), "Name oder Nummer")
                if (svc != null) {
                    IconButton(Glyph.Undo, "Rückgängig", { report(svc.undo()) }, enabled = svc.canUndo, filled = true, shortcut = "Strg+Z")
                    SmallButton("Neue Fixtures", { dialog = "add" }, active = true, icon = Glyph.Plus)
                }
            },
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val roomy = maxWidth > 760.dp
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.weight(1f)) {
                        Box(Modifier.weight(1f)) {
                            if (tab == Tab.DMX) RightClickMenu(Modifier.fillMaxSize(), entries = { selectionEntries(ctx, order) }) { UniverseGrid(ctx, conflicts) }
                            else {
                                DataGrid(
                                    ctx.selection, rows, { it.patchId }, cols,
                                    menu = { if (svc == null) selectionEntries(ctx, order) else actions(svc) + modes(svc).let { if (it.isEmpty()) it else listOf(MenuEntry.Divider) + it } },
                                    onEdit = { targets, columns, text -> commit(targets, columns.first().title, text) },
                                )
                                if (rows.isEmpty()) when {
                                    ctx.fixtures.isEmpty() -> EmptyState("Noch nichts gepatcht", if (svc != null) "Lege die ersten Fixtures an, damit du sie steuern kannst." else noFixturesHint(ctx), Glyph.Plug)
                                    tab == Tab.FREE && q.isEmpty() && filter == null -> EmptyState("Alles gepatcht", "Hier stehen Fixtures ohne DMX-Adresse.", Glyph.Check)
                                    else -> EmptyState("Nichts gefunden", "Prüfe Suche und Typ-Filter.", Glyph.Search)
                                }
                            }
                        }
                        if (roomy) Column(Modifier.width(196.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            SideTitle("Typ")
                            SideButton("Alle", ctx.fixtures.size.toString(), filter == null) { kind = null }
                            for ((name, n) in kinds) SideButton(name, "$n", filter == name) { kind = if (filter == name) null else name }
                            if (svc != null) {
                                SideTitle(if (sel.isEmpty()) "Auswahl" else "${picked().size} gewählt")
                                for (e in actions(svc)) when (e) {
                                    is MenuEntry.Item -> SideButton(e.label, null, e.checked, e.enabled, e.danger, e.onClick)
                                    else -> Spacer(Modifier.height(5.dp))
                                }
                                val modes = modes(svc)
                                if (modes.size > 1) { SideTitle("Mode"); for (e in modes) if (e is MenuEntry.Item) SideButton(e.label.removePrefix("Mode "), null, e.checked, onClick = e.onClick) }
                            }
                        }
                    }
                    PoolTabs(
                        listOf(PoolTab(Tab.ALL, "Fixtures", ctx.fixtures.size), PoolTab(Tab.PATCHED, "Gepatcht", patched.size), PoolTab(Tab.FREE, "Nicht gepatcht", free.size), PoolTab(Tab.DMX, "DMX-Belegung")),
                        tab, { tab = it },
                    )
                }
                val s = svc
                if (s != null) when (dialog) {
                    "add" -> AddFixturesDialog(ctx, s, { dialog = null }, ::report)
                    "readdress" -> FormDialog(
                        "Adressieren", listOf(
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
                        "Nummerieren", listOf(FormField("Ab Nummer", "1")), "Übernehmen", { dialog = null },
                        onOk = { v -> v[0].toIntOrNull()?.let { n -> report(s.renumber(dialogIds, n)).also { if (it == null) dialog = null } } ?: "Zahl erwartet" },
                    )
                    "rename" -> FormDialog(
                        "Umbenennen", listOf(FormField("Name", "Spot #")), "Übernehmen", { dialog = null },
                        preview = { v -> if (v[0].isBlank()) null else dialogIds.take(3).indices.joinToString(", ") { nameFor(v[0], it, dialogIds.size) } },
                        onOk = { v -> report(s.rename(dialogIds, v[0])).also { if (it == null) dialog = null } },
                    )
                }
            }
        }
    }

    @Composable
    private fun SideTitle(text: String) { Text(text, color = Palette.TextLo, fontSize = 12.sp, modifier = Modifier.padding(start = 3.dp, top = 6.dp, bottom = 1.dp)) }

    @Composable
    private fun SideButton(text: String, note: String?, on: Boolean, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().height(32.dp).focusRing(PoolShape).clip(PoolShape).then(if (enabled) Modifier.hoverFill(if (on) Palette.Raised else Palette.Inset, if (on) Palette.Raised else Palette.Hover) else Modifier)
                .semantics { selected = on }.clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, color = if (!enabled) Palette.LineStrong else if (danger) Palette.Danger else Palette.TextHi, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (note != null) Text(note, color = Palette.TextLo, fontSize = 12.sp) else if (on) Icon(Glyph.Check, Palette.TextHi, size = 11.dp)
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
                        Text("Universe $u", color = Palette.TextHi, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text("${owner.count { it != null }}/$DMX_SIZE", color = Palette.TextLo, fontSize = 12.sp, fontFamily = Geist)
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
                                clash[a] -> Palette.Danger
                                o == null -> Palette.Track
                                else -> Color.hsv((o.patchId * 47 % 360).toFloat(), 0.45f, if (o.patchId in sel) 1f else 0.7f)
                            }
                            drawRoundRect(c, Offset((i % 32) * cell + 1f, (i / 32) * cell + 1f), Size(cell - 2f, cell - 2f), CornerRadius(cell * 0.18f))
                        }
                    }
                }
            }
        }
    }
}
