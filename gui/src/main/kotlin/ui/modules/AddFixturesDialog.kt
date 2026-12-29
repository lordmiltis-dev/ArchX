package archx.gui.ui.modules

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.AddRequest
import archx.gui.panel.DMX_SIZE
import archx.gui.panel.MAX_UNIVERSE
import archx.gui.panel.PatchResult
import archx.gui.panel.PatchService
import archx.gui.panel.planAddresses
import archx.gui.panel.slot
import archx.gui.ui.components.FieldBox
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.IconButton
import archx.gui.ui.components.Modal
import archx.gui.ui.components.PoolShape
import archx.gui.ui.components.SmallButton
import archx.gui.ui.components.Stepper
import archx.gui.ui.components.focusRing
import archx.gui.ui.components.hoverFill
import archx.gui.ui.theme.InnerShape
import archx.gui.ui.theme.Palette

/**
 * Neue Fixtures: links in Spalten Hersteller, Typ und Mode wählen, darunter Anzahl und Startwerte,
 * rechts die Belegung des Universe mit den Plätzen, die gleich vergeben werden.
 */
@Composable
fun AddFixturesDialog(ctx: ModuleContext, svc: PatchService, onClose: () -> Unit, report: (PatchResult) -> String?) {
    val makers = svc.types.map { it.maker }.distinct()
    var maker by remember { mutableStateOf(makers.first()) }
    val types = svc.types.filter { it.maker == maker }
    var typeId by remember { mutableStateOf(types.first().id) }
    val type = types.firstOrNull { it.id == typeId } ?: types.first()
    var modeName by remember { mutableStateOf("") }
    val mode = type.modes.firstOrNull { it.name == modeName } ?: type.modes.first()
    // solange niemand tippt, folgt der Name dem Typ
    var typedName by remember { mutableStateOf<String?>(null) }
    val name = typedName ?: "${type.name} #"

    val taken = ctx.fixtures.mapNotNull { it.slot() }
    val nextNumber = (ctx.fixtures.maxOfOrNull { ctx.number(it.patchId) } ?: 0) + 1
    var count by remember { mutableIntStateOf(1) }
    var number by remember { mutableIntStateOf(nextNumber) }
    var universe by remember { mutableIntStateOf(1) }
    var address by remember { mutableIntStateOf(1) }
    var gap by remember { mutableIntStateOf(0) }
    var autoAddress by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    val plan = planAddresses(taken, mode.attributes.size, count, universe, if (autoAddress) 1 else address, gap)
    val shownAddress = if (autoAddress) plan?.first()?.first ?: 1 else address

    fun create() {
        if (plan == null) return
        error = report(svc.add(AddRequest(type.id, mode.name, count, number, name, universe, if (autoAddress) 1 else address, gap)))
        if (error == null) onClose()
    }

    Modal(onClose, 860.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Neue Fixtures", color = Palette.TextHi, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            IconButton(Glyph.Close, "Schließen", onClose, filled = true)
        }
        Row(Modifier.padding(top = 14.dp).height(176.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choices("Hersteller", makers.map { it.ifBlank { "Ohne" } to null }, makers.indexOf(maker), Modifier.weight(1f)) { maker = makers[it] }
            Choices("Typ", types.map { it.name to null }, types.indexOf(type), Modifier.weight(1.2f)) { typeId = types[it].id }
            Choices("Mode", type.modes.map { it.name to "${it.attributes.size} Kanäle" }, type.modes.indexOf(mode), Modifier.weight(1.1f)) { modeName = type.modes[it].name }
            Column(Modifier.weight(1.4f).fillMaxHeight()) {
                Text("Kanäle", color = Palette.TextLo, fontSize = 12.sp, modifier = Modifier.padding(start = 10.dp, bottom = 6.dp))
                Column(Modifier.weight(1f).fillMaxWidth().clip(InnerShape).background(Palette.Inset).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    mode.attributes.forEachIndexed { i, a -> Row(Modifier.height(22.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", color = Palette.TextLo, fontSize = 12.sp, modifier = Modifier.width(26.dp))
                        Box(Modifier.size(7.dp).background(Palette.attribute(a), CircleShape))
                        Text(a, color = Palette.TextHi, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(start = 9.dp))
                    } }
                }
            }
        }
        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            Column(Modifier.width(310.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Name", color = Palette.TextMid, fontSize = 13.sp, modifier = Modifier.width(72.dp))
                    FieldBox(name, { typedName = it }, Modifier.weight(1f), label = "Name", onEnter = ::create, onEscape = onClose)
                }
                Stepper("Anzahl", count, 1..512, { count = it })
                Stepper("Ab Nummer", number, 1..99999, { number = it })
                Stepper("Universe", universe, 1..MAX_UNIVERSE, { universe = it })
                Stepper("Adresse", shownAddress, 1..DMX_SIZE, { address = it }, auto = autoAddress, onAuto = { address = shownAddress; autoAddress = it })
                Stepper("Lücke", gap, 0..511, { gap = it })
            }
            Column(Modifier.weight(1f)) {
                val here = taken.filter { it.universe == universe }
                val next = plan.orEmpty().filter { it.universe == universe }
                Row {
                    Text("Universe $universe", color = Palette.TextHi, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text("${here.sumOf { it.last - it.first + 1 }} von $DMX_SIZE belegt", color = Palette.TextLo, fontSize = 12.sp)
                }
                Canvas(
                    Modifier.padding(top = 8.dp).fillMaxWidth().aspectRatio(2f).semantics { contentDescription = "Belegung von Universe $universe" }.pointerInput(Unit) {
                        // Klick in die Belegung setzt die Startadresse
                        detectTapGestures { p -> val cell = size.width / 32f; address = ((p.y / cell).toInt() * 32 + (p.x / cell).toInt() + 1).coerceIn(1, DMX_SIZE); autoAddress = false }
                    },
                ) {
                    val cell = size.width / 32f
                    val state = IntArray(DMX_SIZE + 1)
                    here.forEach { s -> for (a in s.first..minOf(s.last, DMX_SIZE)) state[a] = 1 }
                    next.forEach { s -> for (a in s.first..minOf(s.last, DMX_SIZE)) state[a] = 2 }
                    for (a in 1..DMX_SIZE) drawRoundRect(
                        when (state[a]) { 2 -> Palette.Primary; 1 -> Palette.LineStrong; else -> Palette.Strip },
                        Offset(((a - 1) % 32) * cell + 1f, ((a - 1) / 32) * cell + 1f), Size(cell - 2f, cell - 2f), CornerRadius(cell * 0.18f),
                    )
                }
                val text = error ?: if (plan == null) "Dafür ist kein Platz mehr" else {
                    val a = plan.first(); val b = plan.last()
                    "$count × ${mode.attributes.size} Kanäle, Universe ${a.universe} Adresse ${a.first} bis " + (if (b.universe != a.universe) "Universe ${b.universe} Adresse " else "") + b.last
                }
                Text(text, color = if (error != null || plan == null) Palette.Danger else Palette.TextMid, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            SmallButton("Abbrechen", onClose)
            SmallButton(if (count == 1) "Fixture anlegen" else "$count Fixtures anlegen", ::create, active = true, enabled = plan != null && name.isNotBlank())
        }
    }
}

/** Eine Spalte der Bibliothek. */
@Composable
private fun Choices(title: String, items: List<Pair<String, String?>>, picked: Int, modifier: Modifier, onPick: (Int) -> Unit) {
    Column(modifier.fillMaxHeight()) {
        Text(title, color = Palette.TextLo, fontSize = 12.sp, modifier = Modifier.padding(start = 10.dp, bottom = 6.dp))
        Column(Modifier.weight(1f).fillMaxWidth().clip(InnerShape).background(Palette.Inset).verticalScroll(rememberScrollState()).padding(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            items.forEachIndexed { i, (text, note) ->
                val on = i == picked
                Row(
                    Modifier.fillMaxWidth().height(32.dp).focusRing(PoolShape).clip(PoolShape).hoverFill(if (on) Palette.Raised else Color.Transparent, if (on) Palette.Raised else Palette.Hover)
                        .semantics { selected = on }.clickable(role = Role.RadioButton) { onPick(i) }.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text, color = if (on) Palette.TextHi else Palette.TextMid, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (note != null) Text(note, color = Palette.TextLo, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}
