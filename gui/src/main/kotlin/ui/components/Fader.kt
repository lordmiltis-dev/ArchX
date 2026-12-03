package archx.gui.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.ui.theme.Palette
import kotlin.math.roundToInt

/** Zahlenanzeige 0..100 in einem kleinen Kasten. */
@Composable
fun Readout(value: Float, modifier: Modifier = Modifier, mixed: Boolean = false) {
    Box(
        modifier
            .width(46.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Palette.Inset)
            .border(1.dp, Palette.Line, RoundedCornerShape(4.dp))
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (mixed) "—" else (value * 100).roundToInt().toString().padStart(3, ' '),
            color = Palette.TextHi,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun VerticalFader(label: String, value: Float, enabled: Boolean, height: Dp, onValueChange: (Float) -> Unit) {
    val onChange by rememberUpdatedState(onValueChange)
    val isEnabled by rememberUpdatedState(enabled)
    val current by rememberUpdatedState(value)
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }

    fun toValue(y: Float, h: Float, cap: Float): Float {
        val travel = h - cap
        return if (travel <= 0f) 0f else (1f - (y - cap / 2) / travel).coerceIn(0f, 1f)
    }

    Canvas(
        Modifier
            .size(width = 48.dp, height = height)
            .clip(RoundedCornerShape(4.dp))
            .then(if (focused) Modifier.border(1.dp, Palette.LineStrong, RoundedCornerShape(4.dp)) else Modifier)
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
                val step = when (e.key) {
                    Key.DirectionUp -> 0.01f
                    Key.DirectionDown -> -0.01f
                    Key.PageUp -> 0.1f
                    Key.PageDown -> -0.1f
                    else -> null
                }
                when {
                    step != null -> onChange((current + step).coerceIn(0f, 1f))
                    e.key == Key.Home -> onChange(1f)
                    e.key == Key.MoveEnd -> onChange(0f)
                    else -> return@onKeyEvent false
                }
                true
            }
            .pointerInput(Unit) {
                val cap = 22.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    focus.requestFocus()
                    if (!isEnabled) return@awaitEachGesture
                    onChange(toValue(down.position.y, size.height.toFloat(), cap))
                    down.consume()
                    drag(down.id) {
                        it.consume()
                        onChange(toValue(it.position.y, size.height.toFloat(), cap))
                    }
                }
            },
    ) {
        val trackW = 4.dp.toPx()
        val capW = 30.dp.toPx()
        val capH = 22.dp.toPx()
        val travel = size.height - capH
        val cy = capH / 2 + (1f - value) * travel
        val cx = size.width / 2
        val fill = if (enabled) Palette.Accent else Palette.LineStrong

        drawRoundRect(Palette.Inset, Offset(cx - trackW / 2, 0f), Size(trackW, size.height), CornerRadius(trackW / 2))
        drawRoundRect(fill, Offset(cx - trackW / 2, cy), Size(trackW, size.height - cy), CornerRadius(trackW / 2))

        for (i in 0..20) {
            val ty = capH / 2 + i * travel / 20
            val major = i % 5 == 0
            val len = (if (major) 8.dp else 4.dp).toPx()
            val c = if (major) Palette.LineStrong else Palette.Line
            drawLine(c, Offset(0f, ty), Offset(len, ty), strokeWidth = 1.dp.toPx())
            drawLine(c, Offset(size.width - len, ty), Offset(size.width, ty), strokeWidth = 1.dp.toPx())
        }

        val capColor = if (enabled) Color(0xFFCFD3D8) else Color(0xFF3A3E45)
        drawRoundRect(capColor, Offset(cx - capW / 2, cy - capH / 2), Size(capW, capH), CornerRadius(3.dp.toPx()))
        drawLine(
            if (enabled) Color(0xFF15171A) else Color(0xFF1E2024),
            Offset(cx - capW / 2 + 5.dp.toPx(), cy),
            Offset(cx + capW / 2 - 5.dp.toPx(), cy),
            strokeWidth = 2.dp.toPx(),
        )
    }
}
