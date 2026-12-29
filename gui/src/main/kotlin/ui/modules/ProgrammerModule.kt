package archx.gui.ui.modules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.Hsv
import archx.gui.panel.ParamGroup
import archx.gui.panel.Rgb
import archx.gui.panel.hsvToRgb
import archx.gui.panel.rgbToHsv
import archx.gui.ui.components.ColorPicker
import archx.gui.ui.components.EmptyState
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.XYPad
import archx.gui.ui.theme.Palette
import kotlin.math.abs

/** Farbe und Position auf einer Fläche. Einzelne Werte stehen in den Reglern rechts. */
object ProgrammerModule : PanelModule {
    override val id = "programmer"
    override val title = "Farbe & Position"

    @Composable
    override fun Content(ctx: ModuleContext) {
        val prog = ctx.programmer
        val sel = ctx.selection.selected.toList()
        val rgb = sel.filter { id -> listOf("Red", "Green", "Blue").all { ctx.has(id, it) } }
        val heads = sel.filter { ctx.has(it, "Pan") && ctx.has(it, "Tilt") }
        fun mean(ids: List<Int>, a: String) = ids.map { prog.level(it, a) }.average().toFloat()

        PanelFrame(title) {
            if (rgb.isEmpty() && heads.isEmpty()) {
                EmptyState(if (sel.isEmpty()) "Nichts ausgewählt" else "Keine Farbe, keine Position", if (sel.isEmpty()) "Wähle Fixtures mit Farbe oder Bewegung." else "Die gewählten Fixtures haben weder RGB noch Pan und Tilt.")
                return@PanelFrame
            }
            BoxWithConstraints(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                val side = maxWidth > maxHeight * 1.2f
                val both = rgb.isNotEmpty() && heads.isNotEmpty()
                val parts: List<@Composable (Modifier) -> Unit> = listOfNotNull(
                    if (rgb.isEmpty()) null else { m ->
                        var hsv by remember { mutableStateOf(Hsv(0f, 1f, 1f)) }
                        val now = Rgb(mean(rgb, "Red"), mean(rgb, "Green"), mean(rgb, "Blue"))
                        val mine = hsvToRgb(hsv)
                        val inSync = abs(mine.r - now.r) < 0.01f && abs(mine.g - now.g) < 0.01f && abs(mine.b - now.b) < 0.01f
                        Part("Farbe", rgb.size, m) { ratio ->
                            ColorPicker(if (inSync) hsv else rgbToHsv(now), enabled = ctx.connected, ratio = ratio, onChange = {
                                hsv = it
                                val c = hsvToRgb(it)
                                for (id in rgb) { prog.set(id, "Red", c.r); prog.set(id, "Green", c.g); prog.set(id, "Blue", c.b) }
                                ctx.console.param = ParamGroup.COLOR
                            })
                        }
                    },
                    if (heads.isEmpty()) null else { m ->
                        Part("Position", heads.size, m) { ratio ->
                            XYPad("Pan und Tilt", mean(heads, "Pan"), mean(heads, "Tilt"), enabled = ctx.connected, modifier = Modifier.fillMaxWidth().aspectRatio(ratio), onChange = { x, y ->
                                for (id in heads) { prog.set(id, "Pan", x); prog.set(id, "Tilt", y) }
                                ctx.console.param = ParamGroup.POSITION
                            })
                        }
                    },
                )
                if (side && both) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { parts.forEach { it(Modifier.weight(1f)) } }
                else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { parts.forEach { it(Modifier.weight(1f)) } }
            }
        }
    }

    /** [content] bekommt das Seitenverhältnis, mit dem es den Platz gerade füllt. */
    @Composable
    private fun Part(name: String, count: Int, modifier: Modifier, content: @Composable (Float) -> Unit) {
        Column(modifier) {
            Text("$name, $count ${if (count == 1) "Fixture" else "Fixtures"}", color = Palette.TextLo, fontSize = 12.sp, modifier = Modifier.padding(start = 2.dp, bottom = 7.dp))
            BoxWithConstraints(Modifier.weight(1f)) { content((maxWidth / (maxHeight - 40.dp).coerceAtLeast(60.dp)).coerceIn(0.4f, 8f)) }
        }
    }
}
