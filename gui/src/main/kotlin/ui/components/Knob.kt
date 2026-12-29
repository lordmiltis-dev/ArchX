package archx.gui.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.ui.theme.Digits
import archx.gui.ui.theme.Geist
import archx.gui.ui.theme.Palette
import kotlin.math.roundToInt

/**
 * Drehregler (Encoder). Ziehen hoch/runter, Mausrad, Shift = fein,
 * Doppelklick = Reset auf [default]. [mixed] zeigt an, dass die gewählten Fixtures unterschiedliche Werte haben.
 */
@Composable
fun Knob(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    default: Float = 0f,
    mixed: Boolean = false,
    size: Dp = 76.dp,
    color: Color = Palette.Level,
) {
    val onChange by rememberUpdatedState(onValueChange)
    val isEnabled by rememberUpdatedState(enabled)
    val current by rememberUpdatedState(value)
    val focus = remember { FocusRequester() }
    val measurer = rememberTextMeasurer()
    var focused by remember { mutableStateOf(false) }

    Canvas(
        modifier
            .size(size)
            .then(if (focused) Modifier.border(1.dp, Palette.Brand, CircleShape) else Modifier)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                setProgress { v -> if (isEnabled) onChange(v.coerceIn(0f, 1f)); isEnabled }
            }
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onKeyEvent { e ->
                if (!isEnabled || e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionUp, Key.DirectionRight -> onChange((current + 0.01f).coerceIn(0f, 1f))
                    Key.DirectionDown, Key.DirectionLeft -> onChange((current - 0.01f).coerceIn(0f, 1f))
                    Key.PageUp -> onChange((current + 0.1f).coerceIn(0f, 1f))
                    Key.PageDown -> onChange((current - 0.1f).coerceIn(0f, 1f))
                    Key.Home -> onChange(1f)
                    Key.MoveEnd -> onChange(0f)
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
                    // zweiter Klick innerhalb von 300 ms = Reset
                    if (down.uptimeMillis - lastDown < 300) {
                        onChange(default)
                        lastDown = 0
                        down.consume()
                        return@awaitEachGesture
                    }
                    lastDown = down.uptimeMillis
                    var v = current
                    down.consume()
                    drag(down.id) {
                        val fine = currentEvent.keyboardModifiers.isShiftPressed
                        val dy = it.positionChange().y
                        v = (v - dy / (if (fine) 1200f else 200f)).coerceIn(0f, 1f)
                        onChange(v)
                        it.consume()
                    }
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        if (e.type == PointerEventType.Scroll && isEnabled) {
                            val dy = e.changes.first().scrollDelta.y
                            val step = if (e.keyboardModifiers.isShiftPressed) 0.002f else 0.02f
                            onChange((current - dy * step).coerceIn(0f, 1f))
                            e.changes.forEach { it.consume() }
                        }
                    }
                }
            },
    ) {
        val stroke = 7.dp.toPx()
        val r = this.size.minDimension / 2 - stroke / 2 - 2.dp.toPx()
        val tl = Offset(center.x - r, center.y - r)
        val sz = Size(r * 2, r * 2)
        // 270 Grad Bogen, Lücke unten
        drawArc(Palette.Strip, 135f, 270f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        val col = when {
            !enabled -> Palette.LineStrong
            mixed -> Palette.Mixed
            else -> color
        }
        if (value > 0f) drawArc(col, 135f, 270f * value, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        val number = measurer.measure(
            if (mixed) "–" else (value * 100).roundToInt().toString(),
            TextStyle(color = if (enabled) Palette.TextHi else Palette.TextLo, fontFamily = Geist, fontFeatureSettings = Digits, fontWeight = FontWeight.Medium, fontSize = (this.size.minDimension / density * 0.29f).sp),
        )
        drawText(number, topLeft = Offset(center.x - number.size.width / 2, center.y - number.size.height / 2))
    }
}
