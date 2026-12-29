package archx.gui.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import archx.gui.panel.Spot
import archx.gui.ui.theme.Palette

/** Farbfelder nebeneinander, das Licht einer Reihe von Lampen. */
@Composable
fun Swatches(colors: List<Color>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (colors.isEmpty()) return@Canvas
        val gap = if (colors.size > 24) 0f else 2.dp.toPx()
        val w = (size.width - gap * (colors.size - 1)) / colors.size
        colors.forEachIndexed { i, c -> drawRoundRect(c, Offset(i * (w + gap), 0f), Size(w, size.height), CornerRadius(2.dp.toPx())) }
    }
}

/** Kleine Bühne von oben, jede Lampe ein Lichtfleck. */
@Composable
fun MiniStage(spots: Map<Int, Spot>, lights: Map<Int, Color>, modifier: Modifier = Modifier) {
    Canvas(modifier.clip(PoolShape).background(Color(0xFF0B0C0D))) {
        val r = size.minDimension * 0.24f
        for ((id, s) in spots) {
            val c = lights[id] ?: continue
            val at = Offset(s.x * size.width, s.y * size.height)
            if (c != Palette.Track) drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.75f), Color.Transparent), at, r), r, at, blendMode = BlendMode.Plus)
            drawCircle(c, 3.dp.toPx(), at)
        }
    }
}
