@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package archx.gui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import archx.gui.ui.components.PadButton
import kotlin.test.Test
import kotlin.test.assertEquals

/** Eine Flash-Taste darf nie hängen bleiben: auf jedes Drücken folgt genau ein Loslassen. */
class PadButtonTest {
    private val log = ArrayList<String>()
    private var shown by mutableStateOf(true)
    private var enabled by mutableStateOf(true)

    private fun withPads(block: ImageComposeScene.() -> Unit) {
        val scene = ImageComposeScene(300, 300, Density(1f)) {
            Column {
                if (shown) PadButton("A", false, { log += "A+" }, onRelease = { log += "A-" }, enabled = enabled)
                PadButton("B", false, { log += "B+" }, onRelease = { log += "B-" })
            }
        }
        try { scene.frame(); scene.block() } finally { scene.close() }
    }

    private var time = 0L
    private fun ImageComposeScene.frame() = repeat(3) { time += 16_000_000; render(time) }
    private fun ImageComposeScene.key(k: Key, t: KeyEventType) { sendKeyEvent(KeyEvent(k, t)); frame() }
    private fun ImageComposeScene.tab() { key(Key.Tab, KeyEventType.KeyDown); key(Key.Tab, KeyEventType.KeyUp) }

    @Test fun mousePressAndRelease() = withPads {
        sendPointerEvent(PointerEventType.Press, Offset(20f, 20f)); frame()
        assertEquals(listOf("A+"), log)
        sendPointerEvent(PointerEventType.Release, Offset(20f, 20f)); frame()
        assertEquals(listOf("A+", "A-"), log)
    }

    @Test fun keyRepeatPressesOnce() = withPads {
        tab()
        repeat(3) { key(Key.Spacebar, KeyEventType.KeyDown) }
        assertEquals(listOf("A+"), log)
        key(Key.Spacebar, KeyEventType.KeyUp)
        assertEquals(listOf("A+", "A-"), log)
    }

    @Test fun losingFocusReleases() = withPads {
        tab()
        key(Key.Spacebar, KeyEventType.KeyDown)
        tab()
        assertEquals(listOf("A+", "A-"), log)
    }

    @Test fun disappearingReleases() = withPads {
        tab()
        key(Key.Spacebar, KeyEventType.KeyDown)
        shown = false
        frame()
        assertEquals(listOf("A+", "A-"), log)
    }

    @Test fun disablingWhileHeldReleases() = withPads {
        tab()
        key(Key.Spacebar, KeyEventType.KeyDown)
        enabled = false
        frame()
        assertEquals(listOf("A+", "A-"), log)
    }
}
