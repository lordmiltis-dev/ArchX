package archx.gui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import archx.gui.ui.theme.Palette

/** Eintrag eines Rechtsklick-Menüs. */
sealed interface MenuEntry {
    class Item(val label: String, val hint: String? = null, val danger: Boolean = false, val enabled: Boolean = true, val checked: Boolean = false, val onClick: () -> Unit) : MenuEntry
    class Title(val text: String) : MenuEntry
    data object Divider : MenuEntry
}

/**
 * Rechtsklick-Menü für alles in [content]. Das innerste Menü gewinnt, die äußeren bleiben zu.
 * [onOpen] läuft vor dem Aufbau der Einträge (z. B. um das angeklickte Ding auszuwählen).
 */
@Composable
fun RightClickMenu(
    modifier: Modifier = Modifier,
    onOpen: () -> Unit = {},
    entries: () -> List<MenuEntry>,
    content: @Composable () -> Unit,
) {
    var at by remember { mutableStateOf<IntOffset?>(null) }
    var shown by remember { mutableStateOf<List<MenuEntry>>(emptyList()) }
    val latestOpen by rememberUpdatedState(onOpen)
    val latestEntries by rememberUpdatedState(entries)
    Box(
        modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Main)
                    val c = e.changes.firstOrNull() ?: continue
                    if (e.buttons.isSecondaryPressed && c.pressed && !c.previousPressed && !c.isConsumed) {
                        c.consume()
                        latestOpen()
                        shown = latestEntries()
                        at = IntOffset(c.position.x.toInt(), c.position.y.toInt())
                    }
                }
            }
        },
    ) {
        content()
        val pos = at
        if (pos != null && shown.isNotEmpty()) {
            Popup(offset = pos, onDismissRequest = { at = null }, properties = PopupProperties(focusable = true)) {
                MenuSurface(shown) { at = null }
            }
        }
    }
}

/** Menü, das sich per Linksklick unter [content] öffnet. */
@Composable
fun ClickMenu(entries: () -> List<MenuEntry>, modifier: Modifier = Modifier, content: @Composable (open: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var height by remember { mutableStateOf(0) }
    Box(modifier.onSizeChanged { height = it.height }) {
        content { open = true }
        if (open) {
            Popup(offset = IntOffset(0, height), onDismissRequest = { open = false }, properties = PopupProperties(focusable = true)) {
                MenuSurface(entries()) { open = false }
            }
        }
    }
}

@Composable
private fun MenuSurface(entries: List<MenuEntry>, close: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier
            .padding(6.dp)
            .shadow(14.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(Palette.Strip)
            .border(1.dp, Palette.LineStrong, shape)
            .widthIn(min = 200.dp, max = 300.dp)
            .padding(vertical = 5.dp),
    ) {
        for (e in entries) when (e) {
            is MenuEntry.Title -> Text(
                e.text.uppercase(), color = Palette.TextLo, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 4.dp),
            )
            MenuEntry.Divider -> Box(Modifier.padding(vertical = 5.dp).fillMaxWidth().height(1.dp).background(Palette.Line))
            is MenuEntry.Item -> {
                val color = when {
                    !e.enabled -> Palette.TextLo.copy(alpha = 0.5f)
                    e.danger -> Palette.Accent
                    e.checked -> Palette.Brand
                    else -> Palette.TextHi
                }
                Row(
                    Modifier
                        .padding(horizontal = 4.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .then(if (e.enabled) Modifier.hoverFill(Color.Transparent, Palette.Hover).clickable { close(); e.onClick() } else Modifier)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(e.label, color = color, fontSize = 12.sp, fontWeight = if (e.checked) FontWeight.SemiBold else FontWeight.Normal)
                    if (e.checked) Text("✓", color = Palette.Brand, fontSize = 11.sp, modifier = Modifier.padding(start = 20.dp))
                    if (e.hint != null) Text(e.hint, color = Palette.TextLo, fontSize = 11.sp, modifier = Modifier.padding(start = 20.dp))
                }
            }
        }
    }
}
