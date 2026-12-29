package archx.gui.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.Slot
import archx.gui.ui.components.ClickMenu
import archx.gui.ui.components.EmptyState
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.Icon
import archx.gui.ui.components.IconButton
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.SplitPane
import archx.gui.ui.components.card
import archx.gui.ui.components.focusRing
import archx.gui.ui.components.hoverFill
import archx.gui.ui.modules.ModuleContext
import archx.gui.ui.modules.Modules
import archx.gui.ui.theme.ControlShape
import archx.gui.ui.theme.Palette
import java.awt.Cursor

/** Umbauten am Entwurf, solange der Bearbeitungsmodus läuft. */
class LayoutActions(
    val setModule: (Path, String) -> Unit,
    val split: (Path, Boolean) -> Unit,
    val remove: (Path) -> Unit,
)

/** Zeichnet ein Layout. Mit [edit] stehen statt der Module Platzhalter zum Umbauen da. */
@Composable
fun LayoutHost(layout: Layout, path: Path, ctx: ModuleContext, dock: DockState, onFraction: (Path, Float) -> Unit, edit: LayoutActions?) {
    when (layout) {
        is Layout.Leaf ->
            if (edit != null) EditPane(layout, path, dock, edit)
            else {
                val m = Modules.byId(layout.moduleId)
                if (m != null) m.Content(ctx) else PanelFrame("Unbekanntes Feld") { EmptyState("Modul „${layout.moduleId}“ gibt es nicht", "Bearbeite die Ansicht und wähle ein anderes.") }
            }
        is Layout.Split -> SplitPane(
            horizontal = layout.horizontal,
            fraction = layout.fraction,
            onFractionChange = { onFraction(path, it) },
            first = { LayoutHost(layout.first, path + 0, ctx, dock, onFraction, edit) },
            second = { LayoutHost(layout.second, path + 1, ctx, dock, onFraction, edit) },
        )
    }
}

@Composable
private fun EditPane(leaf: Layout.Leaf, path: Path, dock: DockState, edit: LayoutActions) {
    val title = Modules.byId(leaf.moduleId)?.title ?: leaf.moduleId
    val slot = remember { DockState.Slot() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val currentTitle by rememberUpdatedState(title)
    DisposableEffect(path) {
        dock.register(path, slot)
        onDispose { dock.unregister(path, slot) }
    }
    Column(
        Modifier.fillMaxSize()
            .onGloballyPositioned { slot.rect = it.boundsInRoot(); origin = it.positionInRoot() }
            .alpha(if (dock.source == path) 0.45f else 1f)
            .card()
            .pointerHoverIcon(PointerIcon(Cursor(Cursor.MOVE_CURSOR)))
            .pointerInput(path) {
                detectDragGestures(
                    onDragStart = { dock.start(path, currentTitle, origin + it) },
                    onDrag = { c, _ -> c.consume(); dock.move(origin + c.position) },
                    onDragEnd = { dock.finish() },
                    onDragCancel = { dock.cancel() },
                )
            }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ClickMenu({ Modules.all.map { m -> MenuEntry.Item(m.title, checked = m.id == leaf.moduleId) { edit.setModule(path, m.id) } } }) { open ->
            Row(
                Modifier.height(38.dp).focusRing(ControlShape).clip(ControlShape).hoverFill(Palette.Strip, Palette.Hover)
                    .semantics { contentDescription = "Inhalt wählen, jetzt $title" }.clickable(role = Role.Button, onClick = open).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Text(title, color = Palette.TextHi, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Icon(Glyph.ChevronDown, Palette.TextMid, size = 11.dp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(Glyph.SplitRight, "Rechts teilen", { edit.split(path, true) }, filled = true)
            IconButton(Glyph.SplitDown, "Unten teilen", { edit.split(path, false) }, filled = true)
            IconButton(Glyph.Trash, "Feld entfernen", { edit.remove(path) }, filled = true, enabled = path.isNotEmpty())
        }
    }
}

/** Zeigt beim Ziehen, wo das Feld landet, und ein Etikett am Zeiger. */
@Composable
fun DockOverlay(dock: DockState, modifier: Modifier = Modifier) {
    if (dock.source == null) return
    val target = dock.target
    val density = LocalDensity.current
    Canvas(modifier.fillMaxSize()) {
        val r = target?.let { t -> dock.rectOf(t.first)?.let { zoneRect(it, t.second) } } ?: return@Canvas
        val radius = CornerRadius(18.dp.toPx())
        drawRoundRect(Palette.Raised, r.topLeft, r.size, radius)
        drawRoundRect(Palette.Primary, r.topLeft, r.size, radius, style = Stroke(1.5.dp.toPx()))
    }
    Text(
        dock.title, color = Palette.Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier
            .offset { IntOffset(dock.pointer.x.toInt() + with(density) { 14.dp.roundToPx() }, dock.pointer.y.toInt() + with(density) { 10.dp.roundToPx() }) }
            .clip(ControlShape).background(Palette.Primary).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
