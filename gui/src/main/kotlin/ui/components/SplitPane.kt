package archx.gui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import archx.gui.ui.theme.Palette

import java.awt.Cursor

/**
 * Teilt den Platz in zwei Bereiche mit ziehbarer Trennlinie.
 * [fraction] ist der Anteil von [first], liegt immer zwischen [min] und 1-[min].
 */
@Composable
fun SplitPane(
    horizontal: Boolean,
    fraction: Float,
    onFractionChange: (Float) -> Unit,
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    min: Float = 0.15f,
) {
    val change by rememberUpdatedState(onFractionChange)
    val f = fraction.coerceIn(min, 1f - min)
    val fNow by rememberUpdatedState(f)
    val handle = 8.dp
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val total = if (horizontal) maxWidth else maxHeight
        val firstSize = (total - handle) * f
        val cursor = PointerIcon(Cursor(if (horizontal) Cursor.E_RESIZE_CURSOR else Cursor.N_RESIZE_CURSOR))
        if (horizontal) {
            Box(Modifier.width(firstSize).fillMaxHeight()) { first() }
            Box(Modifier.offset(x = firstSize + handle).width(total - firstSize - handle).fillMaxHeight()) { second() }
        } else {
            Box(Modifier.height(firstSize).fillMaxWidth()) { first() }
            Box(Modifier.offset(y = firstSize + handle).height(total - firstSize - handle).fillMaxWidth()) { second() }
        }
        var dragging by remember { mutableStateOf(false) }
        val (hoverSrc, over) = rememberHover()
        val lit = over || dragging
        val grip = Modifier
            .offset(x = if (horizontal) firstSize else 0.dp, y = if (horizontal) 0.dp else firstSize)
            .then(if (horizontal) Modifier.width(handle).fillMaxHeight() else Modifier.height(handle).fillMaxWidth())
            .hoverable(hoverSrc)
            .pointerHoverIcon(cursor)
            .pointerInput(horizontal, with(density) { total.toPx() }) {
                val totalPx = with(density) { (total - handle).toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var cur = fNow
                    down.consume()
                    dragging = true
                    drag(down.id) {
                        val d = if (horizontal) it.positionChange().x else it.positionChange().y
                        cur = (cur + d / totalPx).coerceIn(min, 1f - min)
                        change(cur)
                        it.consume()
                    }
                    dragging = false
                }
            }
        // keine Linie, nur ein kleiner Griff, der beim Drüberfahren erscheint
        Box(grip, contentAlignment = Alignment.Center) {
            val pill = if (horizontal) Modifier.width(3.dp).height(40.dp) else Modifier.height(3.dp).width(40.dp)
            Box(pill.clip(CircleShape).background(if (dragging) Palette.Brand else if (lit) Palette.LineStrong else Color.Transparent))
        }
    }
}
