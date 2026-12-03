package archx.gui.ui.modules

import androidx.compose.runtime.Composable
import archx.gui.guilink.FixtureView
import archx.gui.panel.FaderPanelModel
import archx.gui.panel.FaderBank
import archx.gui.panel.GroupStore
import archx.gui.panel.MasterBoard
import archx.gui.panel.PatchService
import archx.gui.panel.SelectionModel
import archx.gui.ui.components.ToastState

/** Alles, was ein Modul braucht. [version] ändert sich bei jeder Änderung im Model, davon abhängig neu einlesen. */
class ModuleContext(
    val model: FaderPanelModel,
    val version: Int,
    val selection: SelectionModel,
    val groups: GroupStore,
    val bank: FaderBank,
    val toasts: ToastState,
    val master: MasterBoard,
    val patch: PatchService? = null,
) {
    val connected: Boolean = model.connected
    val fixtures: List<FixtureView> = model.fixtures

    /** Alle Werte als Map, einmal pro Version gelesen. */
    val values: Map<Pair<Int, String>, Float> =
        fixtures.flatMap { f -> f.attributes.map { (f.patchId to it.name) to (model.valueOf(f.patchId, it.name) ?: 0f) } }.toMap()
}

/**
 * Ein Fenster der Oberfläche. Neues Modul = Klasse schreiben und in [Modules.all] eintragen,
 * danach kann es in jedem Workspace-Layout benutzt werden.
 */
interface PanelModule {
    val id: String
    val title: String

    @Composable
    fun Content(ctx: ModuleContext)
}

object Modules {
    val all: List<PanelModule> = listOf(
        FixturesModule,
        FadersModule,
        MasterModule,
        ProgrammerModule,
        GroupsModule,
        ExecutorsModule,
        SheetModule,
        PatchModule,
    )

    fun byId(id: String): PanelModule? = all.firstOrNull { it.id == id }
}
