#include "../include/link/submaster_config.h"

#include <arpa/inet.h>

#include <charconv>
#include <cmath>
#include <cstring>
#include <string_view>

#include "../include/link/todo.h"

namespace archx::dmx::link {

ParseResult ParseSubmasterArgs(int argc, const char* const* argv) {
  // ZIEL
  //   Aus der Kommandozeile eine SubmasterConfig machen und jede ungültige Eingabe mit einer klaren
  //   Meldung ablehnen. Wichtig vor allem bei --target-ip: DmxOutput prüft die Adresse erst in seinem
  //   Sende-Thread und wirft dort eine Ausnahme, das beendet das ganze Programm.
  //
  // EIN-/AUSGABE (Beispiele)
  //   { "prog" }                                   -> ok, alle Vorgaben
  //   { "prog", "--link-port", "5000", "--fps", "30" } -> ok, link_port 5000, fps 30
  //   { "prog", "--help" }                         -> ok = true, help = true
  //   { "prog", "--link-port", "70000" }           -> ok = false, error enthält "--link-port"
  //   { "prog", "--target-ip", "999.1.1.1" }       -> ok = false, error enthält "--target-ip"
  //   { "prog", "--bogus" }                        -> ok = false, error enthält "--bogus"
  //
  // REGELN (genau so testet es test_submaster_config.cpp)
  //   --link-port N     0..65535 (0 erlaubt: das Betriebssystem wählt, für Tests)
  //   --artnet-port N   1..65535
  //   --fps X           Kommazahl, 1..100, weder NaN noch unendlich
  //   --target-ip A     IPv4-Adresse, geprüft mit inet_pton(AF_INET, ...); "255.255.255.255" ist gültig
  //   --help / -h       sofort ok + help = true, ohne weitere Argumente zu lesen
  //   Wert steht im NÄCHSTEN Argument ("--link-port 5000"); eine Option mehrfach: die letzte gilt.
  //   Jedes andere Argument (unbekannte Option oder freistehendes Wort) ist ein Fehler.
  //
  // SCHRITTE
  //   1. ParseResult r; r.config hat schon die Vorgaben. Schleife i = 1 .. argc-1 (argv[0] ist der Programmname).
  //   2. std::string_view arg = argv[i]; bei "--help"/"-h": r.ok = true; r.help = true; return r.
  //   3. Bekannte Option: Fehlt das nächste Argument (i + 1 >= argc) -> Fehler "Wert fehlt für <option>".
  //   4. Zahlen: std::from_chars(first, last, wert) und DANACH prüfen, dass ec == std::errc() UND
  //      ptr == last (sonst wäre "12abc" ein gültiges 12). Für Ports einen unsigned-Typ größer als 16 Bit
  //      lesen (z. B. int), erst danach den Bereich prüfen, sonst wird 70000 still zu 4464.
  //      "-5", "", "1.5" sind für Ports Fehler.
  //   5. fps mit std::from_chars(double) (GCC >= 11), dann std::isfinite und Bereich 1..100 prüfen.
  //   6. IP: inet_pton(AF_INET, text, &addr) == 1, sonst Fehler.
  //   7. Fehlerfall: r.ok = false; r.error = "<Option>: <was falsch war>"; return r (Rest nicht mehr lesen).
  //   8. Am Ende r.ok = true.
  //
  // FALLEN
  //   * std::stoi/atoi nehmen "12abc" und werfen oder liefern 0: nicht verwenden.
  //   * Die Fehlermeldung MUSS den Namen der Option enthalten (die Tests suchen danach).
  //
  // TEST
  //   test_submaster_config.cpp (Vorgaben, alle Optionen, Hilfe, jede Fehlerart).
  ParseResult r;
  auto fail = [&](std::string_view option, std::string_view reason) -> ParseResult {
    r.ok = false;
    r.error = std::string(option)+ ": "+std::string(reason);
    return r;
  };

  for (int i = 1; i < argc; ++i) {
    std::string_view arg = argv[i];
    if (arg == "-h" || arg == "--help") {
      r.ok = true;
      r.help = true;
      return r;
    }

    if (arg == "--link-port" || arg == "--artnet-port" || arg == "--fps" || arg == "--target-ip") {
      if (i+1 >= argc) {
        return fail(arg, "Invalid Value Missing");
      }
      std::string_view val = argv[++i];

      if (arg == "--link-port" || arg == "--artnet-port") {
        int port = 0;
        auto [ptr, ec] = std::from_chars(val.data(), val.data() + val.size(), port);
        if (ec != std::errc() || ptr != val.data() + val.size()) {
          return fail(arg, "Invalid Portnumber");
        }

        int min_port = (arg == "--link-port") ? 0 : 1;
        if (port < min_port || port > 65535) {
          return fail(arg, "Port number out of range");
        }

        if (arg == "--link-port") {
          r.config.link_port = static_cast<std::uint16_t>(port);
        }else {
          r.config.artnet_port = static_cast<std::uint16_t>(port);
        }
      }else if (arg == "--fps") {
        double fps = 0.0;
        auto [ptr, ec] = std::from_chars(val.data(), val.data() + val.size(), fps);
        if (ec != std::errc() || ptr != val.data() + val.size() || !std::isfinite(fps)) {
          return fail(arg, "Invalid FPS");
        }
        if (fps < 1.0 || fps > 100.0) {
          return fail(arg, "FPS out of range");
        }
        r.config.frames_per_second = fps;
      }else if (arg == "--target-ip") {
        std::string ip_str(val);
        in_addr addr{};
        if (inet_pton(AF_INET, ip_str.c_str(), &addr) != 1) {
          return fail(arg, "Invalid IPv4 Address");
        }
        r.config.target_ip = std::move(ip_str);
      }
    }else {
      return fail(arg, "Unknown Option");
    }
  }
  r.ok = true;
  return r;
}

}  // namespace archx::dmx::link
