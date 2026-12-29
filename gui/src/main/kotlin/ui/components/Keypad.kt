package archx.gui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.ui.theme.ControlShape
import archx.gui.ui.theme.Palette

/** Eine Taste des Ziffernblocks: was darauf steht und was sie in die Befehlszeile schreibt. */
private class PadKey(val label: String, val text: String)

private val padKeys = listOf(
    listOf(PadKey("7", "7"), PadKey("8", "8"), PadKey("9", "9"), PadKey("Thru", " thru "), PadKey("Full", " full")),
    listOf(PadKey("4", "4"), PadKey("5", "5"), PadKey("6", "6"), PadKey("+", " + "), PadKey("@", " @ ")),
    listOf(PadKey("1", "1"), PadKey("2", "2"), PadKey("3", "3"), PadKey("−", " - "), PadKey("Gruppe", "group ")),
    listOf(PadKey("0", "0"), PadKey(".", "."), PadKey("/", "/")),
)

/** Ziffernblock wie am Pult, schreibt in die Befehlszeile. */
@Composable
fun Keypad(onType: (String) -> Unit, onBackspace: () -> Unit, onEnter: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        padKeys.forEachIndexed { i, row ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (k in row) KeyButton(k.label, { onType(k.text) }, Modifier.weight(1f))
                if (i == padKeys.lastIndex) {
                    KeyButton("Zurück", onBackspace, Modifier.weight(1f))
                    KeyButton("Enter", onEnter, Modifier.weight(1f), primary = true)
                }
            }
        }
    }
}

@Composable
private fun KeyButton(label: String, onClick: () -> Unit, modifier: Modifier, primary: Boolean = false) {
    Box(
        modifier.fillMaxHeight().focusRing(PoolShape).clip(PoolShape).hoverFill(if (primary) Palette.Primary else Palette.Strip, if (primary) Color.White else Palette.Hover)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (primary) Palette.Ink else Palette.TextHi, fontSize = if (label.length > 2) 13.sp else 16.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
}

/** Zahl mit Minus und Plus. Klick auf die Zahl öffnet die Eingabe. Mit [auto] lässt sich die Wahl dem Programm überlassen. */
@Composable
fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit, modifier: Modifier = Modifier, auto: Boolean? = null, onAuto: (Boolean) -> Unit = {}) {
    var editing by remember { mutableStateOf(false) }
    val ink = if (auto == true) Palette.TextLo else Palette.TextHi
    fun set(v: Int) { if (auto == true) onAuto(false); onChange(v.coerceIn(range)) }
    Row(modifier.height(34.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = Palette.TextMid, fontSize = 13.sp, maxLines = 1, modifier = Modifier.width(72.dp))
        Row(Modifier.height(32.dp).clip(ControlShape).background(Palette.Strip), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Glyph.Minus, "$label verringern", { set(value - 1) }, enabled = value > range.first)
            Box(Modifier.width(56.dp).fillMaxHeight().semantics { contentDescription = "$label eingeben" }.clickable(role = Role.Button) { editing = true }, contentAlignment = Alignment.Center) {
                if (editing) CellEdit("$value") { t -> editing = false; t?.toIntOrNull()?.let(::set) }
                else Text("$value", color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
            IconButton(Glyph.Plus, "$label erhöhen", { set(value + 1) }, enabled = value < range.last)
        }
        if (auto != null) SmallButton("Auto", { onAuto(!auto) }, active = auto)
    }
}
