@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package archx.gui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import archx.gui.panel.CueStore
import archx.gui.panel.Cuelist
import archx.gui.panel.Look
import archx.gui.panel.ShowStore
import archx.gui.ui.DemoShow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Cuelists, Effekte und gespeicherte Shows. */
class CuelistUiTest : UiTest() {
    @Test fun cuesAreRecordedAndPlayed() = scene(5) {
        click("Befehlszeile"); type("1 thru 4 full"); key(Key.Enter)
        click("Record"); click("Platz 1, frei")
        assertTrue(has("Playback 1 Cuelist 1"))
        click("Befehlszeile"); type("1 thru 4 @ 20"); key(Key.Enter); click("Cue aufnehmen")
        key(Key.Escape); click("Clear  4")
        wait(400)
        assertEquals(listOf(0, 0), dimmers(1, 4))
        click("Go Cuelist 1"); wait(800)
        assertTrue(dimmers(1)[0] in 20..80, "Blende steht bei ${dimmers(1)}")
        shot("cues-fading"); wait(2000)
        assertEquals(listOf(100, 100), dimmers(1, 4))
        key(Key.Spacebar); wait(2400)
        assertEquals(listOf(20, 20), dimmers(1, 4))
        click("Zurück Cuelist 1"); wait(2400)
        assertEquals(100, dimmers(1)[0])
        val m = nodes().first { label(it) == "Master Cuelist 1" }.boundsInRoot
        click(Offset(m.center.x, m.bottom - 3)); assertEquals(0, dimmers(1)[0])
        click(Offset(m.center.x, m.top + 3)); wait(100)
        click("Stopp Cuelist 1"); wait(1400)
        assertEquals(0, dimmers(1)[0])
    }

    @Test fun cueTimesAreEditedInTheTable() {
        lateinit var id: Cuelist
        cues.record(1, mapOf((1 to "Dimmer") to Look(1f))); cues.record(1, mapOf((1 to "Dimmer") to Look(0f)))
        scene(5) {
            id = cues.lists.single()
            val x = at("Fade").x
            drag(Offset(x, at("Cue 1").y), Offset(x, at("Cue 2").y))
            type("0,5"); key(Key.Enter)
            assertEquals(listOf(0.5f, 0.5f), cues.byId(id.id)!!.cues.map { it.fade })
            click("Cue 2"); type("Finale"); key(Key.Enter)
            assertTrue(has("Finale"))
            click(Offset(at("Nr").x, at("Finale").y)); type("1,5"); key(Key.Enter)
            assertEquals(listOf(1f, 1.5f), cues.byId(id.id)!!.cues.map { it.number })
            key(Key.Delete); assertEquals(1, cues.byId(id.id)!!.cues.size)
            click("Rückgängig"); assertEquals(2, cues.byId(id.id)!!.cues.size)
            click("Befehlszeile"); type("cue 1"); key(Key.Enter); wait(800)
            assertEquals(1f, value(1))
            click("Befehlszeile"); type("release"); key(Key.Enter); wait(1400)
            assertEquals(0f, value(1))
        }
    }

    @Test fun effectRunsOverTheSelection() = scene(4) {
        for (i in 1..4) click("$i Dimmer $i")
        click("2 Lauflicht")
        val seen = HashSet<Set<Int>>()
        repeat(24) { wait(100); seen += (1..4).filter { value(it) > 0.6f }.toSet() }
        assertTrue(setOf(1) in seen && setOf(4) in seen, "$seen")
        shot("effects")
        click("Effekt stoppen"); wait(200)
        assertEquals(listOf(50, 50, 50, 50), dimmers(1, 2, 3, 4))
    }

    @Test fun fanAndHighlightKeys() = scene {
        click("1 Dimmer"); click("6 50 %"); click("Fächern")
        val b = nodes().last { label(it) == "Dimmer" && it.boundsInRoot.height > 100 }.boundsInRoot
        val travel = b.height - 44
        val cap = Offset(b.center.x, b.top + 22 + travel * 0.5f)
        drag(cap, cap - Offset(0f, travel * 0.3f))
        val d = dimmers(1, 2, 3, 4)
        assertTrue(d[0] in 18..22 && d[1] in 38..42 && d[2] in 58..62 && d[3] in 78..82, "$d")
        click("Highlight"); assertEquals(listOf(100, 100, 100, 100), dimmers(1, 2, 3, 4))
        shot("fan")
        click("Highlight"); assertEquals(d, dimmers(1, 2, 3, 4))
    }

    @Test fun showIsSavedWhenTheWindowCloses() {
        val dir = java.nio.file.Files.createTempDirectory("archx-show").toFile()
        scene(5, dir) {
            click("Befehlszeile"); type("1 full"); key(Key.Enter); click("Record"); click("Platz 3, frei")
            click(ShowStore.DEFAULT); shot("show-dialog"); click("Speichern unter …"); shot("show-name")
            key(Key.Enter)
            assertTrue(has("${ShowStore.DEFAULT} Kopie"))
        }
        cues = CueStore()
        scene(5, dir) { assertEquals(3, cues.lists.single().slot); assertTrue(has("${ShowStore.DEFAULT} Kopie")) }
        dir.deleteRecursively()
    }

    @Test fun demoListsPlay() {
        val d = DemoShow.create {}
        cues = DemoShow.cues(d.model)
        scene(5) { click("Go Ablauf"); click("Go Chaser"); click("Go Welle"); wait(3000); shot("cues-demo"); assertTrue(value(5, "Red") > 0.5f) }
    }
}
