package archx.gui.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.Cue
import archx.gui.panel.Cuelist
import archx.gui.panel.Programmer
import archx.gui.panel.patchConflicts
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.Hint
import archx.gui.ui.components.Icon
import archx.gui.ui.components.IconButton
import archx.gui.ui.components.KeyCap
import archx.gui.ui.components.Keypad
import archx.gui.ui.components.Modal
import archx.gui.ui.components.SmallButton
import archx.gui.ui.components.StatusChip
import archx.gui.ui.components.ValueSlider
import archx.gui.ui.components.card
import archx.gui.ui.components.focusRing
import archx.gui.ui.components.hoverFill
import archx.gui.ui.modules.ModuleContext
import archx.gui.ui.theme.ControlShape
import archx.gui.ui.theme.Outfit
import archx.gui.ui.theme.Palette
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import javax.imageio.ImageIO
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop

private val clock = DateTimeFormatter.ofPattern("HH:mm:ss")

/** Welche Teile der Oberfläche gerade aufgeklappt sind. */
class Panes(val views: Boolean, val belts: Boolean, val faders: Boolean, val keypad: Boolean)

/** Kopfzeile: links die Ausgabe mit Grand Master und Blackout, rechts die ausklappbaren Teile und der Zustand. */
@Composable
fun TopBar(ctx: ModuleContext, modeLabel: String?, showName: String, onShow: () -> Unit, panes: Panes, onViews: () -> Unit, onBelts: () -> Unit, onFaders: () -> Unit, onKeypad: () -> Unit, onKeys: () -> Unit, onUndo: () -> Unit, onRedo: () -> Unit, canUndo: Boolean, canRedo: Boolean) {
    val gm = ctx.master.gm
    val conflicts = remember(ctx.fixtures) { patchConflicts(ctx.fixtures).size }
    BoxWithConstraints(Modifier.fillMaxWidth().height(46.dp).card(ControlShape).padding(horizontal = 7.dp)) {
        val roomy = maxWidth > 1080.dp
        val wide = maxWidth > 1300.dp
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(Glyph.Sidebar, "Ansichten ein- und ausblenden", onViews, shortcut = "Strg+B", filled = panes.views)
            if (roomy) {
                val logo = remember { javax.imageio.ImageIO.read(Thread.currentThread().contextClassLoader.getResource("archx_logo.png")).toComposeImageBitmap() }
                Image(logo, null, Modifier.size(24.dp))
                Text("ArchX", color = Palette.TextHi, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = Outfit, maxLines = 1)
            }
            if (modeLabel != null) Text(modeLabel, color = Palette.TextMid, fontSize = 12.sp, maxLines = 1, modifier = Modifier.border(1.dp, Palette.LineStrong, ControlShape).padding(horizontal = 8.dp, vertical = 2.dp))
            if (wide) Hint("Show öffnen, anlegen, kopieren") { SmallButton(showName, onShow, icon = Glyph.Folder) } else IconButton(Glyph.Folder, "Show $showName", onShow)
            IconButton(Glyph.Undo, "Schritt zurück", onUndo, enabled = canUndo, shortcut = "Strg+Z")
            IconButton(Glyph.Redo, "Schritt vor", onRedo, enabled = canRedo, shortcut = "Strg+Y")
            Spacer(Modifier.width(6.dp))
            ValueSlider("Grand", gm.level, { gm.changeLevel(it) }, Modifier.width(if (roomy) 280.dp else 160.dp), enabled = ctx.connected, labelWidth = 46.dp)
            SmallButton("Blackout", { gm.changeBlackout(!gm.blackout) }, active = gm.blackout, enabled = ctx.connected, icon = Glyph.Power, activeColor = Palette.Danger)
            Spacer(Modifier.weight(1f))
            if (conflicts > 0 && roomy) StatusChip("$conflicts überlappen", Palette.Warn)
            PaneButton("Regler", Glyph.Sliders, panes.belts, onBelts, roomy)
            PaneButton("Fader", Glyph.Fader, panes.faders, onFaders, roomy)
            PaneButton("Tasten", Glyph.Keypad, panes.keypad, onKeypad, roomy)
            IconButton(Glyph.Help, "Tastenkürzel und Befehle", onKeys)
            StatusChip(if (ctx.connected) "Verbunden" else "Getrennt", if (ctx.connected) Palette.Ok else Palette.Danger, Modifier.padding(start = 4.dp, end = 8.dp))
            if (wide) Clock()
        }
    }
}

@Composable
private fun Clock() {
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalTime.now(); delay(500) } }
    Text(clock.format(now), color = Palette.TextMid, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(end = 10.dp))
}

@Composable
private fun PaneButton(label: String, glyph: Glyph, on: Boolean, onClick: () -> Unit, text: Boolean) {
    if (!text) { IconButton(glyph, "$label ein- und ausblenden", onClick, filled = on); return }
    Row(
        Modifier.height(32.dp).focusRing(ControlShape).clip(ControlShape).hoverFill(if (on) Palette.Raised else Color.Transparent, if (on) Palette.Raised else Palette.Hover)
            .semantics { selected = on; contentDescription = "$label ein- und ausblenden" }.clickable(role = Role.Switch, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val ink = if (on) Palette.TextHi else Palette.TextMid
        Icon(glyph, ink, size = 13.dp)
        Text(label, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

private val keys = listOf(
    "Auswahl" to listOf("Dazu oder heraus" to "Klick", "Bereich dazu" to "Shift+Klick", "Alle" to "Strg+A", "Vorige, nächste" to "Alt+Pfeil links, rechts", "Als Gruppe speichern" to "Strg+G", "Auswahl aufheben" to "Esc"),
    "Befehle, danach Enter" to listOf("Fixtures wählen" to "1 thru 10 - 8", "Gruppe wählen" to "group 2", "Dimmer setzen" to "@ 50", "Dimmer ändern" to "@ + 10", "Über die Auswahl verteilen" to "@ 0 thru 100", "Alles im Programmer" to ".", "Auswahl umkehren" to "/", "Cue starten" to "cue 3", "Cue aufnehmen" to "record cue 2.5", "Cuelist starten, beenden" to "go 2, release 2", "Kopieren, verschieben" to "copy cue 1 @ 5, move group 2 @ 7", "Makro starten" to "macro 1", "Master und Tempo" to "grand 80, bpm 128"),
    "Werte" to listOf("Befehlszeile" to "Ziffer tippen, Strg+K", "Fein regeln" to "Shift+Ziehen", "Genau eingeben" to "Klick auf die Zahl", "Zurück, wieder vor" to "Strg+Z, Strg+Y"),
    "Cuelists" to listOf("Go für die gewählte Liste" to "Leertaste", "Cues kopieren, ausschneiden" to "Strg+C, Strg+X", "Hinter dem gewählten einfügen" to "Strg+V"),
    "Tabellen" to listOf("Zellen wählen" to "Ziehen, Shift+Pfeile", "Für alle gewählten eingeben" to "Tippen, Enter", "Wert freigeben" to "Entf"),
    "Ansichten" to listOf("Wechseln" to "F1 – F12", "Leiste ein- und ausblenden" to "Strg+B"),
)

@Composable
fun KeysDialog(onClose: () -> Unit) {
    Modal(onClose, 760.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tastenkürzel und Befehle", color = Palette.TextHi, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            IconButton(Glyph.Close, "Schließen", onClose, filled = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            for (half in listOf(keys.take(2), keys.drop(2))) Column(Modifier.weight(1f)) {
                for ((title, list) in half) {
                    Text(title, color = Palette.TextLo, fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                    for ((what, key) in list) Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(what, color = Palette.TextHi, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        KeyCap(key)
                    }
                }
            }
        }
    }
}
