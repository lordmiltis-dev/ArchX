@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package archx.gui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import archx.gui.panel.ControlHub
import archx.gui.panel.CueStore
import archx.gui.panel.MacroStore
import archx.gui.ui.DemoShow
import archx.gui.ui.Workspace
import archx.gui.ui.WorkspaceStore
import archx.gui.ui.modules.Modules
import java.io.File
import kotlin.math.roundToInt
import org.jetbrains.skia.EncodedImageFormat

/** Bedienung mit simulierter Maus und Tastatur. Ziele werden über ihre Beschriftung gefunden, nicht über feste Koordinaten. */
abstract class UiTest {
    protected lateinit var demo: DemoShow.Demo
    protected var time = 0L
    protected val outDir = System.getenv("ARCHX_RENDER_DIR")?.let { File(it).apply { mkdirs() } }

    protected fun ImageComposeScene.frame(n: Int = 3) { repeat(n) { time += 16_000_000; render(time) } }

    protected fun ImageComposeScene.shot(name: String) {
        frame(20)
        outDir?.let { File(it, "$name.png").writeBytes(render(time).encodeToData(EncodedImageFormat.PNG)!!.bytes) }
    }

    protected fun ImageComposeScene.key(k: Key, ctrl: Boolean = false, shift: Boolean = false, alt: Boolean = false) {
        for (t in listOf(KeyEventType.KeyDown, KeyEventType.KeyUp)) { sendKeyEvent(KeyEvent(k, t, isCtrlPressed = ctrl, isShiftPressed = shift, isAltPressed = alt)); frame() }
    }

    // Label und Co. brauchen einen Bildschirm, den es in der CI nicht gibt
    private val source = object : java.awt.Component() {}

    protected fun ImageComposeScene.type(text: String) {
        for (c in text) {
            val native = java.awt.event.KeyEvent(source, java.awt.event.KeyEvent.KEY_TYPED, 0L, 0, java.awt.event.KeyEvent.VK_UNDEFINED, c)
            sendKeyEvent(KeyEvent(Key.Unknown, KeyEventType.Unknown, codePoint = c.code, nativeEvent = native)); frame()
        }
    }

    protected fun ImageComposeScene.nodes(): List<SemanticsNode> {
        fun walk(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::walk)
        return semanticsOwners.flatMap { walk(it.unmergedRootSemanticsNode) }
    }

    protected fun label(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() ?: n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text

    /** Mitte des [nth]-ten Elements mit genau dieser Beschriftung. */
    protected fun ImageComposeScene.at(text: String, nth: Int = 0): Offset =
        nodes().filter { label(it) == text }.getOrNull(nth)?.boundsInRoot?.center ?: error("„$text“ ist nicht da: ${nodes().mapNotNull(::label).distinct()}")

    protected fun ImageComposeScene.has(text: String) = nodes().any { label(it) == text }

    protected fun ImageComposeScene.drag(from: Offset, to: Offset, shift: Boolean = false) {
        val mods = PointerKeyboardModifiers(isShiftPressed = shift)
        val held = PointerButtons(isPrimaryPressed = true)
        sendPointerEvent(PointerEventType.Move, from, keyboardModifiers = mods); frame()
        sendPointerEvent(PointerEventType.Press, from, timeMillis = time / 1_000_000, buttons = held, keyboardModifiers = mods, button = PointerButton.Primary); frame()
        if (from != to) for (i in 1..10) { sendPointerEvent(PointerEventType.Move, from + (to - from) * (i / 10f), timeMillis = time / 1_000_000, buttons = held, keyboardModifiers = mods); frame() }
        sendPointerEvent(PointerEventType.Release, to, timeMillis = time / 1_000_000, buttons = PointerButtons(), keyboardModifiers = mods, button = PointerButton.Primary); frame()
        // weit genug auseinander, dass zwei Klicks kein Doppelklick sind
        time += 450_000_000; frame(2)
    }

    protected fun ImageComposeScene.click(p: Offset, shift: Boolean = false) = drag(p, p, shift)
    protected fun ImageComposeScene.click(text: String, nth: Int = 0, shift: Boolean = false) = click(at(text, nth), shift)

    protected fun value(id: Int, attribute: String = "Dimmer") = demo.model.valueOf(id, attribute) ?: error("$id hat kein $attribute")
    protected fun dimmers(vararg ids: Int) = ids.map { (value(it) * 100).roundToInt() }

    protected var cues = CueStore()

    protected var control = ControlHub()

    protected fun scene(view: Int = 0, showDir: File? = null, macros: MacroStore = MacroStore(), test: ImageComposeScene.() -> Unit) {
        val store = WorkspaceStore(null, Modules.all.map { it.id }.toSet(), "fixtures")
        val scene = ImageComposeScene(1440, 900, Density(1f)) {
            var version by remember { mutableIntStateOf(0) }
            val d = remember { DemoShow.create { version++ }.also { demo = it } }
            Workspace(d.model, version, store, d.patch, masterFile = null, startView = view, groups = remember { DemoShow.groups(d.model) },
                cues = cues, showDir = showDir, macros = macros, control = control, drive = frames)
        }
        try { scene.frame(35); scene.test() } finally { scene.close() }
    }

    protected fun ImageComposeScene.wait(ms: Int) { repeat((ms + 99) / 100) { time += 100_000_000; render(time) }; frame() }
}

/** Takt an die gezeichneten Bilder gehängt, damit die Tests die Zeit in der Hand haben. */
val frames: suspend ((Long) -> Unit) -> Unit = { tick -> while (true) withFrameMillis { tick(it) } }
