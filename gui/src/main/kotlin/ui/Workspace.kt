package archx.gui.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import archx.gui.ui.components.hoverFill
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import archx.gui.ui.components.LocalPaneChrome
import archx.gui.ui.components.PaneChrome
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.FaderPanelModel
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import archx.gui.ui.components.ClickMenu
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.RightClickMenu
import archx.gui.panel.FaderBank
import archx.gui.panel.GroupStore
import archx.gui.panel.SelectionModel
import archx.gui.ui.components.LoadingScreen
import archx.gui.ui.components.SplitPane
import archx.gui.ui.components.ToastHost
import archx.gui.ui.components.ToastState
import archx.gui.ui.modules.ModuleContext
import archx.gui.panel.MasterBoard
import archx.gui.panel.PatchService
import archx.gui.ui.modules.Modules
import archx.gui.ui.theme.ArchXTheme
import archx.gui.ui.theme.Palette

/**
 * Hauptfenster: Workspace-Leiste links, Layout in der Mitte, Kommandozeile unten.
 * Layouts lassen sich im Fenster umbauen (Modul wechseln, teilen, schließen) und werden gespeichert.
 * [modeLabel] steht nur im Status (z. B. "Demo").
 */
@OptIn(FlowPreview::class)
@Composable
fun Workspace(
    model: FaderPanelModel,
    version: Int,
    store: WorkspaceStore,
    patch: PatchService? = null,
    masterFile: java.io.File? = MasterBoard.defaultFile(),
    modeLabel: String? = null,
) {
    val selection = remember { SelectionModel() }
    val groups = remember { GroupStore() }
    val bank = remember { FaderBank() }
    val toasts = remember { ToastState() }
    val master = remember { MasterBoard(model, { groups.groups.toList() }, masterFile) }
    var active by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    val items = store.items
    val idx = active.coerceIn(0, items.lastIndex)

    val dock = remember { DockState() }
    val ctx = remember(version) { ModuleContext(model, version, selection, groups, bank, toasts, master, patch) }
    // nach dem ersten Mal bleibt die Oberfläche stehen, auch wenn die Verbindung abreißt
    var everReady by remember { mutableStateOf(false) }
    val ready = everReady || (ctx.connected && ctx.fixtures.isNotEmpty())
    SideEffect { if (ready) everReady = true }

    // neue Show: weggefallene Fixtures aus Auswahl und Gruppen werfen
    LaunchedEffect(version) {
        val valid = model.fixtures.map { it.patchId }.toSet()
        selection.retain(valid)
        groups.retain(valid)
        bank.retain(valid)
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(store) {
        snapshotFlow { LayoutCodec.encode(store.items.toList()) }.drop(1).debounce(400).collect { store.save() }
    }

    val hotkeys = listOf(Key.F1, Key.F2, Key.F3, Key.F4, Key.F5, Key.F6, Key.F7, Key.F8, Key.F9, Key.F10, Key.F11, Key.F12)
    ArchXTheme { Box(
        Modifier
            .fillMaxSize()
            .background(Palette.Bg)
            .focusRequester(focus)
            .focusTarget()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (e.key == Key.Z && e.isCtrlPressed && patch?.canUndo == true) { patch.undo(); return@onPreviewKeyEvent true }
                val i = hotkeys.indexOf(e.key)
                if (i in items.indices) { active = i; true } else false
            },
    ) {
        Crossfade(ready, animationSpec = tween(400)) { isReady ->
            if (!isReady) {
                LoadingScreen(ctx.connected)
            } else {
                Column(Modifier.fillMaxSize()) {
                    Rail(
                        items.map { it.name }, idx, { active = it }, ctx.connected, modeLabel,
                        onAdd = { tpl ->
                            var name = tpl.name
                            var n = 2
                            while (items.any { it.name == name }) name = "${tpl.name} ${n++}"
                            items.add(tpl.copy(name = name)); active = items.lastIndex
                        },
                        onRename = { i, n -> items[i] = items[i].copy(name = n.ifBlank { items[i].name }) },
                        onDuplicate = { i ->
                            items.add(i + 1, items[i].copy(name = "${items[i].name} Kopie")); active = i + 1
                        },
                        onMove = { i, d ->
                            val j = i + d
                            if (j in items.indices) { val t = items[i]; items[i] = items[j]; items[j] = t; active = j }
                        },
                        onDelete = { i -> if (items.size > 1) { items.removeAt(i); active = (idx.coerceAtMost(items.lastIndex) - if (i <= idx) 1 else 0).coerceAtLeast(0) } },
                    )
                    Column(Modifier.weight(1f).fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            val def = items[idx]
                            fun edit(f: (Layout) -> Layout) { items[idx] = def.copy(layout = f(def.layout)) }
                            dock.onDrop = { src, dst, zone -> edit { it.moveLeaf(src, dst, zone) } }
                            LayoutHost(
                                def.layout, emptyList(), ctx, dock,
                                onModule = { p, id -> edit { it.setModule(p, id) } },
                                onSplit = { p, h -> edit { it.splitAt(p, h, "fixtures") } },
                                onFraction = { p, f -> edit { it.setFraction(p, f) } },
                                onClose = { p ->
                                    val next = def.layout.removeAt(p)
                                    when {
                                        next != null -> edit { next }
                                        items.size > 1 -> { items.removeAt(idx); active = (idx - 1).coerceAtLeast(0) }
                                        else -> edit { Layout.Leaf("fixtures") }
                                    }
                                },
                                lastWorkspace = items.size == 1,
                            )
                        }
                        CommandLine(ctx)
                    }
                }
            }
        }
        DockOverlay(dock)
        ToastHost(toasts, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 64.dp))
    } }
}

/** Zeigt beim Ziehen, wo das Feld landet, und ein Etikett am Zeiger. */
@Composable
private fun DockOverlay(dock: DockState) {
    if (dock.source == null) return
    val target = dock.target
    val density = androidx.compose.ui.platform.LocalDensity.current
    Canvas(Modifier.fillMaxSize()) {
        if (target != null) {
            val r = zoneRect(dock.rectOf(target.first) ?: return@Canvas, target.second).let { androidx.compose.ui.geometry.Rect(it.left + 4.dp.toPx(), it.top + 4.dp.toPx(), it.right - 4.dp.toPx(), it.bottom - 4.dp.toPx()) }
            drawRoundRect(Palette.Brand.copy(alpha = 0.16f), r.topLeft, r.size, androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
            drawRoundRect(Palette.Brand, r.topLeft, r.size, androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        }
    }
    Text(
        dock.title,
        color = Palette.TextHi,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .offset { androidx.compose.ui.unit.IntOffset(dock.pointer.x.toInt() + with(density) { 14.dp.roundToPx() }, dock.pointer.y.toInt() + with(density) { 10.dp.roundToPx() }) }
            .clip(RoundedCornerShape(6.dp))
            .background(Palette.Strip)
            .border(1.dp, Palette.Brand, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

private val moduleNames = Modules.all.map { it.id to it.title }

@Composable
private fun LayoutHost(
    layout: Layout,
    path: Path,
    ctx: ModuleContext,
    dock: DockState,
    onModule: (Path, String) -> Unit,
    onSplit: (Path, Boolean) -> Unit,
    onFraction: (Path, Float) -> Unit,
    onClose: (Path) -> Unit,
    lastWorkspace: Boolean,
) {
    when (layout) {
        is Layout.Leaf -> {
            val m = Modules.byId(layout.moduleId)
            val chrome = PaneChrome(
                layout.moduleId, moduleNames,
                pick = { onModule(path, it) },
                split = { onSplit(path, it) },
                close = { onClose(path) },
                closeLabel = when {
                    path.isNotEmpty() -> "Feld schließen"
                    lastWorkspace -> "Zurücksetzen"
                    else -> "Workspace löschen"
                },
                path = path,
                dock = dock,
            )
            val slot = remember { DockState.Slot() }
            DisposableEffect(path) {
                dock.register(path, slot)
                onDispose { dock.unregister(path, slot) }
            }
            CompositionLocalProvider(LocalPaneChrome provides chrome) {
                Box(Modifier.fillMaxSize().onGloballyPositioned { slot.rect = it.boundsInRoot() }) {
                if (m != null) m.Content(ctx) else Text("Modul \"${layout.moduleId}\" gibt es nicht", color = Palette.Accent, fontSize = 12.sp)
                }
            }
        }
        is Layout.Split -> SplitPane(
            horizontal = layout.horizontal,
            fraction = layout.fraction,
            onFractionChange = { onFraction(path, it) },
            first = { LayoutHost(layout.first, path + 0, ctx, dock, onModule, onSplit, onFraction, onClose, lastWorkspace) },
            second = { LayoutHost(layout.second, path + 1, ctx, dock, onModule, onSplit, onFraction, onClose, lastWorkspace) },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Rail(
    names: List<String>,
    active: Int,
    onSelect: (Int) -> Unit,
    connected: Boolean,
    modeLabel: String?,
    onAdd: (WorkspaceDef) -> Unit,
    onRename: (Int, String) -> Unit,
    onDuplicate: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onDelete: (Int) -> Unit,
) {
    var editing by remember { mutableIntStateOf(-1) }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp)) {
    Row(
        Modifier.clip(RoundedCornerShape(16.dp)).background(Palette.Panel).border(1.dp, Palette.Line, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val logo = remember { javax.imageio.ImageIO.read(Thread.currentThread().contextClassLoader.getResource("archx_logo.png")).toComposeImageBitmap() }
            // Punkt am Logo zeigt die Verbindung, mehr Status braucht man hier nicht
            Box {
                androidx.compose.foundation.Image(logo, "ArchX", Modifier.size(30.dp))
                Box(Modifier.align(Alignment.BottomEnd).size(9.dp).clip(CircleShape).background(Palette.Panel).padding(1.5.dp).clip(CircleShape).background(if (connected) Palette.Ok else Palette.Accent))
            }
            Text("ArchX", color = Palette.TextHi, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            if (modeLabel != null) Text(modeLabel.uppercase(), color = Palette.Warn, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
        }
        names.forEachIndexed { i, name ->
            val on = i == active
            val shape = CircleShape
            RightClickMenu(
                entries = {
                    listOf(
                        MenuEntry.Title(name),
                        MenuEntry.Item("Umbenennen") { editing = i },
                        MenuEntry.Item("Duplizieren") { onDuplicate(i) },
                        MenuEntry.Divider,
                        MenuEntry.Item("Nach oben", enabled = i > 0) { onMove(i, -1) },
                        MenuEntry.Item("Nach unten", enabled = i < names.lastIndex) { onMove(i, 1) },
                        MenuEntry.Divider,
                        MenuEntry.Item("Löschen", danger = true, enabled = names.size > 1) { onDelete(i) },
                    )
                },
            ) { Row(
                Modifier
                    .clip(shape)
                    .hoverFill(if (on) Palette.Accent.copy(alpha = 0.16f) else Color.Transparent, if (on) Palette.Accent.copy(alpha = 0.22f) else Palette.Strip)
                    .semantics { role = Role.Tab; selected = on }
                    .combinedClickable(onDoubleClick = { editing = i; onSelect(i) }) { onSelect(i) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (editing == i) {
                    var text by remember { mutableStateOf(name) }
                    val fr = remember { FocusRequester() }
                    LaunchedEffect(Unit) { fr.requestFocus() }
                    BasicTextField(
                        text, { text = it.take(24) },
                        singleLine = true,
                        textStyle = TextStyle(color = Palette.TextHi, fontSize = 13.sp),
                        cursorBrush = SolidColor(Palette.Brand),
                        modifier = Modifier.width(110.dp).focusRequester(fr).onPreviewKeyEvent {
                            if (it.type == KeyEventType.KeyDown && (it.key == Key.Enter || it.key == Key.Escape)) {
                                if (it.key == Key.Enter) onRename(i, text.trim())
                                editing = -1
                                true
                            } else false
                        },
                    )
                } else {
                    Text(name, color = if (on) Palette.TextHi else Palette.TextMid, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } }
        }
        ClickMenu({
            listOf<MenuEntry>(MenuEntry.Title("Neuer Workspace"), MenuEntry.Item("Leer") { onAdd(WorkspaceDef("Workspace", Layout.Leaf("fixtures"))) }) +
                DefaultWorkspaces.create().map { t -> MenuEntry.Item(t.name) { onAdd(t) } }
        }) { open ->
            Row(
                Modifier.size(34.dp).clip(CircleShape).hoverFill(Palette.Strip, Palette.Hover).clickable(onClick = open),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) { Text("+", color = Palette.TextMid, fontSize = 16.sp) }
        }
    }
    }
}
