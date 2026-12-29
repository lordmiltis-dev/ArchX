package archx.gui.panel

import androidx.compose.runtime.mutableStateListOf
import archx.gui.ui.removeAt
import java.io.File

enum class TileKind(val label: String, val fader: Boolean) {
    GRAND("Grand Master", true),
    BLACKOUT("Blackout", false),
    FULL("Voll", false),
    CLEAR("Alles 0", false),
    SELECTION("Auswahl", true),
    GROUP("Gruppe", true),
    TAP("Tap", false),
    CLOCK("Uhr", false),
    STATUS("Status", false),
}

enum class TileSize { S, M, L }

enum class TileColor { BRAND, ACCENT, WARN, OK }

data class Tile(
    val id: Int,
    val kind: TileKind,
    val size: TileSize = TileSize.M,
    val color: TileColor = TileColor.BRAND,
    val group: String = "",
)

/** Was auf dem Master-Panel liegt. Wird von allen Master-Fenstern geteilt und in eine Datei geschrieben. */
class MasterBoard(model: FaderPanelModel, groups: () -> List<FixtureGroup>, private val file: File? = null) {
    val gm = GrandMaster(model, groups)
    val tiles = mutableStateListOf<Tile>()
    private var next = 1

    init {
        val loaded = runCatching { file?.takeIf { it.isFile }?.readText() }.getOrNull()?.let(::decode)
        if (loaded.isNullOrEmpty()) reset() else loaded.forEach { tiles += it.copy(id = next++) }
    }

    fun add(kind: TileKind, group: String = "") {
        val color = when (kind) {
            TileKind.BLACKOUT -> TileColor.ACCENT
            TileKind.FULL -> TileColor.WARN
            else -> TileColor.BRAND
        }
        tiles += Tile(next++, kind, if (kind.fader) TileSize.M else TileSize.S, color, group)
        save()
    }

    fun remove(id: Int) { tiles.removeAll { it.id == id }; save() }

    fun update(id: Int, f: (Tile) -> Tile) {
        val i = tiles.indexOfFirst { it.id == id }
        if (i >= 0) { tiles[i] = f(tiles[i]); save() }
    }

    fun move(id: Int, by: Int) {
        val i = tiles.indexOfFirst { it.id == id }
        val j = i + by
        if (i < 0 || j !in tiles.indices) return
        val t = tiles.removeAt(i)
        tiles.add(j, t)
        save()
    }

    fun reset() {
        tiles.clear()
        for (k in listOf(TileKind.SELECTION, TileKind.FULL, TileKind.CLEAR, TileKind.TAP)) {
            tiles += Tile(next++, k, if (k.fader) TileSize.M else TileSize.S, when (k) {
                TileKind.BLACKOUT -> TileColor.ACCENT
                TileKind.FULL -> TileColor.WARN
                else -> TileColor.BRAND
            })
        }
        save()
    }

    private fun save() {
        val f = file ?: return
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(encode(tiles.toList()))
            tmp.renameTo(f)
        }
    }

    companion object {
        fun encode(list: List<Tile>) = list.joinToString("\n") { "${it.kind.name},${it.size.name},${it.color.name},${it.group.replace(",", " ")}" }

        fun decode(text: String): List<Tile> = text.lines().mapNotNull { line ->
            val p = line.split(",", limit = 4)
            if (p.size < 3) return@mapNotNull null
            val kind = runCatching { TileKind.valueOf(p[0]) }.getOrNull() ?: return@mapNotNull null
            val size = runCatching { TileSize.valueOf(p[1]) }.getOrDefault(TileSize.M)
            val color = runCatching { TileColor.valueOf(p[2]) }.getOrDefault(TileColor.BRAND)
            Tile(0, kind, size, color, p.getOrElse(3) { "" })
        }

        fun defaultFile(): File {
            val base = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() } ?: (System.getProperty("user.home") + "/.config")
            return File(base, "archx/gui-master.txt")
        }
    }
}
