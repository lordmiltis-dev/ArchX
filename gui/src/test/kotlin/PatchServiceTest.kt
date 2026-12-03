package archx.gui

import archx.gui.panel.AddRequest
import archx.gui.panel.DemoPatchService
import archx.gui.panel.FaderPanelModel
import archx.gui.panel.FlagChange
import archx.gui.panel.PatchResult
import archx.gui.panel.Slot
import archx.gui.panel.nameFor
import archx.gui.panel.planAddresses
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PatchServiceTest {
    private fun setup(): Pair<FaderPanelModel, DemoPatchService> {
        val m = FaderPanelModel { _, _, _ -> }
        return m to DemoPatchService(m, DemoPatchService.demoEntries())
    }

    private fun req(count: Int, uni: Int = 1, adr: Int = 1, gap: Int = 0, nr: Int = 1, type: String = "par", mode: String = "4ch") =
        AddRequest(type, mode, count, nr, "Neu", uni, adr, gap)

    @Test fun planKeepsGapAndSkipsTaken() {
        val taken = listOf(Slot(1, 5, 8))
        assertEquals(listOf(Slot(1, 1, 2), Slot(1, 9, 10)), planAddresses(taken, 2, 2, 1, 1, 4))
    }

    @Test fun planRollsOverToNextUniverse() {
        val p = planAddresses(emptyList(), 100, 6, 1, 1, 0)!!
        assertEquals(Slot(1, 401, 500), p[4])
        assertEquals(Slot(2, 1, 100), p[5])
    }

    @Test fun planFailsWhenUniversesRunOut() {
        assertNull(planAddresses(emptyList(), 512, 3, 64, 1, 0))
    }

    @Test fun namePattern() {
        assertEquals("Spot 2", nameFor("Spot #", 1, 5))
        assertEquals("Spot 2", nameFor("Spot", 1, 3))
        assertEquals("Spot", nameFor("Spot", 0, 1))
    }

    @Test fun addPlacesAfterExistingAndKeepsNumbersFree() {
        val (m, s) = setup()
        assertIs<PatchResult.Ok>(s.add(req(2, nr = 5)))
        val f = m.fixtures
        assertEquals(14, f.size)
        // Demo belegt 1..42, die neuen kommen direkt dahinter und überspringen vergebene Nr.
        assertEquals(43, f[12].address)
        assertEquals(47, f[13].address)
        assertEquals(listOf(13, 14), f.takeLast(2).map { s.meta(it.patchId)!!.number })
    }

    @Test fun explicitAddressConflictIsRejected() {
        val (m, s) = setup()
        val r = s.setAddress(1, 1, 2)
        assertIs<PatchResult.Fail>(r)
        assertEquals(1, m.fixtures.first().address)
    }

    @Test fun addressBeyondUniverseIsRejected() {
        val (_, s) = setup()
        assertIs<PatchResult.Fail>(s.setAddress(10, 1, 510))
        assertIs<PatchResult.Fail>(s.setAddress(10, 0 + 65, 1))
    }

    @Test fun duplicateNumberIsRejected() {
        val (_, s) = setup()
        assertIs<PatchResult.Fail>(s.setNumber(1, 2))
        assertIs<PatchResult.Ok>(s.setNumber(1, 99))
    }

    @Test fun undoRestoresAndKeepsValues() {
        val (m, s) = setup()
        m.setValueFromUser(5, "Red", 0.7f)
        s.remove(listOf(1, 2))
        assertEquals(10, m.fixtures.size)
        assertTrue(s.canUndo)
        s.undo()
        assertEquals(12, m.fixtures.size)
        assertEquals(0.7f, m.valueOf(5, "Red"))
    }

    @Test fun modeChangeKeepsMatchingValuesAndChecksOverlap() {
        val (m, s) = setup()
        m.setValueFromUser(5, "Red", 0.4f)
        // 7ch braucht mehr Platz, direkt daneben liegt das nächste Par
        assertIs<PatchResult.Fail>(s.setMode(listOf(5), "7ch"))
        s.unpatch(listOf(6, 7, 8, 9, 10, 11, 12))
        assertIs<PatchResult.Ok>(s.setMode(listOf(5), "7ch"))
        assertEquals(7, m.fixtures.first { it.patchId == 5 }.attributes.size)
        assertEquals(0.4f, m.valueOf(5, "Red"))
    }

    @Test fun readdressAndUnpatch() {
        val (m, s) = setup()
        assertIs<PatchResult.Ok>(s.readdress(listOf(11, 12), 2, 10, 5))
        val spots = m.fixtures.filter { it.patchId in listOf(11, 12) }
        assertEquals(listOf(2 to 10, 2 to 21), spots.map { it.universe to it.address })
        s.unpatch(listOf(11))
        assertEquals(0 to 0, m.fixtures.first { it.patchId == 11 }.let { it.universe to it.address })
    }

    @Test fun duplicateAndFlags() {
        val (m, s) = setup()
        assertIs<PatchResult.Ok>(s.duplicate(listOf(11)))
        assertEquals(13, m.fixtures.size)
        assertEquals("Spot 1 Kopie", m.fixtures.last().name)
        s.setFlags(listOf(11), FlagChange(invertPan = true))
        assertTrue(s.meta(11)!!.invertPan)
    }
}
