package archx.gui

import archx.gui.ui.*
import org.junit.jupiter.api.Test
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LayoutTest {
    private val known = setOf("a", "b", "c")
    private val l = Layout.Split(true, Layout.Leaf("a"), Layout.Leaf("b"), 0.3f)

    @Test fun roundTrip() {
        val all = listOf(WorkspaceDef("Eins", l), WorkspaceDef("Zwei", Layout.Leaf("c")))
        assertEquals(all, LayoutCodec.decodeAll(LayoutCodec.encode(all), known, "a"))
    }

    @Test fun badInputIsSanitised() {
        val t = "Ok\th(0.5,a,zzz)\nkaputt\th(\nFlach\tv(9,a,b)"
        val r = LayoutCodec.decodeAll(t, known, "a")
        assertEquals(listOf("Ok", "Flach"), r.map { it.name })
        assertEquals(listOf("a", "a"), r[0].layout.moduleIds())
        assertEquals(0.9f, (r[1].layout as Layout.Split).fraction.coerceAtMost(0.9f))
    }

    @Test fun removeLiftsSibling() {
        assertEquals(Layout.Leaf("b"), l.removeAt(listOf(0)))
        assertNull(Layout.Leaf("a").removeAt(emptyList()))
    }

    @Test fun splitAndSetModule() {
        val s = Layout.Leaf("a").splitAt(emptyList(), false, "b") as Layout.Split
        assertEquals(listOf("a", "b"), s.moduleIds())
        assertEquals(listOf("c", "b"), s.setModule(listOf(0), "c").moduleIds())
    }

    @Test fun storeSavesAndLoads() {
        val f = Files.createTempDirectory("archx").resolve("w.txt").toFile()
        val s = WorkspaceStore(f, known, "a")
        s.items.clear(); s.items.add(WorkspaceDef("X", l)); s.save()
        assertEquals(listOf(WorkspaceDef("X", l)), WorkspaceStore(f, known, "a").items.toList())
    }

    @Test fun oldDefaultsGiveWayToBuiltinViews() {
        val modules = archx.gui.ui.modules.Modules.all.map { it.id }.toSet()
        val f = Files.createTempDirectory("archx").resolve("w.txt").toFile()
        // Playback wurde umgebaut und muss bleiben, der Rest ist unverändert der alte Start-Satz
        val changed = BuiltinViews.legacy.map { if (it.name == "Playback") it.copy(layout = Layout.Leaf("faders")) else it }
        f.writeText(LayoutCodec.encode(changed))
        assertEquals(listOf("Playback"), WorkspaceStore(f, modules, "fixtures").items.map { it.name })
    }

    @Test fun startsWithoutOwnViews() {
        val f = Files.createTempDirectory("archx").resolve("w.txt").toFile()
        assertEquals(emptyList(), WorkspaceStore(f, known, "a").items.toList())
    }

    @Test fun namesStayUnique() {
        assertEquals("Live 3", uniqueName(" Live ", listOf("Live", "Live 2")))
        assertEquals("Ansicht", uniqueName("  ", emptyList()))
    }

    @Test fun dockCenterSwaps() {
        val r = l.moveLeaf(listOf(0), listOf(1), DockZone.Center)
        assertEquals(listOf("b", "a"), r.moduleIds())
    }

    @Test fun dockEdgeMovesAndLiftsSibling() {
        val three = Layout.Split(true, Layout.Leaf("a"), Layout.Split(false, Layout.Leaf("b"), Layout.Leaf("c")), 0.3f)
        // a links an c ablegen: b bleibt übrig und rückt hoch
        val r = three.moveLeaf(listOf(0), listOf(1, 1), DockZone.Left)
        assertEquals(listOf("b", "a", "c"), r.moduleIds())
        assertEquals(false, (r as Layout.Split).horizontal)
    }

    @Test fun dockOnSelfDoesNothing() {
        assertEquals(l, l.moveLeaf(listOf(0), listOf(0), DockZone.Right))
    }
}
