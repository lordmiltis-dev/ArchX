package archx.master.app

import archx.master.dmxlink.DmxLinkClient
import archx.master.dmxlink.OutputLink
import archx.master.guilink.GuiBridge
import archx.master.guilink.GuiLinkServer
import dev.archx.master.ValueEngine
import dev.archx.schema.Showfile
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Der komplette Master (Phase 2) als Klasse, testbar ohne eigenen Prozess:
 *
 *   GUI <--TCP--> GuiLinkServer --> GuiBridge --> ValueEngine
 *                                       |
 *                                  OutputLink --> DmxLinkClient --TCP--> DMX-Submaster
 *
 * Die Show kommt von außen (Phase 2: eingebaute Beispielshow; Phase 8: der Savefile-Interpreter in Rust
 * lädt/speichert Showfiles, der Master liest selbst keine Dateien).
 *
 * Regeln (MasterAppTest):
 *  - [start] richtet alles in dieser Reihenfolge ein und lässt bei einem Fehler NICHTS laufen:
 *      1. ValueEngine(show) + engine.load()        (prüft die Show, wirft bei ungültiger Show)
 *      2. DmxLinkClient anlegen (noch nicht starten) und GuiBridge mit OutputLink darauf
 *      3. GuiLinkServer starten                     <- schlägt zuerst fehl, wenn der GUI-Port belegt ist
 *      4. bridge.publishAll() und danach DmxLinkClient.start()   (Standardwerte sofort ausgeben)
 *  - Zweiter [start] oder Start nach [close]: IllegalStateException.
 *  - [close] ist idempotent, kehrt zügig zurück, schließt GUI-Server und DMX-Client (in dieser Reihenfolge).
 */
class MasterApp(
    private val config: MasterConfig,
    private val show: Showfile,
) : AutoCloseable {

    // Vorschlag für den Zustand: engine, bridge, dmxClient, guiServer als nullable/lateinit; started, closed.
    private var engine: ValueEngine? = null
    private var dmxClient: DmxLinkClient? = null
    private var bridge: GuiBridge? = null
    private var guiServer: GuiLinkServer? = null
    private val lock = Any()

    private var started = false
    private var closed = false
    /** Der tatsächlich gebundene GUI-Port (nach [start]; bei guiPort = 0 der vom System gewählte). */
    val guiPort: Int get() = synchronized(lock){
        check(started && !closed){"Master not running"}
        guiServer!!.localPort
    }

    /** @throws IllegalStateException bei zweitem Start/nach close, java.io.IOException wenn der GUI-Port nicht bindbar ist. */
    fun start() {
        // ZIEL
        //   Alle Teile verdrahten, starten und bei einem Fehler wieder abbauen.
        //
        // SCHRITTE
        //   1. synchronized(lock) { check(!started && !closed); started = true }   (Zustand zuerst, damit zwei Threads
        //      nicht doppelt starten)
        //   2. val engine = ValueEngine(show); engine.load()
        //   3. val dmx = DmxLinkClient(port = config.dmxPort, host = config.dmxHost)
        //   4. val bridge = GuiBridge(engine, OutputLink { universe, data -> dmx.sendFrame(universe, data) })
        //   5. val gui = GuiLinkServer(bridge, config.guiPort); gui.start()
        //        -> wirft IOException bei belegtem Port. Dann: nichts gestartet (dmx wurde noch nicht gestartet),
        //           started = false setzen und die Ausnahme weiterwerfen.
        //   6. bridge.publishAll()   (DmxLinkClient nimmt Rahmen schon VOR start() an und sendet sie nach dem Verbinden)
        //   7. dmx.start()
        //   8. Referenzen in Felder legen, damit close() sie erreicht.
        //
        // FALLEN
        //   * ValueEngine.setValue ist nicht thread-sicher, der Zugriff läuft ausschließlich über die GuiBridge
        //     (sie hat das Lock). Gib die Engine nicht an andere Threads weiter.
        //   * Reihenfolge 6 vor 7 ist Absicht, aber nicht zwingend; 3 vor 6 ist zwingend (publishAll braucht den Link).
        //   * Läuft in Schritt 5 etwas schief, dürfen weder GUI-Server noch DMX-Client als Leichen bleiben.
        //
        // TEST
        //   MasterAppTest: guiPortBusy..., startTwiceFails, startOpensTheGuiPortAndTheGuiGetsTheShowView.

        synchronized(lock){
            check(!started && !closed){"Master allready started"}
            started = true
        }

        var localDmx: DmxLinkClient? = null
        var localGui: GuiLinkServer? = null

        try {

            val localEngine = ValueEngine(show).apply { load() }

            localDmx = DmxLinkClient(port = config.dmxPort, host = config.dmxHost)
            val localBridge = GuiBridge(localEngine, OutputLink { universe, data -> localDmx.sendFrame(universe, data) })

            localGui = GuiLinkServer(localBridge, config.guiPort).apply { start() }

            localBridge.publishAll()
            localDmx.start()

            val cleanUp = synchronized(lock){
                if (closed){
                    true
                }
                else{
                    engine = localEngine
                    bridge = localBridge
                    dmxClient = localDmx
                    guiServer = localGui
                    false
                }
            }

            if (cleanUp){
                runCatching { localGui?.close() }
                runCatching { localDmx?.close() }
            }

        }catch (t: Throwable){
            runCatching { localGui?.close() }
            runCatching { localDmx?.close() }

            synchronized(lock){
                started = false
            }

            throw t
        }
    }

    override fun close() {
        // ZIEL
        //   Alles sauber beenden, beliebig oft aufrufbar.
        //
        // SCHRITTE
        //   1. synchronized(lock) { if (closed) return; closed = true }
        //   2. runCatching { guiServer?.close() }   (trennt die GUI, beendet den Server-Thread)
        //   3. runCatching { dmxClient?.close() }   (trennt den DMX-Submaster)
        //
        // FALLEN
        //   * Darf nie werfen (runCatching), auch wenn start() nie oder nur halb lief.
        //   * Zuerst die GUI schließen: sonst kann noch ein Befehl ankommen und an einen toten Client gehen.
        //
        // TEST
        //   MasterAppTest.closeIsQuickAndClosesBothConnections
        val guiToClose: GuiLinkServer?
        val dmxToClose: DmxLinkClient?

        synchronized(lock){
            if (closed) return

            closed = true

            guiToClose = guiServer
            dmxToClose = dmxClient
            println("dmxToClose = $dmxToClose")

            guiServer = null
            dmxClient = null
            bridge = null
            engine = null
        }

        runCatching { guiToClose?.close() }
        runCatching { dmxToClose?.close() }
        
    }
}
