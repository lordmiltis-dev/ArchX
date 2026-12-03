package archx.gui.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import archx.gui.panel.Hsv
import archx.gui.panel.hsvToRgb
import archx.gui.ui.theme.Palette

/** Pan/Tilt-Fläche. x und y laufen von 0 bis 1, y=0 ist oben. Doppelklick = Mitte. */
@Composable
fun XYPad(
    label: String,
    x: Float,
    y: Float,
    onChange: (x: Float, y: Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val change by rememberUpdatedState(onChange)
    val isEnabled by rememberUpdatedState(enabled)
    val cx by rememberUpdatedState(x)
    val cy by rememberUpdatedState(y)
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }

    Canvas(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Palette.Inset)
            .border(1.dp, if (focused) Palette.LineStrong else Palette.Line, RoundedCornerShape(6.dp))
            .semantics { contentDescription = label }
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onKeyEvent { e ->
                if (!isEnabled || e.type != KeyEventType.KeyDown) return@onKeyEvent false
                val s = 0.01f
                when (e.key) {
                    Key.DirectionLeft -> change((cx - s).coerceIn(0f, 1f), cy)
                    Key.DirectionRight -> change((cx + s).coerceIn(0f, 1f), cy)
                    Key.DirectionUp -> change(cx, (cy - s).coerceIn(0f, 1f))
                    Key.DirectionDown -> change(cx, (cy + s).coerceIn(0f, 1f))
                    else -> return@onKeyEvent false
                }
                true
            }
            .pointerInput(Unit) {
                var lastDown = 0L
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    focus.requestFocus()
                    if (!isEnabled) return@awaitEachGesture
                    if (down.uptimeMillis - lastDown < 300) {
                        change(0.5f, 0.5f)
                        lastDown = 0
                        down.consume()
                        return@awaitEachGesture
                    }
                    lastDown = down.uptimeMillis
                    fun at(p: Offset) = change(
                        (p.x / size.width).coerceIn(0f, 1f),
                        (p.y / size.height).coerceIn(0f, 1f),
                    )
                    at(down.position)
                    down.consume()
                    drag(down.id) { at(it.position); it.consume() }
                }
            },
    ) {
        val line = 1.dp.toPx()
        for (i in 1..3) {
            drawLine(Palette.Line, Offset(size.width * i / 4, 0f), Offset(size.width * i / 4, size.height), line)
            drawLine(Palette.Line, Offset(0f, size.height * i / 4), Offset(size.width, size.height * i / 4), line)
        }
        val p = Offset(x * size.width, y * size.height)
        val col = if (enabled) Palette.Accent else Palette.LineStrong
        drawLine(col.copy(alpha = 0.5f), Offset(p.x, 0f), Offset(p.x, size.height), line)
        drawLine(col.copy(alpha = 0.5f), Offset(0f, p.y), Offset(size.width, p.y), line)
        drawCircle(col, 7.dp.toPx(), p)
        drawCircle(Palette.TextHi, 7.dp.toPx(), p, style = Stroke(1.5.dp.toPx()))
    }
}

/** Farbwähler: SV-Fläche plus Hue-Leiste. Gibt HSV raus, Umrechnung auf RGB macht der Aufrufer (hsvToRgb). */
@Composable
fun ColorPicker(
    hsv: Hsv,
    onChange: (Hsv) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val change by rememberUpdatedState(onChange)
    val isEnabled by rememberUpdatedState(enabled)
    val cur by rememberUpdatedState(hsv)
    val hueColors = remember { (0..6).map { val c = hsvToRgb(Hsv(it * 60f, 1f, 1f)); Color(c.r, c.g, c.b) } }

    Column(modifier) {
        Canvas(
            Modifier
                .fillMaxWidth().aspectRatio(1f)
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, Palette.Line, RoundedCornerShape(6.dp))
                .semantics { contentDescription = "Sättigung und Helligkeit" }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!isEnabled) return@awaitEachGesture
                        fun at(p: Offset) = change(
                            cur.copy(
                                s = (p.x / size.width).coerceIn(0f, 1f),
                                v = (1f - p.y / size.height).coerceIn(0f, 1f),
                            ),
                        )
                        at(down.position)
                        down.consume()
                        drag(down.id) { at(it.position); it.consume() }
                    }
                },
        ) {
            val pure = hsvToRgb(Hsv(hsv.h, 1f, 1f)).let { Color(it.r, it.g, it.b) }
            drawRect(Brush.horizontalGradient(listOf(Color.White, pure)))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val p = Offset(hsv.s * size.width, (1f - hsv.v) * size.height)
            drawCircle(Color.Black, 7.dp.toPx(), p, style = Stroke(1.dp.toPx()))
            drawCircle(Color.White, 6.dp.toPx(), p, style = Stroke(1.5.dp.toPx()))
        }
        Spacer(Modifier.height(10.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(18.dp)
                .clip(RoundedCornerShape(4.dp))
                .border(1.dp, Palette.Line, RoundedCornerShape(4.dp))
                .semantics { contentDescription = "Farbton" }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!isEnabled) return@awaitEachGesture
                        fun at(p: Offset) = change(cur.copy(h = (p.x / size.width).coerceIn(0f, 1f) * 360f))
                        at(down.position)
                        down.consume()
                        drag(down.id) { at(it.position); it.consume() }
                    }
                },
        ) {
            drawRect(Brush.horizontalGradient(hueColors))
            val x = hsv.h / 360f * size.width
            drawRect(Color.White, Offset(x - 2.dp.toPx(), 0f), Size(4.dp.toPx(), size.height), style = Stroke(1.5.dp.toPx()))
        }
    }
}
