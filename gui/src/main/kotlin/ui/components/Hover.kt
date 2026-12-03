package archx.gui.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color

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
