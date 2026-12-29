@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package archx.gui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import archx.gui.panel.*
import archx.gui.ui.DemoShow
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** FX im rechten Feld, Bühne, Farbideen, Morph, Makros, Blind und Steuerung von außen. */
class ShowToolsUiTest : UiTest() {
    private fun androidx.compose.ui.ImageComposeScene.command(line: String) { click("Befehlszeile"); type(line); key(Key.Enter); key(Key.Escape) }

    @Test fun effectsInTheRightPanel() = scene {
        click("1 Dimmer"); click("FX"); click("FX Lauflicht")
        val seen = HashSet<Set<Int>>()
        repeat(24) { wait(100); seen += (1..4).filter { value(it) > 0.6f }.toSet() }
        assertTrue(setOf(1) in seen && setOf(4) in seen, "$seen")
        shot("fx-panel")
        val size = nodes().first { label(it) == "FX Größe" }.boundsInRoot
        click(Offset(size.center.x, size.bottom - 3)); wait(500)
        assertEquals(listOf(50, 50, 50, 50), dimmers(1, 2, 3, 4))
        click("Stopp"); click("FX")
        assertTrue(has("Dimmer Voll"))
    }

    @Test fun fxPanelFollowsTheParameterGroup() = scene {
        click("2 LED Par"); click("FX"); click("Farbe", nth = nodes().filter { label(it) == "Farbe" }.lastIndex); wait(100)
        click("FX Regenbogen"); wait(900); shot("fx-color")
        val c = (5..8).map { listOf(value(it, "Red"), value(it, "Green"), value(it, "Blue")) }
        assertTrue(c.toSet().size == 4, "$c")
    }

    @Test fun stageSelectsAndArranges() {
        val dir = Files.createTempDirectory("archx-stage").toFile()
        scene(6, dir) {
            click("Bühne Dimmer 1"); command("@ full")
            assertEquals(100, dimmers(1)[0])
            click("Einrichten")
            val from = at("Bühne Dimmer 1"); drag(from, from + Offset(200f, 150f))
            val to = at("Bühne Dimmer 1"); assertTrue(to.x - from.x > 150 && to.y - from.y > 100, "$from $to")
            click("Fertig")
            val a = at("Bühne Dimmer 2"); val b = at("Bühne Dimmer 4")
            drag(a - Offset(60f, 50f), b + Offset(60f, 10f)); shot("stage-select")
            assertTrue(has("4 gewählt") || has("3 gewählt"))
        }
        scene(6, dir) { assertTrue(at("Bühne Dimmer 1").y - at("Bühne Dimmer 2").y > 100) }
        dir.deleteRecursively()
    }

    @Test fun colorIdeasAndMorph() = scene(7) {
        command("5 thru 8 @ full")
        for (i in 1..4) click("Bühne LED Par $i")
        click("Sonnenuntergang")
        assertTrue(value(5, "Red") > 0.9f && value(8, "Blue") > 0.6f)
        val first = value(8, "Blue"); click("Weiterdrehen"); assertTrue(value(8, "Blue") != first)
        click("Ecke Links oben"); click("Programmer merken")
        shot("morph-a"); click("Ozean"); click("Ecke Rechts oben"); shot("morph-b"); click("Programmer merken")
        shot("morph-c"); val pad = nodes().first { label(it) == "Morph-Fläche" }.boundsInRoot
        drag(pad.center, Offset(pad.left - 5, pad.top + 2)); val left = value(5, "Red")
        drag(pad.center, Offset(pad.right + 5, pad.top + 2)); val right = value(5, "Red")
        assertTrue(left > right + 0.3f, "$left $right")
        click(Offset(pad.center.x, pad.top + 4)); assertTrue(value(5, "Red") in right + 0.1f..left - 0.1f)
        shot("ideas")
    }

    @Test fun blindKeepsTheLight() = scene {
        click("1 Dimmer"); click("Blind"); click("11 100 %")
        assertEquals(listOf(0, 0), dimmers(1, 4)); assertTrue(has("Clear  4"))
        shot("blind"); click("Blind", nth = nodes().filter { label(it) == "Blind" }.lastIndex); wait(100)
        assertEquals(listOf(100, 100), dimmers(1, 4))
    }

    @Test fun macrosAndMidi() = scene(8) {
        click("Platz 1, frei"); shot("macro-dialog")
        key(Key.Tab); key(Key.Tab); type("1 thru 3 @ 40; grand 50"); key(Key.Enter)
        click("1 Makro 1"); assertEquals(listOf(20, 20, 0), dimmers(1, 3, 4))
        command("grand 100")
        control.learning = ControlTarget(Action.GRAND)
        val fader = MidiKey('c', 0, 7)
        control.offer(ControlEvent.Midi(fader, 0.2f)); wait(100)
        control.offer(ControlEvent.Midi(fader, 0.25f)); wait(100)
        assertEquals(10, dimmers(1)[0])
        control.offer(ControlEvent.Osc("/archx/cmd", listOf("4 @ full"))); control.offer(ControlEvent.Osc("/archx/grand", listOf(1f))); wait(100)
        assertEquals(100, dimmers(4)[0])
        shot("macros")
    }

    @Test fun remoteCannotRecordAndMacrosStop() {
        val macros = MacroStore().apply {
            put(Macro(1, "Kreis", listOf("macro 2", "grand 10")))
            put(Macro(2, "Zurück", listOf("macro 1", "grand 20")))
            put(Macro(3, "Flut", List(150) { "macro 4" }))
            put(Macro(4, "Klein", listOf("tap", "tap")))
        }
        scene(8, macros = macros) {
            fun osc(line: String) { control.offer(ControlEvent.Osc("/archx/cmd", listOf(line))); wait(100) }
            osc("1 @ 50"); assertEquals(50, dimmers(1)[0])
            osc("record cue"); osc(" REC  cue 4"); osc("clear")
            // Leerzeichen, die trim() kennt, ein regulärer Ausdruck aber nicht
            osc("\u00a0clear"); osc("\u2003record cue"); osc("clear\n"); osc("\u001fclear")
            assertTrue(cues.lists.isEmpty()); assertEquals(50, dimmers(1)[0])
            // der Fehler im inneren Makro hält auch das äußere an, Grand bleibt oben
            osc("macro 1"); osc("macro 3"); assertEquals(50, dimmers(1)[0])
            osc("group 1 thru 2147483647 @ 30"); assertEquals(30, dimmers(1)[0])
            osc("1 @ 70" + " ".repeat(300)); assertEquals(30, dimmers(1)[0])
        }
    }

    @Test fun changingAPresetChangesTheCue() {
        val d = DemoShow.create {}
        cues = DemoShow.cues(d.model)
        scene(5) {
            command("cue 3"); wait(2500)
            assertTrue(value(5, "Blue") > 0.9f); shot("cues-preview")
            key(Key.F1); frame(10); click("2 LED Par")
            click("Farbe", nth = nodes().filter { label(it) == "Farbe" }.lastIndex); wait(100)
            click("6 Grün"); click("Record"); click("8 Blau"); command("clear"); wait(200)
            assertTrue(value(5, "Green") > 0.9f && value(5, "Blue") < 0.1f)
            shot("preset-linked")
        }
    }
}
