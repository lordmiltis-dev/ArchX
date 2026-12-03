package archx.gui.ui.modules

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import archx.gui.ui.components.hoverFill
import archx.gui.ui.components.rememberHover
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.Readout
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.RightClickMenu
import androidx.compose.foundation.layout.fillMaxSize
import archx.gui.ui.components.VerticalFader
import archx.gui.ui.theme.Palette

private const val ChromeHeight = 330

object FadersModule : PanelModule {
    override val id = "faders"
    override val title = "Fader"

    @Composable
    override fun Content(ctx: ModuleContext) {
        var onlySelected by remember { mutableStateOf(false) }
        val sel = ctx.selection.selected
        val bank = ctx.bank.ids
        val byId = ctx.fixtures.associateBy { it.patchId }
        // leere Fläche = alles zeigen, sonst nur was draufliegt
        val fixtures = when {
            onlySelected -> ctx.fixtures.filter { it.patchId in sel }
            bank.isNotEmpty() -> bank.mapNotNull { byId[it] }
            else -> ctx.fixtures
        }
        val panelMenu = {
            listOf(
                MenuEntry.Item(if (onlySelected) "Alle der Fläche zeigen" else "Nur Auswahl zeigen") { onlySelected = !onlySelected },
                MenuEntry.Item("Auswahl auf die Fläche legen", enabled = sel.isNotEmpty()) { ctx.bank.add(sel) },
                MenuEntry.Divider,
                MenuEntry.Item("Fläche leeren", danger = true, enabled = bank.isNotEmpty()) { ctx.bank.clear() },
            )
        }

        PanelFrame(title, actions = {
            val note = if (onlySelected) "Auswahl" else if (bank.isEmpty()) "alle" else "${bank.size} auf der Fläche"
            Text(note, color = Palette.TextLo, fontSize = 11.sp)
        }) {
          RightClickMenu(Modifier.fillMaxSize(), entries = panelMenu) {
            BoxWithConstraints(Modifier.fillMaxHeight()) {
                val faderHeight = (maxHeight - ChromeHeight.dp + 36.dp).coerceIn(70.dp, 520.dp)
                if (fixtures.isEmpty()) {
                    Text("Keine Fixtures", color = Palette.TextLo, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
                }
                val listState = rememberLazyListState()
                LazyRow(
                    Modifier.fillMaxHeight(),
                    state = listState,
                    contentPadding = PaddingValues(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(fixtures, key = { it.patchId }) { f ->
                        val on = f.patchId in sel
                        val shape = RoundedCornerShape(10.dp)
                        val (hoverSrc, over) = rememberHover()
                        RightClickMenu(entries = {
                            buildList {
                                add(MenuEntry.Title(f.name))
                                add(MenuEntry.Item(if (on) "Aus Auswahl nehmen" else "Auswählen") { ctx.selection.toggle(f.patchId) })
                                if (f.patchId in bank) add(MenuEntry.Item("Von Fläche nehmen") { ctx.bank.remove(listOf(f.patchId)) })
                                else add(MenuEntry.Item("Auf Fläche legen") { ctx.bank.add(listOf(f.patchId)) })
                                add(MenuEntry.Divider)
                                addAll(panelMenu())
                            }
                        }) {
                        // ist das Feld sehr niedrig, scrollt die Karte statt unten abgeschnitten zu werden
                        Column(
                            Modifier.heightIn(max = maxHeight - 28.dp).clip(shape).hoverFill(Palette.Strip, Palette.Hover).hoverable(hoverSrc)
                                .border(1.dp, if (on) Palette.Select else if (over) Palette.LineStrong else Palette.Line, shape)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 10.dp)) {
                                Text(f.name, color = Palette.TextHi, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "U${f.universe}  ${f.address.toString().padStart(3, '0')}",
                                    color = Palette.TextLo,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            Spacer(Modifier.fillMaxWidth().height(1.dp).background(Palette.Line))
                            Row(Modifier.padding(horizontal = 8.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                for (a in f.attributes) {
                                    val value = ctx.values[f.patchId to a.name] ?: 0f
                                    Column(Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Readout(value)
                                        Spacer(Modifier.height(10.dp))
                                        VerticalFader(
                                            label = "${f.name} ${a.name}",
                                            value = value,
                                            enabled = ctx.connected,
                                            height = faderHeight,
                                            onValueChange = { ctx.model.setValueFromUser(f.patchId, a.name, it) },
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            a.name,
                                            color = Palette.TextMid,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                        }
                    }
                }
                HorizontalScrollbar(
                    rememberScrollbarAdapter(listState),
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 14.dp, vertical = 3.dp).height(6.dp),
                    style = defaultScrollbarStyle().copy(
                        unhoverColor = Palette.Line, hoverColor = Palette.LineStrong, thickness = 6.dp,
                        shape = RoundedCornerShape(3.dp),
                    ),
                )
                // Kante rechts ausblenden, damit man sieht, dass es weitergeht
                if (listState.canScrollForward) {
                    Box(
                        Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(28.dp)
                            .background(Brush.horizontalGradient(listOf(Color.Transparent, Palette.Panel))),
                    )
                }
            }
          }
        }
    }
}
