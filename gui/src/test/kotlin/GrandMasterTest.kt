package archx.gui

import archx.gui.guilink.AttributeView
import archx.gui.guilink.FixtureView
import archx.gui.panel.FaderPanelModel
import archx.gui.panel.FixtureGroup
import archx.gui.panel.GrandMaster
import archx.gui.panel.tapBpm
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GrandMasterTest {
    private fun setup(groups: List<FixtureGroup> = emptyList()): Pair<FaderPanelModel, GrandMaster> {
        val m = FaderPanelModel { _, _, _ -> }
        m.applyShowView(listOf(1, 2).map { FixtureView(it, "F$it", 1, it, listOf(AttributeView("Dimmer", 0f))) })
        m.setValueFromUser(1, "Dimmer", 0.8f)
        m.setValueFromUser(2, "Dimmer", 0.4f)
        return m to GrandMaster(m) { groups }
    }

    @Test fun scalesAndRestores() {
        val (m, gm) = setup()
        gm.changeLevel(0.5f)
        assertEquals(0.4f, m.valueOf(1, "Dimmer"))
        assertEquals(0.2f, m.valueOf(2, "Dimmer"))
        gm.changeLevel(1f)
        assertEquals(0.8f, m.valueOf(1, "Dimmer"))
        assertEquals(0.4f, m.valueOf(2, "Dimmer"))
    }

    @Test fun blackoutReturnsOldValues() {
        val (m, gm) = setup()
        gm.changeBlackout(true)
        assertEquals(0f, m.valueOf(1, "Dimmer"))
        assertEquals(0.8f, gm.shown(1))
        gm.changeBlackout(false)
        assertEquals(0.8f, m.valueOf(1, "Dimmer"))
    }

    @Test fun externalChangeBecomesNewBase() {
        val (m, gm) = setup()
        gm.changeLevel(0.5f)
        m.onRemoteValueChanged(1, "Dimmer", 0.3f)
        gm.changeLevel(1f)
        assertEquals(0.6f, m.valueOf(1, "Dimmer")!!, 0.0001f)
    }

    @Test fun groupMasterOnlyTouchesGroup() {
        val (m, gm) = setup(listOf(FixtureGroup("A", setOf(2))))
        gm.setGroupLevel("A", 0.5f)
        assertEquals(0.8f, m.valueOf(1, "Dimmer"))
        assertEquals(0.2f, m.valueOf(2, "Dimmer"))
    }

    @Test fun setBaseWhileScaled() {
        val (m, gm) = setup()
        gm.changeLevel(0.5f)
        gm.setBase(listOf(1, 2), 1f)
        assertEquals(0.5f, m.valueOf(1, "Dimmer"))
        gm.changeLevel(1f)
        assertEquals(1f, m.valueOf(2, "Dimmer"))
    }

    @Test fun tapTempo() {
        assertNull(tapBpm(listOf(0L)))
        assertEquals(120, tapBpm(listOf(0L, 500L, 1000L, 1500L)))
    }
}
