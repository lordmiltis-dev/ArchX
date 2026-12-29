package archx.gui.panel

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop

/** Alles, was zu einer Show gehört und nicht vom Master kommt. */
data class ShowData(
    val groups: List<FixtureGroup>, val presets: List<Preset>, val lists: List<Cuelist>, val bpm: Int,
    val spots: Map<Int, Spot> = emptyMap(), val macros: List<Macro> = emptyList(), val corners: List<MorphCorner?> = emptyList(), val midi: Map<MidiKey, ControlTarget> = emptyMap(),
)

/**
 * Textformat, eine Zeile je Eintrag, Felder durch Tab getrennt. Namen sind URL-kodiert, damit jedes Zeichen geht.
 * Unlesbare Zeilen werden übersprungen, eine fremde oder neuere Datei wird ganz abgelehnt.
 */
object ShowCodec {
    private const val HEAD = "archx-gui-show"
    // 2: Preset-Verweise, Listenfarbe, Bühne, Makros, Morph, MIDI. Version 1 wird weiter gelesen.
    private const val VERSION = 2

    private fun String.esc() = URLEncoder.encode(this, Charsets.UTF_8)
    private fun String.raw() = URLDecoder.decode(this, Charsets.UTF_8)

    fun encode(d: ShowData): String = buildString {
        fun row(vararg f: Any?) { append(f.joinToString("\t") { it?.toString().orEmpty() }).append('\n') }
        row(HEAD, VERSION)
        row("bpm", d.bpm)
        for (g in d.groups) row("group", g.slot, g.name.esc(), (g.ids + g.missing).joinToString(","))
        for (p in d.presets) row("preset", p.group.name, p.slot, p.name.esc(), values(p.values), p.own.entries.joinToString("|") { "${it.key}:${values(it.value)}" })
        for (l in d.lists) {
            row("list", l.slot, l.name.esc(), l.loop, l.color)
            for (c in l.cues) row("cue", c.number, c.name.esc(), c.fade, c.delay, c.auto, looks(c.looks))
        }
        for ((id, s) in d.spots.toSortedMap()) row("spot", id, s.x, s.y)
        for (m in d.macros) row("macro", m.slot, m.name.esc(), m.at, m.lines.joinToString("|") { it.esc() })
        d.corners.forEachIndexed { i, c -> if (c != null) row("corner", i, c.name.esc(), looks(c.looks)) }
        for ((k, t) in d.midi.entries.sortedBy { it.toString() }) row("midi", k.kind, k.channel, k.number, t.action.name, t.slot)
    }

    private fun looks(m: Map<Channel, Look>) = m.entries.joinToString("|") { (k, v) ->
        "${k.first}:${k.second.esc()}:${v.value}" + (v.fx?.let { ":${it.wave.name}:${it.size}:${it.beats}:${it.phase}" } ?: "") + (v.ref?.let { "@${it.group.name}.${it.slot}" } ?: "")
    }

    private fun looks(s: String): Map<Channel, Look> = s.split('|').filter { it.isNotEmpty() }.associate { e ->
        val p = e.substringBefore('@').split(':')
        val ref = e.substringAfter('@', "").takeIf { it.isNotEmpty() }?.split('.')?.let { PresetRef(ParamGroup.valueOf(it[0]), it[1].toInt()) }
        (p[0].toInt() to p[1].raw()) to Look(p[2].unit(), if (p.size < 7) null else Fx(Wave.valueOf(p[3]), p[4].unit(), p[5].toFloat().also { require(it > 0f) }, p[6].toFloat()), ref)
    }

    private fun values(m: Map<String, Float>) = m.entries.joinToString(",") { "${it.key.esc()}=${it.value}" }
    private fun values(s: String) = s.split(',').filter { it.isNotEmpty() }.associate { it.substringBefore('=').raw() to it.substringAfter('=').unit() }
    private fun String.unit() = toFloat().also { require(it in 0f..1f) }
    private fun String.seconds() = toFloat().also { require(it.isFinite() && it >= 0f) }

    fun decode(text: String): ShowData? {
        val lines = text.lines()
        val head = lines.first().split('\t')
        if (head[0] != HEAD || (head.getOrNull(1)?.toIntOrNull() ?: Int.MAX_VALUE) > VERSION) return null
        val groups = ArrayList<FixtureGroup>()
        val presets = ArrayList<Preset>()
        val lists = ArrayList<Cuelist>()
        var bpm = 120
        val spots = HashMap<Int, Spot>()
        val macros = ArrayList<Macro>()
        val corners = arrayOfNulls<MorphCorner>(4)
        val midi = HashMap<MidiKey, ControlTarget>()
        for (line in lines.drop(1)) runCatching {
            val f = line.split('\t')
            when (f[0]) {
                "bpm" -> bpm = f[1].toInt().coerceIn(20, 300)
                "group" -> groups += FixtureGroup(f[2].raw(), f[3].split(',').filter { it.isNotEmpty() }.mapTo(LinkedHashSet()) { it.toInt() }, f[1].toInt())
                "preset" -> presets += Preset(ParamGroup.valueOf(f[1]), f[2].toInt(), f[3].raw(), values(f[4]), f[5].split('|').filter { it.isNotEmpty() }.associate { it.substringBefore(':').toInt() to values(it.substringAfter(':')) })
                "list" -> lists += Cuelist(0, f[1].toInt(), f[2].raw(), emptyList(), f[3].toBoolean(), f.getOrNull(4)?.toIntOrNull() ?: 0)
                "spot" -> spots[f[1].toInt()] = Spot(f[2].unit(), f[3].unit())
                "macro" -> macros += Macro(f[1].toInt(), f[2].raw(), f[4].split('|').filter { it.isNotEmpty() }.map { it.raw() }, f[3].toIntOrNull()?.takeIf { it in 0 until 1440 })
                "corner" -> corners[f[1].toInt()] = MorphCorner(f[2].raw(), looks(f[3]))
                "midi" -> midi[MidiKey(f[1].single(), f[2].toInt(), f[3].toInt())] = ControlTarget(Action.valueOf(f[4]), f[5].toInt())
                "cue" -> {
                    val cue = Cue(0, f[1].toFloat(), f[2].raw(), looks(f[6]), f[3].seconds(), f[4].seconds(), f[5].ifEmpty { null }?.seconds())
                    lists[lists.lastIndex] = lists.last().let { it.copy(cues = it.cues + cue) }
                }
            }
        }
        return ShowData(groups, presets, lists, bpm, spots, macros, corners.toList(), midi)
    }
}

/**
 * Shows als Dateien in [dir], eine davon ist offen und wird laufend gesichert. Ohne [dir] bleibt alles im Speicher.
 */
class ShowStore(
    private val dir: File?, private val groups: GroupStore, private val presets: PresetStore, private val cues: CueStore, private val engine: PlaybackEngine,
    private val stage: StageStore = StageStore(), private val macros: MacroStore = MacroStore(), private val morph: MorphPad? = null, private val control: ControlHub? = null,
) {
    var name by mutableStateOf(DEFAULT)
        private set

    /** Letzter Fehler beim Schreiben oder Lesen, für die Anzeige. */
    var problem by mutableStateOf<String?>(null)
        private set

    /** Läuft, nachdem eine andere Show geladen wurde. */
    var onReplaced: () -> Unit = {}

    private val last get() = File(dir, "last.txt")
    private var written: String? = null

    init {
        if (dir != null) {
            val wanted = runCatching { last.readText().trim() }.getOrNull()?.takeIf { nameError(it) == null } ?: DEFAULT
            // lässt sich die Datei nicht lesen, bleibt sie unangetastet und es geht unter anderem Namen weiter
            if (file(wanted).isFile && load(wanted) != null) name = free("Neue Show")
        }
    }

    fun names(): List<String> = dir?.listFiles { f -> f.name.endsWith(EXT) }.orEmpty().map { it.name.removeSuffix(EXT) }.sortedBy { it.lowercase() }

    fun encoded(): String = ShowCodec.encode(ShowData(
        groups.groups.toList(), presets.presets.toList(), cues.lists.toList(), engine.bpm, stage.placed.toMap(), macros.macros.toList(), morph?.corners?.toList().orEmpty(), control?.map?.toMap().orEmpty(),
    ))

    fun save() {
        val d = dir ?: return
        val text = encoded()
        if (text == written) return
        runCatching {
            d.mkdirs()
            write(file(name), text)
            write(last, name)
        }.onSuccess { written = text; problem = null }.onFailure { problem = "Show konnte nicht gespeichert werden: ${it.message}" }
    }

    /** Null bei Erfolg, sonst der Grund. */
    fun open(wanted: String): String? { save(); return load(wanted) }

    private fun load(wanted: String): String? {
        val text = runCatching { file(wanted).readText() }.getOrNull() ?: return "„$wanted“ ließ sich nicht lesen"
        val d = ShowCodec.decode(text) ?: return "„$wanted“ ist keine lesbare Show dieser Version"
        apply(d)
        name = wanted
        written = null
        save()
        return null
    }

    /** Leere Show anfangen. */
    fun create(wanted: String): String? {
        val n = wanted.trim()
        check(n)?.let { return it }
        save()
        apply(ShowData(emptyList(), PresetStore.defaults(), emptyList(), 120))
        name = n; written = null
        save()
        return null
    }

    /** Aktuellen Stand unter neuem Namen weiterführen, die alte Datei bleibt. */
    fun saveAs(wanted: String): String? {
        val n = wanted.trim()
        check(n)?.let { return it }
        save()
        name = n; written = null
        save()
        return null
    }

    private fun check(n: String) = nameError(n) ?: if (names().any { it.equals(n, true) }) "Name gibt es schon" else null

    private fun apply(d: ShowData) {
        engine.stop()
        groups.groups.clear(); groups.groups += d.groups
        presets.presets.clear(); presets.presets += d.presets
        cues.replace(d.lists)
        engine.changeBpm(d.bpm)
        stage.placed.clear(); stage.placed.putAll(d.spots)
        macros.macros.clear(); macros.macros += d.macros
        morph?.reset(d.corners)
        control?.let { it.learning = null; it.map.clear(); it.map.putAll(d.midi) }
        onReplaced()
    }

    private fun free(wanted: String) = generateSequence(1) { it + 1 }.map { if (it == 1) wanted else "$wanted $it" }.first { !file(it).exists() }

    private fun file(n: String) = File(dir, n + EXT)

    private fun write(f: File, text: String) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(text)
        Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    companion object {
        const val DEFAULT = "Meine Show"
        private const val EXT = ".archx-gui"

        fun nameError(n: String): String? = when {
            n.isBlank() -> "Name fehlt"
            n.length > 40 -> "Höchstens 40 Zeichen"
            n.startsWith(".") || n.any { !it.isLetterOrDigit() && it !in " -_.()" } -> "Nur Buchstaben, Ziffern, Leerzeichen und - _ . ( )"
            else -> null
        }

        fun defaultDir(demo: Boolean): File {
            val base = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() } ?: (System.getProperty("user.home") + "/.config")
            return File(base, if (demo) "archx/gui-shows-demo" else "archx/gui-shows")
        }
    }
}
