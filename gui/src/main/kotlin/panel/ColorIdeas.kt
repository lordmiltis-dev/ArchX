package archx.gui.panel

import androidx.compose.foundation.layout.size

/** Farben, die zusammen funktionieren. */
class ColorIdea(val name: String, val colors: List<Rgb>)

object ColorIdeas {
    /** Aus einer Farbe abgeleitet. Weiß und Schwarz haben keinen Farbton, dann geht es von Blau aus. */
    fun harmonies(base: Rgb): List<ColorIdea> {
        val h = rgbToHsv(base).let { if (it.s < 0.08f || it.v < 0.02f) Hsv(220f, 1f, 1f) else Hsv(it.h, maxOf(it.s, 0.6f), 1f) }
        fun turn(vararg by: Float) = by.map { hsvToRgb(h.copy(h = h.h + it)) }
        return listOf(
            ColorIdea("Gegensatz", turn(0f, 180f)),
            ColorIdea("Nachbarn", turn(-35f, 0f, 35f)),
            ColorIdea("Dreiklang", turn(0f, 120f, 240f)),
            ColorIdea("Split", turn(0f, 150f, 210f)),
            ColorIdea("Vierklang", turn(0f, 90f, 180f, 270f)),
            ColorIdea("Ton in Ton", listOf(1f, 0.65f, 0.3f).map { hsvToRgb(h.copy(s = h.s * it)) }),
        )
    }

    private fun idea(name: String, vararg hex: Int) = ColorIdea(name, hex.map { Rgb((it shr 16 and 255) / 255f, (it shr 8 and 255) / 255f, (it and 255) / 255f) })

    val moods = listOf(
        idea("Sonnenuntergang", 0xFF2A00, 0xFF7A00, 0xFF2D6B, 0x5A12B8),
        idea("Ozean", 0x0018FF, 0x0078FF, 0x00E0D0),
        idea("Nordlicht", 0x00FF6A, 0x00D5C0, 0x7A20FF),
        idea("Neon", 0xFF00A8, 0x00F0FF, 0xB4FF00),
        idea("Feuer", 0xFF0800, 0xFF4800, 0xFFA800),
        idea("Wald", 0x0E7A10, 0x5CD000, 0xE0B000),
        idea("Eis", 0xFFFFFF, 0x9FD8FF, 0x2F6BFF),
        idea("Bonbon", 0xFF5FA8, 0xB06CFF, 0x5FD8FF),
    )

    /** Farbe für Platz [i] von [n]: fließend verlaufend oder reihum abwechselnd. [shift] dreht alles um so viele Plätze weiter. */
    fun pick(colors: List<Rgb>, i: Int, n: Int, blend: Boolean, shift: Int = 0): Rgb {
        val at = (i + shift).mod(maxOf(n, 1))
        if (!blend || n < 2) return colors[(i + shift).mod(colors.size)]
        val p = at.toFloat() / (n - 1) * (colors.size - 1)
        val a = colors[p.toInt().coerceAtMost(colors.size - 1)]
        val b = colors[(p.toInt() + 1).coerceAtMost(colors.size - 1)]
        val f = p - p.toInt()
        return Rgb(a.r + (b.r - a.r) * f, a.g + (b.g - a.g) * f, a.b + (b.b - a.b) * f)
    }

    fun apply(programmer: Programmer, ids: List<Int>, colors: List<Rgb>, blend: Boolean, shift: Int = 0) = ids.forEachIndexed { i, id ->
        val c = pick(colors, i, ids.size, blend, shift)
        programmer.set(id, "Red", c.r); programmer.set(id, "Green", c.g); programmer.set(id, "Blue", c.b); programmer.set(id, "White", 0f)
    }
}
