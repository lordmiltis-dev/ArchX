package archx.gui.ui.modules

import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.Action
import archx.gui.panel.ControlHub
import archx.gui.panel.ControlTarget
import archx.gui.panel.Fx
import archx.gui.panel.slot
import archx.gui.ui.components.ClickMenu
import archx.gui.ui.components.FormDialog
import archx.gui.ui.components.FormField
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.Hint
import archx.gui.ui.components.IconButton
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.SmallButton
import archx.gui.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pulte, Launchpads und Tablets anschließen: MIDI wird angelernt, OSC hat feste Adressen. */
object ControlModule : PanelModule {
    override val id = "control"
    override val title = "MIDI und OSC"

    @Composable
    override fun Content(ctx: ModuleContext) {
        val hub = ctx.control
        val scope = rememberCoroutineScope()
        var devices by remember { mutableStateOf<List<String>?>(null) }
        var asking by remember { mutableStateOf(false) }
        fun report(problem: String?) { if (problem != null) ctx.toasts.show(problem, error = true) }
        // die Suche fragt alle Geräte ab und kann hängen, deshalb nie im Zeichenfaden
        LaunchedEffect(Unit) { devices = withContext(Dispatchers.IO) { ControlHub.devices() } }
        val targets = buildList {
            for (a in listOf(Action.GRAND, Action.BLACKOUT, Action.TAP, Action.GO)) add(a.label to ControlTarget(a))
            for (l in ctx.cues.lists.sortedBy { it.slot }) for (a in listOf(Action.LIST_LEVEL, Action.LIST_GO, Action.LIST_BACK, Action.LIST_STOP)) add("${l.name}: ${a.label}" to ControlTarget(a, l.slot))
            for (g in ctx.groups.groups.sortedBy { it.slot }) for (a in listOf(Action.GROUP_LEVEL, Action.GROUP_FLASH)) add("${g.name}: ${a.label}" to ControlTarget(a, g.slot))
            for (m in ctx.macros.macros.sortedBy { it.slot }) add("Makro ${m.name}" to ControlTarget(Action.MACRO, m.slot))
        }
        PanelFrame(title, subtitle = hub.lastSeen?.let { "Zuletzt: $it" } ?: if (hub.midiName == null) "Zum Anlernen erst ein MIDI-Gerät wählen" else null) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ClickMenu({
                        listOf(MenuEntry.Title("MIDI-Eingang")) + devices.orEmpty().map { d -> MenuEntry.Item(d, checked = d == hub.midiName) { scope.launch { report(withContext(Dispatchers.IO) { hub.startMidi(d) }) } } } +
                            (if (devices.isNullOrEmpty()) listOf(MenuEntry.Item(if (devices == null) "Suche läuft" else "Kein Gerät gefunden", enabled = false) {}) else emptyList()) +
                            listOf(MenuEntry.Divider, MenuEntry.Item("Neu suchen") { devices = null; scope.launch { devices = withContext(Dispatchers.IO) { ControlHub.devices() } } }, MenuEntry.Item("Ausschalten", enabled = hub.midiName != null) { hub.stopMidi() })
                    }) { open -> SmallButton(hub.midiName?.let { "MIDI: $it" } ?: "MIDI ist aus", open, active = hub.midiName != null, activeColor = Palette.Ok) }
                    Hint(hub.oscPeer?.let { "Steuern dürfen dieser Rechner und $it" } ?: "Nur Programme auf diesem Rechner, andere Geräte per IP-Adresse") {
                        SmallButton(hub.oscPort?.let { "OSC: Port $it" } ?: "OSC ist aus", { if (hub.oscPort != null) hub.stopOsc() else asking = true }, active = hub.oscPort != null, activeColor = Palette.Ok)
                    }
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                    items(targets, key = { it.second.toString() }) { (name, t) ->
                        val keyOf = hub.map.entries.firstOrNull { it.value == t }?.key
                        val learning = hub.learning == t
                        Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(name, color = Palette.TextHi, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(t.osc, color = Palette.TextLo, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (keyOf != null && !learning) Text(keyOf.label, color = Palette.TextMid, fontSize = 12.sp, maxLines = 1)
                            SmallButton(if (learning) "Jetzt drücken" else if (keyOf != null) "Neu" else "Anlernen", { hub.learning = if (learning) null else t }, active = learning, enabled = hub.midiName != null || learning, activeColor = Palette.Warn)
                            if (keyOf != null) IconButton(Glyph.Close, "Zuordnung für $name lösen", { hub.map.remove(keyOf) })
                        }
                    }
                }
            }
        }
        if (asking) FormDialog("OSC einschalten", listOf(FormField("Port", "${ControlHub.DEFAULT_PORT}"), FormField("Gerät im Netz (IP)", "")), "Einschalten", { asking = false }, preview = { "Ohne IP-Adresse steuern nur Programme auf diesem Rechner." }, onOk = { v ->
            val port = v[0].trim().toIntOrNull()?.takeIf { it in 1024..65535 }
            if (port == null) "Port zwischen 1024 und 65535" else hub.startOsc(port, v[1].trim().ifEmpty { null }).also { if (it == null) asking = false }
        })
    }
}
