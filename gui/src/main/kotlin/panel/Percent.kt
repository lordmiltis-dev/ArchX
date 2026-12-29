package archx.gui.panel



/** Eingabe wie `50`, `50 %`, `12,5` oder `full` als Wert 0..1, sonst null. */
fun parsePercent(text: String): Float? {
    val t = text.trim().removeSuffix("%").trim().lowercase()
    if (t == "full" || t == "voll") return 1f
    val v = t.replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
    return (v / 100f).coerceIn(0f, 1f)
}
