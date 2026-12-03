package archx.gui.ui.modules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.guilink.FixtureView
import archx.gui.panel.Hsv
import archx.gui.panel.Rgb
import archx.gui.panel.hsvToRgb
import archx.gui.panel.rgbToHsv
import archx.gui.ui.components.ColorPicker
import archx.gui.ui.components.Knob
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.Readout
import archx.gui.ui.components.XYPad
import archx.gui.ui.theme.Palette
import kotlin.math.abs

/** Zeigt die Werte der gewählten Fixtures. Unterschiedliche Werte werden gemittelt und als "gemischt" markiert. */
@OptIn(ExperimentalLayoutApi::class)
object ProgrammerModule : PanelModule {
    override val id = "programmer"
    override val title = "Programmer"

    private class AttrState(val name: String, val targets: List<FixtureView>, val mean: Float, val mixed: Boolean)

    @Composable
    override fun Content(ctx: ModuleContext) {
        val sel = ctx.selection.selected
        val chosen = ctx.fixtures.filter { it.patchId in sel }

        val names = LinkedHashSet<String>()
        chosen.forEach { f -> f.attributes.forEach { names += it.name } }
        val attrs = names.associateWith { n ->
            val t = chosen.filter { f -> f.attributes.any { it.name == n } }
            val v = t.map { ctx.values[it.patchId to n] ?: 0f }
            AttrState(n, t, v.average().toFloat(), (v.max() - v.min()) > 0.005f)
        }

        fun set(a: AttrState, value: Float) = a.targets.forEach { ctx.model.setValueFromUser(it.patchId, a.name, value) }

        PanelFrame(title, actions = {
            Text(if (chosen.isEmpty()) "nichts gewählt" else "${chosen.size} gewählt", color = Palette.TextLo, fontSize = 11.sp)
        }) {
            if (chosen.isEmpty()) {
                Text("Leer", color = Palette.TextLo, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
                return@PanelFrame
            }
            val rgb = listOf("Red", "Green", "Blue").map { attrs[it] }
            val hasColor = rgb.all { it != null }
            val hasPanTilt = attrs["Pan"] != null && attrs["Tilt"] != null
            val special = buildSet {
                if (hasColor) addAll(listOf("Red", "Green", "Blue"))
                if (hasPanTilt) addAll(listOf("Pan", "Tilt"))
            }

            Row(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                if (hasColor) {
                    var hsv by remember { mutableStateOf(Hsv(0f, 1f, 1f)) }
                    val mean = Rgb(rgb[0]!!.mean, rgb[1]!!.mean, rgb[2]!!.mean)
                    val mine = hsvToRgb(hsv)
                    val inSync = abs(mine.r - mean.r) < 0.01f && abs(mine.g - mean.g) < 0.01f && abs(mine.b - mean.b) < 0.01f
                    val shown = if (inSync) hsv else rgbToHsv(mean)
                    Column(Modifier.width(210.dp)) {
                        Text("Farbe", color = Palette.TextMid, fontSize = 11.sp)
                        Spacer(Modifier.height(8.dp))
                        ColorPicker(shown, enabled = ctx.connected, onChange = {
                            hsv = it
                            val c = hsvToRgb(it)
                            set(rgb[0]!!, c.r)
                            set(rgb[1]!!, c.g)
                            set(rgb[2]!!, c.b)
                        })
                    }
                }
                if (hasPanTilt) {
                    val pan = attrs["Pan"]!!
                    val tilt = attrs["Tilt"]!!
                    Column(Modifier.width(190.dp)) {
                        Text("Pan / Tilt", color = Palette.TextMid, fontSize = 11.sp)
                        Spacer(Modifier.height(8.dp))
                        XYPad(
                            "Pan und Tilt",
                            x = pan.mean,
                            y = tilt.mean,
                            enabled = ctx.connected,
                            modifier = Modifier.size(190.dp),
                            onChange = { x, y -> set(pan, x); set(tilt, y) },
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Readout(pan.mean, mixed = pan.mixed)
                            Readout(tilt.mean, mixed = tilt.mixed)
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    for ((n, a) in attrs) {
                        if (n in special) continue
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp)) {
                            Knob(
                                label = n,
                                value = a.mean,
                                mixed = a.mixed,
                                enabled = ctx.connected,
                                default = 0f,
                                onValueChange = { set(a, it) },
                            )
                            Spacer(Modifier.height(6.dp))
                            Readout(a.mean, mixed = a.mixed)
                            Spacer(Modifier.height(4.dp))
                            Text(n, color = Palette.TextMid, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
                Box(Modifier.width(1.dp))
            }
        }
    }
}
