// Programm "link_bench_tx": Sender der Messung. Gibt am Ende EINE JSON-Zeile mit dem Ergebnis des Senders aus.
//
// AUFRUF
//   link_bench_tx --scenario dmx_64u_44hz_burst --port 46200 [--host 127.0.0.1] [--seconds 10] [--nodelay on|off]
//   link_bench_tx --list              (alle Szenarionamen, einen pro Zeile, ausgeben, Rückgabe 0)
//
// SCHRITTE
//   1. Argumente lesen. --scenario Pflicht und muss in BuiltinScenarios() stehen (FindScenario), sonst Meldung mit
//      den gültigen Namen und Rückgabe 2. --port Pflicht. --nodelay on (Vorgabe) oder off, alles andere Fehler.
//   2. SenderOptions füllen, SenderResult r = RunSender(*scenario, options).
//   3. !r.connected: Meldung auf stderr, Rückgabe 1.
//   4. stdout: {"scenario":"<name>","sent":N,"skipped_ticks":N,"duration_s":F,"nodelay":true|false}  (Fixed3 für F)
//   5. Rückgabe 0.
//
// FALLEN
//   * Der Empfänger muss VOR dem Sender laufen (das Skript tools/run_bench.sh sorgt dafür).
//   * skipped_ticks > 0 heißt: Der Sender selbst kam nicht hinterher. Dann sagt die Messung etwas über den Sender, nicht
//     über die Leitung; bench_summary.py markiert so eine Zeile.
#include <cerrno>
#include <cmath>
#include <cstdlib>
#include <iostream>
#include <string>

#include "../include/bench/bench_sender.h"
#include "../include/bench/report.h"
#include "../include/bench/scenario.h"

int main(int argc, char** argv) {
  using namespace archx::bench;
  std::string scenario_name, host = "127.0.0.1";
  bool have_port = false, nodelay = true, list = false;
  long port = 0;
  double seconds = 0;

  for (int i = 1; i < argc; ++i) {
    const std::string arg = argv[i];
    if (arg == "--list") {
      list = true;
      continue;
    }
    if (i + 1 >= argc) {
      std::cerr << "link_bench_tx: missing value for " << arg << "\n";
      return 2;
    }
    const std::string value = argv[++i];
    char* end = nullptr;
    errno = 0;
    if (arg == "--scenario") {
      scenario_name = value;
    } else if (arg == "--host") {
      host = value;
    } else if (arg == "--port") {
      port = std::strtol(value.c_str(), &end, 10);
      if (errno != 0 || end == value.c_str() || *end != '\0' || port < 0 || port > 65535) {
        std::cerr << "link_bench_tx: invalid port: " << value << "\n";
        return 2;
      }
      have_port = true;
    } else if (arg == "--seconds") {
      seconds = std::strtod(value.c_str(), &end);
      if (errno != 0 || end == value.c_str() || *end != '\0' || !std::isfinite(seconds) || seconds < 0) {
        std::cerr << "link_bench_tx: invalid --seconds: " << value << "\n";
        return 2;
      }
    } else if (arg == "--nodelay") {
      if (value != "on" && value != "off") {
        std::cerr << "link_bench_tx: --nodelay must be on or off\n";
        return 2;
      }
      nodelay = value == "on";
    } else {
      std::cerr << "link_bench_tx: unknown option " << arg << "\n";
      return 2;
    }
  }

  if (list) {
    // Names only, one per line: tools/run_bench.sh uses the output as its scenario list.
    for (const auto& s : BuiltinScenarios()) std::cout << s.name << "\n";
    return 0;
  }
  const Scenario* scenario = FindScenario(scenario_name);
  if (scenario == nullptr || !have_port) {
    if (scenario == nullptr) {
      std::cerr << "link_bench_tx: " << (scenario_name.empty() ? "--scenario is required" : "unknown scenario " + scenario_name)
                << "; valid:";
      for (const auto& s : BuiltinScenarios()) std::cerr << " " << s.name;
      std::cerr << "\n";
    } else {
      std::cerr << "link_bench_tx: --port is required\n";
    }
    return 2;
  }

  SenderOptions options;
  options.host = host;
  options.port = static_cast<std::uint16_t>(port);
  options.tcp_nodelay = nodelay;
  options.seconds = seconds;
  const SenderResult r = RunSender(*scenario, options);
  if (!r.connected) {
    std::cerr << "link_bench_tx: " << r.error << "\n";
    return 1;
  }
  if (!r.error.empty()) std::cerr << "link_bench_tx: " << r.error << "\n";
  std::cout << "{\"scenario\":\"" << scenario->name << "\",\"sent\":" << r.sent
            << ",\"skipped_ticks\":" << r.skipped_ticks << ",\"duration_s\":" << Fixed3(r.duration_s)
            << ",\"nodelay\":" << (nodelay ? "true" : "false") << "}\n";
  return 0;
}
