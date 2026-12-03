package archx.gui

import archx.gui.panel.FaderBank
import kotlin.test.Test
import kotlin.test.assertEquals

class FaderBankTest {
    @Test fun addKeepsOrderAndSkipsDuplicates() {
        val b = FaderBank()
        b.add(listOf(5, 2)); b.add(listOf(2, 9))
        assertEquals(listOf(2, 5, 9), b.ids.toList())
    }

    @Test fun retainDropsUnknownIds() {
        val b = FaderBank()
        b.add(listOf(1, 2, 3)); b.retain(setOf(2))
        assertEquals(listOf(2), b.ids.toList())
    }
}
