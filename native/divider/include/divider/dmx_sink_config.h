#pragma once
// Kommandozeile des DMX-Submasters im Divider-Modus (Programm "dmx_sink", Phase 3).
#include <cstdint>
#include <string>
#include <vector>

#include "../../../dmx/include/link/submaster_config.h"

namespace archx::divider {

struct DmxSinkConfig {
  std::string divider_host = "127.0.0.1";
  std::uint16_t divider_port = 46102;
  std::string name = "dmx-artnet";
  std::vector<std::uint16_t> universes;     // ausdrücklich gewünscht (leer erlaubt, wenn all_remaining an ist)
  bool all_remaining = true;
  archx::dmx::link::SubmasterConfig output;  // nur target_ip, artnet_port, frames_per_second werden benutzt
};

struct DmxSinkParseResult {
  bool ok = false;
  bool help = false;
  DmxSinkConfig config;
  std::string error;
};

// Hilfe (fertig): Text für --help.
inline std::string DmxSinkUsage() {
  return "Aufruf: dmx_sink [Optionen]\n"
         "  --divider-host H       Rechner des Dividers                  (Vorgabe 127.0.0.1)\n"
         "  --divider-port N       Port der Ziele am Divider, 1..65535   (Vorgabe 46102)\n"
         "  --name NAME            Name dieses Ziels, 1..64 Bytes        (Vorgabe dmx-artnet)\n"
         "  --universes LISTE      gewünschte Universen, z. B. 0,1,5-8   (Vorgabe: keine)\n"
         "  --all-remaining on|off zusätzlich alle nicht vergebenen      (Vorgabe on)\n"
         "  --target-ip A          Art-Net-Ziel, IPv4                    (Vorgabe 127.0.0.1)\n"
         "  --artnet-port N        Art-Net-UDP-Port, 1..65535            (Vorgabe 6454)\n"
         "  --fps X                Wiederholrate, 1..100                 (Vorgabe 44)\n"
         "  --help, -h             diese Hilfe\n";
}

// Regeln (test_dmx_sink_config.cpp):
//   --divider-host: nicht leer, keine Leerzeichen.   --divider-port: 1..65535.   --name: 1..64 Bytes.
//   --universes: ParseUniverseList.   --all-remaining: genau "on" oder "off".
//   --target-ip / --artnet-port / --fps: wie ParseSubmasterArgs (gleiche Prüfungen, gleiche Fehlermeldungen).
//   --link-port gibt es hier nicht (Fehler, Meldung nennt "--link-port").
//   --help/-h: ok + help. Eine Option mehrfach: die letzte gilt. Unbekanntes oder freistehendes Wort: Fehler.
//   Ein Ziel, das nie etwas bekäme (keine --universes und --all-remaining off), ist ein Fehler, Meldung nennt "--universes".
//   Jede Fehlermeldung nennt die Option.
DmxSinkParseResult ParseDmxSinkArgs(int argc, const char* const* argv);

}  // namespace archx::divider
