// Programm "dmx_sink": der DMX-Submaster im Divider-Modus (Phase 3): meldet sich beim Divider an und gibt die empfangenen
// Rahmen als Art-Net aus. Ersetzt später das Programm dmx_submaster (Server-Modus aus Phase 2).
//
// TODO (kleiner Rest ohne eigenen Test; wird beim Handtest geprüft):
//
// SCHRITTE
//   1. ParseDmxSinkArgs(argc, argv). !ok -> Fehlermeldung + DmxSinkUsage() auf stderr, Rückgabe 2. help -> DmxSinkUsage() auf stdout, 0.
//   2. SIGINT/SIGTERM-Handler (nur ein Flag setzen), signal(SIGPIPE, SIG_IGN).
//   3. DmxDividerSubmaster sink(result.config); try { sink.Start(); } catch (const std::exception& e) -> Meldung, Rückgabe 1.
//      Start() kehrt auch zurück, wenn der Divider noch nicht läuft: der Client verbindet sich selbst, sobald er da ist.
//   4. Eine Zeile: "dmx_sink '<name>' läuft: Divider 127.0.0.1:<port>, Art-Net -> <ip>:<port>".
//   5. Schleife bis zum Signal, alle 200 ms: Änderungen von sink.connected() melden ("verbunden mit dem Divider" /
//      "Verbindung zum Divider verloren, versuche es weiter"), nur bei Änderung.
//   6. sink.Stop(); Schlusszeile mit PacketsSent() und RejectedFrames(); Rückgabe 0.
//
// FALLEN
//   * Läuft der Divider nicht, ist das KEIN Fehler: dmx_sink wartet und verbindet sich später (Wiederverbinden mit Pause).
//   * Beim Verlust des Dividers sendet die Ausgabe die letzten Rahmen weiter (Lampen bleiben an): nichts löschen.
#include <iostream>

int main() {
  std::cerr << "dmx_sink: noch nicht implementiert (siehe TODO in dmx_sink_main.cpp)\n";
  return 1;
}
