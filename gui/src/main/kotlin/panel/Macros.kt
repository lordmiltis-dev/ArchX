package archx.gui.panel

import androidx.compose.runtime.mutableStateListOf

/** Mehrere Befehle auf einer Taste. [at] startet es täglich von selbst, in Minuten seit Mitternacht. */
data class Macro(val slot: Int, val name: String, val lines: List<String>, val at: Int? = null)

class MacroStore {
    val macros = mutableStateListOf<Macro>()
    private var minute: Int? = null

    fun at(slot: Int): Macro? = macros.firstOrNull { it.slot == slot }

    fun put(m: Macro) { val i = macros.indexOfFirst { it.slot == m.slot }; if (i < 0) macros += m else macros[i] = m }

    fun remove(m: Macro) { macros.removeAll { it.slot == m.slot } }

    /**
     * Was in dieser Minute dran ist, jede Minute nur einmal. Beim Start mitten in einer Minute passiert noch nichts,
     * verschlafene Zeiten werden nicht nachgeholt.
     */
    fun due(now: Int): List<Macro> {
        val before = minute
        minute = now
        return if (before == null || before == now) emptyList() else macros.filter { it.at == now }.sortedBy { it.slot }
    }

    companion object {
        /** `19:30` oder `7:05` als Minuten, sonst null. */
        fun parseTime(text: String): Int? {
            val m = Regex("""(\d{1,2})[:.](\d{2})""").matchEntire(text.trim()) ?: return null
            val (h, min) = m.destructured
            return if (h.toInt() < 24 && min.toInt() < 60) h.toInt() * 60 + min.toInt() else null
        }

        fun time(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)
    }
}
