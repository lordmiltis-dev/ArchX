package archx.gui.panel

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import javax.sound.midi.MidiDevice
import javax.sound.midi.MidiMessage
import javax.sound.midi.MidiSystem
import javax.sound.midi.Receiver
import javax.sound.midi.Sequencer
import javax.sound.midi.ShortMessage
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.drop

/** Was sich von außen steuern lässt. [path] ist der Teil der OSC-Adresse, [fader] nimmt Zwischenwerte. */
enum class Action(val label: String, val path: String, val fader: Boolean = false) {
    GRAND("Grand Master", "grand", true),
    BLACKOUT("Blackout", "blackout"),
    TAP("Tap", "tap"),
    GO("Go der gewählten Liste", "go"),
    LIST_LEVEL("Fader", "list/level", true),
    LIST_GO("Go", "list/go"),
    LIST_BACK("Zurück", "list/back"),
    LIST_STOP("Stopp", "list/stop"),
    GROUP_LEVEL("Fader", "group/level", true),
    GROUP_FLASH("Flash", "group/flash"),
    MACRO("Makro", "macro"),
}

/** [slot] ist der Platz der Liste, der Gruppe oder des Makros. */
data class ControlTarget(val action: Action, val slot: Int = 0) {
    val osc: String get() = "/archx/" + if ('/' in action.path) action.path.replace("/", "/$slot/") else if (action == Action.MACRO) "macro/$slot" else action.path

    companion object {
        fun ofOsc(address: String): ControlTarget? {
            val p = address.removePrefix("/archx/").takeIf { it != address }?.split('/') ?: return null
            val slot = p.getOrNull(1)?.toIntOrNull()
            val path = if (slot == null) p.joinToString("/") else (p.take(1) + p.drop(2)).joinToString("/")
            val action = Action.entries.firstOrNull { it.path == path } ?: return null
            val wantsSlot = '/' in action.path || action == Action.MACRO
            return if (wantsSlot != (slot != null)) null else ControlTarget(action, slot ?: 0)
        }
    }
}

/** Taste (`n`), Drehregler (`c`) oder Pitch-Fader (`p`) an einem MIDI-Gerät. */
data class MidiKey(val kind: Char, val channel: Int, val number: Int) {
    val label: String get() = when (kind) { 'n' -> "Note $number"; 'c' -> "CC $number"; else -> "Pitch" } + ", Kanal ${channel + 1}"
}

sealed interface ControlEvent {
    /** [value] 0..1. */
    data class Midi(val key: MidiKey, val value: Float) : ControlEvent
    data class Osc(val address: String, val args: List<Any>) : ControlEvent
}

/** OSC 1.0, nur Empfang. Kaputte Pakete ergeben einfach nichts. */
object OscCodec {
    fun parse(data: ByteArray, length: Int = data.size): List<ControlEvent.Osc> = runCatching { read(ByteBuffer.wrap(data, 0, length).slice(), 0) }.getOrDefault(emptyList())

    private fun read(b: ByteBuffer, depth: Int): List<ControlEvent.Osc> {
        require(depth < 4)
        val address = text(b)
        if (address == "#bundle") {
            b.getLong()
            return buildList {
                while (b.remaining() >= 4) {
                    val n = b.getInt()
                    require(n in 0..b.remaining())
                    addAll(read(b.slice(b.position(), n), depth + 1))
                    b.position(b.position() + n)
                }
            }
        }
        require(address.startsWith("/"))
        val types = if (b.hasRemaining()) text(b) else ","
        return listOf(ControlEvent.Osc(address, types.drop(1).map { t ->
            when (t) {
                'i' -> b.getInt(); 'f' -> b.getFloat(); 's' -> text(b); 'h' -> b.getLong(); 'd' -> b.getDouble(); 'T' -> true; 'F' -> false
                else -> error("Typ $t")
            }
        }))
    }

    private fun text(b: ByteBuffer): String {
        val from = b.position()
        var end = from
        while (b.get(end) != 0.toByte()) end++
        val out = ByteArray(end - from).also { b.get(it) }
        b.position((from + (end - from + 4) / 4 * 4).coerceAtMost(b.limit()))
        return out.toString(Charsets.UTF_8)
    }
}

/**
 * Steuerung von außen per MIDI und OSC. Beides ist aus, bis man es einschaltet.
 * Ereignisse kommen auf fremden Threads an und warten in einer Schlange, bis die Oberfläche sie mit [drain] abholt.
 * Zuordnungen gehören zur Show, Gerät und Port zum Rechner ([file]).
 */
class ControlHub(private val file: File? = null) : AutoCloseable {
    val map = mutableStateMapOf<MidiKey, ControlTarget>()

    /** Wartet auf die nächste Taste am Gerät, um sie [learning] zuzuordnen. */
    var learning by mutableStateOf<ControlTarget?>(null)
    var oscPort by mutableStateOf<Int?>(null)
        private set

    /** Gerät, das außer diesem Rechner steuern darf. Null: nur dieser Rechner. */
    var oscPeer by mutableStateOf<String?>(null)
        private set
    var midiName by mutableStateOf<String?>(null)
        private set

    /** Zuletzt Empfangenes, zum Prüfen der Verbindung. */
    var lastSeen by mutableStateOf<String?>(null)
        private set

    private val queue = ConcurrentLinkedQueue<ControlEvent>()
    private var socket: DatagramSocket? = null
    private var device: MidiDevice? = null

    fun offer(e: ControlEvent) { if (queue.size < 2000) queue += e }

    fun drain(onTarget: (ControlTarget, Float) -> Unit, onCommand: (String) -> Unit) {
        // begrenzt je Takt, damit eine Flut von außen die Oberfläche nicht anhält
        repeat(MAX_PER_TICK) {
            when (val e = queue.poll() ?: return) {
                is ControlEvent.Midi -> {
                    lastSeen = "${e.key.label}: ${(e.value * 127).toInt()}"
                    val want = learning
                    // Loslassen einer Taste ist keine Zuordnung
                    if (want != null) { if (e.value > 0f) { map.entries.filter { it.value == want }.forEach { map.remove(it.key) }; map[e.key] = want; learning = null } }
                    else map[e.key]?.let {
                        // eine leise angeschlagene Taste ist trotzdem gedrückt
                        onTarget(it, if (e.key.kind == 'n' && !it.action.fader) (if (e.value > 0f) 1f else 0f) else e.value)
                    }
                }
                is ControlEvent.Osc -> {
                    lastSeen = e.address + e.args.joinToString("") { " $it" }.take(40)
                    val v = when (val a = e.args.firstOrNull()) { null -> 1f; is Number -> a.toFloat(); is Boolean -> if (a) 1f else 0f; else -> 1f }
                    if (e.address == "/archx/cmd") (e.args.firstOrNull() as? String)?.takeIf { it.length <= MAX_COMMAND }?.let(onCommand)
                    else if (v.isFinite()) ControlTarget.ofOsc(e.address)?.let { onTarget(it, v.coerceIn(0f, 1f)) }
                }
            }
        }
    }

    /**
     * Null bei Erfolg, sonst der Grund. Ohne [peer] hört OSC nur auf diesem Rechner, sonst auch auf diese eine IP-Adresse.
     * OSC selbst kennt keine Anmeldung, Absender lassen sich in einem fremden Netz fälschen.
     */
    fun startOsc(port: Int, peer: String? = null): String? {
        stopOsc()
        // nur Ziffern-Adressen, damit hier nie ein Name im Netz nachgeschlagen wird
        val allowed = peer?.let { p -> p.takeIf(ipv4::matches)?.let(InetAddress::getByName) ?: return "„$p“ ist keine IP-Adresse" }
        val s = runCatching { if (allowed == null) DatagramSocket(port, InetAddress.getLoopbackAddress()) else DatagramSocket(port) }.getOrElse { return "Port $port ist nicht frei: ${it.message}" }
        socket = s
        oscPort = s.localPort
        oscPeer = peer
        thread(isDaemon = true, name = "osc") {
            val p = DatagramPacket(ByteArray(8192), 8192)
            while (!s.isClosed) runCatching { p.length = p.data.size; s.receive(p); if (p.address.isLoopbackAddress || p.address == allowed) OscCodec.parse(p.data, p.length).forEach(::offer) }
        }
        remember()
        return null
    }

    fun stopOsc() { socket?.close(); socket = null; oscPort = null; oscPeer = null; remember() }

    fun startMidi(name: String): String? {
        stopMidi()
        val info = inputs().firstOrNull { it.name == name } ?: return "„$name“ ist nicht angeschlossen"
        return runCatching {
            val d = MidiSystem.getMidiDevice(info)
            d.open()
            d.transmitter.receiver = object : Receiver {
                override fun send(message: MidiMessage, timeStamp: Long) { (message as? ShortMessage)?.let(::midi)?.let(::offer) }
                override fun close() {}
            }
            device = d; midiName = name; remember()
        }.exceptionOrNull()?.let { "„$name“ ließ sich nicht öffnen: ${it.message}" }
    }

    fun stopMidi() { runCatching { device?.close() }; device = null; midiName = null; remember() }

    private var restoring = false

    private fun remember() {
        val f = file ?: return
        if (restoring) return
        runCatching { f.parentFile.mkdirs(); f.writeText(listOfNotNull(oscPort?.let { "osc\t$it" + oscPeer?.let { p -> " $p" }.orEmpty() }, midiName?.let { "midi\t$it" }).joinToString("\n")) }
    }

    /** Einschalten, was beim letzten Mal an war. Rückgabe sind Fehler. */
    fun restore(): List<String> {
        val saved = runCatching { file?.readLines() }.getOrNull().orEmpty().map { it.split('\t', limit = 2) }.filter { it.size == 2 }
        restoring = true
        try { return saved.mapNotNull { (k, v) -> when (k) { "osc" -> v.split(' ').let { p -> p[0].toIntOrNull()?.let { startOsc(it, p.getOrNull(1)) } }; "midi" -> startMidi(v); else -> null } } } finally { restoring = false }
    }

    override fun close() { restoring = true; stopOsc(); stopMidi() }

    companion object {
        const val DEFAULT_PORT = 8000
        private const val MAX_PER_TICK = 200
        private const val MAX_COMMAND = 200
        private val ipv4 = Regex("""(25[0-5]|2[0-4]\d|1?\d?\d)(\.(25[0-5]|2[0-4]\d|1?\d?\d)){3}""")

        fun midi(m: ShortMessage): ControlEvent.Midi? = when (m.command) {
            ShortMessage.NOTE_ON -> ControlEvent.Midi(MidiKey('n', m.channel, m.data1), m.data2 / 127f)
            ShortMessage.NOTE_OFF -> ControlEvent.Midi(MidiKey('n', m.channel, m.data1), 0f)
            ShortMessage.CONTROL_CHANGE -> ControlEvent.Midi(MidiKey('c', m.channel, m.data1), m.data2 / 127f)
            ShortMessage.PITCH_BEND -> ControlEvent.Midi(MidiKey('p', m.channel, 0), (m.data2 * 128 + m.data1) / 16383f)
            else -> null
        }

        private fun inputs() = runCatching { MidiSystem.getMidiDeviceInfo().filter { i -> runCatching { MidiSystem.getMidiDevice(i) }.getOrNull().let { it != null && it !is Sequencer && it.maxTransmitters != 0 } } }.getOrDefault(emptyList())

        /** Angeschlossene Eingänge. Kann kurz dauern. */
        fun devices(): List<String> = inputs().map { it.name }.distinct()
    }
}
