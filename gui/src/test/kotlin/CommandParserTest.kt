package archx.gui

import archx.gui.panel.CommandParser
import archx.gui.panel.CommandResult
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class CommandParserTest {
    private val known = (1..10).toList()

    private fun ok(input: String, current: Set<Int> = emptySet()) =
        assertIs<CommandResult.Ok>(CommandParser.parse(input, known, current))

    @Test fun range() = assertEquals(setOf(1, 2, 3, 4, 5), ok("1 thru 5").selection)

    @Test fun rangeWithAddAndLevel() {
        val r = ok("1 thru 3 + 8 @ 50")
        assertEquals(setOf(1, 2, 3, 8), r.selection)
        assertEquals(0.5f, r.level)
    }

    @Test fun removeUsesCurrent() = assertEquals(setOf(1, 3), ok("- 2", setOf(1, 2, 3)).selection)

    @Test fun levelOnlyKeepsSelection() {
        val r = ok("@ full", setOf(4))
        assertNull(r.selection)
        assertEquals(1f, r.level)
    }

    @Test fun decimalComma() = assertEquals(0.125f, ok("all @ 12,5").level)

    @Test fun unknownFixture() { assertIs<CommandResult.Error>(CommandParser.parse("42", known, emptySet())) }
    @Test fun garbage() { assertIs<CommandResult.Error>(CommandParser.parse("1 # 2", known, emptySet())) }
    @Test fun levelWithoutSelection() { assertIs<CommandResult.Error>(CommandParser.parse("@ 50", known, emptySet())) }
    @Test fun levelOutOfRange() { assertIs<CommandResult.Error>(CommandParser.parse("all @ 150", known, emptySet())) }
    @Test fun clear() = assertEquals(emptySet(), ok("clear", setOf(1)).selection)
}
