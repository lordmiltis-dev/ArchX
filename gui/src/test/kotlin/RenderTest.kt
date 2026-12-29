package archx.gui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import archx.gui.ui.BuiltinViews
import archx.gui.ui.DemoShow
import archx.gui.ui.Gallery
import archx.gui.ui.Workspace
import archx.gui.ui.WorkspaceDef
import archx.gui.ui.WorkspaceStore
import archx.gui.ui.modules.Modules
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Zeichnet jede Ansicht ohne Fenster. Fängt Abstürze beim Zeichnen ab;
 * mit `ARCHX_RENDER_DIR=/pfad` werden die Bilder zusätzlich als PNG abgelegt.
 */
class RenderTest {
    private val outDir = System.getenv("ARCHX_RENDER_DIR")?.let { File(it).apply { mkdirs() } }

    private fun render(name: String, w: Int, h: Int, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(w, h, Density(1f), content = content)
        try {
            var image = scene.render(0)
            // Animationen und LaunchedEffects auslaufen lassen
            for (i in 1..60) { Thread.sleep(4); image = scene.render(i * 16_000_000L) }
            val png = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
            assertTrue(png.size > 2_000, "$name ist leer")
            outDir?.let { File(it, "$name.png").writeBytes(png) }
        } finally { scene.close() }
    }

    @Composable
    private fun DemoWorkspace(view: Int) {
        var version by remember { mutableIntStateOf(0) }
        val demo = remember { DemoShow.create { version++ } }
        val dir = remember { Files.createTempDirectory("archx-render").toFile().apply { deleteOnExit() } }
        val store = remember {
            // ein paar Werte, damit man Pegel und Farben sieht
            demo.model.fixtures.forEachIndexed { n, f ->
                f.attributes.forEachIndexed { k, a -> demo.model.setValueFromUser(f.patchId, a.name, ((n * 23 + k * 37) % 101) / 100f) }
            }
            WorkspaceStore(File(dir, "ws.txt"), Modules.all.map { it.id }.toSet(), "fixtures").also {
                it.items.clear()
                it.items.add(WorkspaceDef("Theater", BuiltinViews.templates[2].layout))
                it.items.add(WorkspaceDef("Aufbau", BuiltinViews.templates[1].layout))
            }
        }
        Workspace(demo.model, version, store, demo.patch, masterFile = null, modeLabel = "Demo", startView = view, groups = remember { DemoShow.groups(demo.model) }, cues = remember { DemoShow.cues(demo.model) }, macros = remember { DemoShow.macros() }, corners = remember { DemoShow.corners(demo.model) }, drive = frames)
    }

    @Test
    fun rendersEveryView() {
        BuiltinViews.all.forEachIndexed { i, v -> render("view-$i", 1440, 900) { DemoWorkspace(i) } }
        render("view-own", 1440, 900) { DemoWorkspace(BuiltinViews.all.size) }
    }

    @Test
    fun rendersSmallWindow() {
        render("small", 800, 560) { DemoWorkspace(0) }
        render("medium", 1200, 760) { DemoWorkspace(2) }
    }

    @Test
    fun rendersGallery() = render("gallery", 1200, 1700) { Gallery() }
}
