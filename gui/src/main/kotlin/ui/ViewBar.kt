package archx.gui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.Icon
import archx.gui.ui.components.IconButton
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.PoolShape
import archx.gui.ui.components.RightClickMenu
import archx.gui.ui.components.card
import archx.gui.ui.components.focusRing
import archx.gui.ui.components.hoverFill
import archx.gui.ui.theme.Palette

/** Eine Ansicht in der Leiste. [menu] ist per Rechtsklick erreichbar. */
class NavItem(val name: String, val glyph: Glyph, val menu: () -> List<MenuEntry>)

/** Senkrechte Leiste mit nummerierten Ansichten. Die Nummer ist zugleich die F-Taste. */
@Composable
fun ViewBar(fixed: List<NavItem>, own: List<NavItem>, active: Int, onSelect: (Int) -> Unit, onNew: () -> Unit, onManage: () -> Unit) {
    BoxWithConstraints(Modifier.width(92.dp).fillMaxHeight()) {
    // so hoch, dass alle hineinpassen, solange sie lesbar bleiben
    val count = fixed.size + own.size
    val tile = ((maxHeight - 54.dp) / count - 5.dp).coerceIn(47.dp, 66.dp)
    Column(
        Modifier.fillMaxSize().card().verticalScroll(rememberScrollState()).padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        (fixed + own).forEachIndexed { i, item ->
            if (i == fixed.size) Box(Modifier.padding(vertical = 3.dp).fillMaxWidth().height(1.dp).background(Palette.Line))
            val on = i == active
            val ink = if (on) Palette.TextHi else Palette.TextMid
            RightClickMenu(entries = item.menu) {
                Box(
                    Modifier.fillMaxWidth().height(tile).focusRing(PoolShape).clip(PoolShape).hoverFill(if (on) Palette.Raised else Palette.Inset, if (on) Palette.Raised else Palette.Hover)
                        .semantics { selected = on; contentDescription = item.name }.clickable(role = Role.Tab) { onSelect(i) },
                ) {
                    Text("${i + 1}", color = Palette.TextLo, fontSize = 12.sp, lineHeight = 14.sp, modifier = Modifier.padding(start = 7.dp, top = 4.dp))
                    Icon(item.glyph, ink, Modifier.align(Alignment.TopCenter).padding(top = if (tile < 58.dp) 6.dp else 11.dp), if (tile < 58.dp) 14.dp else 16.dp)
                    Text(
                        item.name, color = ink, fontSize = 12.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 3.dp).height(if (tile < 58.dp) 26.dp else 30.dp).wrapContentHeight(),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            IconButton(Glyph.Plus, "Neue Ansicht", onNew)
            if (own.isNotEmpty()) IconButton(Glyph.Gear, "Eigene Ansichten verwalten", onManage)
        }
    }
}
}
