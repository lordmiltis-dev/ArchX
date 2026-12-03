package archx.gui.panel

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

    private val base = HashMap<Int, Float>()
    private val applied = HashMap<Int, Float>()
    private val lastFactor = HashMap<Int, Float>()

    fun groupLevel(name: String) = groupLevels[name] ?: 1f

    private fun factorOf(id: Int): Float {
        var f = if (blackout) 0f else level
        for (g in groups()) if (id in g.ids) f *= groupLevel(g.name)
        return f
    }

    private fun dimmers() = model.fixtures.filter { f -> f.attributes.any { it.name == DIMMER } }.map { it.patchId }

    /** Was der Dimmer "eigentlich" hat, ohne Master. */
    fun shown(id: Int): Float = base[id] ?: model.valueOf(id, DIMMER) ?: 0f

    fun changeLevel(v: Float) { level = v.coerceIn(0f, 1f); refresh() }

    fun changeBlackout(on: Boolean) { blackout = on; refresh() }

    fun setGroupLevel(name: String, v: Float) { groupLevels[name] = v.coerceIn(0f, 1f); refresh() }

    /** Dimmer direkt auf [v] setzen (vor dem Master). */
    fun setBase(ids: Collection<Int>, v: Float) {
        val value = v.coerceIn(0f, 1f)
        for (id in ids) {
            if (model.valueOf(id, DIMMER) == null) continue
            val f = factorOf(id)
            if (f >= 1f) { forget(id); model.setValueFromUser(id, DIMMER, value); continue }
            val out = value * f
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
            if (f >= 1f) forget(id) else { base[id] = b; applied[id] = b * f; lastFactor[id] = f }
            model.setValueFromUser(id, DIMMER, b * f)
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
