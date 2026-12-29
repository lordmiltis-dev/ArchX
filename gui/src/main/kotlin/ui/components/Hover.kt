package archx.gui.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.ui.theme.Palette

/** Hintergrund, der beim Drüberfahren weich auf [hover] wechselt. Vorher clip() setzen, wenn es Ecken hat. */
fun Modifier.hoverFill(base: Color, hover: Color): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    val c by animateColorAsState(if (over) hover else base, tween(110))
    hoverable(src).background(c)
}

/** Wie [hoverFill], liefert aber nur den Hover-Zustand zurück (z. B. für Rahmenfarben). */
@androidx.compose.runtime.Composable
fun rememberHover(): Pair<MutableInteractionSource, Boolean> {
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    return src to over
}

/** Rahmen bei Tastaturfokus. Muss in der Kette vor clickable()/focusable() stehen. */
fun Modifier.focusRing(shape: Shape): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    onFocusChanged { focused = it.isFocused }
        .then(if (focused && keyboard) Modifier.border(2.dp, Palette.Brand, shape) else Modifier)
}

/** Leerer Bereich: sagt, was fehlt, und was als Nächstes zu tun ist. [action] ist die passende Taste dazu. */
@androidx.compose.runtime.Composable
fun EmptyState(title: String, hint: String? = null, glyph: Glyph = Glyph.Bulb, modifier: Modifier = Modifier, action: (@androidx.compose.runtime.Composable () -> Unit)? = null) {
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val roomy = maxHeight > 200.dp
        Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (roomy) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(Palette.Strip), contentAlignment = Alignment.Center) { Icon(glyph, Palette.TextHi, size = 17.dp) }
                Spacer(Modifier.height(16.dp))
            }
            Text(title, color = Palette.TextHi, fontSize = if (roomy) 17.sp else 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            if (hint != null) Text(hint, color = Palette.TextLo, fontSize = 13.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp).widthIn(max = 320.dp))
            if (action != null) Box(Modifier.padding(top = 16.dp)) { action() }
        }
    }
}
