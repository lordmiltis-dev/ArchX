package archx.gui.ui.modules

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import archx.gui.ui.components.FormDialog
import archx.gui.ui.components.FormField
import archx.gui.ui.components.SmallButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.FixtureGroup
import archx.gui.ui.components.PadButton
import archx.gui.ui.components.PanelFrame
import archx.gui.ui.components.MenuEntry
import archx.gui.ui.components.RightClickMenu
import androidx.compose.foundation.layout.fillMaxSize
import archx.gui.ui.theme.Palette

/** Gruppen sind nur in der GUI, der Master kennt sie (noch) nicht. */
@OptIn(ExperimentalLayoutApi::class)
object GroupsModule : PanelModule {
    override val id = "groups"
    override val title = "Gruppen"

    @Composable
    override fun Content(ctx: ModuleContext) {
        val sel = ctx.selection.selected
        var renaming by remember { mutableStateOf<FixtureGroup?>(null) }
        PanelFrame(
            title,
            toolbar = {
                SmallButton("+ Gruppe", { ctx.groups.save(sel) }, enabled = sel.isNotEmpty())
                Text("${ctx.groups.groups.size}", color = Palette.TextLo, fontSize = 11.sp)
            },
        ) {
            RightClickMenu(Modifier.fillMaxSize(), entries = { selectionEntries(ctx, emptyList()).filter { it !is MenuEntry.Item || it.label.startsWith("Als Gruppe") } }) {
                Box(Modifier.fillMaxSize()) {
                    if (ctx.groups.groups.isEmpty()) {
                        Text("Auswahl treffen, dann + Gruppe", color = Palette.TextLo, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center))
                    }
                    FlowRow(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        for (g in ctx.groups.groups) {
                            RightClickMenu(entries = {
                                listOf(
                                    MenuEntry.Title(g.name),
                                    MenuEntry.Item("Auswählen") { ctx.selection.replace(g.ids.sorted()) },
                                    MenuEntry.Item("Auf Fader-Fläche legen") { ctx.bank.add(g.ids); ctx.toasts.show("${g.ids.size} auf der Fader-Fläche") },
                                    MenuEntry.Item("Umbenennen") { renaming = g },
                                    MenuEntry.Item("Mit Auswahl überschreiben") { ctx.groups.setIds(g, sel) },
                                    MenuEntry.Divider,
                                    MenuEntry.Item("Gruppe löschen", danger = true) { ctx.groups.remove(g) },
                                )
                            }) {
                                PadButton(
                                    label = "${g.name}\n${g.ids.size} Fix.",
                                    lit = g.ids.isNotEmpty() && g.ids == sel,
                                    onPress = { ctx.selection.replace(g.ids.sorted()) },
                                    color = Palette.Select,
                                )
                            }
                        }
                    }
                }
            }
        }
        renaming?.let { g ->
            FormDialog("Umbenennen", listOf(FormField("Name", g.name)), "Übernehmen", { renaming = null },
                onOk = { v -> ctx.groups.rename(g, v[0]).also { if (it == null) renaming = null } })
        }
    }
}

/** Flash-Tasten pro Gruppe: gedrückt halten = Dimmer 100 %, loslassen = alter Wert zurück. */
@OptIn(ExperimentalLayoutApi::class)
object ExecutorsModule : PanelModule {
    override val id = "executors"
    override val title = "Executor"

    @Composable
    override fun Content(ctx: ModuleContext) {
        var flashing by remember { mutableStateOf(emptySet<FixtureGroup>()) }
        val saved = remember { HashMap<Pair<Int, FixtureGroup>, Float>() }

        PanelFrame(title) {
            if (ctx.groups.groups.isEmpty()) {
                Box(Modifier.fillMaxSize()) { Text("Keine Gruppen", color = Palette.TextLo, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center)) }
            }
            FlowRow(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (g in ctx.groups.groups) {
                    PadButton(
                        label = "Flash\n${g.name}",
                        lit = g in flashing,
                        enabled = ctx.connected,
                        onPress = {
                            for (id in g.ids) {
                                val old = ctx.model.valueOf(id, "Dimmer") ?: continue
                                saved[id to g] = old
                                ctx.model.setValueFromUser(id, "Dimmer", 1f)
                            }
                            flashing = flashing + g
                        },
                        onRelease = {
                            for (id in g.ids) saved.remove(id to g)?.let { ctx.model.setValueFromUser(id, "Dimmer", it) }
                            flashing = flashing - g
                        },
                    )
                }
            }
        }
    }
}
