package archx.gui

import archx.gui.guilink.AttributeView
import archx.gui.guilink.FixtureView
import archx.gui.panel.CommandParser
import archx.gui.panel.CommandResult
import archx.gui.panel.FaderPanelModel
import archx.gui.panel.FixtureGroup
import archx.gui.panel.GrandMaster
import archx.gui.panel.GroupStore
import archx.gui.panel.ParamGroup
import archx.gui.panel.Preset
import archx.gui.panel.PresetStore
import archx.gui.panel.Programmer
import archx.gui.panel.SelectionModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProgrammerTest {
    private val model = FaderPanelModel { _, _, _ -> }.apply {
        applyShowView((1..4).map { FixtureView(it, "F$it", 1, it * 10, listOf("Dimmer", "Red", "Green", "Blue").map { a -> AttributeView(a, 0.2f) }) })
        setConnected(true)
    }
    private val group = FixtureGroup("A", setOf(1, 2), 1)
    private val gm = GrandMaster(model) { listOf(group) }
    private val prog = Programmer(model, gm)
    private fun dim(id: Int) = model.valueOf(id, "Dimmer")!!

    @Test fun clearRestoresWhatWasThereAndCanBeUndone() {
        prog.set(1, "Dimmer", 0.5f); prog.set(1, "Dimmer", 0.9f); prog.set(2, "Red", 1f)
        assertEquals(setOf(1, 2), prog.fixtures)
        val undo = prog.clear()
        assertEquals(0.2f, dim(1)); assertEquals(0.2f, model.valueOf(2, "Red")); assertEquals(0, prog.size)
        undo()
        assertEquals(0.9f, dim(1)); assertEquals(2, prog.size)
    }

    @Test fun releaseTouchesOnlyWhatWasAsked() {
        prog.set(1, "Dimmer", 1f); prog.set(1, "Red", 1f)
        prog.release(listOf(1), listOf("Red"))
        assertEquals(1f, dim(1)); assertEquals(0.2f, model.valueOf(1, "Red")); assertFalse(prog.has(1, "Red"))
    }

    @Test fun dimmerIsStoredBeforeTheGrandMaster() {
        gm.changeLevel(0.5f)
        prog.set(1, "Dimmer", 0.8f)
        assertEquals(0.4f, dim(1), 0.001f); assertEquals(0.8f, prog.level(1, "Dimmer"), 0.001f)
        gm.changeBlackout(true); prog.set(1, "Dimmer", 1f)
        assertEquals(0f, dim(1))
    }

    @Test fun moveKeepsDifferencesAndSpreadCoversTheRange() {
        prog.set(1, "Dimmer", 0.3f)
        prog.move(listOf(1, 2), "Dimmer", 0.1f)
        assertEquals(0.4f, dim(1), 0.001f); assertEquals(0.3f, dim(2), 0.001f)
        prog.spread(listOf(3, 2, 1), "Dimmer", 0f, 1f)
        assertEquals(listOf(1f, 0.5f, 0f), listOf(dim(1), dim(2), dim(3)))
    }

    @Test fun flashGoesFullAndComesBack() {
        gm.setGroupLevel("A", 0.5f)
        gm.flash("A", true)
        assertEquals(1f, dim(1)); assertEquals(0.2f, dim(3))
        gm.flash("A", false)
        assertEquals(0.1f, dim(1), 0.001f); assertEquals(0.2f, prog.level(1, "Dimmer"), 0.001f)
        gm.setGroupLevel("A", 1f)
        assertEquals(0.2f, dim(1), 0.001f)
    }

    @Test fun flashStaysBehindTheBlackout() {
        gm.changeBlackout(true); gm.flash("A", true)
        assertEquals(0f, dim(1))
    }

    @Test fun recordingAPresetTakesOnlyItsGroup() {
        val store = PresetStore()
        assertNull(store.record(ParamGroup.COLOR, 20, model, prog))
        prog.set(1, "Red", 1f); prog.set(2, "Red", 0.5f); prog.set(1, "Dimmer", 1f)
        val p = store.record(ParamGroup.COLOR, 20, model, prog)!!
        store.put(p)
        assertEquals(mapOf("Red" to 1f), p.values)
        prog.clear()
        store.apply(p, listOf(1, 2, 3), prog)
        assertEquals(listOf(1f, 0.5f, 1f), (1..3).map { model.valueOf(it, "Red") })
        assertTrue(store.matches(p, listOf(1, 2, 3), model, prog)); assertFalse(store.matches(p, listOf(4), model, prog))
    }

    @Test fun putReturnsWhatItReplaced() {
        val store = PresetStore()
        val old = store.at(ParamGroup.COLOR, 3)
        assertEquals(old, store.put(Preset(ParamGroup.COLOR, 3, "Neu", mapOf("Red" to 0.3f))))
        assertEquals("Neu", store.at(ParamGroup.COLOR, 3)?.name)
    }

    @Test fun groupsKeepTheirSlot() {
        val g = GroupStore()
        g.save(setOf(1), 5); assertEquals(1, g.freeSlot())
        g.rename(g.at(5)!!, "Front"); g.save(setOf(2, 3), 5)
        assertEquals(FixtureGroup("Front", setOf(2, 3), 5), g.at(5))
    }

    @Test fun pressAddsAndStepWalksThroughTheSelection() {
        val s = SelectionModel(); val all = listOf(1, 2, 3, 4)
        s.press(3, all, false); s.press(1, all, false)
        assertEquals(listOf(3, 1), s.selected.toList()); assertEquals(1, s.last)
        val seen = List(3) { s.step(1, all); s.selected.toList() }
        assertEquals(listOf(listOf(3), listOf(1), listOf(3, 1)), seen)
    }

    private fun ok(text: String, now: Set<Int> = emptySet()) =
        assertIs<CommandResult.Ok>(CommandParser.parse(text, (1..4).toList(), now, mapOf(1 to setOf(1, 2), 2 to setOf(4)), setOf(3)))

    @Test fun commandLineKnowsGroupsAndShortcuts() {
        assertEquals(setOf(1, 2, 3), ok("group 1 + 3").selection)
        assertEquals(setOf(1, 2, 4), ok("group 1 thru 2").selection)
        assertEquals(setOf(3), ok(".").selection); assertEquals(setOf(1, 2, 3, 4), ok(".0").selection)
        assertEquals(emptySet(), ok("0", setOf(1)).selection); assertEquals(setOf(2, 3, 4), ok("/", setOf(1)).selection)
        assertEquals(listOf(4, 3, 2), ok("4 thru 2").selection!!.toList()); assertEquals(1f, ok("2 full").level)
    }

    @Test fun commandLineKnowsRelativeAndSpreadLevels() {
        assertEquals(-0.25f, ok("1 @ -25").delta)
        val r = ok("@ 0 thru 100", setOf(1, 2)); assertEquals(0f, r.level); assertEquals(1f, r.spreadTo)
        assertIs<CommandResult.Error>(CommandParser.parse("@ + 10", listOf(1), emptySet()))
        assertIs<CommandResult.Error>(CommandParser.parse("group 9", listOf(1), emptySet()))
    }
}
