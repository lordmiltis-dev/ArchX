package archx.master.guilink

import archx.guilink.proto.GuiToMaster
import archx.guilink.proto.MasterToGui
import archx.master.dmxlink.FrameCodec
import archx.master.dmxlink.FrameDecoder
import com.google.protobuf.InvalidProtocolBufferException
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket


/**
 * TCP-Server für die Verbindung der GUI (nur 127.0.0.1). Gegenstück zum GuiLinkClient in gui/.
 * Rahmenformat: [archx.master.dmxlink.FrameCodec] / [archx.master.dmxlink.FrameDecoder].
 *
 * Regeln (GuiLinkServerTest):
 *  - Lauscht NUR auf Loopback, nie auf allen Adressen. [port] 0 = das Betriebssystem wählt (für Tests).
 *  - [start] wirft IllegalStateException bei zweitem Start oder nach [close], java.io.IOException wenn
 *    der Port nicht gebunden werden kann. Danach sind [localPort] und [localAddress] gültig.
 *  - Höchstens EINE aktive Verbindung: eine neue ersetzt die alte (die alte wird geschlossen).
 *  - Direkt nach dem Verbinden wird `handler.initialView()` gesendet (ein Rahmen), danach jeder Befehl
 *    der GUI an `handler.onCommand` (Reihenfolge bleibt).
 *  - Nicht lesbare Befehle (GuiToMaster.parseFrom wirft) und Befehle ohne gesetztes oneof werden
 *    übersprungen, die Verbindung bleibt offen. Ein Framing-Fehler schließt NUR diese Verbindung.
 *  - Wirft der Handler, wird das abgefangen: die Verbindung bleibt offen.
 *  - Ein angefangener Rahmen einer abgebrochenen Verbindung wird verworfen (neuer FrameDecoder je Verbindung).
 *  - [send] schickt eine Nachricht an die aktive Verbindung; false, wenn keine besteht oder das Schreiben
 *    fehlschlägt. Schreiben nie gleichzeitig aus zwei Threads (Rahmen dürfen sich nicht vermischen).
 *  - [close] ist idempotent, kehrt zügig zurück (< 1 s, auch bei blockierten Reads/accept) und schließt alles.
 */
class GuiLinkServer(
    private val handler: GuiLinkHandler,
    private val port: Int = DEFAULT_GUI_PORT,
) : AutoCloseable {

    companion object {
        /** TODO: Standardport festlegen und in ADR 0008 aufschreiben (die GUI nimmt ihn als Vorgabe). */
        const val DEFAULT_GUI_PORT = 46100
    }

    // Vorschlag für den Zustand (anpassen, wenn du es anders löst):
    private val lock = Object()
    private var serverSocket: ServerSocket? = null
    @Volatile private var active: Socket? = null          // aktive Verbindung
    private val writeLock = Any()
    private var started = false
    private var closed = false
    @Volatile private var acceptThread: Thread? = null
    @Volatile private var clientThread: Thread? = null

    val localPort: Int get() = synchronized(lock){
        serverSocket?.localPort?: port
    }
    val localAddress: InetAddress get() = synchronized(lock){
        serverSocket?.inetAddress ?: InetAddress.getLoopbackAddress()
    }

    /** Zählt jede angenommene Verbindung. */
    @Volatile var connectionsAccepted: Int = 0
        private set

    fun start() {
        // TODO: Zustand prüfen; ServerSocket(port, backlog, InetAddress.getLoopbackAddress()) (reuseAddress);
        //       Accept-Thread (Daemon) starten, der accept() ausführt.
        synchronized(lock){
            check(!started) { "Server already started" }
            check(!closed) { "Server already closed" }

            val socket = ServerSocket()

            try {
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(localAddress,localPort), 50)
            }catch (e: IOException) {
                runCatching { socket.close() }
                throw e
            }

            serverSocket = socket
            started = true

            acceptThread = Thread(::acceptLoop, "gui_link_server_accept").apply {
                isDaemon = true
                start()
            }
        }
    }

    fun send(message: MasterToGui): Boolean {
        // TODO: active lesen; unter writeLock FrameCodec.encode(message.toByteArray()) schreiben + flush;
        //       IOException -> false. Eine Show ohne Fixtures serialisiert zu 2 Bytes (0a 00), nie leer.
        val encoode = FrameCodec.encode(message.toByteArray())
        val socket = active?: return false

        return try {
            synchronized(writeLock){

                if (active !== socket || closed){
                    return false
                }

                val out = socket.getOutputStream()
                out.write(encoode)
                out.flush()
                true
            }
        }catch (_: IOException){
            false
        }
    }

    override fun close() {
        // TODO: Idempotent, darf nicht werfen. closed = true, ServerSocket und aktive Verbindung schließen
        //       (weckt accept/read), Threads mit Zeitlimit joinen.
        val ss: ServerSocket?
        val clientSocket: Socket?
        val acceptT: Thread?
        val clientT: Thread?

        synchronized(lock) {
            if (closed) return
            closed = true

            ss = serverSocket
            clientSocket = active
            active = null

            acceptT = acceptThread   // Feld in der Klasse merken (siehe unten)
            clientT = clientThread   // Feld in der Klasse merken (siehe unten)
            lock.notifyAll()
        }

        // Außerhalb des Locks schließen, um Deadlocks zu vermeiden und blockierte accept()/read()-Aufrufe sofort zu wecken
        runCatching { ss?.close() }
        runCatching { clientSocket?.close() }

        acceptT?.interrupt()
        clientT?.interrupt()

        // Mit kurzem Zeitlimit (< 1 s laut KDoc!) auf das Ende der Threads warten
        runCatching { acceptT?.join(200) }
        runCatching { clientT?.join(200) }
    }

    private fun acceptLoop() {
        // TODO: Schleife bis closed: accept(); alte Verbindung schließen (ersetzen); active setzen;
        //       connectionsAccepted++; Reader-Thread für die neue Verbindung starten.

        val socket = synchronized(lock){ serverSocket }
            ?:return

        while (!isClosed()){
            val client = try {
                socket.accept()
            }catch (_: IOException){
                break
            }

            val previosSocket: Socket?
            synchronized(lock){
                if (closed){
                    runCatching { client.close() }
                    break
                }
                previosSocket = active
                active = client
                connectionsAccepted++

                clientThread = Thread({readLoop(client)}, "gui_link_server_client").apply {
                    isDaemon = true
                    start()
                }
            }

            runCatching { previosSocket?.close() }
        }
    }

    private fun readLoop(socket: Socket) {
        // TODO: 1. initialView() senden (über denselben Schreibweg wie send; der Handler darf werfen).
        //       2. Lesen -> FrameDecoder.feed -> je Payload GuiToMaster.parseFrom (try/catch
        //          InvalidProtocolBufferException) -> msgCase == SET_VALUE? -> handler.onCommand (try/catch).
        //       3. read() == -1, IOException oder decoder.failed -> Verbindung beenden; active nur dann
        //          auf null setzen, wenn es noch DIESE Verbindung ist (sie kann ersetzt worden sein).
        // Falle: Nie unter einem Lock lesen oder den Handler aufrufen.

        val decoder = FrameDecoder()
        val buffer = ByteArray(4096)

        try {

            val init = try {
                handler.initialView()
            }catch (_: Throwable){
                null
            }
            if (init != null) {
                sendToSocket(socket, init)
            }

            val input = socket.getInputStream()
            while (!isClosed() && active == socket) {
                val bytesRead = input.read(buffer)
                if (bytesRead == -1)break

                val payloads = decoder.feed(buffer, 0, bytesRead)

                for (payload in payloads) {
                    val proto = try {
                        GuiToMaster.parseFrom(payload)
                    }catch (_: InvalidProtocolBufferException){
                        continue
                    }

                    if (proto.msgCase == GuiToMaster.MsgCase.MSG_NOT_SET){
                      continue
                    }

                    try {
                        handler.onCommand(proto)
                    }catch (_: Throwable){

                    }
                }

                if (decoder.failed)break
            }
        }catch (_: IOException){

        }finally {
            synchronized(lock){
                if (active === socket){
                    active = null
                }
            }
            runCatching { socket.close() }
        }
    }

    private fun sendToSocket(target: Socket, message: MasterToGui): Boolean {
        val encoded = FrameCodec.encode(message.toByteArray())
        return try {
            synchronized(writeLock) {
                if (active !== target || closed) return false
                val out = target.getOutputStream()
                out.write(encoded)
                out.flush()
                true
            }
        } catch (_: IOException) {
            false
        }
    }


    private fun isClosed(): Boolean = synchronized(lock) { closed }
}
