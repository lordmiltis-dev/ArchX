package archx.gui.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.ShowStore
import archx.gui.ui.components.FormDialog
import archx.gui.ui.components.FormField
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.IconButton
import archx.gui.ui.components.Modal
import archx.gui.ui.components.WideButton
import archx.gui.ui.components.focusRing
import archx.gui.ui.components.hoverFill
import archx.gui.ui.theme.InnerShape
import archx.gui.ui.theme.Palette

/** Shows öffnen, neu anfangen und unter anderem Namen weiterführen. Gesichert wird von selbst. */
@Composable
fun ShowDialog(shows: ShowStore, onClose: () -> Unit) {
    var naming by remember { mutableStateOf<Boolean?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    naming?.let { copy ->
        FormDialog(if (copy) "Show speichern unter" else "Neue Show", listOf(FormField("Name", if (copy) "${shows.name} Kopie" else "")), if (copy) "Speichern" else "Anlegen", { naming = null }, onOk = { v ->
            (if (copy) shows.saveAs(v[0]) else shows.create(v[0])).also { if (it == null) onClose() }
        })
        return
    }
    Modal(onClose, 440.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Show", color = Palette.TextHi, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Text("Gruppen, Presets und Cuelists werden laufend gesichert. Der Patch gehört nicht dazu.", color = Palette.TextLo, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
            IconButton(Glyph.Close, "Schließen", onClose, filled = true)
        }
        Spacer(Modifier.height(16.dp))
        Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in (shows.names() + shows.name).distinct()) {
                val on = n == shows.name
                Row(
                    Modifier.fillMaxWidth().focusRing(InnerShape).clip(InnerShape).hoverFill(if (on) Palette.Strip else Palette.Inset, Palette.Hover).semantics { selected = on }
                        .clickable(role = Role.Button) { if (on) onClose() else { error = shows.open(n); if (error == null) onClose() } }.padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(n, color = Palette.TextHi, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (on) Text("geöffnet", color = Palette.TextLo, fontSize = 12.sp)
                }
            }
        }
        error?.let { Text(it, color = Palette.Danger, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp)) }
        Spacer(Modifier.height(16.dp))
        WideButton("Speichern unter …", { naming = true }, primary = true)
        Spacer(Modifier.height(8.dp))
        WideButton("Neue Show …", { naming = false })
    }
}
