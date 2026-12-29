@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package archx.gui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import archx.gui.panel.*
import kotlin.test.*

/** Rückgängig, Kopieren und Verschieben über die Oberfläche. */
class UndoUiTest : UiTest() {
    @Test fun poolsCopyMoveAndGoBack() = scene {
        cues.record(1, mapOf((1 to "Dimmer") to Look(1f))); wait(100)
        click("Kopieren"); click("Playback 1 Cuelist 1"); shot("copy-armed"); click("Playback 4 frei")
        assertEquals("Cuelist 1 Kopie", cues.at(4)?.name); shot("copy-done")
        click("Verschieben"); click("Playback 1 Cuelist 1"); click("Playback 4 Cuelist 1 Kopie")
        assertEquals("Cuelist 1", cues.at(4)?.name); assertEquals("Cuelist 1 Kopie", cues.at(1)?.name)
        key(Key.Z, ctrl = true); assertEquals("Cuelist 1", cues.at(1)?.name); shot("undo-toast")
        key(Key.Z, ctrl = true); assertNull(cues.at(4))
        key(Key.Y, ctrl = true); assertEquals("Cuelist 1 Kopie", cues.at(4)?.name)
        click("Schritt zurück"); assertNull(cues.at(4)); click("Schritt vor"); key(Key.Z, ctrl = true, shift = true)
        assertEquals("Cuelist 1", cues.at(4)?.name)
        click("Verschieben"); key(Key.Escape); click("Playback 2 frei"); assertNull(cues.at(2))
    }

    @Test fun toastTakesBackExactlyThatStep() = scene {
        cues.record(1, mapOf((1 to "Dimmer") to Look(1f))); wait(100)
        click("Kopieren"); click("Playback 1 Cuelist 1"); click("Playback 2 frei"); click("Rückgängig")
        assertNull(cues.at(2)); assertNotNull(cues.at(1))
        // kam danach etwas anderes, holt die Meldung nur ihr eigenes zurück
        click("Löschen"); click("Playback 1 Cuelist 1"); click("Befehlszeile"); type("1 full"); key(Key.Enter); click("Rückgängig")
        assertNotNull(cues.at(1)); assertEquals(100, dimmers(1)[0])
        key(Key.Z, ctrl = true); assertNull(cues.at(1)); key(Key.Z, ctrl = true); assertEquals(0, dimmers(1)[0]); key(Key.Z, ctrl = true); assertNotNull(cues.at(1))
    }

    @Test fun presetsMoveWithinTheirTab() = scene {
        click("Verschieben"); click("6 50 %"); click("11 100 %")
        assertTrue(has("11 50 %") && has("6 100 %")); shot("preset-moved")
        click("Befehlszeile"); key(Key.Z, ctrl = true); assertTrue(has("6 50 %"))
    }

    @Test fun faderAndClearGoBack() = scene {
        click("Befehlszeile"); type("1 thru 2 full"); key(Key.Enter); assertEquals(listOf(100, 100), dimmers(1, 2))
        key(Key.Z, ctrl = true); assertEquals(listOf(0, 0), dimmers(1, 2))
        key(Key.Y, ctrl = true); assertEquals(listOf(100, 100), dimmers(1, 2))
        type("undo"); key(Key.Enter); assertEquals(listOf(0, 0), dimmers(1, 2))
    }

    @Test fun cuesAreCopiedByKeyboard() {
        repeat(3) { cues.record(1, mapOf((1 to "Dimmer") to Look(it / 2f))) }; cues.record(2, emptyMap())
        scene(5) {
            val x = at("Nr").x
            click(Offset(x, at("Cue 1").y)); key(Key.C, ctrl = true)
            click(Offset(x, at("Cue 2").y)); key(Key.V, ctrl = true)
            assertEquals(listOf(1f, 2f, 2.5f, 3f), cues.at(1)!!.cues.map { it.number }); shot("cue-pasted")
            key(Key.Z, ctrl = true); assertEquals(3, cues.at(1)!!.cues.size)
            click(Offset(x, at("Cue 3").y)); key(Key.X, ctrl = true); click("Playback 2 Cuelist 2")
            click(Offset(x, at("Cue 1").y)); key(Key.V, ctrl = true)
            assertEquals(2, cues.at(1)!!.cues.size); assertEquals(2, cues.at(2)!!.cues.size)
            click("Befehlszeile"); type("move cue 1 @ 7"); key(Key.Enter); assertEquals(listOf(2f, 7f), cues.at(2)!!.cues.map { it.number })
            type("copy list 2 @ 5"); key(Key.Enter); assertEquals(2, cues.at(5)!!.cues.size)
        }
    }
}
