package archx.gui

import archx.gui.panel.parsePercent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PercentTest {
    @Test fun readsUsualInput() {
        assertEquals(0.5f, parsePercent("50"))
        assertEquals(0.5f, parsePercent(" 50 % "))
        assertEquals(0.125f, parsePercent("12,5"))
        assertEquals(1f, parsePercent("Full"))
    }

    @Test fun clampsAndRejects() {
        assertEquals(1f, parsePercent("300"))
        assertEquals(0f, parsePercent("-4"))
        for (bad in listOf("", "abc", "NaN", "%")) assertNull(parsePercent(bad), bad)
    }
}
