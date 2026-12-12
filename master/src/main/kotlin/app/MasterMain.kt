package archx.master.app

import patchbuilding.ExampleShow
import kotlin.system.exitProcess

/**
 * Programm "master" (Phase 2): startet den Master mit der eingebauten Beispielshow.
 *
 * TODO (kleiner Rest ohne eigenen Test; wird beim Handtest geprüft):
 *
 * ZIEL
 *   Kommandozeile lesen, MasterApp starten, bis zum Beenden laufen lassen, sauber herunterfahren.
 *
 * VORBEREITUNG
 *   ExampleShow aus master/src/test/kotlin nach master/src/main/kotlin/patchbuilding/ verschieben und dort
 *   `package patchbuilding` an den Anfang setzen (die Datei steht heute im Testordner und ohne Package, ein
 *   Programm im Hauptordner kann sie so nicht benutzen). Die Tests, die ExampleShow nutzen, bekommen dann
 *   `import patchbuilding.ExampleShow`.
 *
 * SCHRITTE
 *   1. when (val args = MasterConfig.parse(args)):
 *        Help    -> println(MasterConfig.usage()); return
 *        Invalid -> System.err.println(message + "\n" + usage()); exitProcess(2)
 *        Run     -> weiter mit args.config
 *   2. val show = ExampleShow().exampleShow()
 *   3. val app = MasterApp(config, show); try { app.start() } catch (e: Exception) -> Meldung, exitProcess(1)
 *      (typisch: IOException, wenn der GUI-Port schon belegt ist)
 *   4. Runtime.getRuntime().addShutdownHook(Thread { app.close() })   // Strg+C schließt sauber
 *   5. println("master läuft: GUI 127.0.0.1:${app.guiPort}, DMX ${config.dmxHost}:${config.dmxPort}")
 *   6. Den Haupt-Thread blockieren: Thread.currentThread().join() (der Shutdown-Hook beendet das Programm).
 *
 * FALLEN
 *   * Alle Threads in DmxLinkClient/GuiLinkServer sind Daemon-Threads: ohne Blockieren in Schritt 6 endet
 *     die JVM sofort wieder.
 *   * Gradle: Plugin `application` mit mainClass = "archx.master.app.MasterMainKt" einbauen (docs/step-2-6.md),
 *     dann startet `./gradlew run --args="--gui-port 46100"`.
 *
 * Bis zur Implementierung beendet sich das Programm mit einer Meldung.
 */
fun main(args: Array<String>) {
   val config = when(val args = MasterConfig.parse(args)) {
        MasterConfig.Args.Help -> {
            println(MasterConfig.usage())
            return
        }

        is MasterConfig.Args.Invalid -> {
            System.err.println("${args.message}\n${MasterConfig.usage()}")
            exitProcess(2)
        }

        is MasterConfig.Args.Run -> args.config
    }

    val show = ExampleShow().exampleShow()
    val app = MasterApp(config, show)

    try {
        app.start()
    }catch(e: Exception) {
        System.err.println(e.message)
        exitProcess(1)
    }

  Runtime.getRuntime().addShutdownHook(Thread {app.close()})

    println("master läuft: GUI 127.0.0.1:${app.guiPort}, DMX ${config.dmxHost}:${config.dmxPort}")
    Thread.currentThread().join()


}
