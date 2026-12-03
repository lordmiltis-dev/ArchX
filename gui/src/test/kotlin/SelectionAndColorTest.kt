package archx.gui

import archx.gui.panel.Hsv
import archx.gui.panel.Rgb
import archx.gui.panel.SelectionModel
import archx.gui.panel.hsvToRgb
import archx.gui.panel.rgbToHsv
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class SelectionAndColorTest {
    private val order = listOf(1, 2, 3, 4, 5, 6)

    @Test fun plainClickReplaces() {
        val s = SelectionModel()
        s.click(2, order, false, false)
        s.click(4, order, false, false)
        assertEquals(setOf(4), s.selected)
    }

    @Test fun ctrlToggles() {
        val s = SelectionModel()
        s.click(2, order, false, false)
        s.click(4, order, true, false)
        s.click(2, order, true, false)
        assertEquals(setOf(4), s.selected)
    }

    @Test fun shiftSelectsRangeFromAnchor() {
        val s = SelectionModel()
        s.click(2, order, false, false)
        s.click(5, order, false, true)
        assertEquals(setOf(2, 3, 4, 5), s.selected)
    }

    @Test fun retainDropsGoneIds() {
        val s = SelectionModel()
        s.replace(listOf(1, 2, 9))
        s.retain(setOf(1, 2))
        assertEquals(setOf(1, 2), s.selected)
    }

    @Test fun hsvRoundTrip() {
        for (c in listOf(Rgb(1f, 0f, 0f), Rgb(0.2f, 0.6f, 0.9f), Rgb(0.5f, 0.5f, 0.5f))) {
            val back = hsvToRgb(rgbToHsv(c))
            assertEquals(c.r, back.r, 0.001f); assertEquals(c.g, back.g, 0.001f); assertEquals(c.b, back.b, 0.001f)
        }
    }

    @Test fun pureGreenIsHue120() = assertEquals(Hsv(120f, 1f, 1f), rgbToHsv(Rgb(0f, 1f, 0f)))
}
