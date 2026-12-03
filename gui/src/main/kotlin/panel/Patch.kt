package archx.gui.panel

import archx.gui.guilink.FixtureView

/** Belegte Kanäle eines Fixtures (jedes Attribut = ein Kanal). */
fun FixtureView.channels(): Int = attributes.size.coerceAtLeast(1)

fun FixtureView.lastAddress(): Int = address + channels() - 1

/** patchIds, die sich im selben Universe mit einem anderen Fixture überlappen. */
fun patchConflicts(fixtures: List<FixtureView>): Set<Int> {
    val out = HashSet<Int>()
    for ((_, group) in fixtures.filter { it.universe > 0 && it.address > 0 }.groupBy { it.universe }) {
        val sorted = group.sortedBy { it.address }
        var prev: FixtureView? = null
        for (f in sorted) {
            val p = prev
            if (p != null && f.address <= p.lastAddress()) { out += p.patchId; out += f.patchId }
            if (p == null || f.lastAddress() > p.lastAddress()) prev = f
        }
    }
    return out
}
