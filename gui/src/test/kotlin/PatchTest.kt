package archx.gui

import archx.gui.guilink.AttributeView
import archx.gui.guilink.FixtureView
import archx.gui.panel.patchConflicts
import kotlin.test.Test
import kotlin.test.assertEquals

class PatchTest {
    private fun fx(id: Int, uni: Int, adr: Int, ch: Int) =
        FixtureView(id, "F$id", uni, adr, List(ch) { AttributeView("a$it", 0f) })

    @Test fun overlapIsFound() {
        assertEquals(setOf(1, 2), patchConflicts(listOf(fx(1, 1, 1, 4), fx(2, 1, 4, 4), fx(3, 1, 8, 1))))
    }

    @Test fun otherUniverseAndTouchingRangesAreFine() {
        assertEquals(emptySet(), patchConflicts(listOf(fx(1, 1, 1, 4), fx(2, 1, 5, 4), fx(3, 2, 1, 4))))
    }

    @Test fun longFixtureCoversLaterOnes() {
        assertEquals(setOf(1, 2, 3), patchConflicts(listOf(fx(1, 1, 1, 20), fx(2, 1, 5, 1), fx(3, 1, 10, 1))))
    }
}
