package archx.gui.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.parsePercent
import archx.gui.ui.theme.ControlShape
import archx.gui.ui.theme.Digits
import archx.gui.ui.theme.Geist
import archx.gui.ui.theme.Palette
import kotlin.math.abs
import kotlin.math.roundToInt

/** Zahlenanzeige 0..100 in einem kleinen Kasten. */
@Composable
fun Readout(value: Float, modifier: Modifier = Modifier, mixed: Boolean = false) {
    Box(
        modifier
            .width(46.dp)
            .clip(ControlShape)
            .background(Palette.Inset)
            .border(1.dp, Palette.Line, ControlShape)
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (mixed) "—" else (value * 100).roundToInt().toString(),
            color = if (mixed) Palette.Mixed else Palette.TextHi,
            fontSize = 12.sp,
            fontFamily = Geist,
            maxLines = 1,
            softWrap = false,
        )
    }
}

val LaneWidth = 60.dp
private val CapHeight = 44.dp
private val ClickSlop = 3.dp

/** Wert als Zahl. Ein Klick darauf öffnet ein Feld für die genaue Eingabe. */
@Composable
fun ValueText(
    label: String,
    value: Float,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    text: String = (value * 100).roundToInt().toString(),
    fontSize: TextUnit = 14.sp,
    align: Alignment = Alignment.CenterEnd,
) {
    var editing by remember { mutableStateOf(false) }
    Box(modifier, contentAlignment = align) {
        if (editing) {
            CellEdit((value * 100).roundToInt().toString(), Modifier.width(44.dp)) { t ->
                editing = false
                t?.let(::parsePercent)?.let(onValueChange)
            }
        } else Box(
            Modifier.widthIn(min = 40.dp).heightIn(min = 22.dp).clip(RoundedCornerShape(6.dp)).hoverFill(Color.Transparent, if (enabled) Palette.Hover else Color.Transparent)
                .semantics { contentDescription = "$label eingeben" }
                .clickable(enabled = enabled, role = Role.Button) { editing = true }
                .padding(horizontal = 5.dp),
            contentAlignment = align,
        ) { Text(text, color = if (enabled) Palette.TextHi else Palette.TextLo, fontSize = fontSize, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false) }
    }
}

/** Bahnform für eine Reihe zusammengehöriger Fader: außen rund, innen fast gerade. */
fun laneShape(index: Int, count: Int): Shape {
    val l = if (index == 0) 18.dp else 5.dp
    val r = if (index == count - 1) 18.dp else 5.dp
    return RoundedCornerShape(topStart = l, bottomStart = l, topEnd = r, bottomEnd = r)
}

/**
 * Fader als volle Bahn in Kanalfarbe, oben in der Füllung sitzen Griff und Wert.
 * [text] steht statt der Zahl da, etwa eine Spanne; [onType] bekommt eingetippte Werte, sonst [onValueChange].
 * Klick auf die Bahn setzt den Wert, Klick auf den Griff öffnet die genaue Eingabe, Ziehen mit Shift regelt fein.
 */
@Composable
fun VerticalFader(label: String, value: Float, enabled: Boolean, height: Dp, color: Color = Palette.Level, width: Dp = LaneWidth, shape: Shape = laneShape(0, 1), text: String? = null, onType: ((Float) -> Unit)? = null, onValueChange: (Float) -> Unit) {
    val onChange by rememberUpdatedState(onValueChange)
    val isEnabled by rememberUpdatedState(enabled)
    val current by rememberUpdatedState(value)
    val focus = remember { FocusRequester() }
    val measurer = rememberTextMeasurer()
    var focused by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }

    fun toValue(y: Float, h: Float, cap: Float): Float {
        val travel = h - cap
        return if (travel <= 0f) 0f else (1f - (y - cap / 2) / travel).coerceIn(0f, 1f)
    }

    Box(Modifier.size(width = width, height = height)) {
    Canvas(
        Modifier
            .fillMaxSize()
            .clip(shape)
            .then(if (focused) Modifier.border(2.dp, Palette.Brand, shape) else Modifier)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                onClick("$label eingeben") { if (isEnabled) editing = true; isEnabled }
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
                    e.key == Key.Enter || e.key == Key.NumPadEnter -> editing = true
                    else -> return@onKeyEvent false
                }
                true
            }
            .pointerInput(Unit) {
                val cap = CapHeight.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (currentEvent.buttons.isSecondaryPressed) return@awaitEachGesture
                    focus.requestFocus()
                    if (!isEnabled) return@awaitEachGesture
                    val travel = (size.height - cap).coerceAtLeast(1f)
                    // wer den Griff nimmt, verschiebt ihn von dort aus, statt dass er zum Zeiger springt
                    val onCap = down.position.y - (1f - current) * travel in 0f..cap
                    var v = if (onCap || currentEvent.keyboardModifiers.isShiftPressed) current else toValue(down.position.y, size.height.toFloat(), cap)
                    if (v != current) onChange(v)
                    down.consume()
                    var moved = 0f
                    val released = drag(down.id) {
                        val dy = it.positionChange().y
                        // kleines Zittern beim Klicken ist noch kein Ziehen
                        val before = moved
                        moved += abs(dy)
                        it.consume()
                        if (moved > ClickSlop.toPx()) {
                            val fine = if (currentEvent.keyboardModifiers.isShiftPressed) 0.15f else 1f
                            v -= (if (before <= ClickSlop.toPx()) it.position.y - down.position.y else dy) / travel * fine
                            onChange(v.coerceIn(0f, 1f))
                        }
                    }
                    if (released && onCap && moved <= ClickSlop.toPx()) editing = true
                }
            },
    ) {
        val capH = CapHeight.toPx()
        val travel = size.height - capH
        val top = (1f - value) * travel
        drawRect(Palette.Track)
        // bei 0 bleibt nur der Griff stehen, ohne Farbe: aus ist aus
        val lit = enabled && value > 0f
        val fill = if (lit) lerp(Palette.Track, color, 0.6f + 0.4f * value) else Color(0xFF3B3C3C)
        // unten schneidet die Bahnform ab, sichtbar rund ist nur die Oberkante
        val round = 10.dp.toPx()
        drawRoundRect(fill, Offset(0f, top), Size(size.width, size.height - top + round), CornerRadius(round))
        val ink = when {
            !enabled -> Palette.TextLo
            fill.luminance() > 0.18f -> Palette.Ink
            else -> Palette.TextHi
        }
        val bar = Size(20.dp.toPx(), 3.dp.toPx())
        drawRoundRect(ink.copy(alpha = 0.55f), Offset((size.width - bar.width) / 2, top + 7.dp.toPx()), bar, CornerRadius(bar.height / 2))
        if (editing) return@Canvas
        val number = measurer.measure(
            text ?: (value * 100).roundToInt().toString(),
            TextStyle(color = ink, fontFamily = Geist, fontWeight = FontWeight.Medium, fontSize = if (text == null) 20.sp else 13.sp, fontFeatureSettings = Digits),
        )
        drawText(number, topLeft = Offset((size.width - number.size.width) / 2, top + 14.dp.toPx()))
    }
        if (editing) Box(Modifier.offset { IntOffset(0, ((1f - current) * (height - CapHeight).toPx() + 14.dp.toPx()).roundToInt()) }.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CellEdit((value * 100).roundToInt().toString(), Modifier.width(44.dp)) { t ->
                editing = false
                t?.let(::parsePercent)?.let(onType ?: onValueChange)
            }
        }
    }
}
