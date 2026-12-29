package archx.gui.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import archx.gui.ui.removeAt
import archx.gui.ui.theme.ControlShape
import archx.gui.ui.theme.Geist
import archx.gui.ui.theme.InnerShape
import archx.gui.ui.theme.Palette
import kotlinx.coroutines.delay

/**
 * Große Taste (Executor/Flash). Leuchtet bei [lit] ganz in [color], wie eine hinterleuchtete Taste; erste Zeile der Beschriftung groß. [onPress] kommt beim Drücken,
 * [onRelease] beim Loslassen, also auch als Momentary-Taste (Flash) nutzbar.
 */
@Composable
fun PadButton(
    label: String,
    lit: Boolean,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
    onRelease: () -> Unit = {},
    enabled: Boolean = true,
    color: Color = Palette.Level,
    size: Dp = 84.dp,
) {
    val shape = InnerShape
    Column(
        modifier
            .size(size)
            .focusRing(shape)
            .clip(shape)
            .hoverFill(if (lit) color else Palette.Strip, if (lit) color else Palette.Hover)
            .hold(label, lit, enabled, onPress, onRelease)
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        val ink = when {
            !enabled -> Palette.TextLo
            lit -> Palette.Ink
            color == Palette.Danger -> color
            else -> Palette.TextHi
        }
        val lines = label.split('\n', limit = 2)
        Text(lines[0], color = ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (lines.size > 1) Text(lines[1], color = if (lit) Palette.Ink else Palette.TextMid, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Taste, die wirkt, solange sie gedrückt ist, mit Maus, Finger oder Tastatur. */
fun Modifier.hold(label: String, lit: Boolean, enabled: Boolean, onPress: () -> Unit, onRelease: () -> Unit): Modifier = composed {
    val press by rememberUpdatedState(onPress)
    val release by rememberUpdatedState(onRelease)
    val isEnabled by rememberUpdatedState(enabled)
    // per Tastatur gehalten; muss auch bei Fokusverlust losgelassen werden, sonst hängt ein Flash
    var keyHeld by remember { mutableStateOf(false) }
    fun keyUp() { if (keyHeld) { keyHeld = false; release() } }
    DisposableEffect(Unit) { onDispose { keyUp() } }
    this
            .semantics {
                role = Role.Button; contentDescription = label; selected = lit
                if (enabled) onClick { press(); release(); true } else disabled()
            }
            .onFocusChanged { if (!it.isFocused) keyUp() }
            .onKeyEvent { e ->
                if (e.key != Key.Enter && e.key != Key.NumPadEnter && e.key != Key.Spacebar) return@onKeyEvent false
                if (e.type == KeyEventType.KeyUp) keyUp()
                else if (e.type == KeyEventType.KeyDown && isEnabled && !keyHeld) { keyHeld = true; press() }
                true
            }
            .focusable(enabled)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (!isEnabled) return@awaitEachGesture
                    down.consume()
                    press()
                    do {
                        val e = awaitPointerEvent()
                        e.changes.forEach { it.consume() }
                    } while (e.changes.any { it.pressed })
                    release()
                }
            }
}

/** Kleiner Status mit Punkt, z. B. "Verbunden". */
@Composable
fun StatusChip(text: String, color: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(7.dp))
        Text(text, color = Palette.TextHi, fontSize = 13.sp, maxLines = 1)
    }
}

/** Name unter einer Bahn. Ausgewählt liegt er auf heller Fläche. */
@Composable
fun NameTag(text: String, on: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.height(28.dp).clip(ControlShape).background(if (on) Palette.Brand else Color.Transparent).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
        Text(text, color = if (on) Palette.Ink else Palette.TextHi, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Suchfeld mit Platzhalter und Löschen-Button. */
@Composable
fun SearchField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "Suchen") {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(color = Palette.TextHi, fontSize = 13.sp, fontFamily = Geist),
        cursorBrush = SolidColor(Palette.Brand),
        modifier = modifier,
        decorationBox = { inner ->
            Row(
                Modifier
                    .clip(ControlShape)
                    .background(Palette.Strip)
                    .height(34.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Glyph.Search, Palette.TextLo, size = 13.dp)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, color = Palette.TextLo, fontSize = 13.sp)
                    inner()
                }
                if (value.isNotEmpty()) {
                    Box(
                        Modifier.size(18.dp).clip(CircleShape).hoverFill(Color.Transparent, Palette.Hover)
                            .semantics { role = Role.Button; contentDescription = "Suche leeren" }.clickable { onValueChange("") },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Glyph.Close, Palette.TextMid, size = 9.dp) }
                }
            }
        },
    )
}

/** Kleine Taste für Werkzeugleisten (Alle, Keine, ...). */
@Composable
fun SmallButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    icon: Glyph? = null,
    activeColor: Color = Palette.Primary,
) {
    val shape = ControlShape
    val color = if (!enabled) Palette.TextLo.copy(alpha = 0.6f) else if (active) Palette.Ink else Palette.TextHi
    Row(
        modifier
            .height(32.dp)
            .focusRing(shape)
            .clip(shape)
            .then(
                when {
                    !enabled -> Modifier
                    active -> Modifier.hoverFill(activeColor, if (activeColor == Palette.Primary) Color.White else activeColor)
                    else -> Modifier.hoverFill(Palette.Strip, Palette.Hover)
                },
            )
            .semantics { selected = active }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, color, size = 11.dp)
        Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Breite Taste für Dialoge. [primary] ist die eine Haupthandlung, alle anderen haben nur einen Rand. */
@Composable
fun WideButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false) {
    Box(
        modifier.fillMaxWidth().height(36.dp).focusRing(ControlShape).clip(ControlShape)
            .then(if (primary) Modifier.hoverFill(Palette.Primary, Color.White) else Modifier.border(1.dp, Palette.Raised, ControlShape).hoverFill(Color.Transparent, Palette.Strip))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (primary) Palette.Ink else Palette.TextHi, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
}

@Stable
class ToastState {
    class Toast(val id: Long, val text: String, val error: Boolean, val action: String?, val onAction: () -> Unit)

    val items = mutableStateListOf<Toast>()
    private var next = 0L

    /** [action] ist eine zusätzliche Taste in der Meldung, z. B. "Rückgängig". */
    fun show(text: String, error: Boolean = false, action: String? = null, onAction: () -> Unit = {}) {
        items.removeAll { it.text == text }
        items += Toast(next++, text, error, action, onAction)
        if (items.size > 3) items.removeAt(0)
    }
}

/** Meldungen unten rechts, verschwinden nach ein paar Sekunden von selbst. */
@Composable
fun ToastHost(state: ToastState, modifier: Modifier = Modifier) {
    Column(modifier.width(320.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (t in state.items) {
            LaunchedEffect(t.id) {
                delay(if (t.error || t.action != null) 6000 else 2500)
                state.items.remove(t)
            }
            AnimatedVisibility(true, enter = fadeIn(), exit = fadeOut()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(InnerShape)
                        .background(Palette.Popup)
                        .border(1.dp, if (t.error) Palette.Danger else Palette.Raised, InnerShape)
                        .clickable { state.items.remove(t) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(if (t.error) Glyph.Close else Glyph.Check, if (t.error) Palette.Danger else Palette.Ok)
                    Text(t.text, color = Palette.TextHi, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    if (t.action != null) SmallButton(t.action, { state.items.remove(t); t.onAction() })
                }
            }
        }
    }
}
