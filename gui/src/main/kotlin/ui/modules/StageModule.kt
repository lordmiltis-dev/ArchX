package archx.gui.ui.modules

import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.key
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.Cuelist
import archx.gui.panel.picture
import archx.gui.ui.components.EmptyState
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.PoolShape
import archx.gui.ui.components.RightClickMenu
import archx.gui.ui.components.SmallButton
import archx.gui.ui.components.clickWithModifiers
import archx.gui.ui.theme.Palette
import kotlin.math.roundToInt

/** Bilder aller Cues einer Liste, so wie sie nach der Blende aussehen. Nur neu gerechnet, wenn sich etwas daran ändert. */
@Composable
fun cuePictures(ctx: ModuleContext, list: Cuelist?): Map<Int, Map<Int, Color>> {
    val presets = ctx.presets.presets.toList()
    return remember(list, presets, ctx.fixtures) {
        list?.cues.orEmpty().associate { c -> c.id to picture(list!!.state(c), ctx.fixtures, ctx.presets::resolve).mapValues { lampColor(it.value) } }
    }
}

/** Reihenfolge der Lampen von links nach rechts, für schmale Vorschauen. */
fun fromLeft(ctx: ModuleContext, picture: Map<Int, Color>): List<Color> = picture.entries.sortedBy { ctx.spots[it.key]?.x ?: 0f }.map { it.value }

/** Die Bühne von oben mit dem Licht, das gerade brennt. Antippen oder Aufziehen wählt aus. */
object StageModule : PanelModule {
    override val id = "stage"
    override val title = "Bühne"

    @Composable
    override fun Content(ctx: ModuleContext) {
        var editing by remember { mutableStateOf(false) }
        val order = ctx.fixtures.map { it.patchId }
        PanelFrame(title, subtitle = if (editing) "Lampen an ihren Platz ziehen" else if (ctx.programmer.blind) "Vorschau, das Licht bleibt" else null, actions = {
            if (editing) SmallButton("In Reihen ordnen", {
                val old = ctx.stage.placed.toMap()
                ctx.stage.placed.clear()
                undoable(ctx, "Bühne neu geordnet") { ctx.stage.placed.putAll(old) }
            }, enabled = ctx.stage.placed.isNotEmpty())
            SmallButton(if (editing) "Fertig" else "Einrichten", { editing = !editing }, active = editing)
        }) {
            if (ctx.fixtures.isEmpty()) { EmptyState("Keine Fixtures in der Show", noFixturesHint(ctx), Glyph.Stage); return@PanelFrame }
            RightClickMenu(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, bottom = 10.dp), entries = { selectionEntries(ctx, order) }) { Plan(ctx, order, editing) }
        }
    }

    @Composable
    private fun Plan(ctx: ModuleContext, order: List<Int>, editing: Boolean) {
        val latest by rememberUpdatedState(ctx)
        var frame by remember { mutableStateOf<Rect?>(null) }
        BoxWithConstraints(Modifier.fillMaxSize().clip(PoolShape).background(Color(0xFF0A0B0C))) {
            val (w, h) = constraints.maxWidth.toFloat() to constraints.maxHeight.toFloat()
            Canvas(
                Modifier.fillMaxSize().pointerInput(w, h) {
                    var from = Offset.Zero
                    detectDragGestures(
                        onDragStart = { from = it; frame = Rect(it, it) },
                        onDragCancel = { frame = null },
                        onDragEnd = {
                            frame?.let { f -> latest.selection.add(latest.spots.filterValues { f.contains(Offset(it.x * w, it.y * h)) }.keys.sortedBy { order.indexOf(it) }) }
                            frame = null
                        },
                    ) { e, _ -> e.consume(); frame = Rect(minOf(from.x, e.position.x), minOf(from.y, e.position.y), maxOf(from.x, e.position.x), maxOf(from.y, e.position.y)) }
                },
            ) {
                for (i in 1..7) drawLine(Palette.Line, Offset(size.width * i / 8, 0f), Offset(size.width * i / 8, size.height))
                for (i in 1..4) drawLine(Palette.Line, Offset(0f, size.height * i / 5), Offset(size.width, size.height * i / 5))
                val reach = size.minDimension * 0.22f
                for (f in ctx.fixtures) {
                    val s = ctx.spots[f.patchId] ?: continue
                    val light = ctx.lights[f.patchId] ?: continue
                    val power = maxOf(light.r, light.g, light.b)
                    if (power <= 0.01f) continue
                    val c = lampColor(light)
                    val at = Offset(s.x * size.width, s.y * size.height)
                    fun level(a: String) = if (ctx.programmer.blind) ctx.programmer.level(f.patchId, a) else ctx.values[f.patchId to a] ?: 0.5f
                    // bewegte Lampen leuchten dorthin, wohin Pan und Tilt zeigen
                    val hit = if (ctx.has(f.patchId, "Pan") && ctx.has(f.patchId, "Tilt")) at + Offset((level("Pan") - 0.5f) * 3.2f * reach, (level("Tilt") - 0.5f) * 3.2f * reach) else at
                    if (hit != at) {
                        val d = hit - at
                        val side = Offset(-d.y, d.x) / d.getDistance().coerceAtLeast(1f) * reach * 0.35f
                        drawPath(Path().apply { moveTo(at.x, at.y); lineTo(hit.x + side.x, hit.y + side.y); lineTo(hit.x - side.x, hit.y - side.y); close() }, Brush.linearGradient(listOf(c.copy(alpha = 0.5f), c.copy(alpha = 0f)), at, hit), blendMode = BlendMode.Plus)
                    }
                    drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.25f + 0.5f * power), Color.Transparent), hit, reach), reach, hit, blendMode = BlendMode.Plus)
                }
                frame?.let { drawRect(Palette.Strip, it.topLeft, it.size); drawRect(Palette.Primary, it.topLeft, it.size, style = Stroke(1.dp.toPx())) }
            }
            for (f in ctx.fixtures) {
                val s = ctx.spots[f.patchId] ?: continue
                key(f.patchId) {
                val on = f.patchId in ctx.selection.selected
                Column(
                    Modifier.offset { IntOffset((s.x * w - 36.dp.toPx()).roundToInt(), (s.y * h - 15.dp.toPx()).roundToInt()) }.width(72.dp)
                        .semantics { role = Role.Button; selected = on; contentDescription = "Bühne ${f.name}" }
                        .then(
                            if (editing) Modifier.pointerInput(f.patchId, w, h) {
                                detectDragGestures { e, by ->
                                    e.consume()
                                    val now = latest.spots[f.patchId] ?: return@detectDragGestures
                                    // gewählte Lampen wandern gemeinsam
                                    val ids = if (f.patchId in latest.selection.selected) latest.selection.selected else setOf(f.patchId)
                                    val before = latest.stage.placed[f.patchId] ?: now
                                    for (id in ids) (latest.stage.placed[id] ?: latest.spots[id])?.let { p -> if (id != f.patchId) latest.stage.place(id, p.x + by.x / w, p.y + by.y / h) }
                                    latest.stage.place(f.patchId, before.x + by.x / w, before.y + by.y / h)
                                }
                            } else Modifier.clickWithModifiers { _, shift -> latest.selection.press(f.patchId, order, shift) },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(30.dp).background(lampColor(ctx.lights[f.patchId]), CircleShape).border(if (on) 2.dp else 1.dp, if (on) Color.White else Palette.LineStrong, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${ctx.number(f.patchId)}", color = if (lampColor(ctx.lights[f.patchId]).luminance() > 0.2f) Palette.Ink else Color.White, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(f.name, color = if (on) Color.White else Palette.TextMid, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
                }
            }
        }
    }
}
