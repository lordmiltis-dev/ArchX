// Programm "link_bench_rx": Empfänger der Messung. Gibt am Ende EINE JSON-Zeile mit dem Bericht aus.
//
// AUFRUF
//   link_bench_rx --port 46200 [--scenario dmx_1u_44hz] [--expected-sent N] [--timeout-s 60]
//
// SCHRITTE
//   1. Argumente lesen (--port Pflicht, 0..65535; --scenario Beschriftung für den Bericht, Vorgabe "unnamed";
//      --expected-sent Vorgabe 0 = höchste Nummer + 1; --timeout-s Vorgabe 60). Fehler: Meldung auf stderr, Rückgabe 2.
//   2. BenchReceiver rx; if (!rx.Start(port)) -> Meldung, Rückgabe 1.
//   3. Auf stderr "link_bench_rx wartet auf 127.0.0.1:<rx.port()>" (damit das Skript weiß, dass er bereit ist).
//   4. rx.WaitFinished(timeout_s * 1000) - false (Zeitüberschreitung): Meldung auf stderr; trotzdem berichten.
//   5. BenchReport r = rx.Report(expected_sent, scenario); std::cout << ToJson(r) << "\n"; std::cerr << ToText(r);
//   6. rx.Stop(); Rückgabe 0 (auch bei Verlusten: die Bewertung macht tools/bench_summary.py).
//
// FALLEN
//   * Das JSON gehört nach stdout, alles andere nach stderr (das Skript liest stdout).
//   * Strg+C: nicht nötig zu behandeln, die Messung ist kurz.
#include <cerrno>
#include <cmath>
#include <cstdint>
#include <cstdlib>
#include <iostream>
#include <string>

#include "../include/bench/bench_receiver.h"
#include "../include/bench/report.h"

namespace {

bool ParseUint(const std::string& text, std::uint64_t max, std::uint64_t& out) {
  if (text.empty() || text[0] == '-') return false;
  char* end = nullptr;
  errno = 0;
  const unsigned long long v = std::strtoull(text.c_str(), &end, 10);
  if (errno != 0 || end == text.c_str() || *end != '\0' || v > max) return false;
  out = v;
  return true;
}

}  // namespace

int main(int argc, char** argv) {
  using namespace archx::bench;
  bool have_port = false;
  std::uint64_t port = 0, expected_sent = 0, timeout_s = 60;
  std::string scenario = "unnamed";

  for (int i = 1; i < argc; ++i) {
    const std::string arg = argv[i];
    if (i + 1 >= argc) {
      std::cerr << "link_bench_rx: missing value for " << arg << "\n";
      return 2;
    }
    const std::string value = argv[++i];
    bool ok = true;
    if (arg == "--port") {
      ok = ParseUint(value, 65535, port);
      have_port = ok;
    } else if (arg == "--scenario") {
      scenario = value;
    } else if (arg == "--expected-sent") {
      ok = ParseUint(value, UINT64_MAX, expected_sent);
    } else if (arg == "--timeout-s") {
      ok = ParseUint(value, 86400, timeout_s);
    } else {
      std::cerr << "link_bench_rx: unknown option " << arg << "\n";
      return 2;
    }
    if (!ok) {
      std::cerr << "link_bench_rx: invalid value for " << arg << ": " << value << "\n";
      return 2;
    }
  }
  if (!have_port) {
    std::cerr << "usage: link_bench_rx --port N [--scenario NAME] [--expected-sent N] [--timeout-s N]\n";
    return 2;
  }

  BenchReceiver rx;
  if (!rx.Start(static_cast<std::uint16_t>(port))) {
    std::cerr << "link_bench_rx: cannot listen on 127.0.0.1:" << port << "\n";
    return 1;
  }
  // The runner script waits for this line.
  std::cerr << "link_bench_rx wartet auf 127.0.0.1:" << rx.port() << std::endl;

  if (!rx.WaitFinished(static_cast<int>(timeout_s * 1000))) {
    std::cerr << "link_bench_rx: timeout after " << timeout_s << " s, reporting what arrived\n";
  }
  const BenchReport report = rx.Report(expected_sent, scenario);
  std::cout << ToJson(report) << "\n";   // stdout carries only the JSON line
  std::cerr << ToText(report);
  rx.Stop();
  return 0;
}
