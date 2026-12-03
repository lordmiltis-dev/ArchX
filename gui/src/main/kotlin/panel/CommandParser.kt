package archx.gui.panel

sealed interface CommandResult {
    /** [selection] ist null, wenn die Auswahl bleibt wie sie war. [level] gilt für den Dimmer (0..1). */
    data class Ok(val selection: Set<Int>?, val level: Float?, val message: String) : CommandResult

    data class Error(val message: String) : CommandResult
}

/**
 * Kleine Kommandozeile im Onyx-Stil, z. B. `1 thru 5 + 8 @ 50`, `all @ full`, `- 3`, `clear`.
 * Kennt nur Fixture-Ids und den Dimmer; mehr kann das Protokoll gerade nicht.
 */
object CommandParser {
    private val token = Regex("""\d+(?:[.,]\d+)?|[a-zäöüß]+|[@+\-]""")

    fun parse(input: String, known: Collection<Int>, current: Set<Int>): CommandResult {
        val text = input.trim().lowercase()
        val tokens = token.findAll(text).map { it.value }.toList()
        if (tokens.isEmpty()) return CommandResult.Error("Leere Eingabe")
        if (tokens.joinToString("") .length < text.replace(" ", "").length) {
            return CommandResult.Error("Das verstehe ich nicht: \"${input.trim()}\"")
        }
        if (tokens.size == 1 && tokens[0] in setOf("clear", "none", "keine")) {
            return CommandResult.Ok(emptySet(), null, "Auswahl geleert")
        }

        val ids = known.toSet()
        var pos = 0
        var selection: Set<Int>? = null
        var level: Float? = null

        fun term(): Set<Int> {
            val t = tokens.getOrNull(pos) ?: error("Nach dem Operator fehlt was")
            pos++
            if (t == "all" || t == "alle") return ids
            val a = t.toIntOrNull() ?: error("Das verstehe ich nicht: \"$t\"")
            if (tokens.getOrNull(pos) == "thru" || tokens.getOrNull(pos) == "bis") {
                pos++
                val b = tokens.getOrNull(pos)?.toIntOrNull() ?: error("Nach \"thru\" fehlt eine Zahl")
                pos++
                val hit = ids.filter { it in minOf(a, b)..maxOf(a, b) }.toSet()
                if (hit.isEmpty()) error("Zwischen $a und $b gibt es keine Fixture")
                return hit
            }
            if (a !in ids) error("Fixture $a gibt es nicht")
            return setOf(a)
        }

        fun parseLevel(): Float {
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

        return try {
            // "@ 50", "full" und "out" allein wirken auf die aktuelle Auswahl
            if (tokens[0] == "@") {
                pos = 1
                level = parseLevel()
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
                        "@" -> { level = parseLevel(); break }
                        else -> error("Das verstehe ich nicht: \"$next\"")
                    }
                }
            }
            if (pos < tokens.size) error("Das verstehe ich nicht: \"${tokens[pos]}\"")

            val target = selection ?: current
            if (level != null && target.isEmpty()) error("Nix ausgewählt")
            val msg = buildString {
                if (selection != null) append("${selection.size} gewählt")
                if (level != null) {
                    if (isNotEmpty()) append(", ")
                    append("Dimmer ${(level * 100).toInt()} %")
                }
            }
            CommandResult.Ok(selection, level, msg)
        } catch (e: IllegalStateException) {
            CommandResult.Error(e.message ?: "Fehler")
        }
    }
}
