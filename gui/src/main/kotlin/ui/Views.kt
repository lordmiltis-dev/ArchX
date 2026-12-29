package archx.gui.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.Macro
import archx.gui.panel.Programmer
import archx.gui.panel.Wave
import archx.gui.ui.components.ClickMenu
import archx.gui.ui.components.FieldBox
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.IconButton
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.Modal
import archx.gui.ui.components.WideButton
import archx.gui.ui.components.focusRing
import archx.gui.ui.components.hoverFill
import archx.gui.ui.modules.Modules
import archx.gui.ui.theme.InnerShape
import archx.gui.ui.theme.Palette

/** Feste Ansicht der Leiste links. Aufbau steht im Code, eigene Ansichten liegen im [WorkspaceStore]. */
class BuiltinView(val name: String, val glyph: Glyph, val layout: Layout)

object BuiltinViews {
    val all = listOf(
        BuiltinView(
            "Presets", Glyph.Group,
            Layout.Split(false, Layout.Split(true, Layout.Leaf("fixtures"), Layout.Leaf("groups"), 0.5f), Layout.Leaf("presets"), 0.52f),
        ),
        BuiltinView("Fader", Glyph.Sliders, Layout.Leaf("faders")),
        BuiltinView("Tabelle", Glyph.Table, Layout.Leaf("sheet")),
        BuiltinView("Programmer", Glyph.Palette, Layout.Split(true, Layout.Leaf("fixtures"), Layout.Leaf("programmer"), 0.42f)),
        BuiltinView("Effekte", Glyph.Wave, Layout.Split(true, Layout.Leaf("fixtures"), Layout.Leaf("effects"), 0.42f)),
        BuiltinView("Cuelists", Glyph.Cues, Layout.Split(true, Layout.Leaf("cuelists"), Layout.Leaf("cues"), 0.27f)),
        BuiltinView("Bühne", Glyph.Stage, Layout.Leaf("stage")),
        BuiltinView("Ideen", Glyph.Spark, Layout.Split(true, Layout.Leaf("stage"), Layout.Split(false, Layout.Leaf("ideas"), Layout.Leaf("morph"), 0.5f), 0.52f)),
        BuiltinView("Makros", Glyph.Macro, Layout.Split(true, Layout.Leaf("macros"), Layout.Leaf("control"), 0.5f)),
        BuiltinView("Patch", Glyph.Plug, Layout.Leaf("patch")),
    )

    /** Ausgangspunkte für eine neue eigene Ansicht. */
    val templates: List<WorkspaceDef> = listOf(
        WorkspaceDef("Ein Feld", Layout.Leaf("faders")),
        WorkspaceDef("Zwei Spalten", Layout.Split(true, Layout.Leaf("fixtures"), Layout.Leaf("programmer"), 0.5f)),
        WorkspaceDef("Fader mit Leiste", Layout.Split(false, Layout.Leaf("executors"), Layout.Leaf("faders"), 0.3f)),
    ) + all.filter { it.layout is Layout.Split }.map { WorkspaceDef(it.name, it.layout) } +
        WorkspaceDef("Fader und Flash", Layout.Split(true, Layout.Leaf("faders"), Layout.Split(false, Layout.Leaf("executors"), Layout.Leaf("master"), 0.5f), 0.72f))

    /**
     * Die Start-Workspaces älterer Versionen. Unverändert gespeicherte fallen beim Laden weg,
     * weil es dafür jetzt feste Ansichten gibt; alles Angepasste bleibt als eigene Ansicht erhalten.
     */
    val legacy: List<WorkspaceDef> = listOf(
        WorkspaceDef("Fader", Layout.Leaf("faders")),
        WorkspaceDef("Programmer", Layout.Split(true, Layout.Split(false, Layout.Leaf("fixtures"), Layout.Leaf("groups"), 0.62f), Layout.Leaf("programmer"), 0.46f)),
        WorkspaceDef("Playback", Layout.Split(false, Layout.Leaf("executors"), Layout.Leaf("faders"), 0.3f)),
        WorkspaceDef("Tabelle", Layout.Split(true, Layout.Leaf("sheet"), Layout.Leaf("programmer"), 0.62f)),
        WorkspaceDef("Master", Layout.Split(true, Layout.Leaf("master"), Layout.Split(false, Layout.Leaf("groups"), Layout.Leaf("executors")), 0.4f)),
        WorkspaceDef("Patch", Layout.Split(true, Layout.Leaf("patch"), Layout.Leaf("fixtures"), 0.55f)),
    )
}

/** Freier Name: hängt bei Bedarf eine Zahl an. */
fun uniqueName(wanted: String, taken: Collection<String>): String {
    val base = wanted.trim().ifBlank { "Ansicht" }
    if (base !in taken) return base
    var n = 2
    while ("$base $n" in taken) n++
    return "$base $n"
}

/** Kleine Skizze der Aufteilung. */
@Composable
fun LayoutThumb(layout: Layout, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val gap = 3.dp.toPx()
        fun draw(l: Layout, x: Float, y: Float, w: Float, h: Float) {
            when (l) {
                is Layout.Leaf -> drawRoundRect(Palette.LineStrong, Offset(x, y), Size(w, h), CornerRadius(3.dp.toPx()))
                is Layout.Split -> if (l.horizontal) {
                    val a = (w - gap) * l.fraction
                    draw(l.first, x, y, a, h); draw(l.second, x + a + gap, y, w - a - gap, h)
                } else {
                    val a = (h - gap) * l.fraction
                    draw(l.first, x, y, w, a); draw(l.second, x, y + a + gap, w, h - a - gap)
                }
            }
        }
        draw(layout, 0f, 0f, size.width, size.height)
    }
}

/** Name und Vorlage wählen, danach geht es direkt in den Bearbeitungsmodus. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewViewDialog(onClose: () -> Unit, onCreate: (name: String, layout: Layout) -> Unit) {
    var name by remember { mutableStateOf("") }
    var pick by remember { mutableIntStateOf(1) }
    fun create() { onCreate(name.ifBlank { BuiltinViews.templates[pick].name }, BuiltinViews.templates[pick].layout) }
    Modal(onClose, 460.dp) {
        Text("Neue Ansicht", color = Palette.TextHi, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        Text("Wähle einen Ausgangspunkt. Felder kannst du danach verschieben, teilen und tauschen.", color = Palette.TextLo, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(18.dp))
        Text("Name", color = Palette.TextHi, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        FieldBox(name, { name = it.take(24) }, Modifier.fillMaxWidth(), focusFirst = true, placeholder = BuiltinViews.templates[pick].name, onEnter = ::create, onEscape = onClose)
        Spacer(Modifier.height(18.dp))
        FlowRow(maxItemsInEachRow = 3, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BuiltinViews.templates.forEachIndexed { i, t ->
                val on = i == pick
                Column(
                    Modifier.weight(1f).focusRing(InnerShape).clip(InnerShape).hoverFill(if (on) Palette.Strip else Palette.Inset, Palette.Hover)
                        .border(1.dp, if (on) Palette.Primary else Color.Transparent, InnerShape)
                        .semantics { selected = on }.clickable(role = Role.RadioButton) { pick = i }.padding(12.dp),
                ) {
                    LayoutThumb(t.layout, Modifier.fillMaxWidth().height(54.dp))
                    Text(t.name, color = if (on) Palette.TextHi else Palette.TextMid, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 9.dp))
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        WideButton("Anlegen und einrichten", ::create, primary = true)
        Spacer(Modifier.height(8.dp))
        WideButton("Abbrechen", onClose)
    }
}

/** Alle eigenen Ansichten auf einen Blick: ordnen, umbenennen, kopieren, löschen. */
@Composable
fun ManageViewsDialog(
    items: List<WorkspaceDef>,
    onClose: () -> Unit,
    onOpen: (Int) -> Unit,
    onNew: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onDelete: (Int) -> Unit,
    menu: (Int) -> List<MenuEntry>,
) {
    Modal(onClose, 520.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Eigene Ansichten", color = Palette.TextHi, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Text("Die Reihenfolge gilt auch für die Leiste links und die F-Tasten.", color = Palette.TextLo, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
            IconButton(Glyph.Close, "Schließen", onClose, filled = true)
        }
        Spacer(Modifier.height(16.dp))
        if (items.isEmpty()) {
            Text("Noch keine. Lege eine an oder kopiere eine feste Ansicht per Rechtsklick in der Leiste links.", color = Palette.TextMid, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEachIndexed { i, d ->
                Row(
                    Modifier.fillMaxWidth().focusRing(InnerShape).clip(InnerShape).hoverFill(Palette.Inset, Palette.Strip).clickable { onOpen(i) }.padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LayoutThumb(d.layout, Modifier.size(56.dp, 36.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(d.name, color = Palette.TextHi, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(d.layout.moduleIds().distinct().mapNotNull { Modules.byId(it)?.title }.joinToString(", "), color = Palette.TextLo, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(Glyph.ArrowUp, "${d.name} nach oben", { onMove(i, -1) }, enabled = i > 0)
                    IconButton(Glyph.ArrowDown, "${d.name} nach unten", { onMove(i, 1) }, enabled = i < items.lastIndex)
                    IconButton(Glyph.Trash, "${d.name} löschen", { onDelete(i) })
                    ClickMenu({ menu(i) }) { open -> IconButton(Glyph.More, "Mehr zu ${d.name}", open) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        WideButton("Neue Ansicht", onNew, primary = true)
    }
}
