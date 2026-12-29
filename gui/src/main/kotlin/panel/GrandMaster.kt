package archx.gui.panel

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Grand Master, Blackout und Gruppen-Master, alles in der GUI: wir merken uns die "echten" Dimmerwerte
 * und schicken Wert * Faktor. Werte, die ein Pult setzt, skaliert das nicht, die werden nur beim
 * nächsten Faktorwechsel als neuer Basiswert übernommen.
 */
class GrandMaster(private val model: FaderPanelModel, private val groups: () -> List<FixtureGroup>) {
    var level by mutableStateOf(1f)
        private set
    var blackout by mutableStateOf(false)
        private set
    private val groupLevels = mutableStateMapOf<String, Float>()
    var flashing by mutableStateOf(emptySet<String>())
        private set

    private val base = mutableStateMapOf<Int, Float>()
    private val applied = HashMap<Int, Float>()
    private val lastFactor = HashMap<Int, Float>()

    fun groupLevel(name: String) = groupLevels[name] ?: 1f

    private fun factorOf(id: Int): Float {
        var f = if (blackout) 0f else level
        for (g in groups()) if (id in g.ids) f *= groupLevel(g.name)
        return f
    }

    /** Flash hebt Gruppen-Master und Dimmer auf, Grand Master und Blackout nicht. */
    private fun flashed(id: Int) = flashing.isNotEmpty() && groups().any { it.name in flashing && id in it.ids }

    private fun outOf(id: Int, base: Float): Float = if (flashed(id)) (if (blackout) 0f else level) else base * factorOf(id)

    fun flash(name: String, on: Boolean) { flashing = if (on) flashing + name else flashing - name; refresh() }

    /** Pegel wandert beim Umbenennen mit. */
    fun renamed(old: String, new: String) { groupLevels.remove(old)?.let { groupLevels[new] = it }; flashing = flashing - old; refresh() }

    private fun dimmers() = model.fixtures.filter { f -> f.attributes.any { it.name == DIMMER } }.map { it.patchId }

    /** Was der Dimmer "eigentlich" hat, ohne Master. */
    fun shown(id: Int): Float {
        val cur = model.valueOf(id, DIMMER) ?: return 0f
        val b = base[id] ?: return cur
        val last = lastFactor[id] ?: 1f
        // hat inzwischen ein Pult den Wert gesetzt, gilt der
        return if (cur == applied[id]) b else if (last > 0f) (cur / last).coerceAtMost(1f) else cur
    }

    fun changeLevel(v: Float) { level = v.coerceIn(0f, 1f); refresh() }

    fun changeBlackout(on: Boolean) { blackout = on; refresh() }

    fun setGroupLevel(name: String, v: Float) { groupLevels[name] = v.coerceIn(0f, 1f); refresh() }

    /** Dimmer direkt auf [v] setzen (vor dem Master). */
    fun setBase(ids: Collection<Int>, v: Float) {
        val value = v.coerceIn(0f, 1f)
        for (id in ids) {
            if (model.valueOf(id, DIMMER) == null) continue
            val f = factorOf(id)
            if (f >= 1f && !flashed(id)) { forget(id); model.setValueFromUser(id, DIMMER, value); continue }
            val out = outOf(id, value)
            base[id] = value; applied[id] = out; lastFactor[id] = f
            model.setValueFromUser(id, DIMMER, out)
        }
    }

    private fun forget(id: Int) { base.remove(id); applied.remove(id); lastFactor.remove(id) }

    private fun refresh() {
        for (id in dimmers()) {
            val cur = model.valueOf(id, DIMMER) ?: continue
            val old = base[id]
            val last = lastFactor[id] ?: 1f
            val b = when {
                old == null -> cur
                cur != applied[id] -> if (last > 0f) (cur / last).coerceAtMost(1f) else cur
                else -> old
            }
            val f = factorOf(id)
            val out = outOf(id, b)
            if (f >= 1f && !flashed(id)) forget(id) else { base[id] = b; applied[id] = out; lastFactor[id] = f }
            model.setValueFromUser(id, DIMMER, out)
        }
    }

    companion object { const val DIMMER = "Dimmer" }
}

/** BPM aus Tap-Zeitpunkten (ms); null bei weniger als zwei Taps. Nur die letzten fünf zählen. */
fun tapBpm(times: List<Long>): Int? {
    val t = times.takeLast(5)
    if (t.size < 2) return null
    val avg = (t.last() - t.first()).toDouble() / (t.size - 1)
    return if (avg <= 0) null else Math.round(60000.0 / avg).toInt().coerceIn(20, 300)
}
