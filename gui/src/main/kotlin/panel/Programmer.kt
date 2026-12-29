package archx.gui.panel

import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import archx.gui.guilink.FixtureView

/** Parametergruppen wie an einem Pult. Der Buchstabe steht auf den Presets. */
enum class ParamGroup(val label: String, val letter: String) {
    INTENSITY("Intensität", "I"),
    POSITION("Position", "P"),
    COLOR("Farbe", "F"),
    BEAM("Beam", "B"),
}

private val colorNames = setOf("red", "green", "blue", "white", "amber", "uv", "lime", "cyan", "magenta", "yellow", "ctc", "cto", "ctb", "color", "hue", "saturation")

fun paramGroup(attribute: String): ParamGroup {
    val n = attribute.lowercase()
    return when {
        n == "dimmer" || n == "intensity" -> ParamGroup.INTENSITY
        n.startsWith("pan") || n.startsWith("tilt") -> ParamGroup.POSITION
        n in colorNames || n.startsWith("color") -> ParamGroup.COLOR
        else -> ParamGroup.BEAM
    }
}

/**
 * Was von Hand gesetzt wurde. Jeder Wert merkt sich, was darunter gilt; [clear] und [release] stellen das wieder her.
 * Laufende Cues schreiben über [feed] und ändern so nur, was unter dem Programmer liegt.
 * Dimmer laufen über den [GrandMaster], hier steht immer der Wert davor.
 */
class Programmer(private val model: FaderPanelModel, private val gm: GrandMaster) {
    private val before = mutableStateMapOf<Channel, Float>()

    // mit Effekt ist die Ausgabe in Bewegung, der eingestellte Wert steht dann hier
    private val center = mutableStateMapOf<Channel, Float>()
    private val effects = mutableStateMapOf<Channel, Fx>()

    // Werte, die unverändert aus einem Preset stammen
    private val refs = mutableStateMapOf<Channel, PresetRef>()

    /** Blind: der Programmer ändert nichts am Licht. Seine Werte stehen dann alle in [center]. */
    var blind by mutableStateOf(false)
        private set

    // was ohne Highlight ausgegeben würde
    private val lit = mutableStateMapOf<Channel, Float>()

    /** Zählt jede Änderung von Hand, nicht das, was Cues und Effekte ausgeben. */
    var edits by mutableStateOf(0)
        private set

    val size: Int get() = before.size
    val fixtures: Set<Int> get() = before.keys.mapTo(sortedSetOf()) { it.first }

    /** Stand der Show, bei jeder Übertragung vom Master ein neues Objekt. */
    internal val show: Any get() = model.fixtures

    fun has(id: Int, attribute: String) = (id to attribute) in before

    fun exists(id: Int, attribute: String) = model.valueOf(id, attribute) != null

    fun fx(id: Int, attribute: String): Fx? = effects[id to attribute]

    fun ref(id: Int, attribute: String): PresetRef? = refs[id to attribute]

    /** Was bei [ids] in dieser Parametergruppe gerade schwingt, in der Reihenfolge von [ids]. */
    fun moving(ids: List<Int>, group: ParamGroup): List<Channel> =
        if (effects.isEmpty()) emptyList() else effects.keys.filter { paramGroup(it.second) == group && it.first in ids }.sortedWith(compareBy({ ids.indexOf(it.first) }, { it.second }))

    fun changeBlind(on: Boolean) {
        if (on == blind) return
        if (on) {
            for (k in before.keys) if (k !in center) center[k] = level(k.first, k.second)
            blind = true
            for ((k, v) in before.toMap()) write(k, v)
        } else {
            blind = false
            for (k in before.keys.toList()) { val v = center[k] ?: continue; if (k !in effects) center.remove(k); write(k, v) }
        }
    }

    fun level(id: Int, attribute: String): Float = (id to attribute).let { center[it] ?: lit[it] ?: output(it) }

    /** Der Wert unter dem Programmer. */
    fun below(id: Int, attribute: String): Float = before[id to attribute] ?: level(id, attribute)

    /** Ausgabe der Cues. Steht der Wert im Programmer, ändert sich nur, worauf er zurückfällt. */
    fun feed(id: Int, attribute: String, value: Float) {
        val k = id to attribute
        val old = before[k]
        if (old == null || blind) write(k, value)
        if (old != null && old != value) before[k] = value
    }

    fun set(id: Int, attribute: String, value: Float, ref: PresetRef? = null) {
        if (!value.isFinite() || !exists(id, attribute)) return
        edits++
        val k = id to attribute
        before.getOrPut(k) { level(id, attribute) }
        val v = value.coerceIn(0f, 1f)
        if (ref == null) refs.remove(k) else refs[k] = ref
        if (k in effects || blind) center[k] = v else write(k, v)
    }

    /** Alle um denselben Betrag verschieben, Unterschiede bleiben. */
    fun move(ids: Collection<Int>, attribute: String, by: Float) = ids.forEach { set(it, attribute, level(it, attribute) + by) }

    /** Auffächern: die letzte geht um [by] hoch, die erste genauso weit herunter, die anderen anteilig. */
    fun fan(ids: List<Int>, attribute: String, by: Float) =
        ids.forEachIndexed { i, id -> if (ids.size > 1) set(id, attribute, level(id, attribute) + by * (2f * i / (ids.size - 1) - 1)) }

    /** Gleichmäßig von [from] bis [to] verteilen, in der Reihenfolge von [ids]. */
    fun spread(ids: List<Int>, attribute: String, from: Float, to: Float) =
        ids.forEachIndexed { i, id -> set(id, attribute, if (ids.size == 1) from else from + (to - from) * i / (ids.size - 1)) }

    fun setFx(id: Int, attribute: String, fx: Fx?) {
        if (!exists(id, attribute)) return
        edits++
        val k = id to attribute
        if (fx == null) { effects.remove(k) ?: return; if (!blind) center.remove(k)?.let { write(k, it) }; return }
        val v = level(id, attribute)
        before.getOrPut(k) { v }
        center[k] = v
        effects[k] = fx
    }

    /** Ein Bild der laufenden Effekte ausgeben. */
    fun tick(beat: Double) {
        if (blind) return
        for ((k, fx) in effects.toMap()) center[k]?.let { write(k, (it + fx.offset(beat)).coerceIn(0f, 1f)) }
    }

    fun looks(): Map<Channel, Look> = before.keys.associateWith { Look(level(it.first, it.second), effects[it], refs[it]) }

    fun load(looks: Map<Channel, Look>) {
        for ((k, l) in looks) { setFx(k.first, k.second, null); set(k.first, k.second, l.value, l.ref); l.fx?.let { setFx(k.first, k.second, it) } }
    }

    /** Nach dem Verschieben von Presets: neue Plätze, gleiche Werte. */
    fun remap(f: (PresetRef) -> PresetRef) {
        edits++
        for ((k, r) in refs.toMap()) refs[k] = f(r)
    }

    fun release(ids: Collection<Int>, attributes: Collection<String>) {
        edits++
        for (id in ids) for (a in attributes) { val k = id to a; before.remove(k)?.let { drop(k); write(k, it) } }
    }

    /** Leert den Programmer. Der Rückgabewert setzt alles wieder so, wie es war. */
    fun clear(): () -> Unit {
        val now = looks()
        val old = before.toMap()
        edits++
        before.clear(); center.clear(); effects.clear(); refs.clear()
        for ((k, v) in old) write(k, v)
        return { load(now) }
    }

    /** [ids] hell und weiß zeigen, um sie auf der Bühne zu finden. Mit einer leeren Menge ist alles wieder wie vorher. */
    fun highlight(ids: Set<Int>) {
        val want = ids.flatMapTo(HashSet()) { id -> litAttributes.filter { exists(id, it) }.map { id to it } }
        for (k in lit.keys.toList()) if (k !in want) lit.remove(k)?.let { emit(k, it) }
        for (k in want) if (k !in lit) { lit[k] = output(k); emit(k, 1f) }
    }

    /** Neue Show: nur noch, was es darin gibt. */
    fun retain(fixtures: List<FixtureView>) {
        val valid = fixtures.flatMapTo(HashSet()) { f -> f.attributes.map { f.patchId to it.name } }
        for (map in listOf(before, center, effects, refs, lit)) map.keys.toList().forEach { if (it !in valid) map.remove(it) }
    }

    private fun drop(k: Channel) { center.remove(k); effects.remove(k); refs.remove(k) }

    private fun output(k: Channel): Float = if (k.second == GrandMaster.DIMMER) gm.shown(k.first) else model.valueOf(k.first, k.second) ?: 0f

    private fun write(k: Channel, v: Float) { if (k in lit) lit[k] = v else emit(k, v) }

    private fun emit(k: Channel, v: Float) {
        if (k.second == GrandMaster.DIMMER) gm.setBase(listOf(k.first), v) else model.setValueFromUser(k.first, k.second, v)
    }

    private companion object { val litAttributes = listOf(GrandMaster.DIMMER, "Red", "Green", "Blue", "White") }
}
