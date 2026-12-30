// Programm "archx_divider": Divider/Assembler (Phase 3). Nimmt Rahmen vom Master (Port 46101) entgegen und verteilt sie an
// angemeldete Ziele (Port 46102).
//
// TODO (kleiner Rest ohne eigenen Test; wird beim Handtest geprüft):
//
// AUFRUF
//   archx_divider [--master-port N] [--sink-port N] [--hello-timeout-ms N] [--help]
//
// SCHRITTE
//   1. Argumente lesen: --master-port und --sink-port 0..65535 (Vorgabe 46101 und 46102), --hello-timeout-ms 100..60000
//      (Vorgabe 5000). Strenge Zahlenprüfung wie in ParseSubmasterArgs (std::from_chars, Ende prüfen). Fehler: Meldung und
//      Hilfe auf stderr, Rückgabe 2. --help: Hilfe auf stdout, Rückgabe 0.
//   2. SIGINT/SIGTERM: sigaction mit einem Handler, der nur ein Flag (volatile sig_atomic_t oder std::atomic<bool>) setzt.
//      SIGPIPE ignorieren (signal(SIGPIPE, SIG_IGN)).
//   3. DividerConfig füllen; Divider divider(config); try { divider.Start(); } catch (const std::exception& e) -> Meldung, Rückgabe 1
//      (typisch: Port belegt, zum Beispiel läuft noch der alte dmx_submaster im Server-Modus auf 46101).
//   4. Eine Zeile: "archx_divider läuft: Master 127.0.0.1:<master_port>, Ziele 127.0.0.1:<sink_port>".
//   5. Schleife bis zum Signal: alle 200 ms schlafen; ändert sich divider.SinkNames(), eine Zeile "Ziele: a, b" ausgeben
//      (nur bei Änderung, nicht ständig).
//   6. divider.Stop(); eine Schlusszeile mit Stats() (Rahmen, Zustellungen, angemeldete Ziele); Rückgabe 0.
//
// FALLEN
//   * Im Handlauf nicht gleichzeitig den alten dmx_submaster (Server-Modus, Port 46101) und den Divider starten.
//   * Im Signalhandler nichts tun außer das Flag setzen (kein cout, kein join, keine Locks).
#include <iostream>

int main() {
  std::cerr << "archx_divider: noch nicht implementiert (siehe TODO in divider_main.cpp)\n";
  return 1;
}
