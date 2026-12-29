package archx.gui.panel

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateMapOf
import archx.gui.guilink.FixtureView

/** Platz auf der Bühne, beides 0..1, y=0 ist hinten. */
data class Spot(val x: Float, val y: Float)

/** Wo die Lampen hängen. Was niemand verschoben hat, steht in ordentlichen Reihen. */
class StageStore {
    val placed = mutableStateMapOf<Int, Spot>()

    fun place(id: Int, x: Float, y: Float) { if (x.isFinite() && y.isFinite()) placed[id] = Spot(x.coerceIn(0.03f, 0.97f), y.coerceIn(0.05f, 0.95f)) }

    /** [rows] sind die Fixtures nach Typ, jeder Typ bekommt eine Reihe. */
    fun spots(rows: List<List<Int>>): Map<Int, Spot> = buildMap {
        // lange Reihen umbrechen, sonst liegen die Lampen übereinander
        val lines = rows.flatMap { it.chunked(16) }
        lines.forEachIndexed { r, ids ->
            ids.forEachIndexed { i, id -> put(id, placed[id] ?: Spot((i + 0.5f) / ids.size, (r + 0.5f) / lines.size)) }
        }
    }
}

/** Das Licht je Fixture, das [looks] ergibt, ohne Effekte. Grundlage für Vorschaubilder. */
fun picture(looks: Map<Channel, Look>, fixtures: List<FixtureView>, resolve: (Channel, Look) -> Float): Map<Int, Rgb> = fixtures.mapNotNull { f ->
    // was der Cue nicht setzt, bleibt dunkel
    outputColor(f.attributes.associate { a -> (f.patchId to a.name).let { k -> a.name to (looks[k]?.let { resolve(k, it) } ?: 0f) } })?.let { f.patchId to it }
}.toMap()
