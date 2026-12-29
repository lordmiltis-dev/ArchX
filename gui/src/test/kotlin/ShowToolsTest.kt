package archx.gui

import archx.gui.panel.*
import archx.gui.guilink.AttributeView
import archx.gui.guilink.FixtureView
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.file.Files
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Preset-Verweise, Blind, Bühne, Makros, Morph, Farbideen, MIDI und OSC ohne Oberfläche. */
class ShowToolsTest {
    private val attrs = listOf("Dimmer", "Red", "Green", "Blue", "White")
    private val model = FaderPanelModel { _, _, _ -> }.apply { applyShowView((1..4).map { id -> FixtureView(id, "Par $id", 1, id * 5, attrs.map { AttributeView(it, 0f) }) }); setConnected(true) }
    private val prog = Programmer(model, GrandMaster(model) { emptyList() })
    private val presets = PresetStore()
    private val cues = CueStore()
    private val engine = PlaybackEngine(cues, prog, presets::resolve).also { it.tick(0) }

    private fun near(want: Float, got: Float?) = assertTrue(got != null && abs(want - got) < 0.01f, "erwartet $want, ist $got")
    private fun v(id: Int, a: String = "Dimmer") = model.valueOf(id, a)

    @Test fun cuesFollowTheirPreset() {
        presets.apply(presets.at(ParamGroup.COLOR, 3)!!, listOf(1), prog)
        prog.set(1, "White", 0.5f)
        val list = cues.record(1, prog.looks()).first.id
        prog.clear(); engine.go(list); engine.tick(3000)
        near(1f, v(1, "Red")); near(0.5f, v(1, "White"))
        // Rot wird zu Blau, der laufende Cue zieht mit; von Hand Geändertes bleibt
        presets.put(presets.at(ParamGroup.COLOR, 3)!!.copy(values = mapOf("Red" to 0f, "Green" to 0f, "Blue" to 1f, "White" to 0f)))
        engine.tick(3100)
        near(0f, v(1, "Red")); near(1f, v(1, "Blue")); near(0.5f, v(1, "White"))
        presets.remove(presets.at(ParamGroup.COLOR, 3)!!)
        engine.tick(3200); near(1f, v(1, "Red"))
    }

    @Test fun blindDoesNotTouchTheLight() {
        prog.set(1, "Dimmer", 0.6f)
        prog.changeBlind(true); near(0f, v(1)); near(0.6f, prog.level(1, "Dimmer"))
        prog.set(2, "Dimmer", 0.8f); prog.setFx(2, "Dimmer", Fx(Wave.SINE, 1f, 1f)); engine.tick(300)
        near(0f, v(2))
        val list = cues.record(1, mapOf((1 to "Dimmer") to Look(0.3f))).first.id
        engine.go(list); engine.tick(5000); near(0.3f, v(1)); near(0.6f, prog.level(1, "Dimmer"))
        prog.setFx(2, "Dimmer", null)
        prog.changeBlind(false); near(0.6f, v(1)); near(0.8f, v(2))
        prog.clear(); near(0.3f, v(1)); near(0f, v(2))
    }

    @Test fun morphMixesItsCorners() {
        val pad = MorphPad(prog, presets::resolve)
        pad.move(0f, 0f); assertEquals(0, prog.size)
        pad.corners[0] = MorphCorner("A", mapOf((1 to "Dimmer") to Look(1f)))
        pad.corners[1] = MorphCorner("B", mapOf((1 to "Dimmer") to Look(0.2f), (2 to "Red") to Look(1f)))
        pad.move(0f, 0f); near(1f, v(1)); near(0f, v(2, "Red"))
        pad.move(0.5f, 0f); near(0.6f, v(1)); near(0.5f, v(2, "Red"))
        // unten sind beide Ecken leer, das Bild bleibt stehen
        pad.move(0.5f, 1f); near(0.6f, v(1))
        prog.clear(); near(0f, v(1))
    }

    @Test fun colorIdeas() {
        val split = ColorIdeas.harmonies(Rgb(1f, 0f, 0f)).first { it.name == "Gegensatz" }.colors
        near(1f, split[1].g); near(1f, split[1].b); near(0f, split[1].r)
        assertTrue(ColorIdeas.harmonies(Rgb(0f, 0f, 0f)).all { i -> i.colors.all { maxOf(it.r, it.g, it.b) > 0.9f } })
        val two = listOf(Rgb(1f, 0f, 0f), Rgb(0f, 0f, 1f))
        near(0.5f, ColorIdeas.pick(two, 1, 3, true).r)
        assertEquals(two[1], ColorIdeas.pick(two, 0, 4, false, 1))
        assertEquals(two[0], ColorIdeas.pick(two, 0, 1, true))
        ColorIdeas.apply(prog, listOf(1, 2, 3, 4), two, blend = false); near(1f, v(3, "Red")); near(1f, v(4, "Blue"))
    }

    @Test fun macroTimes() {
        assertEquals(1170, MacroStore.parseTime("19:30")); assertEquals("07:05", MacroStore.time(MacroStore.parseTime("7:05")!!))
        assertNull(MacroStore.parseTime("24:00")); assertNull(MacroStore.parseTime("abc"))
        val m = MacroStore().apply { put(Macro(1, "Auf", listOf("go 1"), 600)) }
        assertTrue(m.due(600).isEmpty()); assertTrue(m.due(601).isEmpty())
        assertEquals("Auf", m.due(600).single().name); assertTrue(m.due(600).isEmpty())
    }

    @Test fun oscAddresses() {
        for (a in Action.entries) { val t = ControlTarget(a, if ('/' in a.path || a == Action.MACRO) 3 else 0); assertEquals(t, ControlTarget.ofOsc(t.osc), t.osc) }
        assertNull(ControlTarget.ofOsc("/archx/list/go")); assertNull(ControlTarget.ofOsc("/other/grand")); assertNull(ControlTarget.ofOsc("/archx/grand/2"))
    }

    private fun osc(address: String, types: String, vararg data: Byte): ByteArray {
        fun pad(s: String) = s.toByteArray().let { it.copyOf((it.size / 4 + 1) * 4) }
        return pad(address) + pad(",$types") + data
    }

    @Test fun oscPackets() {
        val half = java.nio.ByteBuffer.allocate(4).putFloat(0.5f).array()
        val msg = osc("/archx/grand", "f", *half)
        assertEquals(listOf<Any>(0.5f), OscCodec.parse(msg).single().args)
        val bundle = "#bundle\u0000".toByteArray() + ByteArray(8) + java.nio.ByteBuffer.allocate(4).putInt(msg.size).array() + msg
        assertEquals("/archx/grand", OscCodec.parse(bundle).single().address)
        for (n in 0 until msg.size) OscCodec.parse(msg.copyOf(n)) // abgeschnitten darf nie werfen
        val r = java.util.Random(1); repeat(2000) { OscCodec.parse(ByteArray(r.nextInt(64)).also(r::nextBytes)) }
    }

    @Test fun oscArrivesOverTheNetwork() = ControlHub().use { hub ->
        assertNull(hub.startOsc(0))
        val msg = osc("/archx/list/2/go", "")
        DatagramSocket().use { it.send(DatagramPacket(msg, msg.size, InetAddress.getLoopbackAddress(), hub.oscPort!!)) }
        val seen = ArrayList<ControlTarget>()
        val until = System.currentTimeMillis() + 3000
        while (seen.isEmpty() && System.currentTimeMillis() < until) { hub.drain({ t, _ -> seen += t }, {}); Thread.sleep(10) }
        assertEquals(listOf(ControlTarget(Action.LIST_GO, 2)), seen)
        assertNotNull(ControlHub().startOsc(hub.oscPort!!))
        Unit
    }

    @Test fun midiLearn() {
        val hub = ControlHub()
        val key = MidiKey('n', 0, 36)
        val seen = ArrayList<Pair<ControlTarget, Float>>()
        fun send(k: MidiKey, v: Float) { hub.offer(ControlEvent.Midi(k, v)); hub.drain({ t, x -> seen += t to x }, {}) }
        hub.learning = ControlTarget(Action.LIST_GO, 1)
        send(key, 0f); assertNotNull(hub.learning)
        send(key, 1f); assertNull(hub.learning); assertTrue(seen.isEmpty())
        send(key, 1f); assertEquals(ControlTarget(Action.LIST_GO, 1) to 1f, seen.single())
        hub.learning = ControlTarget(Action.LIST_GO, 1); send(key.copy(number = 40), 1f)
        assertEquals(setOf(40), hub.map.keys.map { it.number }.toSet())
        assertEquals(1f, ControlHub.midi(javax.sound.midi.ShortMessage(javax.sound.midi.ShortMessage.CONTROL_CHANGE, 2, 7, 127))!!.value)
    }

    @Test fun everythingSurvivesARestart() {
        val dir = Files.createTempDirectory("archx-tools").toFile()
        fun store(c: CueStore, st: StageStore, m: MacroStore, h: ControlHub, p: MorphPad) = ShowStore(dir, GroupStore(), PresetStore(), c, PlaybackEngine(c, prog), st, m, p, h)
        val look = mapOf((1 to "Red") to Look(0.4f, Fx(Wave.SINE, 0.5f, 2f, 0.1f), PresetRef(ParamGroup.COLOR, 3)), (2 to "Blue") to Look(1f, null, PresetRef(ParamGroup.COLOR, 8)))
        val a = StageStore().apply { place(2, 0.2f, 0.7f) }
        val m = MacroStore().apply { put(Macro(4, "Start | A", listOf("go 1", "grand 50; x"), 1170)) }
        val h = ControlHub().apply { map[MidiKey('c', 1, 7)] = ControlTarget(Action.LIST_LEVEL, 2) }
        val p = MorphPad(prog, presets::resolve).apply { corners[2] = MorphCorner("Ecke", look) }
        cues.record(2, look); cues.update(cues.at(2)!!.id) { it.copy(color = 5) }
        store(cues, a, m, h, p).save()
        val (c2, a2, m2) = Triple(CueStore(), StageStore(), MacroStore()); val h2 = ControlHub(); val p2 = MorphPad(prog, presets::resolve)
        store(c2, a2, m2, h2, p2)
        assertEquals(look, c2.at(2)!!.cues.single().looks); assertEquals(5, c2.at(2)!!.color)
        assertEquals(a.placed.toMap(), a2.placed.toMap()); assertEquals(m.macros.toList(), m2.macros.toList())
        assertEquals(h.map.toMap(), h2.map.toMap()); assertEquals(p.corners.toList(), p2.corners.toList())
        val old = ShowCodec.decode("archx-gui-show\t1\nlist\t3\tAlt\ttrue\ncue\t1.0\tEins\t2.0\t0.0\t\t1:Dimmer:0.5\n")!!
        assertEquals(0, old.lists.single().color); assertEquals(Look(0.5f), old.lists.single().cues.single().looks.values.single())
        dir.deleteRecursively()
    }

    @Test fun picturesOfCues() {
        val pic = picture(mapOf((1 to "Dimmer") to Look(1f), (1 to "Red") to Look(0f, null, PresetRef(ParamGroup.COLOR, 3))), model.fixtures, presets::resolve)
        near(1f, pic[1]!!.r); near(0f, pic[2]!!.r)
        val spots = StageStore().apply { place(3, 5f, -1f) }.spots(listOf(listOf(1, 2), listOf(3, 4)))
        assertEquals(Spot(0.97f, 0.05f), spots[3]); assertEquals(Spot(0.25f, 0.25f), spots[1])
    }

    @Test fun oscStaysLocalUnlessADeviceIsNamed() {
        val file = java.io.File.createTempFile("archx-osc", ".txt")
        ControlHub(file).use { hub ->
            assertEquals(null, hub.startOsc(0)); assertEquals(null, hub.oscPeer)
            assertTrue(hub.startOsc(0, "tablet.local") != null && hub.oscPort == null)
            assertEquals(null, hub.startOsc(0, "192.0.2.7")); assertTrue(file.readText().endsWith(" 192.0.2.7"))
        }
        ControlHub(file).use { hub -> hub.restore(); assertEquals("192.0.2.7", hub.oscPeer) }
        file.delete()
    }

    @Test fun floodIsSpreadOverTicks() {
        val hub = ControlHub()
        repeat(500) { hub.offer(ControlEvent.Osc("/archx/tap", emptyList())) }
        var n = 0
        hub.drain({ _, _ -> n++ }, {}); assertTrue(n in 1..200)
        repeat(4) { hub.drain({ _, _ -> n++ }, {}) }; assertEquals(500, n)
    }
}
