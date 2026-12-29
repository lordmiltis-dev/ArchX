package archx.gui.panel

import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.floor

/**
 * Ein Cue enthält nur, was sich mit ihm ändert; alles andere läuft aus den Cues davor weiter (Tracking).
 * Zeiten in Sekunden. [auto]: startet so lange nach dem Ende des vorigen von selbst, null wartet auf Go.
 */
data class Cue(
    val id: Int,
    val number: Float,
    val name: String,
    val looks: Map<Channel, Look>,
    val fade: Float = 2f,
    val delay: Float = 0f,
    val auto: Float? = null,
)

/** [loop]: nach dem letzten Cue geht es beim ersten weiter. [color] ist eine selbst vergebene Markierung, 0 ist keine. */
data class Cuelist(val id: Int, val slot: Int, val name: String, val cues: List<Cue>, val loop: Boolean = false, val color: Int = 0) {
    fun after(number: Float?): Cue? = cues.firstOrNull { number == null || it.number > number } ?: cues.firstOrNull()?.takeIf { loop }
    fun before(number: Float): Cue? = cues.lastOrNull { it.number < number }
    fun state(cue: Cue): Map<Channel, Look> = LinkedHashMap<Channel, Look>().also { m -> cues.filter { it.number <= cue.number }.forEach { m.putAll(it.looks) } }
}

fun cueNumber(n: Float): String = if (n == floor(n)) "${n.toInt()}" else "$n"

/** Cuelists auf festen Plätzen, dieselben wie in der Playback-Leiste. */
class CueStore {
    val lists = mutableStateListOf<Cuelist>()
    private var next = 1

    internal fun newId() = next++

    fun at(slot: Int): Cuelist? = lists.firstOrNull { it.slot == slot }
    fun byId(id: Int): Cuelist? = lists.firstOrNull { it.id == id }

    fun update(id: Int, f: (Cuelist) -> Cuelist) {
        val i = lists.indexOfFirst { it.id == id }
        if (i >= 0) lists[i] = f(lists[i]).let { l -> l.copy(cues = l.cues.sortedBy { it.number }) }
    }

    fun updateCue(list: Int, cue: Int, f: (Cue) -> Cue) = update(list) { l -> l.copy(cues = l.cues.map { if (it.id == cue) f(it) else it }) }

    /**
     * Legt [looks] als neuen Cue auf [slot] an, ohne [number] hinter dem letzten.
     * Gibt es die Nummer schon, kommen die Werte in diesen Cue dazu.
     */
    fun record(slot: Int, looks: Map<Channel, Look>, number: Float? = null): Pair<Cuelist, Cue> {
        val list = at(slot) ?: Cuelist(next++, slot, freeName(), emptyList()).also { lists += it }
        val n = number ?: (floor(list.cues.lastOrNull()?.number ?: 0f) + 1)
        val old = list.cues.firstOrNull { it.number == n }
        val cue = old?.copy(looks = old.looks + looks) ?: Cue(next++, n, "Cue ${cueNumber(n)}", looks)
        update(list.id) { l -> l.copy(cues = l.cues.filter { it.id != cue.id } + cue) }
        return byId(list.id)!! to cue
    }

    fun remove(list: Cuelist) { lists.removeAll { it.id == list.id } }

    /** Ersetzt alles, z. B. beim Öffnen einer Show. Ids werden neu vergeben. */
    fun replace(all: List<Cuelist>) {
        lists.clear()
        for (l in all) lists += l.copy(id = next++, cues = l.cues.map { it.copy(id = next++) }.sortedBy { it.number })
    }

    private fun freeName() = generateSequence(1) { it + 1 }.map { "Cuelist $it" }.first { n -> lists.none { it.name == n } }
}

/** Zwischenstand eines Parameters. [weight] blendet zwischen Grundwert und Cue, [swing] den Effekt ein und aus. */
internal class Lane(val value: Float, val weight: Float, val fx: Fx?, val swing: Float)

/** Laufender Zustand einer Cuelist, ohne [cue] blendet sie gerade aus. */
class Run internal constructor(internal val from: Map<Channel, Lane>, internal val to: Map<Channel, Look>, val cue: Cue?, internal var start: Long, internal val fadeMs: Float, internal val delayMs: Float) {
    var progress by mutableStateOf(0f)
        internal set
    var paused by mutableStateOf(false)
        internal set
    val releasing: Boolean get() = cue == null

    internal fun advance(ms: Long) {
        val t = ms - start - delayMs
        progress = if (fadeMs <= 0f) (if (t >= 0) 1f else 0f) else (t / fadeMs).coerceIn(0f, 1f)
    }
}

/**
 * Spielt Cuelists und Effekte ab. Der Master kennt keine Cues, deshalb rechnet die GUI und schickt fertige Werte;
 * ist sie zu, steht das Licht. Dimmer mehrerer Listen: der höchste gewinnt. Alles andere: die zuletzt gestartete.
 */
class PlaybackEngine(private val store: CueStore, private val programmer: Programmer, private val resolve: (Channel, Look) -> Float = { _, l -> l.value }) {
    private val runs = mutableStateMapOf<Int, Run>()
    private val order = ArrayList<Int>()
    private val levels = mutableStateMapOf<Int, Float>()
    private val base = HashMap<Channel, Float>()
    private val sent = HashMap<Channel, Float>()
    private var show: Any? = null
    private var now: Long? = null

    /** Stelle im Takt, läuft immer weiter. */
    var beat = 0.0
        private set

    var bpm by mutableStateOf(120)
        private set

    fun changeBpm(v: Int) { bpm = v.coerceIn(20, 300) }

    fun run(list: Int): Run? = runs[list]
    fun level(list: Int): Float = levels[list] ?: 1f
    fun setLevel(list: Int, v: Float) { levels[list] = v.coerceIn(0f, 1f) }
    val running: Boolean get() = runs.isNotEmpty()

    /** Nächster Cue, bei einer pausierten Liste läuft zuerst die Blende weiter. */
    fun go(list: Int) {
        val r = runs[list]
        if (r?.paused == true) { r.paused = false; return }
        store.byId(list)?.after(r?.cue?.number)?.let { start(list, it) }
    }

    fun back(list: Int) {
        val n = runs[list]?.cue?.number ?: return
        store.byId(list)?.before(n)?.let { start(list, it) }
    }

    fun goTo(list: Int, cue: Int) { store.byId(list)?.cues?.firstOrNull { it.id == cue }?.let { start(list, it) } }

    fun pause(list: Int) { runs[list]?.let { if (!it.releasing) it.paused = !it.paused } }

    fun release(list: Int) {
        val r = runs[list] ?: return
        if (!r.releasing) runs[list] = Run(lanes(r), emptyMap(), null, now ?: 0, ReleaseMs, 0f)
    }

    fun releaseAll() = runs.keys.toList().forEach(::release)

    /** Sofort alles loslassen, z. B. vor einer anderen Show. */
    fun stop() {
        runs.clear(); order.clear(); levels.clear()
        for ((k, v) in base) programmer.feed(k.first, k.second, v)
        base.clear(); sent.clear()
    }

    private val taps = ArrayList<Long>()

    /** Tempo im Takt mitklopfen. */
    fun tap(ms: Long) {
        if (taps.isNotEmpty() && ms - taps.last() > 2500) taps.clear()
        taps += ms
        tapBpm(taps)?.let(::changeBpm)
    }

    private fun start(list: Int, cue: Cue, at: Long = now ?: 0) {
        val l = store.byId(list) ?: return
        val from = runs[list]?.let(::lanes).orEmpty()
        order.remove(list); order += list
        runs[list] = Run(from, l.state(cue), cue, at, cue.fade * 1000, cue.delay * 1000)
    }

    private fun lanes(r: Run): Map<Channel, Lane> {
        val p = r.progress
        return (r.from.keys + r.to.keys).associateWith { k ->
            val a = r.from[k]
            val b = r.to[k]
            val goal = b?.let { resolve(k, it) }
            fun mix(x: Float, y: Float) = x + (y - x) * p
            Lane(
                if (goal == null) a!!.value else if (a == null || a.weight == 0f) goal else mix(a.value, goal),
                mix(a?.weight ?: 0f, if (b == null) 0f else 1f),
                b?.fx ?: a?.fx,
                mix(a?.swing ?: 0f, if (b?.fx != null) 1f else 0f),
            )
        }.filterValues { it.weight > 0f || p < 1f }
    }

    /** Ein Bild rechnen und ausgeben. [ms] ist eine beliebige, stetig laufende Uhr. */
    fun tick(ms: Long) {
        val step = (ms - (now ?: ms)).coerceAtLeast(0)
        now = ms
        beat += step / 60_000.0 * bpm
        for ((id, r) in runs.toMap()) {
            val list = store.byId(id)
            // Liste gelöscht, während sie lief
            if (list == null && !r.releasing) { release(id); continue }
            if (r.paused) { r.start += step; continue }
            r.advance(ms)
            if (r.progress < 1f) continue
            if (r.releasing) { runs.remove(id); order.remove(id); continue }
            val next = list?.after(r.cue!!.number) ?: continue
            val due = r.start + ((next.auto ?: continue) * 1000 + r.fadeMs + r.delayMs).toLong()
            // zum fälligen Zeitpunkt, nicht zum nächsten Bild, sonst liefe ein Chaser langsam aus dem Takt
            if (ms >= due) { start(id, next, if (ms - due > 1000) ms else due); runs[id]?.advance(ms) }
        }
        output()
        programmer.tick(beat)
    }

    private fun output() {
        if (runs.isEmpty() && base.isEmpty()) return
        // nach einem Verbindungsabriss kennt der Master den Stand der Cues nicht, dann alles noch einmal
        programmer.show.let { if (it !== show) { show = it; sent.clear() } }
        val stack = order.mapNotNull { id -> runs[id]?.let { level(id) to lanes(it) } }
        val used = stack.flatMapTo(HashSet()) { it.second.keys }
        for (k in used) if (k !in base && programmer.exists(k.first, k.second)) base[k] = programmer.below(k.first, k.second)
        for ((k, ground) in base) {
            var v = ground
            if (k.second == GrandMaster.DIMMER) {
                var cover = 0f
                var high = 0f
                for ((level, lanes) in stack) lanes[k]?.let { cover = maxOf(cover, it.weight); high = maxOf(high, it.moved() * level * it.weight) }
                v = ground * (1 - cover) + high
            } else for ((_, lanes) in stack) lanes[k]?.let { v += (it.moved() - v) * it.weight }
            v = v.coerceIn(0f, 1f)
            // nur Änderungen schicken: ein stehender Cue überschreibt nicht, was ein Pult inzwischen gesetzt hat
            if (sent.put(k, v) != v) programmer.feed(k.first, k.second, v)
        }
        base.keys.retainAll(used)
        sent.keys.retainAll(used)
    }

    private fun Lane.moved() = if (fx == null || swing == 0f) value else (value + fx.offset(beat) * swing).coerceIn(0f, 1f)

    private companion object { const val ReleaseMs = 1000f }
}
