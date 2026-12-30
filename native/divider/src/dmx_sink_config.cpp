#include "../include/divider/dmx_sink_config.h"

#include <charconv>

#include "../include/divider/todo.h"
#include "../include/divider/universe_list.h"

namespace archx::divider {

DmxSinkParseResult ParseDmxSinkArgs(int argc, const char* const* argv) {
  // ZIEL
  //   Die Kommandozeile von dmx_sink lesen. Die drei Art-Net-Optionen (--target-ip, --artnet-port, --fps) prüft schon
  //   ParseSubmasterArgs: nicht noch einmal schreiben, sondern wiederverwenden.
  //
  // EIN-/AUSGABE (Beispiele)
  //   { "dmx_sink" }                                           -> ok, alle Vorgaben
  //   { "dmx_sink", "--universes", "0,2-3", "--all-remaining", "off", "--fps", "30" } -> ok, universes {0,2,3}, fps 30
  //   { "dmx_sink", "--all-remaining", "off" }                 -> Fehler, Meldung nennt "--universes" (Ziel bekäme nie etwas)
  //   { "dmx_sink", "--link-port", "5" }                       -> Fehler, Meldung nennt "--link-port"
  //   { "dmx_sink", "--fps", "nan" }                           -> Fehler, Meldung nennt "--fps" (kommt von ParseSubmasterArgs)
  //
  // SCHRITTE
  //   1. DmxSinkParseResult r; std::vector<const char*> pass{argv[0]};   // Argumente für ParseSubmasterArgs
  //   2. Schleife i = 1 .. argc-1:
  //        "--help"/"-h"            -> r.ok = r.help = true; return r;
  //        "--link-port"            -> Fehler "--link-port gibt es im Divider-Modus nicht"
  //        eigene Optionen (--divider-host/-port, --name, --universes, --all-remaining): Wert = argv[++i] (fehlt er: Fehler
  //                                    "Wert fehlt für <Option>") und sofort prüfen (Regeln in dmx_sink_config.h);
  //        --target-ip/--artnet-port/--fps: Option und Wert (soweit vorhanden) an `pass` hängen, später prüft sie der Teilparser;
  //        sonst                    -> Fehler "unbekannte Option oder Argument: <x>"
  //   3. archx::dmx::link::ParseSubmasterArgs(pass.size(), pass.data()); !ok -> r.error = sub.error; return r;
  //      Sonst r.config.output = sub.config.
  //   4. universes leer und all_remaining false -> Fehler, Meldung nennt "--universes".
  //   5. r.ok = true.
  //
  // FALLEN
  //   * Zahlen: std::from_chars in einen int, Ende prüfen (ptr == last), dann Bereich 1..65535; "12abc", "", " 5", "1.5" sind ungültig.
  //   * Ein Wert, der selbst wie eine Option aussieht (--divider-port --name x): ist keine Zahl und wird so abgelehnt.
  //   * Jede Fehlermeldung muss den Namen der Option enthalten (die Tests suchen danach).
  //
  // TEST: test_dmx_sink_config.cpp
  (void)argc;
  (void)argv;
  ARCHX_TODO("ParseDmxSinkArgs");
}

}  // namespace archx::divider
