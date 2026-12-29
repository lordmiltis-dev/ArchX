package archx.gui.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateListOf
import java.io.File
import java.util.Locale

/**
 * Layouts als Text, damit man sie speichern und von Hand ändern kann.
 * Leaf = Modul-Id, Teilung = `h(0.50,a,b)` (nebeneinander) oder `v(0.50,a,b)` (untereinander).
 * Pro Zeile ein Workspace: `Name<TAB>Layout`.
 */
object LayoutCodec {
    fun encode(l: Layout): String = when (l) {
        is Layout.Leaf -> l.moduleId
        is Layout.Split -> String.format(
            Locale.ROOT, "%s(%.3f,%s,%s)", if (l.horizontal) "h" else "v", l.fraction, encode(l.first), encode(l.second),
        )
    }

    fun encode(all: List<WorkspaceDef>): String =
        all.joinToString("\n") { "${it.name.replace('\t', ' ').replace('\n', ' ')}\t${encode(it.layout)}" }

    fun decode(text: String): Layout? = runCatching {
        val p = Parser(text.trim())
        p.layout().also { require(p.done()) }
    }.getOrNull()

    /** Kaputte Zeilen werden übersprungen; unbekannte Module durch [fallback] ersetzt. */
    fun decodeAll(text: String, known: Set<String>, fallback: String): List<WorkspaceDef> =
        text.lines().mapNotNull { line ->
            val (name, expr) = line.split('\t', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            val l = decode(expr) ?: return@mapNotNull null
            WorkspaceDef(name.ifBlank { "Workspace" }, l.sanitized(known, fallback))
        }

    private fun Layout.sanitized(known: Set<String>, fallback: String): Layout = when (this) {
        is Layout.Leaf -> if (moduleId in known) this else Layout.Leaf(fallback)
        is Layout.Split -> copy(first = first.sanitized(known, fallback), second = second.sanitized(known, fallback), fraction = fraction.coerceIn(0.1f, 0.9f))
    }

    private class Parser(val s: String) {
        var i = 0
        fun done() = i == s.length

        fun layout(): Layout {
            if ((s.getOrNull(i) == 'h' || s.getOrNull(i) == 'v') && s.getOrNull(i + 1) == '(') {
                val horizontal = s[i] == 'h'
                i += 2
                val end = s.indexOf(',', i)
                val f = s.substring(i, end).toFloat()
                i = end + 1
                val a = layout()
                expect(',')
                val b = layout()
                expect(')')
                return Layout.Split(horizontal, a, b, f)
            }
            val start = i
            while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_' || s[i] == '-')) i++
            require(i > start)
            return Layout.Leaf(s.substring(start, i))
        }

        fun expect(c: Char) {
            require(s.getOrNull(i) == c)
            i++
        }
    }
}

/** Die eigenen Ansichten des Fensters, die festen stehen in [BuiltinViews]. Mit [file] werden Änderungen gespeichert, ohne bleibt alles im Speicher. */
class WorkspaceStore(private val file: File? = null, private val known: Set<String>, private val fallback: String) {
    val items = androidx.compose.runtime.mutableStateListOf<WorkspaceDef>().also { list ->
        val loaded = runCatching { file?.takeIf { it.isFile }?.readText() }.getOrNull()
            ?.let { LayoutCodec.decodeAll(it, known, fallback) }.orEmpty()
        list.addAll(loaded.filter { it !in BuiltinViews.legacy })
    }

    fun save() {
        val f = file ?: return
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(LayoutCodec.encode(items.toList()))
            tmp.renameTo(f)
        }
    }

    companion object {
        fun defaultFile(): File {
            val base = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() } ?: (System.getProperty("user.home") + "/.config")
            return File(base, "archx/gui-workspaces.txt")
        }
    }
}
