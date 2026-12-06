#pragma once
// Kommandozeilen-Einstellungen des DMX-Submasters.
#include <cstdint>
#include <string>

namespace archx::dmx::link {

struct SubmasterConfig {
  std::uint16_t link_port = 46101;        // TCP-Port für die Verbindung vom Master (nur 127.0.0.1). 0 = frei wählen (Tests)
  std::string target_ip = "127.0.0.1";    // Art-Net-Ziel: Unicast- oder Broadcast-Adresse
  std::uint16_t artnet_port = 6454;       // UDP-Port des Art-Net-Ziels
  double frames_per_second = 44.0;        // Wiederholrate der Sendeschleife
};

struct ParseResult {
  bool ok = false;        // false: error enthält eine verständliche Meldung
  bool help = false;      // true bei --help / -h (dann ist ok auch true)
  SubmasterConfig config;
  std::string error;
};

// Parst argv (argv[0] ist der Programmname und wird übersprungen). Siehe submaster_config.cpp.
ParseResult ParseSubmasterArgs(int argc, const char* const* argv);

// Hilfe (fertig): Text für --help und für Fehlermeldungen.
inline std::string SubmasterUsage() {
  return "Aufruf: dmx_submaster [Optionen]\n"
         "  --link-port N     TCP-Port für den Master, 0..65535   (Vorgabe 46101, nur 127.0.0.1)\n"
         "  --target-ip A     Art-Net-Ziel, IPv4-Adresse          (Vorgabe 127.0.0.1)\n"
         "  --artnet-port N   Art-Net-UDP-Port, 1..65535          (Vorgabe 6454)\n"
         "  --fps X           Wiederholrate, 1..100               (Vorgabe 44)\n"
         "  --help, -h        diese Hilfe\n";
}

}  // namespace archx::dmx::link
