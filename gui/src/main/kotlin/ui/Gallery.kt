package archx.gui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.Hsv
import archx.gui.ui.components.ColorPicker
import archx.gui.ui.components.Knob
import archx.gui.ui.components.PadButton
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.Readout
import archx.gui.ui.components.SearchField
import archx.gui.ui.components.SmallButton
import archx.gui.ui.components.SplitPane
import archx.gui.ui.components.StatusChip
import archx.gui.ui.components.ToastHost
import archx.gui.ui.components.ToastState
import archx.gui.ui.components.VerticalFader
import archx.gui.ui.components.XYPad
import archx.gui.ui.theme.ArchXTheme
import archx.gui.ui.theme.Palette

/** Alle Bausteine einzeln, mit ihren Zuständen (`--gallery`). Zum Durchklicken und Reviewen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Gallery() = ArchXTheme {
    val toasts = remember { ToastState() }
    Box(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
            Text("Bausteine", color = Palette.TextHi, fontSize = 20.sp)

            Section("Fader & Anzeige") {
                var a by remember { mutableFloatStateOf(0.6f) }
                var b by remember { mutableFloatStateOf(0.2f) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Readout(a); VerticalFader("aktiv", a, true, 200.dp) { a = it }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Readout(b); VerticalFader("aus", b, false, 200.dp) { b = it }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) { Readout(0f, mixed = true) }
            }

            Section("Knob (Ziehen, Mausrad, Shift = fein, Doppelklick = Reset)") {
                var a by remember { mutableFloatStateOf(0.35f) }
                var b by remember { mutableFloatStateOf(0.7f) }
                Labeled("normal") { Knob("normal", a, { a = it }) }
                Labeled("gemischt") { Knob("gemischt", b, { b = it }, mixed = true) }
                Labeled("aus") { Knob("aus", 0.5f, {}, enabled = false) }
                Labeled("groß") { Knob("groß", a, { a = it }, size = 88.dp) }
            }

            Section("XY-Pad & Farbe") {
                var x by remember { mutableFloatStateOf(0.5f) }
                var y by remember { mutableFloatStateOf(0.5f) }
                var hsv by remember { mutableStateOf(Hsv(210f, 0.8f, 0.9f)) }
                XYPad("Pan/Tilt", x, y, { nx, ny -> x = nx; y = ny }, Modifier.size(200.dp))
                ColorPicker(hsv, { hsv = it }, Modifier.width(220.dp))
            }

            Section("Tasten") {
                var lit by remember { mutableStateOf(false) }
                var held by remember { mutableStateOf(false) }
                PadButton("Toggle", lit, { lit = !lit })
                PadButton("Flash\n(halten)", held, { held = true }, onRelease = { held = false })
                PadButton("Blau", true, {}, color = Palette.Brand)
                PadButton("aus", false, {}, enabled = false)
                SmallButton("Normal", {})
                SmallButton("Aktiv", {}, active = true)
                SmallButton("Gesperrt", {}, enabled = false)
            }

            Section("Status, Suche, Meldungen") {
                var q by remember { mutableStateOf("") }
                StatusChip("Verbunden", Palette.Ok)
                StatusChip("Getrennt", Palette.Accent)
                StatusChip("Demo", Palette.Warn)
                SearchField(q, { q = it }, Modifier.width(220.dp))
                SmallButton("Meldung", { toasts.show("Gruppe 1 gespeichert") })
                SmallButton("Fehler", { toasts.show("Fixture 99 gibt es nicht", error = true) })
            }

            Section("SplitPane (Trennlinie ziehen)") {
                var f by remember { mutableFloatStateOf(0.4f) }
                Box(Modifier.width(520.dp).height(180.dp)) {
                    SplitPane(true, f, { f = it }, {
                        PanelFrame("Links") { Text("erstes", color = Palette.TextLo, modifier = Modifier.padding(12.dp)) }
                    }, {
                        PanelFrame("Rechts") { Text("zweites", color = Palette.TextLo, modifier = Modifier.padding(12.dp)) }
                    })
                }
            }
        }
        ToastHost(toasts, Modifier.align(Alignment.BottomEnd).padding(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = Palette.TextMid, fontSize = 12.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
    }
}

@Composable
private fun Labeled(text: String, content: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        content()
        Text(text, color = Palette.TextLo, fontSize = 11.sp)
    }
}
