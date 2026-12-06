// Programm "dmx_submaster": nimmt Rahmen vom Master entgegen und sendet sie als Art-Net.
//
// TODO (kleiner Rest ohne eigenen Test; wird beim Handtest geprüft):
//
// ZIEL
//   Kommandozeile lesen, DmxSubmaster starten, auf Strg+C / SIGTERM warten, sauber beenden.
//
// SCHRITTE
//   1. ParseSubmasterArgs(argc, argv). !ok -> Fehlermeldung + SubmasterUsage() auf std::cerr, return 2.
//      help -> SubmasterUsage() auf std::cout, return 0.
//   2. Signale: std::atomic<bool> g_stop (Datei-static, ODER volatile sig_atomic_t) und mit sigaction
//      für SIGINT und SIGTERM einen Handler setzen, der nur g_stop = true schreibt.
//      (Im Handler sonst NICHTS tun: kein cout, kein join, keine Locks.)
//   3. DmxSubmaster submaster(result.config); try { submaster.Start(); } catch (const std::exception& e)
//      -> Meldung auf std::cerr, return 1.
//   4. Eine Zeile ausgeben: "dmx_submaster läuft: Link 127.0.0.1:<link_port>, Art-Net -> <ip>:<port>".
//   5. while (!g_stop) std::this_thread::sleep_for(100ms);
//   6. submaster.Stop(); return 0.
//
// FALLEN
//   * Ohne sigaction-Handler beendet Strg+C das Programm ohne Destruktoren: Rahmen bleiben unausgesendet
//     und der Master sieht einen harten Abbruch statt eines Schließens.
//   * SIGPIPE: Schreibt der Server in einen toten Socket, kann SIGPIPE das Programm töten.
//     LinkServer schreibt nur mit send(..., MSG_NOSIGNAL)? Der Server in 2.4 sendet nichts zurück,
//     trotzdem zur Sicherheit signal(SIGPIPE, SIG_IGN) setzen.
//
// CMake: siehe docs/step-2-6.md (Ziel "dmx_submaster").
#include <iostream>

int main() {
  std::cerr << "dmx_submaster: noch nicht implementiert (siehe TODO in dmx_submaster_main.cpp)\n";
  return 1;
}
