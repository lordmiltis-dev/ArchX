package archx.gui.ui

import archx.gui.panel.MorphCorner
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.CommandResult
import archx.gui.panel.ControlHub
import archx.gui.panel.CueStore
import archx.gui.panel.FaderBank
import archx.gui.panel.FaderPanelModel
import archx.gui.panel.FxEditor
import archx.gui.panel.GroupStore
import archx.gui.panel.History
import archx.gui.panel.MacroStore
import archx.gui.panel.MasterBoard
import archx.gui.panel.MorphPad
import archx.gui.panel.PatchService
import archx.gui.panel.PlaybackEngine
import archx.gui.panel.PresetStore
import archx.gui.panel.Programmer
import archx.gui.panel.SelectionModel
import archx.gui.panel.ShowStore
import archx.gui.panel.StageStore
import archx.gui.ui.components.Backdrop
import archx.gui.ui.components.FormDialog
import archx.gui.ui.components.FormField
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.Keypad
import archx.gui.ui.components.LoadingScreen
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.SmallButton
import archx.gui.ui.components.ToastHost
import archx.gui.ui.components.ToastState
import archx.gui.ui.components.card
import androidx.compose.ui.input.key.isShiftPressed
import archx.gui.ui.modules.ModuleContext
import archx.gui.ui.modules.redoStep
import archx.gui.ui.modules.undoStep
import archx.gui.ui.modules.Modules
import archx.gui.ui.modules.saveAsGroup
import archx.gui.ui.modules.tone
import archx.gui.ui.theme.ArchXTheme
import archx.gui.ui.theme.Palette
import java.io.File
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext

/** Ab dieser Fensterbreite sind die Regler von selbst da, ab dieser Höhe die großen Playback-Fader. */
private val BeltsFrom = 1120.dp
private val FadersFrom = 840.dp

private val hotkeys = listOf(Key.F1, Key.F2, Key.F3, Key.F4, Key.F5, Key.F6, Key.F7, Key.F8, Key.F9, Key.F10, Key.F11, Key.F12)

/**
 * Hauptfenster: oben Ausgabe, links die Ansichten, rechts die Regler der Auswahl, unten Befehle und Playbacks.
 * Nur die Mitte wechselt mit der Ansicht, alles andere bleibt an seinem Platz.
 * Feste Ansichten sind für die üblichen Aufgaben da, eigene baut man im Bearbeitungsmodus.
 * [drive] ruft den Takt für Cues und Effekte auf, Tests hängen ihre eigene Uhr ein.
 * [modeLabel] steht nur neben dem Logo (z. B. "Demo"), [startView] zählt feste und eigene Ansichten durch.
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
    startView: Int = 0,
    groups: GroupStore = remember { GroupStore() },
    cues: CueStore = remember { CueStore() },
    macros: MacroStore = remember { MacroStore() },
    corners: List<MorphCorner?> = emptyList(),
    showDir: java.io.File? = null,
    control: ControlHub = remember { ControlHub(showDir?.let { java.io.File(it, "control.txt") }) },
    drive: suspend (tick: (Long) -> Unit) -> Unit = ::realTime,
) {
    val selection = remember { SelectionModel() }
    val bank = remember { FaderBank() }
    val toasts = remember { ToastState() }
    val master = remember { MasterBoard(model, { groups.groups.toList() }, masterFile) }
    val focus = remember { FocusRequester() }
    val console = remember { ConsoleState() }
    val programmer = remember { Programmer(model, master.gm) }
    val presets = remember { PresetStore() }
    val playback = remember { PlaybackEngine(cues, programmer, presets::resolve) }
    val stage = remember { StageStore() }
    val morph = remember { MorphPad(programmer, presets::resolve).apply { reset(corners) } }
    val fx = remember { FxEditor(programmer) }
    val shows = remember { ShowStore(showDir, groups, presets, cues, playback, stage, macros, morph, control) }
    val history = remember { History(groups, presets, cues, macros, stage, morph, control, programmer, master.gm, { model.fixtures.mapTo(HashSet()) { it.patchId } }).also { shows.onReplaced = it::reset } }
    // sobald nichts mehr den Fokus hat, holt ihn das Fenster zurück, sonst wären die Kürzel tot
    var focusLost by remember { mutableStateOf(false) }
    LaunchedEffect(focusLost) { if (focusLost) focus.requestFocus() }
    val own = store.items
    // Aufteilung fester Ansichten gilt bis zum Beenden
    val builtin = remember { mutableStateListOf<Layout>().also { l -> l.addAll(BuiltinViews.all.map { it.layout }) } }
    var active by remember { mutableIntStateOf(startView) }
    val idx = active.coerceIn(0, builtin.size + own.lastIndex)
    val ownIdx = idx - builtin.size

    // Entwurf im Bearbeitungsmodus, erst "Fertig" schreibt ihn zurück
    var draft by remember { mutableStateOf<Layout?>(null) }
    var dialog by remember { mutableStateOf<ViewDialog?>(null) }
    var views by remember { mutableStateOf(true) }
    var keypad by remember { mutableStateOf(false) }
    // ohne eigene Wahl entscheidet die Fenstergröße
    var beltsChoice by remember { mutableStateOf<Boolean?>(null) }
    var fadersChoice by remember { mutableStateOf<Boolean?>(null) }

    val dock = remember { DockState() }
    val ctx = remember(version) { ModuleContext(model, version, selection, groups, bank, toasts, master, programmer, presets, console, cues, playback, stage, macros, morph, control, fx, history, patch) }
    val latest by rememberUpdatedState(ctx)
    // nach dem ersten Mal bleibt die Oberfläche stehen, auch wenn die Verbindung abreißt
    var everReady by remember { mutableStateOf(false) }
    val ready = everReady || (ctx.connected && ctx.fixtures.isNotEmpty())
    SideEffect { if (ready) everReady = true }

    // neue Show: weggefallene Fixtures aus Auswahl und Gruppen werfen
    LaunchedEffect(version) {
        history.note()
        val valid = model.fixtures.map { it.patchId }.toSet()
        selection.retain(valid)
        groups.retain(valid)
        bank.retain(valid)
        programmer.retain(model.fixtures)
        history.rebase()
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(playback) { drive { ms ->
        playback.tick(ms)
        morph.tick(playback.beat)
        control.drain({ t, v -> runTarget(latest, t, v) }) { line -> runRemote(latest, line) }
    } }
    LaunchedEffect(control) { withContext(Dispatchers.IO) { control.restore() }.forEach { toasts.show(it, error = true) } }
    DisposableEffect(control) { onDispose { control.close() } }
    LaunchedEffect(macros) { while (true) { java.time.LocalTime.now().let { macros.due(it.hour * 60 + it.minute) }.forEach { runMacro(latest, it) }; delay(1000) } }
    LaunchedEffect(console.highlight, selection.selected) { programmer.highlight(if (console.highlight) selection.selected else emptySet()) }
    LaunchedEffect(shows) { snapshotFlow { shows.encoded() }.debounce(800).collect { shows.save() } }
    LaunchedEffect(history) { snapshotFlow { history.probe() }.collect { history.note() } }
    LaunchedEffect(shows.problem) { shows.problem?.let { toasts.show(it, error = true) } }
    DisposableEffect(shows) { onDispose { programmer.highlight(emptySet()); shows.save() } }
    LaunchedEffect(store) {
        snapshotFlow { LayoutCodec.encode(store.items.toList()) }.drop(1).debounce(400).collect { store.save() }
    }

    fun commit() { draft?.let { d -> if (ownIdx in own.indices) own[ownIdx] = own[ownIdx].copy(layout = d) }; draft = null; dock.cancel() }
    fun open(i: Int) { if (i != idx) commit(); active = i }
    fun edit(i: Int) { open(builtin.size + i); draft = own[i].layout }
    fun add(name: String, layout: Layout, at: Int = own.size): Int {
        commit()
        own.add(at, WorkspaceDef(uniqueName(name, own.map { it.name } + BuiltinViews.all.map { it.name }), layout))
        active = builtin.size + at
        return at
    }
    fun move(i: Int, by: Int) {
        val j = i + by
        if (i !in own.indices || j !in own.indices) return
        commit()
        val current = own.getOrNull(ownIdx)
        val t = own.removeAt(i); own.add(j, t)
        if (current != null) active = builtin.size + own.indexOfFirst { it === current }.coerceAtLeast(0)
    }
    fun delete(i: Int) {
        if (i !in own.indices) return
        // ein Entwurf der gelöschten Ansicht ist hinfällig, der einer anderen nicht
        if (i == ownIdx) { draft = null; dock.cancel() } else commit()
        val gone = own.removeAt(i)
        if (ownIdx == i) active = if (own.isEmpty()) 0 else builtin.size + i.coerceAtMost(own.lastIndex)
        else if (ownIdx > i) active = idx - 1
        toasts.show("„${gone.name}“ gelöscht", action = "Rückgängig") { add(gone.name, gone.layout, i.coerceAtMost(own.size)) }
    }
    fun ownMenu(i: Int): List<MenuEntry> = own.getOrNull(i)?.let { d ->
        listOf(
            MenuEntry.Item("Felder bearbeiten") { dialog = null; edit(i) },
            MenuEntry.Item("Umbenennen …") { dialog = ViewDialog.Rename(d) },
            MenuEntry.Item("Duplizieren") { dialog = null; add("${d.name} Kopie", d.layout, i + 1) },
            MenuEntry.Divider,
            MenuEntry.Item("Nach oben", enabled = i > 0) { move(i, -1) },
            MenuEntry.Item("Nach unten", enabled = i < own.lastIndex) { move(i, 1) },
            MenuEntry.Divider,
            MenuEntry.Item("Löschen", danger = true) { delete(i) },
        )
    }.orEmpty()
    fun builtinMenu(i: Int): List<MenuEntry> = listOf(
        MenuEntry.Item("Als eigene Ansicht kopieren") { edit(add("${BuiltinViews.all[i].name} Kopie", builtin[i])) },
        MenuEntry.Item("Aufteilung zurücksetzen", enabled = builtin[i] != BuiltinViews.all[i].layout) { builtin[i] = BuiltinViews.all[i].layout },
    )

    // beim Patchen gibt es nichts zu regeln, dort gehört der Platz der Tabelle
    val patching = draft == null && (if (ownIdx < 0) builtin[idx] else own[ownIdx].layout).moduleIds().all { it == "patch" }

    ArchXTheme { BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onFocusChanged { focusLost = !it.hasFocus }
            .focusRequester(focus)
            .focusTarget()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (e.key == Key.B && e.isCtrlPressed) { views = !views; return@onPreviewKeyEvent true }
                if (e.key == Key.Escape && draft != null) { draft = null; dock.cancel(); return@onPreviewKeyEvent true }
                if (e.key == Key.K && e.isCtrlPressed && draft == null && ready) { console.commandFocus.requestFocus(); return@onPreviewKeyEvent true }
                val i = hotkeys.indexOf(e.key)
                if (i in 0 until builtin.size + own.size) { open(i); true } else false
            }
            // erst nach den Eingabefeldern, dort haben diese Tasten ihre eigene Bedeutung
            .onKeyEvent { e ->
                // wie am Pult: Ziffern gehen ohne Umweg in die Befehlszeile
                val c = e.typedChar()
                if (c != null && draft == null && ready && (c.isDigit() || c in "@+-./")) {
                    console.commandFocus.requestFocus()
                    console.type(c.toString())
                    return@onKeyEvent true
                }
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when {
                    e.isCtrlPressed && (e.key == Key.Y || e.key == Key.Z && e.isShiftPressed) -> redoStep(ctx)
                    e.isCtrlPressed && e.key == Key.Z -> undoStep(ctx, patching)
                    e.key == Key.Spacebar && draft == null && ready -> ctx.mainList?.let { playback.go(it.id) }
                    e.key == Key.A && e.isCtrlPressed -> selection.replace(ctx.fixtures.map { it.patchId })
                    e.key == Key.G && e.isCtrlPressed && selection.selected.isNotEmpty() -> saveAsGroup(ctx)
                    e.isAltPressed && e.key == Key.DirectionRight -> selection.step(1, ctx.fixtures.map { it.patchId })
                    e.isAltPressed && e.key == Key.DirectionLeft -> selection.step(-1, ctx.fixtures.map { it.patchId })
                    e.key == Key.Escape -> if (console.verb != null) console.choose(null) else selection.clear()
                    else -> return@onKeyEvent false
                }
                true
            },
    ) {
        val belts = beltsChoice ?: (maxWidth >= BeltsFrom && !patching)
        val faders = fadersChoice ?: (maxHeight >= FadersFrom && !patching)
        Backdrop(tone(ctx.lights.values).copy(alpha = 0.1f))
        Crossfade(ready, animationSpec = tween(400)) { isReady ->
            if (!isReady) {
                LoadingScreen(ctx.connected)
            } else {
                val d = draft
                val shown = d ?: if (ownIdx < 0) builtin[idx] else own[ownIdx].layout
                Column(Modifier.fillMaxSize().padding(Gap), verticalArrangement = Arrangement.spacedBy(Gap)) {
                TopBar(
                    ctx, modeLabel, shows.name, { dialog = ViewDialog.Show }, Panes(views, belts, faders, keypad),
                    onViews = { views = !views }, onBelts = { beltsChoice = !belts }, onFaders = { fadersChoice = !faders }, onKeypad = { keypad = !keypad }, onKeys = { dialog = ViewDialog.Keys },
                    onUndo = { undoStep(ctx, patching) }, onRedo = { redoStep(ctx) }, canUndo = history.canUndo || patching && patch?.canUndo == true, canRedo = history.canRedo,
                )
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                    if (views) ViewBar(
                        BuiltinViews.all.mapIndexed { i, v -> NavItem(v.name, v.glyph) { builtinMenu(i) } },
                        own.mapIndexed { i, o -> NavItem(o.name, Glyph.Layout) { ownMenu(i) } },
                        idx, ::open, onNew = { dialog = ViewDialog.New }, onManage = { dialog = ViewDialog.Manage },
                    )
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(Gap)) {
                        if (d != null) EditBar(own.getOrNull(ownIdx)?.name.orEmpty(), onDiscard = { draft = null; dock.cancel() }, onDone = ::commit)
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            dock.onDrop = { src, dst, zone -> draft = draft?.moveLeaf(src, dst, zone) }
                            // eigene Identität pro Ansicht, sonst wandern Suche und Rollstand mit
                            key(idx, d != null) {
                                LayoutHost(
                                    shown, emptyList(), ctx, dock,
                                    onFraction = { p, f ->
                                        when {
                                            draft != null -> draft = draft?.setFraction(p, f)
                                            ownIdx < 0 -> builtin[idx] = builtin[idx].setFraction(p, f)
                                            else -> own[ownIdx] = own[ownIdx].copy(layout = own[ownIdx].layout.setFraction(p, f))
                                        }
                                    },
                                    edit = if (d == null) null else LayoutActions(
                                        setModule = { p, id -> draft = draft?.setModule(p, id) },
                                        split = { p, h ->
                                            // das neue Feld zeigt etwas, das in der Ansicht noch fehlt
                                            draft = draft?.let { l -> l.splitAt(p, h, Modules.all.map { it.id }.firstOrNull { it !in l.moduleIds() } ?: "fixtures") }
                                        },
                                        remove = { p -> draft = draft?.removeAt(p) ?: draft },
                                    ),
                                )
                            }
                            // nur über der Arbeitsfläche, nie über Leisten, Reglern oder der untersten Tastenreihe
                            ToastHost(toasts, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 58.dp))
                        }
                    }
                    if (belts && d == null) Belts(ctx)
                }
                if (d == null) {
                    CommandBar(ctx)
                    val tall = faders || keypad
                    Row(Modifier.height(if (tall) 204.dp else 58.dp), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                        PlaybackBar(ctx, tall, Modifier.weight(1f))
                        if (keypad) Keypad(console::type, console::backspace, { console.run(ctx) }, Modifier.width(BeltsWidth).fillMaxHeight().card().padding(9.dp))
                    }
                }
                }
            }
        }
        DockOverlay(dock)
        console.renameGroup?.let { g ->
            FormDialog("Umbenennen", listOf(FormField("Name", g.name)), "Übernehmen", { console.renameGroup = null }, onOk = { v ->
                groups.rename(g, v[0]).also { if (it == null) { master.gm.renamed(g.name, v[0].trim()); console.renameGroup = null } }
            })
        }
        console.renameCuelist?.let { l ->
            FormDialog("Umbenennen", listOf(FormField("Name", l.name)), "Übernehmen", { console.renameCuelist = null }, onOk = { v ->
                val name = v[0].trim().take(24)
                if (name.isEmpty()) "Name fehlt" else { cues.update(l.id) { it.copy(name = name) }; console.renameCuelist = null; null }
            })
        }
        when (val w = dialog) {
            null -> {}
            ViewDialog.Show -> ShowDialog(shows) { dialog = null }
            ViewDialog.Keys -> KeysDialog { dialog = null }
            ViewDialog.New -> NewViewDialog({ dialog = null }) { name, layout -> dialog = null; edit(add(name, layout)) }
            ViewDialog.Manage -> ManageViewsDialog(
                own, onClose = { dialog = null }, onOpen = { dialog = null; open(builtin.size + it) }, onNew = { dialog = ViewDialog.New },
                onMove = ::move, onDelete = ::delete, menu = ::ownMenu,
            )
            is ViewDialog.Rename -> FormDialog("Ansicht umbenennen", listOf(FormField("Name", w.view.name)), "Übernehmen", { dialog = null }, onOk = { v ->
                val name = v[0].trim().take(24)
                val i = own.indexOfFirst { it === w.view }
                when {
                    name.isEmpty() -> "Name fehlt"
                    own.any { it !== w.view && it.name == name } || BuiltinViews.all.any { it.name == name } -> "Name gibt es schon"
                    else -> { if (i >= 0) own[i] = own[i].copy(name = name); dialog = null; null }
                }
            })
        }
    } }
}

private val Gap = 8.dp

/** Rund 30 Bilder je Sekunde. Bewusst nicht an die Bildschirmbilder gekoppelt: Cues laufen auch im minimierten Fenster weiter. */
private suspend fun realTime(tick: (Long) -> Unit) {
    while (true) { tick(System.nanoTime() / 1_000_000); delay(33) }
}

private sealed interface ViewDialog {
    data object New : ViewDialog
    data object Manage : ViewDialog
    data object Keys : ViewDialog
    data object Show : ViewDialog
    class Rename(val view: WorkspaceDef) : ViewDialog
}

/** Kopf des Bearbeitungsmodus. */
@Composable
private fun EditBar(name: String, onDiscard: () -> Unit, onDone: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().card().padding(start = 20.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("„$name“ bearbeiten", color = Palette.TextHi, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Felder ziehen zum Verschieben, Zwischenraum ziehen für die Größe.", color = Palette.TextLo, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SmallButton("Verwerfen", onDiscard)
        SmallButton("Fertig", onDone, active = true)
    }
}
