package archx.gui.ui

import archx.gui.panel.ColorIdeas
import archx.gui.panel.MorphCorner
import archx.gui.panel.Macro
import archx.gui.panel.MacroStore
import archx.gui.panel.PresetRef
import archx.gui.panel.ParamGroup
import androidx.compose.foundation.layout.size
import archx.gui.panel.CueStore
import archx.gui.panel.DemoPatchService
import archx.gui.panel.FaderPanelModel
import archx.gui.panel.FixtureGroup
import archx.gui.panel.Fx
import archx.gui.panel.GrandMaster
import archx.gui.panel.GroupStore
import archx.gui.panel.Look
import archx.gui.panel.PatchService
import archx.gui.panel.Wave

/** Lokale Show ohne Master, nur zum Ausprobieren der Oberfläche (`--demo`). */
object DemoShow {
    class Demo(val model: FaderPanelModel, val patch: PatchService)

    /** Ein paar Gruppen, damit Pool und Playback-Leiste nicht leer anfangen. */
    fun groups(model: FaderPanelModel) = GroupStore().apply {
        for ((name, ids) in model.fixtures.groupBy { it.name.substringBeforeLast(' ') }) groups += FixtureGroup(name, ids.mapTo(LinkedHashSet()) { it.patchId }, freeSlot())
        groups += FixtureGroup("Farbe", model.fixtures.filter { f -> f.attributes.any { it.name == "Red" } }.mapTo(LinkedHashSet()) { it.patchId }, freeSlot())
    }

    /** Drei Listen zum Ausprobieren: ein Ablauf mit Go, ein Chaser und ein Effekt. */
    fun cues(model: FaderPanelModel) = CueStore().apply {
        fun ids(attribute: String) = model.fixtures.filter { f -> f.attributes.any { it.name == attribute } }.map { it.patchId }
        val color = ids("Red")
        val plain = ids(GrandMaster.DIMMER) - color.toSet()
        fun dim(ids: List<Int>, v: Float) = ids.associate { (it to GrandMaster.DIMMER) to Look(v) }
        fun paint(ids: List<Int>, r: Float, g: Float, b: Float) = ids.flatMap { listOf((it to "Red") to Look(r), (it to "Green") to Look(g), (it to "Blue") to Look(b)) }.toMap()
        fun name(slot: Int, list: String, vararg cues: String) = at(slot)!!.let { l -> update(l.id) { it.copy(name = list, cues = it.cues.mapIndexed { i, c -> c.copy(name = cues.getOrElse(i) { c.name }) }) } }

        record(1, dim(plain, 0.3f) + dim(color, 0.4f) + paint(color, 1f, 0.7f, 0.4f))
        record(1, dim(plain, 0.9f) + dim(color, 1f))
        // Blau als Verweis: ändert man das Preset, ändert sich der Cue
        record(1, dim(plain, 0.1f) + color.flatMap { id -> listOf("Red" to 0f, "Green" to 0f, "Blue" to 1f).map { (a, v) -> (id to a) to Look(v, null, PresetRef(ParamGroup.COLOR, 8)) } })
        record(1, dim(plain + color, 0f))
        name(1, "Ablauf", "Einlass", "Auftritt", "Ballade", "Dunkel")
        color.forEachIndexed { i, id -> record(2, dim(color - id, 0.1f) + dim(listOf(id), 1f) + if (i == 0) paint(color, 1f, 0f, 0.6f) else emptyMap()) }
        at(2)?.let { l -> update(l.id) { it.copy(name = "Chaser", loop = true, cues = it.cues.map { c -> c.copy(fade = 0.3f, auto = 0.2f) }) } }
        record(3, plain.mapIndexed { i, id -> (id to GrandMaster.DIMMER) to Look(0.5f, Fx(Wave.SINE, 1f, 4f, -i / plain.size.toFloat())) }.toMap())
        name(3, "Welle")
    }

    fun macros() = MacroStore().apply {
        put(Macro(1, "Einlass", listOf("grand 100", "go 1")))
        put(Macro(2, "Party", listOf("bpm 128", "go 2", "go 3")))
        put(Macro(3, "Feierabend", listOf("release", "clear", "grand 100")))
    }

    /** Vier Looks für die Morph-Fläche. */
    fun corners(model: FaderPanelModel): List<MorphCorner> {
        val color = model.fixtures.filter { f -> f.attributes.any { it.name == "Red" } }.map { it.patchId }
        return listOf("Sonnenuntergang", "Ozean", "Nordlicht", "Neon").mapNotNull { n -> ColorIdeas.moods.firstOrNull { it.name == n } }.map { idea ->
            MorphCorner(idea.name, color.flatMapIndexed { i, id ->
                val c = ColorIdeas.pick(idea.colors, i, color.size, true, 0)
                listOf((id to GrandMaster.DIMMER) to Look(1f), (id to "Red") to Look(c.r), (id to "Green") to Look(c.g), (id to "Blue") to Look(c.b))
            }.toMap())
        }
    }

    fun create(onChanged: () -> Unit): Demo {
        val m = FaderPanelModel { _, _, _ -> }
        m.onChanged = onChanged
        val patch = DemoPatchService(m, DemoPatchService.demoEntries())
        m.setConnected(true)
        return Demo(m, patch)
    }
}
