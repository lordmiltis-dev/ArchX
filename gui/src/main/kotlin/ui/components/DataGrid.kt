package archx.gui.ui.components

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.SelectionModel
import archx.gui.ui.theme.ControlShape
import archx.gui.ui.theme.Palette
import archx.gui.ui.typedChar
import kotlinx.coroutines.launch

private val RowH = 28.dp
private val HeadH = 28.dp

/** Inhalt einer Zelle. [swatches] sind Farbfelder statt Text. [level] zeichnet einen Pegel, [marked] hebt den Wert hervor (steht im Programmer). */
class GridCell(val text: String, val color: Color = Palette.TextHi, val level: Float? = null, val fill: Color = Palette.Primary, val marked: Boolean = false, val swatches: List<Color>? = null)

/**
 * Spalte. [band] fasst benachbarte Spalten unter einer Überschrift zusammen, [grow] nimmt den freien Platz.
 * [edit] liefert den Text zum Bearbeiten; null heißt, die Zelle ist nur Anzeige. [numeric]: Tippen von Buchstaben beginnt keine Eingabe.
 */
class GridCol<T>(
    val title: String,
    val width: Dp,
    val band: String? = null,
    val end: Boolean = false,
    val grow: Boolean = false,
    val numeric: Boolean = true,
    val sort: Comparator<T>? = null,
    val edit: ((T) -> String?)? = null,
    val cell: (T) -> GridCell?,
)

/**
 * Tabelle, die sich wie eine Tabellenkalkulation bedient: Zellen anklicken oder aufziehen, Pfeiltasten, lostippen, Enter.
 * Die Zeilen sind die Fixture-Auswahl selbst, eine Eingabe gilt also für alle gewählten Zeilen in den gewählten Spalten.
 */
@Composable
fun <T> DataGrid(
    selection: SelectionModel,
    rows: List<T>,
    id: (T) -> Int,
    cols: List<GridCol<T>>,
    menu: () -> List<MenuEntry>,
    onEdit: (rows: List<T>, cols: List<GridCol<T>>, text: String) -> Unit,
    onDelete: ((rows: List<T>, cols: List<GridCol<T>>) -> Unit)? = null,
    onColumn: (GridCol<T>) -> Unit = {},
    onShortcut: (Key) -> Boolean = { false },
) {
    var sortBy by remember { mutableStateOf<String?>(null) }
    var asc by remember { mutableStateOf(true) }
    val order = cols.firstOrNull { it.title == sortBy }?.sort
    val shown = if (order == null) rows else rows.sortedWith(if (asc) order else order.reversed())

    var anchorRow by remember { mutableStateOf<Int?>(null) }
    var headRow by remember { mutableStateOf<Int?>(null) }
    var anchorCol by remember { mutableIntStateOf(0) }
    var headCol by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val list = rememberLazyListState()
    val across = rememberScrollState()
    val scope = rememberCoroutineScope()
    val range = minOf(anchorCol, headCol)..maxOf(anchorCol, headCol)

    fun select(row: Int, col: Int, extend: Boolean) {
        val ids = shown.map(id)
        if (!extend || anchorRow !in ids) { anchorRow = row; anchorCol = col }
        headRow = row
        if (headCol != col || !extend) cols.getOrNull(col)?.let(onColumn)
        headCol = col
        val a = ids.indexOf(anchorRow); val b = ids.indexOf(row)
        if (a >= 0 && b >= 0) selection.replace(if (a <= b) ids.subList(a, b + 1).toList() else ids.subList(b, a + 1).reversed())
    }
    fun targets() = shown.filter { id(it) in selection.selected }
    fun chosenCols() = cols.filterIndexed { i, _ -> i in range }
    fun begin(first: Char?): Boolean {
        val r = shown.firstOrNull { id(it) == headRow && headRow in selection.selected } ?: return false
        val c = cols.getOrNull(headCol) ?: return false
        val now = c.edit?.invoke(r) ?: return false
        // die Leertaste bleibt für Go frei
        if (first != null && (first.isWhitespace() || c.numeric && !first.isDigit())) return false
        typed = first != null
        editing = first?.toString() ?: now
        return true
    }
    fun step(dy: Int, dx: Int, extend: Boolean) {
        val i = shown.indexOfFirst { id(it) == headRow }
        val to = (if (i < 0) 0 else i + dy).coerceIn(0, shown.lastIndex)
        select(id(shown[to]), (headCol + dx).coerceIn(0, cols.lastIndex), extend)
        val seen = list.layoutInfo.visibleItemsInfo
        if (seen.none { it.index == to } || seen.last().index == to || seen.first().index == to) scope.launch { list.scrollToItem((to - seen.size / 2).coerceAtLeast(0)) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fixed = cols.fold(0.dp) { s, c -> s + c.width }
        val spare = (maxWidth - 20.dp - fixed).coerceAtLeast(0.dp)
        val growing = cols.count { it.grow }.coerceAtLeast(1)
        val widths = cols.map { if (it.grow) it.width + (spare / growing).coerceAtMost(160.dp) else it.width }
        val total = widths.fold(0.dp) { s, w -> s + w }
        val density = LocalDensity.current
        val edges = with(density) { widths.runningFold(0f) { s, w -> s + w.toPx() } }

        fun hit(p: Offset): Pair<Int, Int>? {
            val seen = list.layoutInfo.visibleItemsInfo
            val item = seen.firstOrNull { p.y < it.offset + it.size } ?: seen.lastOrNull() ?: return null
            val c = edges.indexOfLast { it <= p.x }.coerceIn(0, cols.lastIndex)
            return shown.getOrNull(item.index)?.let { id(it) to c }
        }
        val hitNow by rememberUpdatedState(::hit)
        val selectNow by rememberUpdatedState(::select)
        val beginNow by rememberUpdatedState(::begin)

        RightClickMenu(Modifier.fillMaxSize(), entries = menu) {
            Box(Modifier.fillMaxSize().padding(start = 10.dp).horizontalScroll(across)) {
                Column(Modifier.width(total).fillMaxHeight()) {
                    if (cols.any { it.band != null }) Row(Modifier.fillMaxWidth().height(22.dp)) {
                        var i = 0
                        while (i < cols.size) {
                            var j = i
                            while (j + 1 < cols.size && cols[j + 1].band == cols[i].band) j++
                            val w = widths.subList(i, j + 1).fold(0.dp) { s, x -> s + x }
                            Box(Modifier.width(w).fillMaxHeight().gridLines(listOf(with(density) { w.toPx() })), contentAlignment = Alignment.CenterStart) {
                                cols[i].band?.let { Text(it, color = Palette.TextLo, fontSize = 12.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp)) }
                            }
                            i = j + 1
                        }
                    }
                    Row(Modifier.fillMaxWidth().height(HeadH).background(Palette.Strip).gridLines(edges)) {
                        cols.forEachIndexed { i, c ->
                            val on = c.title == sortBy
                            Row(
                                Modifier.width(widths[i]).fillMaxHeight()
                                    .then(if (c.sort == null) Modifier else Modifier.hoverFill(Color.Transparent, Palette.Hover).clickable(role = Role.Button) {
                                        // dritter Klick: wieder die natürliche Reihenfolge
                                        if (!on) { sortBy = c.title; asc = true } else if (asc) asc = false else sortBy = null
                                    }).padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (c.end) Arrangement.End else Arrangement.Start,
                            ) {
                                Text(c.title, color = if (on || (focused && i in range)) Palette.TextHi else Palette.TextMid, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                if (on) Icon(if (asc) Glyph.ArrowUp else Glyph.ArrowDown, Palette.TextHi, Modifier.padding(start = 5.dp), 9.dp)
                            }
                        }
                    }
                    LazyColumn(
                        Modifier.fillMaxWidth().weight(1f)
                            .onKeyEvent { e ->
                                if (editing != null || shown.isEmpty()) return@onKeyEvent false
                                e.typedChar()?.let { return@onKeyEvent begin(it) }
                                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                                if (e.isCtrlPressed) return@onKeyEvent onShortcut(e.key)
                                when (e.key) {
                                    Key.DirectionDown -> step(1, 0, e.isShiftPressed)
                                    Key.DirectionUp -> step(-1, 0, e.isShiftPressed)
                                    Key.DirectionRight -> step(0, 1, e.isShiftPressed)
                                    Key.DirectionLeft -> step(0, -1, e.isShiftPressed)
                                    Key.Enter, Key.NumPadEnter -> return@onKeyEvent begin(null)
                                    Key.Delete, Key.Backspace -> onDelete?.invoke(targets(), chosenCols()) ?: return@onKeyEvent false
                                    else -> return@onKeyEvent false
                                }
                                true
                            }
                            .focusRequester(focus).onFocusChanged { focused = it.isFocused }.focusable()
                            .pointerInput(Unit) {
                                var lastAt = 0L
                                var lastHit: Pair<Int, Int>? = null
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val at = hitNow(down.position) ?: return@awaitEachGesture
                                    val mods = currentEvent.keyboardModifiers
                                    if (currentEvent.buttons.isSecondaryPressed) {
                                        // Rechtsklick in die Auswahl lässt sie stehen
                                        if (at.first !in selection.selected) selectNow(at.first, at.second, false)
                                        return@awaitEachGesture
                                    }
                                    if (editing != null && at == headRow to headCol) return@awaitEachGesture
                                    editing = null
                                    focus.requestFocus()
                                    if (at == lastHit && down.uptimeMillis - lastAt < 350) { lastHit = null; beginNow(null); return@awaitEachGesture }
                                    lastHit = at; lastAt = down.uptimeMillis
                                    if (mods.isCtrlPressed) {
                                        selection.toggle(at.first); headRow = at.first; anchorRow = at.first; headCol = at.second; anchorCol = at.second
                                        return@awaitEachGesture
                                    }
                                    selectNow(at.first, at.second, mods.isShiftPressed)
                                    drag(down.id) { c ->
                                        val to = hitNow(c.position)
                                        if (to != null && to != headRow to headCol) { lastHit = null; selectNow(to.first, to.second, true) }
                                        c.consume()
                                    }
                                }
                            },
                        state = list,
                    ) {
                        itemsIndexed(shown, key = { _, r -> id(r) }) { n, r ->
                            val rowId = id(r)
                            val on = rowId in selection.selected
                            Row(
                                Modifier.fillMaxWidth().height(RowH)
                                    .background(if (on) Palette.Hover else if (n % 2 == 1) Palette.Inset else Color.Transparent)
                                    .gridLines(edges).semantics { selected = on },
                            ) {
                                cols.forEachIndexed { i, c ->
                                    val here = rowId == headRow && i == headCol
                                    val cell = c.cell(r)
                                    Box(
                                        Modifier.width(widths[i]).fillMaxHeight()
                                            .then(if (on && i in range) Modifier.background(if (focused || editing != null) Palette.LineStrong else Palette.Strip) else Modifier)
                                            .then(if (here && on) Modifier.border(1.5.dp, Palette.Primary) else Modifier),
                                        contentAlignment = if (c.end) Alignment.CenterEnd else Alignment.CenterStart,
                                    ) {
                                        val edit = editing
                                        if (here && edit != null) CellEdit(edit, Modifier.padding(horizontal = 3.dp).fillMaxWidth(), append = typed) { text ->
                                            editing = null
                                            focus.requestFocus()
                                            if (text != null) onEdit(targets(), chosenCols(), text)
                                        } else if (cell != null) {
                                            if (cell.swatches != null) Swatches(cell.swatches, Modifier.padding(horizontal = 6.dp).fillMaxWidth().height(12.dp))
                                            else Text(
                                                cell.text, color = cell.color, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = if (cell.marked) FontWeight.SemiBold else FontWeight.Normal,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 8.dp),
                                            )
                                            if (cell.marked) Box(Modifier.align(Alignment.CenterStart).padding(start = 7.dp).size(5.dp).background(Palette.Primary, CircleShape))
                                            if (cell.level != null && cell.level > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(cell.level.coerceIn(0f, 1f)).height(2.dp).background(cell.fill))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        val style = defaultScrollbarStyle().copy(unhoverColor = Palette.Hover, hoverColor = Palette.LineStrong, thickness = 6.dp, shape = ControlShape)
        VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(top = 56.dp, end = 2.dp), style = style)
        HorizontalScrollbar(rememberScrollbarAdapter(across), Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp), style = style)
    }
}

/** Haarlinien rechts an jeder Kante in [edges] und unten. */
private fun Modifier.gridLines(edges: List<Float>): Modifier = drawBehind {
    val w = 1.dp.toPx()
    for (x in edges) if (x > 0f) drawLine(Palette.Line, Offset(x - w / 2, 0f), Offset(x - w / 2, size.height), w)
    drawLine(Palette.Line, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
}
