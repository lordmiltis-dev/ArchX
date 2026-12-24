package archx.master.app

import archx.master.guilink.GuiLinkServer

/** Einstellungen des Masters aus der Kommandozeile. */
data class MasterConfig(
    /** TCP-Port, auf dem der Master die GUI erwartet (nur 127.0.0.1). 0 = das System wählt (Tests). */
    val guiPort: Int = GuiLinkServer.DEFAULT_GUI_PORT,
    /** Rechner des DMX-Submasters (Phase 2: direkte Leitung; Phase 3: Divider/Assembler). */
    val dmxHost: String = "127.0.0.1",
    /** TCP-Port des DMX-Submasters. */
    val dmxPort: Int = DEFAULT_DMX_PORT,
) {
    /** Ergebnis von [parse]. */
    sealed interface Args {
        data class Run(val config: MasterConfig) : Args
        data object Help : Args
        data class Invalid(val message: String) : Args
    }

    companion object {
        const val DEFAULT_DMX_PORT = 46101

        /** Hilfe (fertig): Text für --help und für Fehlermeldungen. */
        fun usage(): String = """
            Aufruf: master [Optionen]
              --gui-port N    TCP-Port für die GUI, 0..65535        (Vorgabe ${GuiLinkServer.DEFAULT_GUI_PORT}, nur 127.0.0.1)
              --dmx-host H    Rechner des DMX-Submasters            (Vorgabe 127.0.0.1)
              --dmx-port N    TCP-Port des DMX-Submasters, 1..65535 (Vorgabe $DEFAULT_DMX_PORT)
              --help, -h      diese Hilfe
        """.trimIndent()

        /**
         * ZIEL
         *   Die Kommandozeile in eine [MasterConfig] umsetzen und jede ungültige Eingabe mit einer klaren
         *   Meldung ablehnen (Invalid), ohne Ausnahme.
         *
         * EIN-/AUSGABE (Beispiele)
         *   arrayOf()                                   -> Run(MasterConfig())            // alle Vorgaben
         *   arrayOf("--gui-port", "5000")               -> Run(MasterConfig(guiPort = 5000))
         *   arrayOf("--help")                           -> Help
         *   arrayOf("--gui-port", "70000")              -> Invalid("--gui-port: ...")      // Meldung nennt die Option
         *   arrayOf("--bogus")                          -> Invalid("... --bogus")
         *
         * REGELN (MasterConfigTest prüft genau das)
         *   --gui-port N    0..65535 (0 erlaubt, für Tests)
         *   --dmx-port N    1..65535
         *   --dmx-host H    nicht leer und nicht nur Leerzeichen; sonst beliebiger Text (ein falscher Name
         *                   scheitert später beim Verbinden, der DmxLinkClient versucht es dann weiter)
         *   --help / -h     sofort Help, die restlichen Argumente werden nicht mehr gelesen
         *   Der Wert steht im NÄCHSTEN Argument; eine Option mehrfach: die letzte gilt.
         *   Jedes andere Argument (unbekannte Option oder freistehendes Wort) ist ungültig.
         *
         * SCHRITTE
         *   1. var config = MasterConfig(); Index i über args (while-Schleife, weil du bei einem Wert um 2 weitergehst).
         *   2. when (args[i]) { "--help", "-h" -> return Args.Help;  "--gui-port", "--dmx-port", "--dmx-host" -> ...;
         *                       else -> return Args.Invalid("unbekanntes Argument: ${args[i]}") }
         *   3. Fehlt der Wert (i + 1 >= args.size): Invalid("Wert fehlt für <Option>").
         *      Ein Wert, der selbst wie eine Option aussieht (beginnt mit "--"), zählt bei Zahlen automatisch als
         *      ungültig, weil er keine Zahl ist.
         *   4. Zahlen mit String.toIntOrNull(): liefert null für "abc", "12abc", "", "1.5", " 5". Danach den Bereich prüfen.
         *      (toIntOrNull akzeptiert ein führendes "+" - das ist hier in Ordnung.)
         *   5. Änderungen mit config = config.copy(guiPort = ...) sammeln, am Ende Args.Run(config).
         *
         * FALLEN
         *   * Nicht toInt() verwenden: wirft NumberFormatException statt Invalid zu liefern.
         *   * Die Fehlermeldung MUSS den Namen der Option enthalten (die Tests suchen danach).
         *
         * TEST
         *   MasterConfigTest.
         */
        fun parse(args: Array<String>): Args {
            var config = MasterConfig()
            var i = 0

            while (i < args.size){
                when(val option = args[i]){
                    "--help", "-h" -> return Args.Help

                    "--gui-port" -> {
                        if (i + 1 >= args.size){
                            return Args.Invalid("Value Missing for --gui-port")
                        }
                        val value = args[i + 1].toIntOrNull()
                        if (value == null || value !in  0..65535){
                            return Args.Invalid("--gui-port: invalid port '${args[i + 1]}. expected 0..65535")
                        }
                        config = config.copy(guiPort = value)
                        i += 2
                    }

                    "--dmx-port" -> {
                        if (i + 1 >= args.size){
                            return Args.Invalid("Value Missing for --dmx-port")
                        }
                        val value = args[i + 1].toIntOrNull()
                        if (value == null || value !in  1..65535){
                            return Args.Invalid("--dmx-port: invalid port '${args[i + 1]}. expected 1..65535")
                        }
                        config = config.copy(dmxPort = value)
                        i += 2
                    }

                    "--dmx-host" -> {
                        if (i + 1 >= args.size){
                            return Args.Invalid("Value Missing for --dmx-host")
                        }
                        val host = args[i + 1]
                        if (host.isBlank()){
                            return Args.Invalid("--dmx-host: blank")
                        }
                        config = config.copy(dmxHost = host)
                        i += 2
                    }
                    else -> return Args.Invalid("Unknown argument: $option")
                }
            }
            return Args.Run(config)
        }
    }
}
