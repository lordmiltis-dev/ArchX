package archx.gui.panel

import androidx.compose.runtime.mutableStateListOf

data class FixtureGroup(val name: String, val ids: Set<Int>)

/** Gespeicherte Auswahlen. Nur im Speicher, nach dem Beenden ist alles weg (Show-Datei kommt später). */
class GroupStore {
    val groups = mutableStateListOf<FixtureGroup>()

    private var counter = 0

    fun save(ids: Set<Int>): FixtureGroup {
        do counter++ while (groups.any { it.name == "Gruppe $counter" })
        return FixtureGroup("Gruppe $counter", ids).also { groups += it }
    }

    /** Null bei Erfolg, sonst der Grund. */
    fun rename(group: FixtureGroup, name: String): String? {
        val n = name.trim()
        if (n.isEmpty()) return "Name fehlt"
        if (groups.any { it != group && it.name == n }) return "Name gibt es schon"
        val i = groups.indexOf(group)
        if (i >= 0) groups[i] = group.copy(name = n)
        return null
    }

    fun setIds(group: FixtureGroup, ids: Set<Int>) {
        val i = groups.indexOf(group)
        if (i >= 0) groups[i] = group.copy(ids = ids)
    }

    fun remove(group: FixtureGroup) {
        groups.remove(group)
    }

    /** Fixtures, die es nach einer neuen Show nicht mehr gibt, aus allen Gruppen nehmen. */
    fun retain(valid: Set<Int>) {
        for (i in groups.indices) {
            val g = groups[i]
            if (g.ids.any { it !in valid }) groups[i] = g.copy(ids = g.ids.filterTo(HashSet()) { it in valid })
        }
    }
}
