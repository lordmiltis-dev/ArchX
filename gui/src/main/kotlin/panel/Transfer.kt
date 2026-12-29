package archx.gui.panel

import kotlin.math.roundToInt

/** Kopieren und Verschieben auf festen Plätzen. Verschieben auf einen belegten Platz tauscht, Kopieren überschreibt ihn. */
enum class Pool(val one: String, val many: String, val words: String) {
    GROUP("Gruppe", "Gruppen", "group|gruppe|g"), PRESET("Preset", "Presets", ""), LIST("Cuelist", "Cuelists", "go|release|rel|list|cuelist"), MACRO("Makro", "Makros", "macro|makro")
}

/** Ein Platz in einem Pool. [param] gibt es nur bei Presets. */
data class Place(val pool: Pool, val slot: Int, val param: ParamGroup? = null) {
    fun fits(o: Place) = pool == o.pool && param == o.param
}

private fun swapped(slot: Int, a: Int, b: Int) = when (slot) { a -> b; b -> a; else -> slot }

private fun copyName(name: String, taken: (String) -> Boolean): String =
    generateSequence(1) { it + 1 }.map { n -> (if (n == 1) " Kopie" else " Kopie $n").let { name.take(24 - it.length).trimEnd() + it } }.first { !taken(it) }

fun GroupStore.move(from: Int, to: Int) { for (i in groups.indices) groups[i] = groups[i].let { g -> g.copy(slot = swapped(g.slot, from, to)) } }

fun GroupStore.copy(from: Int, to: Int) {
    val g = at(from) ?: return
    groups.removeAll { it.slot == to }
    groups += g.copy(slot = to, name = copyName(g.name) { n -> groups.any { it.name == n } })
}

fun MacroStore.move(from: Int, to: Int) { for (i in macros.indices) macros[i] = macros[i].let { m -> m.copy(slot = swapped(m.slot, from, to)) } }

/** Die Kopie startet nicht von selbst, sonst liefe zur gleichen Zeit alles doppelt. */
fun MacroStore.copy(from: Int, to: Int) { at(from)?.let { m -> put(m.copy(slot = to, at = null, name = copyName(m.name) { n -> macros.any { it.name == n && it.slot != to } })) } }

fun CueStore.move(from: Int, to: Int) { for (i in lists.indices) lists[i] = lists[i].let { l -> l.copy(slot = swapped(l.slot, from, to)) } }

fun CueStore.copy(from: Int, to: Int) {
    val l = at(from) ?: return
    lists.removeAll { it.slot == to }
    lists += l.copy(id = newId(), slot = to, name = copyName(l.name) { n -> lists.any { it.name == n } }, cues = l.cues.map { it.copy(id = newId()) })
}

fun PresetStore.copy(group: ParamGroup, from: Int, to: Int) { at(group, from)?.let { p -> put(p.copy(slot = to, name = copyName(p.name) { n -> presets.any { it.group == group && it.name == n && it.slot != to } })) } }

/** Tauscht zwei Preset-Plätze. Cues, Programmer und Morph-Ecken zeigen danach weiter auf dieselben Werte. */
fun movePreset(group: ParamGroup, from: Int, to: Int, presets: PresetStore, cues: CueStore, programmer: Programmer, morph: MorphPad) {
    fun ref(r: PresetRef?) = if (r?.group == group) r.copy(slot = swapped(r.slot, from, to)) else r
    fun looks(m: Map<Channel, Look>) = if (m.values.none { it.ref?.group == group }) m else m.mapValues { (_, l) -> l.copy(ref = ref(l.ref)) }
    for (i in presets.presets.indices) presets.presets[i] = presets.presets[i].let { p -> if (p.group == group) p.copy(slot = swapped(p.slot, from, to)) else p }
    for (i in cues.lists.indices) cues.lists[i] = cues.lists[i].let { l -> l.copy(cues = l.cues.map { it.copy(looks = looks(it.looks)) }) }
    for (i in morph.corners.indices) morph.corners[i] = morph.corners[i]?.let { it.copy(looks = looks(it.looks)) }
    programmer.remap { ref(it)!! }
}

/** Makros, die einen dieser Plätze per Nummer ansprechen. Ihr Text bleibt beim Verschieben, wie er ist. */
fun MacroStore.naming(pool: Pool, slots: Set<Int>): List<Macro> {
    if (pool.words.isEmpty()) return emptyList()
    val word = Regex("""(?:^|[\s+-])(?:${pool.words})\s*(\d+)(?:\s*(?:thru|-)\s*(\d+))?""", RegexOption.IGNORE_CASE)
    return macros.filter { m -> m.lines.any { l -> word.findAll(l).any { r -> val a = r.groupValues[1].toInt(); val b = r.groupValues[2].toIntOrNull() ?: a; slots.any { it in minOf(a, b)..maxOf(a, b) } } } }
}

/** Gemerkte Cues. [cut]: beim Einfügen verschwinden sie an der alten Stelle. */
class CueClip(val list: Int, val cues: List<Cue>, val cut: Boolean)

/** [n] freie Nummern hinter [after], möglichst glatte. Null, wenn dazwischen kein Platz ist. */
fun freeNumbers(cues: List<Cue>, after: Float, n: Int): List<Float>? {
    val a = (after * 100).roundToInt()
    val next = cues.map { (it.number * 100).roundToInt() }.filter { it > a }.minOrNull() ?: 1_000_000
    for (step in listOf(100, 50, 10, 5, 1)) {
        val first = (a / step + 1) * step
        if (first + (n - 1) * step < next) return List(n) { (first + it * step) / 100f }
    }
    return null
}

/**
 * Fügt [clip] in [list] ein, hinter der Nummer [after] oder genau auf [exact]. Gibt die neuen Cues zurück, null ohne freien Platz.
 */
fun CueStore.paste(clip: CueClip, list: Int, after: Float, exact: Float? = null): List<Cue>? {
    val target = byId(list) ?: return null
    val gone = if (clip.cut) clip.cues.mapTo(HashSet()) { it.id } else emptySet()
    val rest = target.cues.filter { it.id !in gone }
    val numbers = if (exact == null) freeNumbers(rest, after, clip.cues.size) else listOf(exact).takeIf { clip.cues.size == 1 && rest.none { it.number == exact } }
    if (numbers == null) return null
    val fresh = clip.cues.zip(numbers) { c, n -> c.copy(id = if (clip.cut) c.id else newId(), number = n, name = if (c.name == "Cue ${cueNumber(c.number)}") "Cue ${cueNumber(n)}" else c.name) }
    if (clip.cut && clip.list != list) update(clip.list) { l -> l.copy(cues = l.cues.filter { it.id !in gone }) }
    update(list) { l -> l.copy(cues = rest + fresh) }
    return fresh
}
