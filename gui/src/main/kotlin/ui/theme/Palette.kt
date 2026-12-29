package archx.gui.ui.theme

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import archx.gui.panel.ParamGroup
import archx.gui.panel.paramGroup

/**
 * Alle Farben an einer Stelle. Die Oberfläche selbst ist grau, Farbe gehört dem Licht:
 * bunt sind nur Kanalwerte, Lampenfarben und Zustände ([Ok], [Warn], [Danger]).
 * Karten und Bedienelemente sind durchscheinendes Weiß, damit der Hintergrund durchkommt.
 */
object Palette {
    val Bg = Color(0xFF070808)

    /** Kartenfläche. */
    val Panel = Color(0xD91A1B1B)

    /** Deckende Fläche für Menüs und Dialoge. */
    val Popup = Color(0xFF1C1D1D)

    val Inset = Color(0x0DFFFFFF)
    val Strip = Color(0x17FFFFFF)
    val Hover = Color(0x24FFFFFF)
    val Raised = Color(0x2EFFFFFF)
    val Line = Color(0x14FFFFFF)
    val LineStrong = Color(0x40FFFFFF)

    /** Deckende Faderbahn, damit sich Farben sauber daraus mischen lassen. */
    val Track = Color(0xFF252626)

    val TextHi = Color(0xFFF4F4F4)
    val TextMid = Color(0xFFBDBDBD)

    /** Kleinste Stufe, hält auf Karten und Eingabefeldern mindestens 4,5:1. */
    val TextLo = Color(0xFF9B9C9C)

    /** Helle Fläche für Haupttasten, Auswahl und aktive Tasten, darauf steht [Ink]. */
    val Primary = Color(0xFFE3E4E4)
    val Ink = Color(0xFF111212)

    val Brand = Primary
    val Select = Primary
    val Level = Primary
    /** Unterschiedliche Werte in der Auswahl, die Anzeige ist nur der Mittelwert. */
    val Mixed = Color(0xFF8C8D8D)
    val Danger = Color(0xFFF0645C)
    val Ok = Color(0xFF62C98D)
    val Warn = Color(0xFFE9B04E)

    /** Farbe eines Attributs auf Fadern, Reglern und in der Tabelle. */
    fun attribute(name: String): Color = when (name) {
        "Red" -> Color(0xFFEC665F)
        "Green" -> Color(0xFF5FCB8C)
        "Blue" -> Color(0xFF6E95F5)
        "Amber" -> Color(0xFFEBB153)
        "UV" -> Color(0xFFA48CF0)
        "White" -> Primary
        else -> group(paramGroup(name))
    }

    /** Gedämpfter Ton je Parametergruppe: Regler rechts, Punkt an der Taste, Buchstabe am Reiter. Nie für Tasten, Kacheln oder Karten. */
    fun group(g: ParamGroup): Color = when (g) {
        ParamGroup.INTENSITY -> Color(0xFFE2CBA0)
        ParamGroup.POSITION -> Color(0xFF8DB6D4)
        ParamGroup.COLOR -> Color(0xFFD597B0)
        ParamGroup.BEAM -> Color(0xFFAFA3D6)
    }

    /** Vorbereiten, ohne dass sich das Licht ändert. */
    val Blind = Color(0xFF8DB6D4)

    /** Markierungen, die man Cuelists selbst gibt. 0 ist keine. */
    val Marks = listOf("Bernstein" to Color(0xFFDDBD80), "Rot" to Color(0xFFDB8C86), "Violett" to Color(0xFFAFA3D6), "Blau" to Color(0xFF8DB6D4), "Grün" to Color(0xFF93C7A6))
    fun mark(i: Int): Color? = Marks.getOrNull(i - 1)?.second
}

/** Karten, Menüs, Dialoge. */
val CardShape = RoundedCornerShape(18.dp)

/** Flächen in einer Karte: Tasten, Fixture-Felder, Vorlagen. */
val InnerShape = RoundedCornerShape(12.dp)

/** Tasten, Eingaben, Navigationszeilen. */
val ControlShape = CircleShape
