package archx.gui.panel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/** Ein Parameter einer Fixture. */
typealias Channel = Pair<Int, String>

/** Form einer Schwingung, [at] liefert -1..1 für eine Phase von 0..1. */
enum class Wave(val label: String) {
    SINE("Welle"), TRIANGLE("Dreieck"), UP("Anstieg"), DOWN("Abfall"), SQUARE("An/Aus"), PULSE("Puls"), RANDOM("Zufall");

    fun at(position: Double): Float {
        val p = position - floor(position)
        return when (this) {
            SINE -> sin(2 * PI * p).toFloat()
            TRIANGLE -> (1 - 4 * abs(p - 0.5)).toFloat()
            UP -> (2 * p - 1).toFloat()
            DOWN -> (1 - 2 * p).toFloat()
            SQUARE -> if (p < 0.5) 1f else -1f
            PULSE -> if (p < 0.2) 1f else -1f
            // je Durchlauf ein neuer, aber immer gleicher Wert
            RANDOM -> { var h = floor(position).toLong() * 0x9E3779B97F4A7C15uL.toLong(); h = h xor (h ushr 29); h *= 0xBF58476D1CE4E5B9uL.toLong(); ((h ushr 40).toDouble() / (1 shl 24) * 2 - 1).toFloat() }
        }
    }
}

/** Bewegung um einen Wert. [size] ist der ganze Hub, [beats] die Dauer eines Durchlaufs, [phase] der Versatz (0..1). */
data class Fx(val wave: Wave, val size: Float, val beats: Float, val phase: Float = 0f) {
    fun offset(beat: Double): Float = size / 2 * wave.at(beat / beats + phase)
}

/** Was ein Cue oder der Programmer für einen Parameter vorsieht. */
data class Look(val value: Float, val fx: Fx? = null, val ref: PresetRef? = null)

/** Teil einer Vorlage: Form, Phase und Tempo relativ zu den Einstellungen. Mit [center] schwingt es um diesen Wert statt um den aktuellen. */
class FxPart(val attribute: String, val wave: Wave, val phase: Float = 0f, val speed: Float = 1f, val center: Float? = null)

class FxTemplate(val name: String, val group: ParamGroup, val parts: List<FxPart>) {
    /** Verteilt den Effekt auf [ids], [spread] ist der Versatz von der ersten bis zur letzten Fixture. */
    fun apply(programmer: Programmer, ids: List<Int>, size: Float, beats: Float, spread: Float, backwards: Boolean) {
        for (part in parts) {
            val usable = ids.filter { programmer.exists(it, part.attribute) }
            usable.forEachIndexed { i, id ->
                val shift = spread * i / usable.size * if (backwards) 1 else -1
                // läuft schon ein Effekt, bleibt seine Mitte
                if (programmer.fx(id, part.attribute) == null) part.center?.let { programmer.set(id, part.attribute, it) }
                programmer.setFx(id, part.attribute, Fx(part.wave, size, beats / part.speed, part.phase + shift))
            }
        }
    }

    companion object {
        /** Vorlagen für [group]. Beam-Parameter heißen je Gerät anders, deshalb kommen sie aus [attributes]. */
        fun of(group: ParamGroup, attributes: Collection<String>): List<FxTemplate> =
            if (group != ParamGroup.BEAM) all.filter { it.group == group }
            else attributes.filter { paramGroup(it) == ParamGroup.BEAM }.take(4).flatMap { a -> listOf(Wave.SINE, Wave.SQUARE).map { FxTemplate("$a ${it.label}", group, listOf(FxPart(a, it, center = 0.5f))) } }

        private fun rgb(wave: Wave) = listOf("Red", "Green", "Blue").mapIndexed { i, a -> FxPart(a, wave, i / 3f, center = 0.5f) }
        private fun dimmer(wave: Wave) = listOf(FxPart("Dimmer", wave, center = 0.5f))

        val all = listOf(
            FxTemplate("Dimmer-Welle", ParamGroup.INTENSITY, dimmer(Wave.SINE)),
            FxTemplate("Lauflicht", ParamGroup.INTENSITY, dimmer(Wave.PULSE)),
            FxTemplate("An/Aus", ParamGroup.INTENSITY, dimmer(Wave.SQUARE)),
            FxTemplate("Anstieg", ParamGroup.INTENSITY, dimmer(Wave.UP)),
            FxTemplate("Abfall", ParamGroup.INTENSITY, dimmer(Wave.DOWN)),
            FxTemplate("Zufall", ParamGroup.INTENSITY, dimmer(Wave.RANDOM)),
            FxTemplate("Kreis", ParamGroup.POSITION, listOf(FxPart("Pan", Wave.SINE), FxPart("Tilt", Wave.SINE, 0.25f))),
            FxTemplate("Acht", ParamGroup.POSITION, listOf(FxPart("Pan", Wave.SINE), FxPart("Tilt", Wave.SINE, speed = 2f))),
            FxTemplate("Pan-Schwenk", ParamGroup.POSITION, listOf(FxPart("Pan", Wave.SINE))),
            FxTemplate("Tilt-Schwenk", ParamGroup.POSITION, listOf(FxPart("Tilt", Wave.SINE))),
            FxTemplate("Regenbogen", ParamGroup.COLOR, rgb(Wave.SINE)),
            FxTemplate("Farbwechsel", ParamGroup.COLOR, rgb(Wave.SQUARE)),
        )
    }
}

/** Einstellungen des Effekts, an dem gerade gedreht wird. Das Feld rechts und die Effekt-Ansicht teilen sich eine Instanz. */
class FxEditor(private val programmer: Programmer) {
    var template by mutableStateOf<FxTemplate?>(null)
        private set
    var size by mutableStateOf(0.5f)
        private set
    var beats by mutableStateOf(4f)
        private set
    var spread by mutableStateOf(1f)
        private set
    var backwards by mutableStateOf(false)
        private set

    /** Neue Auswahl: zeigen, was dort läuft. */
    fun follow(ids: List<Int>, group: ParamGroup) {
        val fx = programmer.moving(ids, group).firstOrNull()?.let { programmer.fx(it.first, it.second) }
        if (template != null && fx != null && template!!.group == group) return
        template = null
        fx?.let { size = it.size; beats = it.beats }
    }

    fun start(t: FxTemplate, ids: List<Int>) {
        for ((id, a) in programmer.moving(ids, t.group)) if (t.parts.none { it.attribute == a }) programmer.setFx(id, a, null)
        template = t
        update(ids, t.group)
    }

    fun change(ids: List<Int>, group: ParamGroup, size: Float = this.size, beats: Float = this.beats, spread: Float = this.spread, backwards: Boolean = this.backwards) {
        this.size = size; this.beats = beats; this.spread = spread; this.backwards = backwards
        update(ids, group)
    }

    fun stop(ids: List<Int>, group: ParamGroup) {
        for ((id, a) in programmer.moving(ids, group)) programmer.setFx(id, a, null)
        template = null
    }

    private fun update(ids: List<Int>, group: ParamGroup) {
        val t = template
        if (t != null) t.apply(programmer, ids, size, beats, spread, backwards)
        else for ((id, a) in programmer.moving(ids, group)) programmer.fx(id, a)?.let { programmer.setFx(id, a, it.copy(size = size, beats = beats)) }
    }

    companion object { val beatSteps = listOf(16f, 8f, 4f, 2f, 1f, 0.5f, 0.25f) }
}
