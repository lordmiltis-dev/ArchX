package archx.gui.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import archx.gui.ui.theme.CardShape
import archx.gui.ui.theme.ControlShape
import archx.gui.ui.theme.Palette
import kotlin.math.roundToInt

/** Dunkler Hintergrund mit Lichtflecken, die durch die Karten scheinen. [light] ist das Licht auf der Bühne. */
@Composable
fun Backdrop(light: Color = Color.Transparent, modifier: Modifier = Modifier) {
    val stage by animateColorAsState(light, tween(700))
    Canvas(modifier.fillMaxSize()) {
        drawRect(Palette.Bg)
        fun glow(x: Float, y: Float, r: Float, color: Color) {
            val c = Offset(size.width * x, size.height * y)
            val radius = size.maxDimension * r
            drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), c, radius), radius, c)
        }
        glow(0.08f, 0.02f, 0.38f, Color(0x1F8FA3A0))
        glow(0.62f, 0.95f, 0.42f, Color(0x1A6F8F8C))
        glow(0.95f, 0.25f, 0.30f, Color(0x149AA6B0))
        glow(0.4f, 0.35f, 0.6f, stage)
    }
}

/** Kartenfläche mit feiner Kante. */
fun Modifier.card(shape: Shape = CardShape): Modifier =
    clip(shape).background(Palette.Panel).border(1.dp, Palette.Line, shape)

/** Runde Symboltaste. [label] ist für Screenreader und als Ersatz für die fehlende Beschriftung Pflicht. */
@Composable
fun IconButton(
    glyph: Glyph,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = false,
    danger: Boolean = false,
    shortcut: String? = null,
    tint: Color? = null,
) = Hint(label, shortcut) {
    val color = if (!enabled) Palette.LineStrong else if (tint != null) tint else if (danger) Palette.Danger else Palette.TextHi
    Box(
        modifier.size(32.dp).focusRing(CircleShape).clip(CircleShape)
            .then(if (enabled) Modifier.hoverFill(if (filled) Palette.Strip else Color.Transparent, Palette.Hover) else Modifier)
            .semantics { contentDescription = label }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(glyph, color, size = 14.dp) }
}

/** Beschriftung nach kurzem Verweilen, mit Tastenkürzel, wenn es eins gibt. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Hint(text: String, shortcut: String? = null, content: @Composable () -> Unit) {
    TooltipArea(
        tooltip = {
            Row(
                Modifier.clip(RoundedCornerShape(9.dp)).background(Palette.Popup).border(1.dp, Palette.Raised, RoundedCornerShape(9.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text, color = Palette.TextHi, fontSize = 12.sp)
                if (shortcut != null) KeyCap(shortcut)
            }
        },
        delayMillis = 500,
        content = content,
    )
}

/** Taste, wie sie auf der Tastatur steht. */
@Composable
fun KeyCap(text: String) {
    Text(text, color = Palette.TextMid, fontSize = 12.sp, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Palette.Strip).padding(horizontal = 6.dp, vertical = 1.dp))
}

/** Umschalter für wenige, sich ausschließende Möglichkeiten. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.height(32.dp).clip(ControlShape).background(Palette.Inset).padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
        for ((value, label) in options) {
            val on = value == selected
            Box(
                Modifier.fillMaxHeight().focusRing(ControlShape).clip(ControlShape)
                    .hoverFill(if (on) Palette.Raised else Color.Transparent, if (on) Palette.Raised else Palette.Hover)
                    .semantics { this.selected = on }
                    .clickable(role = Role.Tab) { onSelect(value) }
                    .padding(horizontal = 11.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (on) Palette.TextHi else Palette.TextLo, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
        }
    }
}

/** Fenster über allem, dunkelt den Rest ab. Esc schließt. */
@Composable
fun Modal(onClose: () -> Unit, width: Dp = 380.dp, content: @Composable ColumnScope.() -> Unit) {
    Popup(alignment = Alignment.Center, onDismissRequest = onClose, properties = PopupProperties(focusable = true)) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            }.padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.width(width).clip(CardShape).background(Palette.Popup).border(1.dp, Palette.Line, CardShape)
                    .verticalScroll(rememberScrollState()).padding(22.dp),
                content = content,
            )
        }
    }
}

/**
 * Waagerechter Regler in einer Zeile, mit [big] zweizeilig und großem Wert. Shift regelt fein.
 * [spread] ist die Spanne wie "14–92", wenn die Auswahl unterschiedliche Werte hat.
 */
@Composable
fun ValueSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    spread: String? = null,
    color: Color = Palette.Primary,
    big: Boolean = false,
    labelWidth: Dp = 64.dp,
) {
    val mixed = spread != null
    val change by rememberUpdatedState(onValueChange)
    val isEnabled by rememberUpdatedState(enabled)
    val current by rememberUpdatedState(value)
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val shown = spread ?: (value * 100).roundToInt().toString()
    val bar: @Composable (Modifier) -> Unit = { barModifier ->
        Canvas(
            barModifier.height(22.dp)
                .semantics {
                    contentDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                    setProgress { v -> if (isEnabled) change(v.coerceIn(0f, 1f)); isEnabled }
                }
                .focusRequester(focus)
                .onFocusChanged { focused = it.isFocused }
                .focusable()
                .onKeyEvent { e ->
                    if (!isEnabled || e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    val step = when (e.key) {
                        Key.DirectionRight, Key.DirectionUp -> 0.01f
                        Key.DirectionLeft, Key.DirectionDown -> -0.01f
                        Key.PageUp -> 0.1f
                        Key.PageDown -> -0.1f
                        else -> return@onKeyEvent false
                    }
                    change((current + step).coerceIn(0f, 1f))
                    true
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        focus.requestFocus()
                        if (!isEnabled) return@awaitEachGesture
                        var v = if (currentEvent.keyboardModifiers.isShiftPressed) current else (down.position.x / size.width).coerceIn(0f, 1f)
                        if (v != current) change(v)
                        down.consume()
                        drag(down.id) {
                            val fine = if (currentEvent.keyboardModifiers.isShiftPressed) 0.15f else 1f
                            v += it.positionChange().x / size.width * fine
                            it.consume()
                            change(v.coerceIn(0f, 1f))
                        }
                    }
                },
        ) {
            val h = 6.dp.toPx()
            val y = (size.height - h) / 2
            val r = CornerRadius(h / 2)
            drawRoundRect(Palette.Strip, Offset(0f, y), Size(size.width, h), r)
            // der Knopf bleibt an beiden Enden ganz auf der Bahn
            val knob = 6.dp.toPx()
            val x = knob + (size.width - 2 * knob) * value
            if (value > 0f) drawRoundRect(if (!enabled) Palette.LineStrong else if (mixed) Palette.Mixed else color, Offset(0f, y), Size(x, h), r)
            if (enabled && !mixed) drawCircle(Palette.TextHi, if (focused) knob * 1.25f else knob, Offset(x, size.height / 2))
        }
    }
    if (big) Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Palette.TextHi, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            ValueText(label, value, enabled, onValueChange, Modifier.height(32.dp), text = shown, fontSize = 20.sp)
        }
        bar(Modifier.fillMaxWidth())
    } else Row(modifier.height(28.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Palette.TextMid, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(labelWidth))
        bar(Modifier.weight(1f))
        ValueText(label, value, enabled, onValueChange, Modifier.width(60.dp), text = shown, fontSize = 13.sp)
    }
}
