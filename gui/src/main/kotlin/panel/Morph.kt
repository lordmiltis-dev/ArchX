package archx.gui.panel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.sin

/** Ein gemerktes Bild in einer Ecke der Morph-Fläche. */
data class MorphCorner(val name: String, val looks: Map<Channel, Look>)

/**
 * Vier Bilder in den Ecken, dazwischen wird stufenlos gemischt. Das Ergebnis steht im Programmer und lässt sich aufnehmen.
 * Kennt eine Ecke einen Parameter nicht, zählt dort der Wert unter dem Programmer. Effekte werden nicht gemischt.
 */
class MorphPad(private val programmer: Programmer, private val resolve: (Channel, Look) -> Float) {
    val corners = mutableStateListOf<MorphCorner?>(null, null, null, null)
    var x by mutableStateOf(0.5f)
        private set
    var y by mutableStateOf(0.5f)
        private set

    /** Der Punkt wandert von selbst im Takt über die Fläche. */
    var drifting by mutableStateOf(false)

    val ready: Boolean get() = corners.count { it != null } > 1

    fun move(toX: Float, toY: Float) {
        if (!toX.isFinite() || !toY.isFinite()) return
        x = toX.coerceIn(0f, 1f); y = toY.coerceIn(0f, 1f)
        if (!ready) return
        val weights = listOf((1 - x) * (1 - y), x * (1 - y), (1 - x) * y, x * y)
        // leere Ecken zählen nicht mit
        val used = corners.zip(weights).mapNotNull { (c, w) -> c?.let { it to w } }
        val sum = used.sumOf { it.second.toDouble() }.toFloat()
        if (sum <= 0.0001f) return
        for (k in used.flatMapTo(LinkedHashSet()) { it.first.looks.keys }) {
            if (!programmer.exists(k.first, k.second)) continue
            var v = 0f
            for ((c, w) in used) v += (c.looks[k]?.let { resolve(k, it) } ?: programmer.below(k.first, k.second)) * w / sum
            if (programmer.fx(k.first, k.second) != null) programmer.setFx(k.first, k.second, null)
            programmer.set(k.first, k.second, v)
        }
    }

    fun tick(beat: Double) {
        if (!drifting) return
        if (!ready) { drifting = false; return }
        val gx = 0.5f + 0.5f * sin(2 * PI * beat / 16).toFloat()
        val gy = 0.5f + 0.5f * sin(2 * PI * beat / 12 + 1).toFloat()
        move(x + (gx - x) * 0.08f, y + (gy - y) * 0.08f)
    }

    fun reset(all: List<MorphCorner?>) { drifting = false; x = 0.5f; y = 0.5f; for (i in 0..3) corners[i] = all.getOrNull(i) }
}
