package archx.gui.ui.modules

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.SearchField
import archx.gui.ui.components.RightClickMenu
import archx.gui.ui.components.hoverFill
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import archx.gui.ui.components.clickWithModifiers
import archx.gui.ui.theme.Palette

@OptIn(ExperimentalLayoutApi::class)
object FixturesModule : PanelModule {
    override val id = "fixtures"
    override val title = "Fixtures"

    @Composable
    override fun Content(ctx: ModuleContext) {
        var query by remember { mutableStateOf("") }
        val shown = ctx.fixtures.filter {
            query.isBlank() || it.name.contains(query, true) || it.patchId.toString() == query.trim()
        }
        val order = shown.map { it.patchId }
        val sel = ctx.selection.selected

        PanelFrame(
            title,
            actions = {
                Text("${sel.size} / ${ctx.fixtures.size}", color = Palette.TextLo, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            },
        ) {
            RightClickMenu(Modifier.fillMaxSize(), entries = { selectionEntries(ctx, order) }) { Column(Modifier.fillMaxSize().padding(12.dp)) {
                SearchField(query, { query = it }, Modifier.fillMaxWidth(), "Suchen")
                Box(Modifier.height(12.dp))
                if (shown.isEmpty()) {
                    Text(if (ctx.fixtures.isEmpty()) "Keine Fixtures in der Show" else "Nichts gefunden", color = Palette.TextLo, fontSize = 12.sp)
                } else {
                    FlowRow(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (f in shown) {
                            val on = f.patchId in sel
                            val dim = ctx.values[f.patchId to "Dimmer"]
                            val shape = RoundedCornerShape(8.dp)
                            val inBank = f.patchId in ctx.bank.ids
                            RightClickMenu(
                                onOpen = { if (!on) ctx.selection.replace(listOf(f.patchId)) },
                                entries = { selectionEntries(ctx, order) },
                            ) {
                                Box(
                                    Modifier
                                        .width(132.dp)
                                        .clip(shape)
                                        .hoverFill(if (on) Palette.Select.copy(alpha = 0.20f) else Palette.Strip, if (on) Palette.Select.copy(alpha = 0.28f) else Palette.Hover)
                                        .semantics { role = Role.Button; selected = on; contentDescription = "${f.name}, ID ${f.patchId}" }
                                        .clickWithModifiers { ctrl, shift -> ctx.selection.click(f.patchId, order, ctrl, shift) },
                                ) {
                                    if (on) Box(Modifier.align(Alignment.CenterStart).width(3.dp).height(24.dp).clip(RoundedCornerShape(2.dp)).background(Palette.Select))
                                    Row(Modifier.padding(start = 12.dp, end = 10.dp, top = 9.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("${f.patchId}", Modifier.width(20.dp), color = if (on) Palette.TextHi else Palette.TextLo, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
                                        Column(Modifier.weight(1f)) {
                                            Text(f.name, color = Palette.TextHi, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("U${f.universe}.${f.address.toString().padStart(3, '0')}", color = Palette.TextLo, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                        }
                                        if (inBank) Box(Modifier.size(5.dp).clip(CircleShape).background(Palette.Brand))
                                    }
                                    if (dim != null) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(dim).height(2.dp).background(Palette.Accent))
                                }
                            }
                        }
                    }
                }
            } }
        }
    }
}
