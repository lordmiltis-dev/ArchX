package archx.gui.panel

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import kotlin.math.abs

/** Verweis auf einen Preset-Platz. Ändert sich das Preset, ändern sich alle Cues mit, die darauf verweisen. */
data class PresetRef(val group: ParamGroup, val slot: Int)

/** Fertige Werte einer Parametergruppe. [own] gilt für die Fixtures, mit denen aufgenommen wurde, [values] für alle anderen. */
data class Preset(
    val group: ParamGroup,
    val slot: Int,
    val name: String,
    val values: Map<String, Float>,
    val own: Map<Int, Map<String, Float>> = emptyMap(),
) {
    fun valuesFor(id: Int): Map<String, Float> = own[id] ?: values
}

/** Presets auf festen Plätzen. Gesichert werden sie mit der Show, siehe [ShowStore]. */
class PresetStore {
    val presets = mutableStateListOf<Preset>().apply { addAll(defaults()) }

    private val index by derivedStateOf { presets.associateBy { PresetRef(it.group, it.slot) } }

    fun at(group: ParamGroup, slot: Int): Preset? = index[PresetRef(group, slot)]

    /** Der Wert, der gerade gilt: der des Presets, sonst der beim Aufnehmen gemerkte. */
    fun resolve(channel: Channel, look: Look): Float = look.ref?.let { index[it] }?.valuesFor(channel.first)?.get(channel.second) ?: look.value

    fun count(group: ParamGroup) = presets.count { it.group == group }

    /** Legt [p] auf seinen Platz und gibt zurück, was dort lag. */
    fun put(p: Preset): Preset? {
        val i = presets.indexOfFirst { it.group == p.group && it.slot == p.slot }
        if (i < 0) { presets += p; return null }
        return presets[i].also { presets[i] = p }
    }

    fun remove(p: Preset) { presets.removeAll { it.group == p.group && it.slot == p.slot } }

    /**
     * Nimmt auf, was für [group] im Programmer steht. Null, wenn da nichts ist.
     * Beim Überschreiben bleibt der Name.
     */
    fun record(group: ParamGroup, slot: Int, model: FaderPanelModel, programmer: Programmer): Preset? {
        val own = model.fixtures.mapNotNull { f ->
            val v = f.attributes.map { it.name }.filter { paramGroup(it) == group && programmer.has(f.patchId, it) }.associateWith { programmer.level(f.patchId, it) }
            if (v.isEmpty()) null else f.patchId to v
        }.toMap()
        if (own.isEmpty()) return null
        // fremde Fixtures bekommen, was die erste mit diesem Parameter hatte
        val common = LinkedHashMap<String, Float>()
        own.values.forEach { m -> m.forEach { (k, v) -> common.putIfAbsent(k, v) } }
        return Preset(group, slot, at(group, slot)?.name ?: "${group.label} $slot", common, own)
    }

    fun apply(p: Preset, ids: Collection<Int>, programmer: Programmer) {
        for (id in ids) for ((a, v) in p.valuesFor(id)) programmer.set(id, a, v, PresetRef(p.group, p.slot))
    }

    /** Steht die Auswahl gerade genau auf diesem Preset? */
    fun matches(p: Preset, ids: Collection<Int>, model: FaderPanelModel, programmer: Programmer): Boolean {
        var any = false
        for (id in ids) for ((a, v) in p.valuesFor(id)) {
            if (model.valueOf(id, a) == null) continue
            if (abs(programmer.level(id, a) - v) > 0.004f) return false
            any = true
        }
        return any
    }

    companion object {
        fun defaults(): List<Preset> = buildList {
            for (i in 0..10) add(Preset(ParamGroup.INTENSITY, i + 1, "${i * 10} %", mapOf("Dimmer" to i / 10f)))
            listOf("Mitte" to (0.5f to 0.5f), "Links" to (0.25f to 0.5f), "Rechts" to (0.75f to 0.5f), "Oben" to (0.5f to 0.25f), "Unten" to (0.5f to 0.75f))
                .forEachIndexed { i, (n, p) -> add(Preset(ParamGroup.POSITION, i + 1, n, mapOf("Pan" to p.first, "Tilt" to p.second))) }
            listOf(
                "Weiß" to Rgb(1f, 1f, 1f), "Warmweiß" to Rgb(1f, 0.72f, 0.42f), "Rot" to Rgb(1f, 0f, 0f), "Orange" to Rgb(1f, 0.4f, 0f), "Gelb" to Rgb(1f, 0.85f, 0f),
                "Grün" to Rgb(0f, 1f, 0f), "Cyan" to Rgb(0f, 1f, 1f), "Blau" to Rgb(0f, 0f, 1f), "Violett" to Rgb(0.45f, 0f, 1f), "Magenta" to Rgb(1f, 0f, 1f),
            ).forEachIndexed { i, (n, c) ->
                add(Preset(ParamGroup.COLOR, i + 1, n, mapOf("Red" to c.r, "Green" to c.g, "Blue" to c.b, "White" to if (n == "Weiß") 1f else 0f)))
            }
        }
    }
}
