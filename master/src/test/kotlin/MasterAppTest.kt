package archx.master.app

import archx.dmxlink.DmxLink
import archx.guilink.proto.GuiToMaster
import archx.guilink.proto.MasterToGui
import archx.guilink.proto.SetValue
import archx.master.dmxlink.FrameCodec
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import patchbuilding.ExampleShow
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private fun cmd(patch: Int, attr: String, value: Float): GuiToMaster =
    GuiToMaster.newBuilder().setSetValue(SetValue.newBuilder().setPatchId(patch).setAttribute(attr).setValue(value)).build()

private fun Socket.readFrame(): ByteArray? {
    val input = getInputStream()
    val header = input.readNBytes(4)
    if (header.isEmpty()) return null
    check(header.size == 4) { "Header abgeschnitten" }
    val len = (header[0].toInt() and 0xFF) or ((header[1].toInt() and 0xFF) shl 8) or
        ((header[2].toInt() and 0xFF) shl 16) or ((header[3].toInt() and 0xFF) shl 24)
    val payload = input.readNBytes(len)
    check(payload.size == len) { "Payload abgeschnitten" }
    return payload
}

/** Liest DMX-Rahmen (universe -> Daten), bis [quietMs] lang nichts mehr kommt. Ergebnis in Ankunftsreihenfolge. */
private fun Socket.drainDmx(quietMs: Int = 400): List<Pair<Int, ByteArray>> {
    soTimeout = quietMs
    val out = mutableListOf<Pair<Int, ByteArray>>()
    try {
        while (true) {
            val p = readFrame() ?: break
            val f = DmxLink.DmxFrame.parseFrom(p)
            out += f.universe to f.data.toByteArray()
        }
    } catch (_: SocketTimeoutException) {
    } catch (_: IOException) {
    }
    return out
}

private fun Socket.writeRaw(bytes: ByteArray) {
    getOutputStream().write(bytes)
    getOutputStream().flush()
}

private fun Socket.waitForClose(timeoutMs: Int = 3000): Boolean {
    // Noch anstehende Nutzdaten (z. B. DMX-Frames) werden verworfen; geschlossen ist erst EOF.
    val deadline = System.nanoTime() + timeoutMs * 1_000_000L
    val input = getInputStream()
    return try {
        var eof = false
        while (!eof) {
            val remainingMs = (deadline - System.nanoTime()) / 1_000_000
            if (remainingMs <= 0) return false
            soTimeout = remainingMs.toInt()
            eof = input.read() == -1
        }
        true
    } catch (_: SocketTimeoutException) {
        false
    } catch (_: IOException) {
        true
    }
}

/**
 * Ende-zu-Ende-Test des Masters (alles auf 127.0.0.1, ohne GUI-Programm und ohne DMX-Submaster):
 * ein Test-Server spielt den DMX-Submaster, ein Test-Socket spielt die GUI.
 * Show: ExampleShow (Par 1 = Patch 1 bei Universum 1/Adresse 1, Par 2 = Patch 2 bei 1/7; Kanäle
 * Dimmer, Red, Grün, Blue, Macro, Strobe).
 */
class MasterAppTest {
    private val toClose = mutableListOf<AutoCloseable>()
    private val dmxServer = ServerSocket(0, 50, InetAddress.getLoopbackAddress()).also { toClose.add(it) }

    private fun <T : AutoCloseable> track(c: T): T = c.also { toClose.add(it) }

    private fun newApp(guiPort: Int = 0): MasterApp =
        track(MasterApp(MasterConfig(guiPort = guiPort, dmxPort = dmxServer.localPort), ExampleShow().exampleShow()))

    private fun acceptDmx(timeoutMs: Int = 3000): Socket {
        dmxServer.soTimeout = timeoutMs
        return track(dmxServer.accept())
    }

    /** Verbindet die "GUI" und liest die erste Nachricht (die ShowView). */
    private fun connectGui(app: MasterApp): Pair<Socket, MasterToGui> {
        val s = track(Socket("127.0.0.1", app.guiPort))
        s.soTimeout = 3000
        return s to MasterToGui.parseFrom(s.readFrame()!!)
    }

    @AfterEach
    fun cleanup() {
        toClose.reversed().forEach { runCatching { it.close() } }
        toClose.clear()
    }

    // ------------------------------------------------------------ Start

    @Test
    fun startOpensTheGuiPortAndTheGuiGetsTheShowView() {
        val app = newApp().also { it.start() }
        assertTrue(app.guiPort > 0)
        val (_, first) = connectGui(app)
        val fixtures = first.showView.fixturesList
        assertEquals(listOf("Par 1", "Par 2"), fixtures.map { it.name })
        assertEquals(listOf(1, 1), fixtures.map { it.universe })       // Show-Nummern, einsbasiert
        assertEquals(listOf(1, 7), fixtures.map { it.address })
        assertEquals(
            listOf("Dimmer", "Red", "Green", "Blue", "Effect", "Strobe"),
            fixtures[0].attributesList.map { it.name },
        )
        assertTrue(fixtures[0].attributesList.all { it.value == 0f })    // Standardwerte
    }

    @Test
    fun startTwiceOrAfterCloseFails() {
        val app = newApp().also { it.start() }
        assertFailsWith<IllegalStateException> { app.start() }
        app.close()
        assertFailsWith<IllegalStateException> { app.start() }
    }

    @Test
    fun aBusyGuiPortFailsWithAnIoExceptionAndStartsNothing() {
        val busy = track(ServerSocket(0, 1, InetAddress.getLoopbackAddress()))
        val app = newApp(guiPort = busy.localPort)
        assertFailsWith<IOException> { app.start() }
        dmxServer.soTimeout = 600
        assertFailsWith<SocketTimeoutException>("der DMX-Client darf nach einem fehlgeschlagenen Start nicht verbinden") {
            dmxServer.accept()
        }
        app.close()                                                     // tRedzdem harmlos
    }

    // ------------------------------------------------------------ DMX-Ausgabe

    @Test
    fun theDmxSideReceivesTheInitialFramesOnConnect() {
        newApp().start()
        val dmx = acceptDmx()
        val frames = dmx.drainDmx()
        assertTrue(frames.isNotEmpty(), "kein Anfangsrahmen angekommen")
        assertEquals(setOf(0), frames.map { it.first }.toSet())          // Show-Universum 1 -> Leitung 0
        assertTrue(frames.all { it.second.size == 512 })
        assertContentEquals(ByteArray(512), frames.last().second)        // Standardwerte aus dem Fixture-Typ: alles 0
    }

    @Test
    fun aGuiCommandReachesTheDmxSide() {
        val app = newApp().also { it.start() }
        val dmx = acceptDmx()
        dmx.drainDmx(300)                                                // Anfangsrahmen weglesen
        val (gui, _) = connectGui(app)
        gui.writeRaw(FrameCodec.encode(cmd(1, "Red", 1f).toByteArray()))
        val frame = dmx.drainDmx().last { it.first == 0 }.second
        assertEquals(255, frame[1].toInt() and 0xFF)                     // Par 1: Adresse 1 + Offset 2 -> Index 1
        assertEquals(0, frame[0].toInt() and 0xFF)                       // Dimmer unberührt
        assertEquals(0, frame[7].toInt() and 0xFF)                       // Par 2 (Adresse 7) unberührt
    }

    @Test
    fun laterCommandsKeepEarlierValues() {
        val app = newApp().also { it.start() }
        val dmx = acceptDmx()
        dmx.drainDmx(300)
        val (gui, _) = connectGui(app)
        gui.writeRaw(FrameCodec.encode(cmd(1, "Red", 1f).toByteArray()))
        gui.writeRaw(FrameCodec.encode(cmd(2, "Blue", 1f).toByteArray()))
        val frame = dmx.drainDmx().last { it.first == 0 }.second
        assertEquals(255, frame[1].toInt() and 0xFF)                     // Par 1 Red
        assertEquals(255, frame[6 + 3].toInt() and 0xFF)                 // Par 2 Blue: Adresse 7 + Offset 4 -> Index 9
    }

    @Test
    fun anInvalidCommandIsIgnoredAndLaterOnesStillWork() {
        val app = newApp().also { it.start() }
        val dmx = acceptDmx()
        dmx.drainDmx(300)
        val (gui, _) = connectGui(app)
        gui.writeRaw(FrameCodec.encode(cmd(99, "Red", 1f).toByteArray()))    // Patch gibt es nicht
        gui.writeRaw(FrameCodec.encode(cmd(1, "Pan", 1f).toByteArray()))     // Attribut gibt es dort nicht
        gui.writeRaw(FrameCodec.encode(cmd(1, "Green", 1f).toByteArray()))
        val frame = dmx.drainDmx().last { it.first == 0 }.second
        assertEquals(255, frame[2].toInt() and 0xFF)
        assertTrue(!gui.waitForClose(200), "die GUI-Verbindung wurde wegen ungültiger Befehle geschlossen")
    }

    // ------------------------------------------------------------ Der Master ist die Wahrheit

    @Test
    fun aReconnectingGuiGetsTheCurrentValuesAgain() {
        val app = newApp().also { it.start() }
        val dmx = acceptDmx()
        dmx.drainDmx(300)
        val (first, _) = connectGui(app)
        first.writeRaw(FrameCodec.encode(cmd(1, "Red", 0.5f).toByteArray()))
        // Auf der DMX-Seite abwarten, bis der Befehl wirklich angewendet ist (0.5 * 255 = 127.5 -> 128):
        val frame = dmx.drainDmx().last { it.first == 0 }.second
        assertEquals(128, frame[1].toInt() and 0xFF)
        first.close()
        val (_, view) = connectGui(app)                                  // "neu verbinden": der Stand bleibt im Master
        assertEquals(0.5f, view.showView.fixturesList[0].attributesList.first { it.name == "Red" }.value)
    }

    // ------------------------------------------------------------ Beenden

    @Test
    fun closeIsQuickIdempotentAndClosesBothConnections() {
        val app = newApp().also { it.start() }
        val dmx = acceptDmx()
        val (gui, _) = connectGui(app)
        val t0 = System.nanoTime()
        app.close()
        app.close()
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 3000)
        assertTrue(gui.waitForClose(2000), "GUI-Verbindung blieb offen")
        assertTrue(dmx.waitForClose(2000), "DMX-Verbindung blieb offen")
    }

    @Test
    fun closeWithoutStartIsHarmless() {
        newApp().close()
    }
}
