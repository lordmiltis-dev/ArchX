package archx.gui

import archx.gui.guilink.AttributeView
import archx.gui.guilink.FixtureView
import archx.gui.panel.*
import java.io.File
import java.nio.file.Files
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaybackTest {
    private val model = FaderPanelModel { _, _, _ -> }.apply {
        applyShowView((1..4).map { FixtureView(it, "F$it", 1, it * 10, listOf("Dimmer", "Red", "Pan").map { a -> AttributeView(a, 0f) }) })
    }
    private val groups = GroupStore()
    private val gm = GrandMaster(model) { groups.groups }
    private val prog = Programmer(model, gm)
    private val store = CueStore()
    private val engine = PlaybackEngine(store, prog).apply { tick(0) }

    private fun v(id: Int, a: String = "Dimmer") = model.valueOf(id, a)!!
    private fun near(want: Float, got: Float) = assertTrue(abs(want - got) < 0.01f, "erwartet $want, ist $got")
    private fun look(vararg p: Pair<Channel, Float>) = p.associate { it.first to Look(it.second) }

    /** Zwei Cues, der zweite ändert nur Rot. */
    private fun list(slot: Int = 1): Int {
        store.record(slot, look((1 to "Dimmer") to 1f))
        return store.record(slot, look((1 to "Red") to 0.8f)).first.id
    }

    @Test fun cuesFadeTrackAndRelease() {
        val id = list()
        engine.go(id); engine.tick(1000); near(0.5f, v(1))
        engine.tick(2000); near(1f, v(1))
        engine.go(id); engine.tick(3000); near(1f, v(1)); near(0.4f, v(1, "Red"))
        engine.tick(4000); near(0.8f, v(1, "Red"))
        engine.go(id); engine.tick(9000); near(0.8f, v(1, "Red"))
        engine.back(id); engine.tick(11000); near(0f, v(1, "Red")); near(1f, v(1))
        engine.release(id); engine.tick(11500); near(0.5f, v(1))
        engine.tick(12000); near(0f, v(1)); assertNull(engine.run(id))
    }

    @Test fun delayPauseAndAutoFollow() {
        val id = list()
        store.updateCue(id, store.byId(id)!!.cues[0].id) { it.copy(delay = 1f) }
        store.updateCue(id, store.byId(id)!!.cues[1].id) { it.copy(auto = 1f, fade = 0f) }
        engine.go(id); engine.tick(1000); near(0f, v(1))
        engine.tick(2000); near(0.5f, v(1))
        engine.pause(id); engine.tick(8000); near(0.5f, v(1))
        engine.go(id); engine.tick(9000); near(1f, v(1)); near(0f, v(1, "Red"))
        engine.tick(9900); assertEquals(1f, engine.run(id)!!.cue!!.number)
        engine.tick(10000); assertEquals(2f, engine.run(id)!!.cue!!.number); near(0.8f, v(1, "Red"))
    }

    @Test fun loopStartsOver() {
        val id = list()
        engine.go(id); engine.tick(2000); engine.go(id); engine.tick(4000)
        engine.go(id); assertEquals(2f, engine.run(id)!!.cue!!.number)
        store.update(id) { it.copy(loop = true) }
        engine.go(id); assertEquals(1f, engine.run(id)!!.cue!!.number)
    }

    @Test fun highestDimmerAndLatestColorWin() {
        val a = store.record(1, look((1 to "Dimmer") to 0.8f, (1 to "Red") to 0.2f)).first.id
        val b = store.record(2, look((1 to "Dimmer") to 0.4f, (1 to "Red") to 0.9f)).first.id
        engine.go(a); engine.go(b); engine.tick(2000)
        near(0.8f, v(1)); near(0.9f, v(1, "Red"))
        engine.setLevel(a, 0.25f); engine.tick(2100); near(0.4f, v(1))
        engine.release(b); engine.tick(3200); near(0.2f, v(1)); near(0.2f, v(1, "Red"))
    }

    @Test fun programmerWinsAndFallsBackToTheCue() {
        val id = list()
        prog.set(1, "Dimmer", 0.3f)
        engine.go(id); engine.tick(2000); near(0.3f, v(1))
        prog.clear(); near(1f, v(1))
        gm.changeLevel(0.5f); engine.tick(2100); near(0.5f, v(1)); near(1f, prog.level(1, "Dimmer"))
    }

    @Test fun deletingARunningListReleasesIt() {
        val id = list()
        engine.go(id); engine.tick(2000)
        store.remove(store.byId(id)!!); engine.tick(2100); engine.tick(3200); near(0f, v(1)); assertTrue(!engine.running)
    }

    @Test fun deskOverridesAStandingCue() {
        val id = list()
        engine.go(id); engine.tick(2000)
        model.onRemoteValueChanged(1, "Dimmer", 0.2f); engine.tick(2100); near(0.2f, v(1))
        engine.release(id); engine.tick(3200); near(0f, v(1))
    }

    @Test fun cueIsSentAgainAfterAReconnect() {
        engine.go(list()); engine.tick(2000)
        model.applyShowView(model.fixtures); near(0f, v(1))
        engine.tick(2100); near(1f, v(1))
    }

    @Test fun effectsMoveAroundTheValueAndGoIntoCues() {
        engine.changeBpm(60)
        prog.set(1, "Dimmer", 0.5f)
        prog.setFx(1, "Dimmer", Fx(Wave.SINE, 1f, 4f))
        engine.tick(1000); near(1f, v(1)); near(0.5f, prog.level(1, "Dimmer"))
        engine.tick(3000); near(0f, v(1))
        val id = store.record(1, prog.looks()).first.id
        prog.clear(); near(0f, v(1))
        engine.go(id); engine.tick(5000); near(1f, v(1))
        engine.release(id); engine.tick(6100); near(0f, v(1))
        prog.set(2, "Pan", 0.4f); prog.setFx(2, "Pan", Fx(Wave.SQUARE, 0.2f, 1f)); engine.tick(6200)
        prog.setFx(2, "Pan", null); near(0.4f, v(2, "Pan"))
        val undo = prog.clear(); near(0f, v(2, "Pan")); undo(); near(0.4f, v(2, "Pan"))
    }

    @Test fun templatesSpreadOverTheSelection() {
        FxTemplate.all.first { it.name == "Lauflicht" }.apply(prog, listOf(1, 2, 3, 4), 1f, 4f, 1f, false)
        engine.changeBpm(60)
        val lit = (0..3).map { engine.tick(it * 1000L + 100); (1..4).filter { id -> v(id) > 0.9f } }
        assertEquals(listOf(listOf(1), listOf(2), listOf(3), listOf(4)), lit)
        assertTrue(FxTemplate.all.map { it.name }.toSet().size == FxTemplate.all.size)
        for (w in Wave.entries) for (i in 0..200) assertTrue(w.at(i / 37.0 - 2) in -1f..1f, "$w")
    }

    @Test fun fanAndHighlight() {
        (1..3).forEach { prog.set(it, "Pan", 0.5f) }
        prog.fan(listOf(1, 2, 3), "Pan", 0.2f)
        near(0.3f, v(1, "Pan")); near(0.5f, v(2, "Pan")); near(0.7f, v(3, "Pan"))
        prog.set(1, "Dimmer", 0.2f)
        prog.highlight(setOf(1)); near(1f, v(1)); near(1f, v(1, "Red")); near(0.2f, prog.level(1, "Dimmer"))
        prog.set(1, "Dimmer", 0.6f); near(1f, v(1))
        prog.highlight(setOf(2)); near(0.6f, v(1)); near(0f, v(1, "Red")); near(1f, v(2))
        prog.highlight(emptySet()); near(0f, v(2))
    }

    @Test fun groupsRememberMissingFixtures() {
        val g = groups.save(linkedSetOf(1, 2))
        groups.retain(emptySet()); assertEquals(emptySet(), groups.at(g.slot)!!.ids)
        groups.retain(setOf(1, 2, 3)); assertEquals(setOf(1, 2), groups.at(g.slot)!!.ids)
    }

    private fun shows(dir: File, g: GroupStore = GroupStore(), p: PresetStore = PresetStore(), c: CueStore = CueStore()) = Triple(ShowStore(dir, g, p, c, PlaybackEngine(c, prog)), g, c)

    @Test fun showSurvivesARestart() {
        val dir = Files.createTempDirectory("archx-show").toFile()
        val (s, g, c) = shows(dir)
        g.groups += FixtureGroup("Front\tLinks | ü=:,", setOf(3, 1), 4)
        c.record(2, mapOf((1 to "Color Wheel") to Look(0.25f, Fx(Wave.RANDOM, 0.5f, 2f, 0.1f)), (2 to "Dimmer") to Look(1f)))
        c.update(c.lists[0].id) { it.copy(name = "Lied 1", loop = true, cues = it.cues.map { q -> q.copy(number = 1.5f, auto = 0.5f, delay = 3f) }) }
        s.save()
        val (s2, g2, c2) = shows(dir)
        assertEquals(s.encoded(), s2.encoded())
        assertEquals(g.groups.toList(), g2.groups.toList())
        assertEquals(c.lists[0].cues[0].copy(id = 0), c2.lists[0].cues[0].copy(id = 0))
        assertNull(s2.create("Zweite")); assertTrue(c2.lists.isEmpty())
        assertNotNull(s2.saveAs("zweite")); assertNotNull(s2.create("../x"))
        assertNull(s2.open(ShowStore.DEFAULT)); assertEquals("Lied 1", c2.lists.single().name)
        assertEquals(listOf(ShowStore.DEFAULT, "Zweite"), s2.names())
        dir.deleteRecursively()
    }

    @Test fun unreadableShowIsNeverOverwritten() {
        val dir = Files.createTempDirectory("archx-show").toFile()
        val f = File(dir, "${ShowStore.DEFAULT}.archx-gui").apply { writeText("archx-gui-show\t99\nneu") }
        val (s, _, _) = shows(dir)
        s.save()
        assertEquals("archx-gui-show\t99\nneu", f.readText())
        assertEquals("Neue Show", s.name)
        dir.deleteRecursively()
    }
}
