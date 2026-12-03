package archx.gui.panel

import archx.gui.guilink.FixtureView

class FixtureMode(val name: String, val attributes: List<String>)

class FixtureType(val id: String, val maker: String, val name: String, val modes: List<FixtureMode>) {
    val label: String get() = if (maker.isBlank()) name else "$maker $name"
    fun mode(name: String): FixtureMode? = modes.firstOrNull { it.name == name }
}

/** Was die Show über ein Fixture weiß, das die Anzeige-Daten ([FixtureView]) nicht tragen. */
data class PatchMeta(
    val number: Int,
    val typeId: String,
    val mode: String,
    val invertPan: Boolean = false,
    val invertTilt: Boolean = false,
    val virtualDimmer: Boolean = false,
)

/** null = Flag nicht anfassen. */
data class FlagChange(val invertPan: Boolean? = null, val invertTilt: Boolean? = null, val virtualDimmer: Boolean? = null)

class AddRequest(
    val typeId: String,
    val mode: String,
    val count: Int,
    val startNumber: Int,
    val name: String,
    val universe: Int,
    val address: Int,
    val gap: Int,
)

sealed interface PatchResult {
    data class Ok(val text: String? = null) : PatchResult
    data class Fail(val text: String) : PatchResult
}

/**
 * Alles, was man am Patch ändern kann. Die Demo hat eine lokale Version, mit einem echten Master
 * kann das später über das Protokoll laufen. Ohne Service ist die Patch-Liste nur eine Anzeige.
 */
interface PatchService {
    val types: List<FixtureType>
    val canUndo: Boolean

    fun meta(patchId: Int): PatchMeta?
    fun add(req: AddRequest): PatchResult
    fun rename(ids: Collection<Int>, pattern: String): PatchResult
    fun setNumber(patchId: Int, number: Int): PatchResult
    fun renumber(ids: Collection<Int>, start: Int): PatchResult
    fun setAddress(patchId: Int, universe: Int, address: Int): PatchResult
    fun readdress(ids: Collection<Int>, universe: Int, address: Int, gap: Int): PatchResult
    fun setMode(ids: Collection<Int>, mode: String): PatchResult
    fun setFlags(ids: Collection<Int>, change: FlagChange): PatchResult
    fun unpatch(ids: Collection<Int>): PatchResult
    fun duplicate(ids: Collection<Int>): PatchResult
    fun remove(ids: Collection<Int>): PatchResult
    fun undo(): PatchResult
}

const val MAX_UNIVERSE = 64
const val DMX_SIZE = 512

/** Belegter Bereich im DMX. */
data class Slot(val universe: Int, val first: Int, val last: Int)

private fun Slot.overlaps(o: Slot) = universe == o.universe && first <= o.last && o.first <= last

/**
 * Sucht für [count] Geräte mit je [channels] Kanälen fortlaufend freie Plätze ab [universe]/[address],
 * mit [gap] freien Kanälen dazwischen. Passt etwas nicht mehr ins Universe, geht es am Anfang des nächsten weiter.
 * null, wenn die Universes ausgehen oder die Eingabe nicht passt.
 */
fun planAddresses(taken: List<Slot>, channels: Int, count: Int, universe: Int, address: Int, gap: Int): List<Slot>? {
    if (channels !in 1..DMX_SIZE || count < 1 || universe !in 1..MAX_UNIVERSE || address !in 1..DMX_SIZE || gap < 0) return null
    val out = ArrayList<Slot>()
    var u = universe
    var a = address
    while (out.size < count) {
        if (u > MAX_UNIVERSE) return null
        if (a + channels - 1 > DMX_SIZE) { u++; a = 1; continue }
        val s = Slot(u, a, a + channels - 1)
        val hit = taken.firstOrNull { it.overlaps(s) } ?: out.firstOrNull { it.overlaps(s) }
        if (hit != null) { a = hit.last + 1; continue }
        out += s
        a += channels + gap
    }
    return out
}

/** "Spot #" -> "Spot 1", "Spot 2"; ohne # bei mehreren "Spot 1", "Spot 2", bei einem unverändert. */
fun nameFor(pattern: String, index: Int, total: Int): String {
    val p = pattern.trim()
    return when {
        '#' in p -> p.replace("#", (index + 1).toString())
        total > 1 -> "$p ${index + 1}"
        else -> p
    }
}

fun FixtureView.slot(): Slot? = if (universe > 0 && address > 0) Slot(universe, address, lastAddress()) else null
