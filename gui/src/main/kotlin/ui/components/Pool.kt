package archx.gui.ui.components

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import archx.gui.ui.theme.ControlShape
import archx.gui.ui.theme.Palette

val PoolShape = RoundedCornerShape(9.dp)
val PoolCellHeight = 58.dp
private val PoolGap = 5.dp

/**
 * Ein nummerierter Platz. Ohne [label] ist er frei. [strip] ist der Farbstreifen oben, [lit] die Auswahl,
 * [mark] färbt nur die Nummer,
 * [strong] die zuletzt gewählte. [armed] umrandet Plätze, auf die eine vorgewählte Funktion gerade wirken kann.
 */
@Composable
fun PoolCell(
    number: Int,
    label: String?,
    onClick: (shift: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    lit: Boolean = false,
    strong: Boolean = false,
    strip: Color? = null,
    note: String? = null,
    armed: Color? = null,
    mark: Color? = null,
) {
    val base = when { strong -> Palette.Primary; lit -> Palette.LineStrong; label != null -> Palette.Strip; else -> Color.Transparent }
    val ink = if (strong) Palette.Ink else Palette.TextHi
    val quiet = if (strong) Palette.Ink else if (lit) Palette.TextHi else Palette.TextLo
    Column(
        modifier.fillMaxWidth().height(PoolCellHeight).clip(PoolShape)
            .hoverFill(base, if (strong) Color.White else if (lit) base else if (label != null) Palette.Hover else Palette.Inset)
            .border(1.dp, armed ?: if (lit) Palette.Primary else if (label == null) Palette.Line else Color.Transparent, PoolShape)
            .semantics { role = Role.Button; selected = lit; contentDescription = if (label == null) "Platz $number, frei" else "$number $label"; onClick { onClick(false); true } }
            .clickWithModifiers { _, shift -> onClick(shift) },
    ) {
        Box(Modifier.fillMaxWidth().height(4.dp).background(strip ?: Color.Transparent))
        Row(Modifier.fillMaxWidth().padding(start = 7.dp, end = 7.dp, top = 2.dp)) {
            Text("$number", color = if (mark != null && !strong) mark else quiet, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, modifier = Modifier.weight(1f))
            if (note != null) Text(note, color = quiet, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1)
        }
        if (label != null) Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 7.dp), contentAlignment = Alignment.CenterStart) {
            Text(label, color = ink, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Raster aus festen Plätzen. Es sind immer so viele da, dass die Fläche voll ist und unter dem letzten belegten noch eine Reihe frei bleibt. */
@Composable
fun SlotGrid(lastUsed: Int, modifier: Modifier = Modifier, cell: @Composable (slot: Int) -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize().padding(horizontal = 10.dp)) {
        val cols = ((maxWidth + PoolGap) / (PoolMin + PoolGap)).toInt().coerceAtLeast(2)
        val rows = maxOf(((maxHeight + PoolGap) / (PoolCellHeight + PoolGap)).toInt(), (lastUsed + cols - 1) / cols + 1)
        PoolGrid(cols) { items(cols * rows) { cell(it + 1) } }
    }
}

/** Raster mit Rollbalken am Rand, der nur da ist, wenn es weitergeht. */
@Composable
fun BoxScope.PoolGrid(cols: Int, content: LazyGridScope.() -> Unit) {
    val state = rememberLazyGridState()
    LazyVerticalGrid(GridCells.Fixed(cols), Modifier.fillMaxSize(), state, horizontalArrangement = Arrangement.spacedBy(PoolGap), verticalArrangement = Arrangement.spacedBy(PoolGap), content = content)
    if (state.canScrollForward || state.canScrollBackward) VerticalScrollbar(
        rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).offset(x = 8.dp).fillMaxHeight(),
        style = defaultScrollbarStyle().copy(unhoverColor = Palette.LineStrong, hoverColor = Palette.TextLo, thickness = 5.dp, shape = ControlShape),
    )
}

val PoolMin = 92.dp

class PoolTab<T>(val value: T, val label: String, val count: Int? = null, val letter: String? = null, val enabled: Boolean = true, val color: Color? = null)

/** Reiter am unteren Rand eines Pools, mit Anzahl. */
@Composable
fun <T> PoolTabs(tabs: List<PoolTab<T>>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (t in tabs) {
            val on = t.value == selected
            Row(
                Modifier.height(32.dp).focusRing(PoolShape).clip(PoolShape).hoverFill(if (on) Palette.Raised else Palette.Inset, if (on) Palette.Raised else Palette.Hover)
                    .semantics { this.selected = on }.clickable(enabled = t.enabled, role = Role.Tab) { onSelect(t.value) }.padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val ink = if (!t.enabled) Palette.LineStrong else if (on) Palette.TextHi else Palette.TextMid
                if (t.letter != null) Box(Modifier.size(18.dp).background(Palette.Strip, RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
                    Text(t.letter, color = t.color ?: ink, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
                }
                Text(t.label, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                if (t.count != null) Text("${t.count}", color = Palette.TextLo, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}
