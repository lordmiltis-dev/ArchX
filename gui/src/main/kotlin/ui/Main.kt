package archx.gui.ui

import archx.gui.panel.MacroStore
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import archx.gui.guilink.GuiCommand
import archx.gui.guilink.GuiLinkClient
import archx.gui.guilink.GuiLinkListener
import archx.gui.guilink.MasterEvent
import archx.gui.panel.CueStore
import archx.gui.panel.FaderPanelModel
import archx.gui.panel.GroupStore
import archx.gui.panel.ShowStore
import archx.gui.ui.modules.Modules
import archx.gui.ui.theme.ArchXTheme

/**
 * Aufruf z. B.: `./gradlew run --args="46100"` (Port des Masters bzw. von tools/fake_master.py).
 * Ohne Master: `--args="--demo"` (lokale Demo-Show) oder `--args="--gallery"` (alle Bausteine einzeln).
 */
fun main(args: Array<String>) = application {
    val gallery = "--gallery" in args
    val demo = "--demo" in args
    val port = args.firstNotNullOfOrNull { it.toIntOrNull() } ?: 46100
    var version by remember { mutableIntStateOf(0) }

    val (model, client, patch) = remember {
        if (demo || gallery) return@remember DemoShow.create { version++ }.let { Triple(it.model, null, it.patch) }
        lateinit var c: GuiLinkClient
        val m = FaderPanelModel { patch, attr, value -> c.sendCommand(GuiCommand.SetValue(patch, attr, value)) }
        m.onChanged = { version++ }
        c = GuiLinkClient(port, object : GuiLinkListener {
            override fun onConnected() = m.setConnected(true)
            override fun onDisconnected() = m.setConnected(false)
            override fun onEvent(event: MasterEvent) {
                when (event) {
                    is MasterEvent.ShowView -> m.applyShowView(event.fixtures)
                    is MasterEvent.ValueChanged -> m.onRemoteValueChanged(event.patchId, event.attribute, event.value)
                }
            }
        })
        Triple(m, c, null)
    }

    val store = remember { WorkspaceStore(WorkspaceStore.defaultFile(), Modules.all.map { it.id }.toSet(), "fixtures") }

    DisposableEffect(client) {
        client?.start()
        onDispose { client?.close() }
    }

    Window(
        onCloseRequest = ::exitApplication,
        title = "ArchX",
        state = rememberWindowState(size = DpSize(1200.dp, 760.dp)),
    ) {
        SideEffect { window.minimumSize = java.awt.Dimension(640, 480) }
        ArchXTheme {
            if (gallery) Gallery() else Workspace(
                model, version, store, patch, modeLabel = if (demo) "Demo" else null, groups = remember { if (demo) DemoShow.groups(model) else GroupStore() },
                cues = remember { if (demo) DemoShow.cues(model) else CueStore() },
                macros = remember { if (demo) DemoShow.macros() else MacroStore() }, corners = remember { if (demo) DemoShow.corners(model) else emptyList() }, showDir = ShowStore.defaultDir(demo),
            )
        }
    }
}
