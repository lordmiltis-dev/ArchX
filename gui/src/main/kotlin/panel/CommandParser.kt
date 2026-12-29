package archx.gui.panel

import androidx.compose.foundation.layout.size
import kotlin.math.abs

sealed interface CommandResult {
    /** [selection] ist null, wenn die Auswahl bleibt wie sie war. [level] gilt für den Dimmer (0..1). */
    data class Ok(
        val selection: Set<Int>?,
        val level: Float?,
        val message: String,
        /** `@ + 10`: vorhandene Werte verschieben. */
        val delta: Float? = null,
        /** `@ 0 thru 100`: von [level] bis hier über die Auswahl verteilen. */
        val spreadTo: Float? = null,
    ) : CommandResult

    data class Error(val message: String) : CommandResult
}

/**
 * Kleine Kommandozeile im Onyx-Stil, z. B. `1 thru 5 + 8 @ 50`, `all @ full`, `- 3`, `clear`.
 * Dazu `group 2`, `@ + 10`, `@ 0 thru 100`, `.` (alles im Programmer), `. 0` (alle), `0` (keine) und `/` (umkehren).
 * Werte gelten für den Dimmer.
 */
object CommandParser {
    private val token = Regex("""\d+(?:[.,]\d+)?|[a-zäöüß]+|[@+\-/.>]""")

    fun parse(
        input: String,
        known: Collection<Int>,
        current: Set<Int>,
        groups: Map<Int, Set<Int>> = emptyMap(),
        programmed: Set<Int> = emptySet(),
    ): CommandResult {
        val text = input.trim().lowercase()
        val tokens = token.findAll(text).map { it.value }.toList()
        if (tokens.isEmpty()) return CommandResult.Error("Leere Eingabe")
        if (tokens.joinToString("") .length < text.replace(" ", "").length) {
            return CommandResult.Error("Das verstehe ich nicht: \"${input.trim()}\"")
        }
        if (tokens.size == 1 && tokens[0] in setOf("clear", "none", "keine", "0")) {
            return CommandResult.Ok(emptySet(), null, "Auswahl geleert")
        }
        fun picked(ids: Set<Int>) = CommandResult.Ok(ids, null, "${ids.size} gewählt")
        if (tokens == listOf(".")) return if (programmed.isEmpty()) CommandResult.Error("Der Programmer ist leer") else picked(programmed)
        if (tokens == listOf(".", "0")) return picked(known.toSet())
        if (tokens == listOf("/")) return picked(known.filterTo(LinkedHashSet()) { it !in current })

        val ids = known.toSet()
        var pos = 0
        var selection: Set<Int>? = null
        var level: Float? = null
        var delta: Float? = null
        var spreadTo: Float? = null
        val through = setOf("thru", "bis", ">")

        fun term(): Set<Int> {
            val t = tokens.getOrNull(pos) ?: error("Nach dem Operator fehlt was")
            pos++
            if (t == "all" || t == "alle") return ids
            if (t == "group" || t == "gruppe" || t == "g") {
                val from = tokens.getOrNull(pos)?.toIntOrNull() ?: error("Nach \"group\" fehlt eine Nummer")
                pos++
                var to = from
                if (tokens.getOrNull(pos) in through) {
                    to = tokens.getOrNull(pos + 1)?.toIntOrNull() ?: error("Nach \"thru\" fehlt eine Zahl")
                    pos += 2
                }
                val hit = groups.filterKeys { it in minOf(from, to)..maxOf(from, to) }.toSortedMap().values
                if (hit.isEmpty()) error(if (from == to) "Gruppe $from gibt es nicht" else "Zwischen $from und $to gibt es keine Gruppe")
                return hit.flatten().filterTo(LinkedHashSet()) { it in ids }
            }
            val a = t.toIntOrNull() ?: error("Das verstehe ich nicht: \"$t\"")
            if (tokens.getOrNull(pos) in through) {
                pos++
                val b = tokens.getOrNull(pos)?.toIntOrNull() ?: error("Nach \"thru\" fehlt eine Zahl")
                pos++
                val hit = ids.filter { it in minOf(a, b)..maxOf(a, b) }.let { if (a > b) it.sortedDescending() else it }.toSet()
                if (hit.isEmpty()) error("Zwischen $a und $b gibt es keine Fixture")
                return hit
            }
            if (a !in ids) error("Fixture $a gibt es nicht")
            return setOf(a)
        }

        fun number(): Float {
            val t = tokens.getOrNull(pos) ?: error("Nach @ fehlt ein Wert")
            pos++
            return when (t) {
                "full" -> 1f
                "out" -> 0f
                else -> {
                    val v = t.replace(',', '.').toFloatOrNull() ?: error("Das ist kein Wert: \"$t\"")
                    if (v !in 0f..100f) error("Wert muss zwischen 0 und 100 liegen")
                    v / 100f
                }
            }
        }

        fun parseLevel() {
            val sign = tokens.getOrNull(pos)
            if (sign == "+" || sign == "-") {
                pos++
                delta = number() * if (sign == "-") -1 else 1
                return
            }
            level = number()
            if (tokens.getOrNull(pos) in through) { pos++; spreadTo = number() }
        }

        return try {
            // "@ 50", "full" und "out" allein wirken auf die aktuelle Auswahl
            if (tokens[0] == "@") {
                pos = 1
                parseLevel()
            } else if (tokens[0] == "full" || tokens[0] == "out") {
                level = if (tokens[0] == "full") 1f else 0f
                pos = 1
            } else {
                var op = '='
                if (tokens[0] == "+" || tokens[0] == "-") {
                    op = tokens[0][0]
                    pos = 1
                }
                while (true) {
                    val ids2 = term()
                    val base = selection ?: if (op == '=') emptySet() else current
                    selection = when (op) {
                        '+' -> base + ids2
                        '-' -> base - ids2
                        else -> ids2
                    }
                    val next = tokens.getOrNull(pos) ?: break
                    pos++
                    when (next) {
                        "+", "-" -> op = next[0]
                        "@" -> { parseLevel(); break }
                        "full", "out" -> { level = if (next == "full") 1f else 0f; break }
                        else -> error("Das verstehe ich nicht: \"$next\"")
                    }
                }
            }
            if (pos < tokens.size) error("Das verstehe ich nicht: \"${tokens[pos]}\"")

            val target = selection ?: current
            if ((level != null || delta != null) && target.isEmpty()) error("Nix ausgewählt")
            val msg = buildString {
                selection?.let { append("${it.size} gewählt") }
                val l = level
                val d = delta
                val to = spreadTo
                if (isNotEmpty() && (l != null || d != null)) append(", ")
                fun pct(v: Float) = Math.round(v * 100)
                if (l != null) append(if (to == null) "Dimmer ${pct(l)} %" else "Dimmer ${pct(l)} bis ${pct(to)} %")
                if (d != null) append("Dimmer ${if (d >= 0) "+" else "−"}${pct(kotlin.math.abs(d))} %")
            }
            CommandResult.Ok(selection, level, msg, delta, spreadTo)
        } catch (e: IllegalStateException) {
            CommandResult.Error(e.message ?: "Fehler")
        }
    }
}
