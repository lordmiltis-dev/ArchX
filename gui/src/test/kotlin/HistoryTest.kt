package archx.gui

import archx.gui.ui.DemoShow
import archx.gui.panel.*
import kotlin.test.*

/** Verlauf, Kopieren und Verschieben ohne Oberfläche. */
class HistoryTest {
    private val model = DemoShow.create {}.model
    private val groups = GroupStore()
    private val gm = GrandMaster(model) { groups.groups.toList() }
    private val presets = PresetStore()
    private val cues = CueStore()
    private val macros = MacroStore()
    private val stage = StageStore()
    private val programmer = Programmer(model, gm)
    private val morph = MorphPad(programmer, presets::resolve)
    private var t = 0L
    private val h = History(groups, presets, cues, macros, stage, morph, ControlHub(), programmer, gm, { model.fixtures.map { it.patchId }.toSet() }) { t }
    private fun step(f: () -> Unit) { t += 5000; f(); h.note() }
    private val dim = 1 to "Dimmer"
    private fun red(slot: Int) = mapOf((5 to "Red") to Look(1f, null, PresetRef(ParamGroup.COLOR, slot)))

    @Test fun stepsGoBackAndForth() {
        step { groups.save(setOf(1, 2), 3) }
        step { cues.record(1, mapOf(dim to Look(1f))) }
        val id = cues.lists.single().id
        step { programmer.set(1, "Dimmer", 0.5f) }
        assertEquals("Werte im Programmer", h.undo()); assertFalse(programmer.has(1, "Dimmer")); assertEquals(0f, model.valueOf(1, "Dimmer"))
        assertEquals("Cuelist „Cuelist 1“ angelegt", h.undo()); assertTrue(cues.lists.isEmpty())
        assertEquals("Gruppe „Gruppe 1“ angelegt", h.undo()); assertNull(h.undo())
        repeat(3) { assertNotNull(h.redo()) }; assertNull(h.redo())
        assertEquals(id, cues.lists.single().id); assertEquals(0.5f, model.valueOf(1, "Dimmer")); assertEquals(3, groups.groups.single().slot)
        h.undo(); step { stage.place(1, 0.5f, 0.5f) }; assertFalse(h.canRedo)
    }

    @Test fun oneDragIsOneStepButClearIsAnother() {
        for (i in 1..9) { t += 30; programmer.set(1, "Dimmer", i / 10f); h.note() }
        t += 30; programmer.clear(); h.note()
        assertEquals("Programmer geleert", h.undo()); assertEquals(0.9f, programmer.level(1, "Dimmer"))
        h.undo(); assertEquals(0, programmer.size); assertFalse(h.canUndo)
        // zwei verschiedene Regler kurz nacheinander sind zwei Schritte
        t += 30; programmer.set(1, "Dimmer", 1f); h.note(); t += 30; programmer.set(2, "Dimmer", 1f); h.note()
        h.undo(); assertTrue(programmer.has(1, "Dimmer")); assertFalse(programmer.has(2, "Dimmer"))
    }

    @Test fun driftingAndRunningCuesAreNoSteps() {
        step { morph.corners[0] = MorphCorner("a", mapOf(dim to Look(0f))); morph.corners[1] = MorphCorner("b", mapOf(dim to Look(1f))) }
        morph.drifting = true
        for (i in 1..20) { t += 100; morph.tick(i / 4.0); h.note() }
        assertEquals("Morph-Ecken", h.undo())
    }

    @Test fun renamedGroupKeepsItsMaster() {
        step { groups.save(setOf(1), 1) }
        val g = groups.groups.single()
        step { groups.rename(g, "Front"); gm.renamed(g.name, "Front") }
        gm.setGroupLevel("Front", 0.4f)
        h.undo(); assertEquals(0.4f, gm.groupLevel("Gruppe 1"))
    }

    @Test fun movedPresetKeepsItsCues() {
        val rot = presets.at(ParamGroup.COLOR, 3)!!; val blau = presets.at(ParamGroup.COLOR, 8)!!
        cues.record(1, red(3)); programmer.set(5, "Red", 1f, PresetRef(ParamGroup.COLOR, 3)); morph.corners[0] = MorphCorner("a", red(8))
        movePreset(ParamGroup.COLOR, 3, 8, presets, cues, programmer, morph)
        assertEquals(rot.name, presets.at(ParamGroup.COLOR, 8)!!.name); assertEquals(blau.name, presets.at(ParamGroup.COLOR, 3)!!.name)
        assertEquals(8, cues.lists.single().cues.single().looks.values.single().ref!!.slot)
        assertEquals(8, programmer.ref(5, "Red")!!.slot); assertEquals(3, morph.corners[0]!!.looks.values.single().ref!!.slot)
    }

    @Test fun copiesAreIndependent() {
        cues.record(1, mapOf(dim to Look(1f))); cues.copy(1, 2)
        val (a, b) = cues.lists.sortedBy { it.slot }
        assertEquals("Cuelist 1 Kopie", b.name); assertNotEquals(a.id, b.id); assertNotEquals(a.cues[0].id, b.cues[0].id)
        groups.save(setOf(1), 1); groups.copy(1, 2); groups.copy(1, 3)
        assertEquals(listOf("Gruppe 1", "Gruppe 1 Kopie", "Gruppe 1 Kopie 2"), groups.groups.map { it.name })
        macros.put(Macro(1, "Abend", listOf("go 1", "group 2 thru 4"), 1200)); macros.copy(1, 4); assertNull(macros.at(4)!!.at)
        assertEquals(2, macros.naming(Pool.LIST, setOf(1)).size); assertEquals(2, macros.naming(Pool.GROUP, setOf(3)).size); assertEquals(0, macros.naming(Pool.MACRO, setOf(1)).size)
    }

    @Test fun cuesFindFreeNumbers() {
        fun nums(vararg n: Float) = n.map { Cue(0, it, "", emptyMap()) }
        assertEquals(listOf(3f, 4f), freeNumbers(nums(1f, 2f), 2f, 2)); assertEquals(listOf(1.5f), freeNumbers(nums(1f, 2f), 1f, 1))
        assertEquals(listOf(1.1f, 1.2f), freeNumbers(nums(1f, 2f), 1f, 2)); assertNull(freeNumbers(nums(1f, 1.01f), 1f, 1)); assertEquals(listOf(1f), freeNumbers(emptyList(), 0f, 1))
        repeat(3) { cues.record(1, mapOf(dim to Look(it / 2f))) }; cues.record(2, mapOf(dim to Look(1f)))
        val a = cues.at(1)!!; val b = cues.at(2)!!
        assertEquals("Cue 1.5", cues.paste(CueClip(a.id, listOf(a.cues[2]), true), a.id, 1f)!!.single().name)
        assertEquals(listOf(1f, 1.5f, 2f), cues.at(1)!!.cues.map { it.number }); assertEquals(a.cues[2].id, cues.at(1)!!.cues[1].id)
        cues.paste(CueClip(a.id, cues.at(1)!!.cues.take(2), true), b.id, 1f)
        assertEquals(1, cues.at(1)!!.cues.size); assertEquals(listOf(1f, 2f, 3f), cues.at(2)!!.cues.map { it.number })
        assertNull(cues.paste(CueClip(b.id, b.cues, false), b.id, 0f, 2f)); assertEquals(3, cues.at(2)!!.cues.size)
    }
}
