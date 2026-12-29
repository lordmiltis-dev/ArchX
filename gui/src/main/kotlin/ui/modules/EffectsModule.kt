package archx.gui.ui.modules

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.FxEditor
import archx.gui.panel.FxTemplate
import archx.gui.panel.ParamGroup
import archx.gui.panel.Wave
import archx.gui.ui.FxPreview
import archx.gui.ui.WaveIcon
import archx.gui.ui.beatLabel
import archx.gui.ui.components.EmptyState
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.PoolCell
import archx.gui.ui.components.PoolGrid
import archx.gui.ui.components.PoolTab
import archx.gui.ui.components.PoolTabs
import archx.gui.ui.components.Segmented
import archx.gui.ui.components.SmallButton
import archx.gui.ui.components.Stepper
import archx.gui.ui.components.ValueSlider
import archx.gui.ui.theme.Palette

private val beatChoices = FxEditor.beatSteps.reversed().map { it to beatLabel(it) }

/** Fertige Effekte für die Auswahl, groß. Dieselben Einstellungen stehen rechts unter FX. */
object EffectsModule : PanelModule {
    override val id = "effects"
    override val title = "Effekte"

    @Composable
    override fun Content(ctx: ModuleContext) {
        val c = ctx.console
        val fx = ctx.fx
        val sel = ctx.selection.selected.toList()
        val moving = ctx.programmer.moving(sel, c.param)
        val free = fx.template != null || moving.isEmpty()
        LaunchedEffect(sel, c.param) { fx.follow(sel, c.param) }
        fun start(t: FxTemplate) {
            when {
                sel.isEmpty() -> ctx.toasts.show("Wähle zuerst Fixtures")
                t.parts.none { p -> sel.any { ctx.has(it, p.attribute) } } -> ctx.toasts.show("${t.group.label} gibt es bei dieser Auswahl nicht", error = true)
                else -> fx.start(t, sel)
            }
        }
        PanelFrame(title, actions = { SmallButton("Effekt stoppen", { fx.stop(sel, c.param) }, enabled = moving.isNotEmpty()) }) {
            Column(Modifier.fillMaxSize()) {
                val templates = FxTemplate.of(c.param, ctx.fixtures.filter { it.patchId in ctx.selection.selected }.flatMapTo(LinkedHashSet()) { f -> f.attributes.map { it.name } })
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp)) {
                    if (templates.isEmpty()) EmptyState("Keine Effekte für ${c.param.label}", if (c.param == ParamGroup.BEAM) "Wähle Fixtures mit Beam-Werten." else null, Glyph.Wave)
                    else BoxWithConstraints(Modifier.fillMaxSize()) {
                        PoolGrid((maxWidth / 112.dp).toInt().coerceIn(2, 8)) {
                            items(templates.size) { i ->
                                val t = templates[i]
                                Box {
                                    PoolCell(i + 1, t.name, { start(t) }, lit = fx.template?.name == t.name && moving.isNotEmpty())
                                    WaveIcon(t, Palette.TextMid, Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp))
                                }
                            }
                        }
                    }
                }
                if (moving.isNotEmpty()) FxPreview(ctx, moving, Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 14.dp, vertical = 4.dp))
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ValueSlider("Größe", fx.size, { fx.change(sel, c.param, size = it) }, Modifier.fillMaxWidth())
                    ValueSlider("Versatz", fx.spread, { fx.change(sel, c.param, spread = it) }, Modifier.fillMaxWidth(), enabled = free)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        Text("Beats", color = Palette.TextMid, fontSize = 13.sp, modifier = Modifier.width(56.dp))
                        Segmented(beatChoices, fx.beats, { fx.change(sel, c.param, beats = it) })
                        SmallButton("Rückwärts", { fx.change(sel, c.param, backwards = !fx.backwards) }, active = fx.backwards, enabled = free)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Stepper("BPM", ctx.playback.bpm, 20..300, ctx.playback::changeBpm)
                        SmallButton("Tap", { ctx.playback.tap(System.currentTimeMillis()) })
                    }
                }
                PoolTabs(ParamGroup.entries.map { PoolTab(it, it.label, null, it.letter, color = Palette.group(it)) }, c.param, { c.param = it })
            }
        }
    }
}
