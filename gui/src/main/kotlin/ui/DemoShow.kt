package archx.gui.ui

import archx.gui.panel.DemoPatchService
import archx.gui.panel.FaderPanelModel
import archx.gui.panel.PatchService

/** Lokale Show ohne Master, nur zum Ausprobieren der Oberfläche (`--demo`). */
object DemoShow {
    class Demo(val model: FaderPanelModel, val patch: PatchService)

    fun create(onChanged: () -> Unit): Demo {
        val m = FaderPanelModel { _, _, _ -> }
        m.onChanged = onChanged
        val patch = DemoPatchService(m, DemoPatchService.demoEntries())
        m.setConnected(true)
        return Demo(m, patch)
    }
}
