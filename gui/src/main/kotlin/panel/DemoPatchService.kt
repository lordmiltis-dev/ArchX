package archx.gui.panel

import archx.gui.guilink.AttributeView
import archx.gui.guilink.FixtureView

/** Kleine Bibliothek für die Demo. */
object DemoLibrary {
    val types: List<FixtureType> = listOf(
        FixtureType("dimmer", "Generic", "Dimmer", listOf(FixtureMode("1ch", listOf("Dimmer")))),
        FixtureType(
            "par", "Generic", "RGB Par",
            listOf(
                FixtureMode("4ch", listOf("Dimmer", "Red", "Green", "Blue")),
                FixtureMode("7ch", listOf("Dimmer", "Red", "Green", "Blue", "Strobe", "Macro", "Speed")),
            ),
        ),
        FixtureType("wash", "Generic", "Wash RGBW", listOf(FixtureMode("5ch", listOf("Dimmer", "Red", "Green", "Blue", "White")))),
        FixtureType(
            "spot", "Generic", "Spot",
            listOf(
                FixtureMode("6ch", listOf("Dimmer", "Pan", "Tilt", "Color Wheel", "Gobo", "Zoom")),
                FixtureMode(
                    "16ch",
                    listOf(
                        "Dimmer", "Pan", "Pan Fine", "Tilt", "Tilt Fine", "Color Wheel", "Gobo", "Gobo Rotation",
                        "Prism", "Focus", "Zoom", "Shutter", "Speed", "Control", "Reset", "Lamp",
                    ),
                ),
            ),
        ),
    )
}

/** Patch nur im Speicher. Jede Änderung geht über [model], die Werte der Attribute bleiben erhalten. */
class DemoPatchService(
    private val model: FaderPanelModel,
    initial: List<Entry>,
    override val types: List<FixtureType> = DemoLibrary.types,
) : PatchService {

    data class Entry(val id: Int, val name: String, val universe: Int, val address: Int, val meta: PatchMeta)

    private var entries: List<Entry> = initial
    private val history = ArrayDeque<List<Entry>>()

    override val canUndo: Boolean get() = history.isNotEmpty()

    init { push() }

    private fun type(e: Entry) = types.firstOrNull { it.id == e.meta.typeId }
    private fun attrs(e: Entry) = type(e)?.mode(e.meta.mode)?.attributes ?: listOf("Dimmer")

    private fun push() {
        model.applyShowView(
            entries.map { e ->
                FixtureView(e.id, e.name, e.universe, e.address, attrs(e).map { AttributeView(it, model.valueOf(e.id, it) ?: 0f) })
            },
        )
    }

    private fun slotOf(e: Entry) = if (e.universe > 0 && e.address > 0) Slot(e.universe, e.address, e.address + attrs(e).size - 1) else null

    private fun validate(list: List<Entry>): String? {
        val numbers = HashSet<Int>()
        for (e in list) {
            if (e.meta.number < 1) return "Nr. muss ab 1 sein"
            if (!numbers.add(e.meta.number)) return "Nr. ${e.meta.number} ist schon vergeben"
            val s = slotOf(e) ?: continue
            if (s.universe > MAX_UNIVERSE) return "Universe 1–$MAX_UNIVERSE"
            if (s.last > DMX_SIZE) return "${e.name} passt nicht mehr ins Universe"
        }
        val patched = list.mapNotNull { e -> slotOf(e)?.let { e to it } }.sortedWith(compareBy({ it.second.universe }, { it.second.first }))
        for (i in 1 until patched.size) {
            val (a, sa) = patched[i - 1]
            val (b, sb) = patched[i]
            if (sa.universe == sb.universe && sb.first <= sa.last) return "${b.name} überlappt ${a.name}"
        }
        return null
    }

    /** Wendet [edit] an, prüft das Ergebnis und merkt sich den alten Stand fürs Undo. */
    private fun commit(done: String, edit: (List<Entry>) -> List<Entry>?): PatchResult {
        val next = edit(entries) ?: return PatchResult.Fail("Nichts zu tun")
        validate(next)?.let { return PatchResult.Fail(it) }
        history.addLast(entries)
        if (history.size > 50) history.removeFirst()
        entries = next
        push()
        return PatchResult.Ok(done)
    }

    private fun List<Entry>.picked(ids: Collection<Int>) = filter { it.id in ids }
    private fun List<Entry>.edit(ids: Collection<Int>, f: (Entry) -> Entry) = map { if (it.id in ids) f(it) else it }
    private fun List<Entry>.firstFree(from: Int, used: Set<Int>): Int { var n = maxOf(1, from); while (n in used) n++; return n }

    override fun meta(patchId: Int) = entries.firstOrNull { it.id == patchId }?.meta

    override fun add(req: AddRequest): PatchResult {
        val t = types.firstOrNull { it.id == req.typeId } ?: return PatchResult.Fail("Typ fehlt")
        val m = t.mode(req.mode) ?: return PatchResult.Fail("Mode fehlt")
        if (req.count !in 1..512) return PatchResult.Fail("Anzahl 1–512")
        if (req.name.isBlank()) return PatchResult.Fail("Name fehlt")
        return commit(if (req.count == 1) "1 gepatcht" else "${req.count} gepatcht") { cur ->
            val slots = planAddresses(cur.mapNotNull { slotOf(it) }, m.attributes.size, req.count, req.universe, req.address, req.gap)
                ?: return@commit null
            val used = cur.mapTo(HashSet()) { it.meta.number }
            var id = (cur.maxOfOrNull { it.id } ?: 0)
            var nr = req.startNumber - 1
            cur + slots.mapIndexed { i, s ->
                nr = cur.firstFree(nr + 1, used).also { used += it }
                Entry(++id, nameFor(req.name, i, req.count), s.universe, s.first, PatchMeta(nr, t.id, m.name))
            }
        }.let { if (it is PatchResult.Fail && it.text == "Nichts zu tun") PatchResult.Fail("Kein Platz im DMX") else it }
    }

    override fun rename(ids: Collection<Int>, pattern: String): PatchResult {
        if (pattern.isBlank()) return PatchResult.Fail("Name fehlt")
        return commit("Umbenannt") { cur ->
            val order = cur.picked(ids).map { it.id }
            if (order.isEmpty()) return@commit null
            cur.edit(ids) { it.copy(name = nameFor(pattern, order.indexOf(it.id), order.size)) }
        }
    }

    override fun setNumber(patchId: Int, number: Int) = commit("Nr. $number") { cur ->
        cur.edit(listOf(patchId)) { it.copy(meta = it.meta.copy(number = number)) }
    }

    override fun renumber(ids: Collection<Int>, start: Int) = commit("Neu nummeriert") { cur ->
        val order = cur.picked(ids).sortedBy { it.meta.number }.map { it.id }
        if (order.isEmpty()) return@commit null
        cur.edit(ids) { it.copy(meta = it.meta.copy(number = start + order.indexOf(it.id))) }
    }

    override fun setAddress(patchId: Int, universe: Int, address: Int): PatchResult {
        val unpatch = universe == 0 && address == 0
        if (!unpatch && (universe !in 1..MAX_UNIVERSE || address !in 1..DMX_SIZE)) return PatchResult.Fail("Universe 1–$MAX_UNIVERSE, Adresse 1–$DMX_SIZE")
        return commit("Adresse gesetzt") { cur -> cur.edit(listOf(patchId)) { it.copy(universe = universe, address = address) } }
    }

    override fun readdress(ids: Collection<Int>, universe: Int, address: Int, gap: Int): PatchResult {
        if (universe !in 1..MAX_UNIVERSE || address !in 1..DMX_SIZE || gap < 0) return PatchResult.Fail("Universe 1–$MAX_UNIVERSE, Adresse 1–$DMX_SIZE")
        return commit("Neu adressiert") { cur ->
            val order = cur.picked(ids).sortedWith(compareBy({ it.meta.number }, { it.id }))
            if (order.isEmpty()) return@commit null
            val taken = cur.filter { it.id !in ids }.mapNotNullTo(ArrayList()) { slotOf(it) }
            val placed = HashMap<Int, Slot>()
            var u = universe
            var a = address
            for (e in order) {
                if (a > DMX_SIZE) { u++; a = 1 }
                val s = planAddresses(taken, attrs(e).size, 1, u, a, 0)?.single() ?: return@commit null
                taken += s
                placed[e.id] = s
                u = s.universe
                a = s.last + 1 + gap
            }
            cur.edit(ids) { e -> placed.getValue(e.id).let { e.copy(universe = it.universe, address = it.first) } }
        }
    }

    override fun setMode(ids: Collection<Int>, mode: String): PatchResult {
        var changed = false
        val r = commit("Mode $mode") { cur ->
            val next = cur.edit(ids) { e -> if (type(e)?.mode(mode) != null) { changed = true; e.copy(meta = e.meta.copy(mode = mode)) } else e }
            if (changed) next else null
        }
        return if (r is PatchResult.Fail && r.text == "Nichts zu tun") PatchResult.Fail("Mode $mode gibt es nicht") else r
    }

    override fun setFlags(ids: Collection<Int>, change: FlagChange) = commit("Flags gesetzt") { cur ->
        cur.edit(ids) {
            it.copy(
                meta = it.meta.copy(
                    invertPan = change.invertPan ?: it.meta.invertPan,
                    invertTilt = change.invertTilt ?: it.meta.invertTilt,
                    virtualDimmer = change.virtualDimmer ?: it.meta.virtualDimmer,
                ),
            )
        }
    }

    override fun unpatch(ids: Collection<Int>) = commit("Entpatcht") { cur -> cur.edit(ids) { it.copy(universe = 0, address = 0) } }

    override fun duplicate(ids: Collection<Int>) = commit("Dupliziert") { cur ->
        val src = cur.picked(ids).sortedWith(compareBy({ it.meta.number }, { it.id }))
        if (src.isEmpty()) return@commit null
        val taken = cur.mapNotNullTo(ArrayList()) { slotOf(it) }
        val used = cur.mapTo(HashSet()) { it.meta.number }
        var id = cur.maxOf { it.id }
        cur + src.map { e ->
            val nr = cur.firstFree(e.meta.number + 1, used).also { used += it }
            val s = slotOf(e)?.let { planAddresses(taken, attrs(e).size, 1, it.universe, it.last + 1, 0)?.single() }?.also { taken += it }
            Entry(++id, "${e.name} Kopie", s?.universe ?: 0, s?.first ?: 0, e.meta.copy(number = nr))
        }
    }

    override fun remove(ids: Collection<Int>) = commit("Gelöscht") { cur ->
        val next = cur.filter { it.id !in ids }
        if (next.size == cur.size) null else next
    }

    override fun undo(): PatchResult {
        val prev = history.removeLastOrNull() ?: return PatchResult.Fail("Nichts rückgängig")
        entries = prev
        push()
        return PatchResult.Ok("Rückgängig")
    }

    companion object {
        /** Start-Show der Demo. */
        fun demoEntries(): List<Entry> {
            val out = ArrayList<Entry>()
            var id = 1
            var addr = 1
            fun add(name: String, typeId: String, mode: String, ch: Int) {
                out += Entry(id, name, 1, addr, PatchMeta(id, typeId, mode))
                id++
                addr += ch
            }
            repeat(4) { add("Dimmer ${it + 1}", "dimmer", "1ch", 1) }
            repeat(4) { add("LED Par ${it + 1}", "par", "4ch", 4) }
            repeat(2) { add("Wash ${it + 1}", "wash", "5ch", 5) }
            repeat(2) { add("Spot ${it + 1}", "spot", "6ch", 6) }
            return out
        }
    }
}
