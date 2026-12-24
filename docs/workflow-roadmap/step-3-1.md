# Schritt 3.1: Messung der TCP-Leitung

Ziel: Zahlen statt Vermutungen. Phase 3 bringt den Divider/Assembler und damit mehr Hops; deine ADRs 0003 und 0008 sagen,
dass Shared Memory oder ZeroMQ erst nach einer Messung kommen. Dieses Paket enthält die Werkzeuge dafür: Sender und
Empfänger in C++, einen Sender in Kotlin (damit auch JVM-Pausen sichtbar werden), die Statistik, ein Skript für die Läufe und
die Auswertung gegen Grenzwerte. Alles mit `TODO` füllst du aus; die TODO-Beschreibungen haben wieder Ziel, Beispiele, Schritte,
Fallen und Test.

## Schritt 0

1. **Neuer Ordner `native/bench/`** (Quelle, Header, Tests, Programme). Er benutzt `FrameDecoder` und `encodeFrame` aus
   deinem `native/dmx/` (Pfade `../../dmx/include/link/frame_codec.h`); passe sie an, falls du dort anders einbindest.
2. **CMake:** diesen Block ans Ende von `native/CMakeLists.txt`:
   ```cmake
   # --- 3.1: Leitungsmessung ---
   add_library(archx_bench STATIC
       bench/src/probe.cpp bench/src/stats.cpp bench/src/pacer.cpp bench/src/recorder.cpp
       bench/src/report.cpp bench/src/bench_sender.cpp bench/src/bench_receiver.cpp)
   target_include_directories(archx_bench PUBLIC ${CMAKE_CURRENT_LIST_DIR}/bench/include)
   target_compile_features(archx_bench PUBLIC cxx_std_20)
   target_link_libraries(archx_bench PUBLIC archx_dmx_link Threads::Threads)
   target_compile_options(archx_bench PRIVATE -Wall -Wextra -pedantic)

   get_filename_component(ARCHX_BENCH_VECTORS_FILE
       ${CMAKE_CURRENT_LIST_DIR}/../schema/testdata/bench_probe_vectors.txt ABSOLUTE)
   foreach(t probe stats pacer recorder report scenario loopback)
       add_executable(test_bench_${t} bench/tests/test_bench_${t}.cpp)
       target_link_libraries(test_bench_${t} PRIVATE archx_bench)
       target_compile_definitions(test_bench_${t} PRIVATE ARCHX_BENCH_VECTORS_PATH="${ARCHX_BENCH_VECTORS_FILE}")
       add_test(NAME bench_${t} COMMAND test_bench_${t})
   endforeach()
   # Tests mit echter Zeit können auf ausgelasteten CI-Rechnern wackeln: in der CI mit `ctest -LE timing` auslassen.
   set_tests_properties(bench_pacer bench_loopback PROPERTIES LABELS timing)

   add_executable(link_bench_rx bench/tools/link_bench_rx.cpp)
   target_link_libraries(link_bench_rx PRIVATE archx_bench)
   add_executable(link_bench_tx bench/tools/link_bench_tx.cpp)
   target_link_libraries(link_bench_tx PRIVATE archx_bench)
   ```
3. **Gradle** (`master/build.gradle.kts`), Aufgabe für den Kotlin-Sender:
   ```kotlin
   tasks.register<JavaExec>("benchTx") {
       group = "verification"
       classpath = sourceSets["main"].runtimeClasspath
       mainClass.set("archx.master.bench.LinkBenchTxKt")
   }
   ```
4. **`.gitignore`:** Zeile `bench-results/` ergänzen.
5. **Package:** `Probe.kt`/`LinkBenchTx.kt` liegen in `archx.master.bench`; `LinkBenchTxTest` nutzt deinen `FrameDecoder` aus
   `archx.master.dmxlink`.

## Dateien

| Pfad | Inhalt |
|---|---|
| `native/bench/include/bench/` | `probe.h`, `stats.h`, `pacer.h`, `recorder.h`, `report.h`, `bench_sender.h`, `bench_receiver.h`; **fertig:** `clock.h`, `scenario.h`, `todo.h` |
| `native/bench/src/` | Gerüst; in `report.cpp` ist `Fixed3` fertig |
| `native/bench/tools/` | `link_bench_rx.cpp`, `link_bench_tx.cpp` (Programme, Gerüst ohne eigenen Test) |
| `native/bench/tests/` | `bench_test.h` (Mini-Testrahmen) und sieben Testdateien |
| `native/bench/run_bench_tests.sh` | Bauen und Testen mit g++ ohne CMake |
| `master/src/main/kotlin/bench/` | `Probe.kt`, `LinkBenchTx.kt` (Gerüst) |
| `master/src/test/kotlin/` | `ProbeTest.kt`, `LinkBenchTxTest.kt` |
| `schema/testdata/bench_probe_vectors.txt` | Referenzwerte für die Probe (C++ und Kotlin) |
| `tools/` | `gen_bench_probe_vectors.py`, `bench_summary.py` + `test_bench_summary.py` (**fertig**), `run_bench.sh` (**fertig**) |
| `docs/adr/0009-transport-messung.md` | Vorlage: Anforderungen, Methode, Platz für Ergebnisse und Entscheidung |

## Was gemessen wird (und was nicht)

Gemessen wird die **einseitige Latenz** einer Nachricht von `send()` im Sender bis `recv()` im Empfänger über TCP auf
Loopback, dazu Jitter (Streuung der Latenz), Abstände zwischen Ankünften, Verlust, Duplikate und Umsortierung. Nicht gemessen
werden die Rechenzeit im Master, das Zeichnen der GUI und das Senden der Art-Net-Pakete.

Szenarien (Daten in `scenario.h`): `dmx_1u_44hz`, `dmx_64u_44hz_burst`, `dmx_64u_44hz_batched`, `events_1khz`, `events_10khz`,
`mixed_dmx64_events1khz`. Der Unterschied zwischen `burst` und `batched` bildet den Fall ab, bei dem ein Sender 64 Rahmen
einzeln schreibt, gegenüber einem `write` mit allem auf einmal (wie dein `DmxLinkClient`).

## Empfohlene Reihenfolge

1. `probe.cpp` → `./run_bench_tests.sh probe` (und `ProbeTest.kt`; beide prüfen dieselben Referenzwerte)
2. `stats.cpp` (Perzentile: Fließkomma-Falle beachten) → `stats`
3. `pacer.cpp` (`TickTimeNs`, dann `TickPlanner`, zuletzt `Pacer`) → `pacer`
4. `recorder.cpp` → `recorder`; `report.cpp` (`ToJson`, `ToText`) → `report`; `scenario` läuft ohne Zutun
5. `bench_receiver.cpp`, dann `bench_sender.cpp` → `loopback`
6. `link_bench_rx.cpp`, `link_bench_tx.cpp` (kein Test, der Handlauf prüft sie)
7. Kotlin: `Probe.kt` → `ProbeTest`; `LinkBenchTx.parseArgs`, dann `run` → `LinkBenchTxTest`
8. Messen: `tools/run_bench.sh`; Ergebnisse in ADR 0009 eintragen

## Messen

```bash
# im Repo-Hauptordner, nach dem Bauen der Programme (BUILD_DIR enthält link_bench_rx und link_bench_tx)
NODELAY_VARIANTS="on off" tools/run_bench.sh                 # C++-Sender, jedes Szenario mit und ohne Nagle
TX=kotlin NODELAY_VARIANTS="on off" tools/run_bench.sh       # JVM-Sender (nur Szenarien mit einem Strom)
python3 tools/bench_summary.py bench-results/<datei>.jsonl   # Tabelle neu ausgeben, z. B. mit --factor 2
```

Das Skript wärmt für den Kotlin-Sender die JVM mit einem 2-Sekunden-Lauf auf (verworfen). Es meldet je Zeile **OK**, **WARN**
(nur das Maximum liegt über dem Grenzwert), **FAIL** (Verlust, Duplikate, Umsortierung, Framing-Fehler oder p99 über dem
Grenzwert) oder **UNGUELTIG** (Sender kam nicht hinterher oder die Uhren passen nicht; die Messung sagt dann nichts über die Leitung).
Messe auf einem ruhigen Rechner (nichts anderes laufen lassen), wiederhole auffällige Läufe, und halte Rechner und Last für ADR 0009 fest.

## Fallen, auf die die Tests zielen

- Perzentile mit `ceil(p / 100 * N)`: bei p = 99,9 und N = 1000 ergibt das Fließkomma 999,0000000000001 und damit Rang 1000 statt 999.
- Takte aufaddieren statt aus der Nummer berechnen: Rundungsfehler summieren sich (44 Hz über einen Tag um Sekunden).
- Nach einem Stillstand alle verpassten Takte nachholen: sendet plötzlich 44 Rahmen auf einmal und verfälscht die Messung.
- Empfangszeit erst nach dem Zerlegen der Rahmen nehmen: misst die eigene Auswertung mit.
- Sendezeit schon beim Planen statt unmittelbar vor `send()` nehmen: misst die eigene Wartezeit.
- `uint64`/`int64` falsch lesen: Bytes erst auf 64 Bit erweitern, dann schieben (`static_cast<uint64_t>(byte) << 56`).
- `SIGPIPE`, wenn der Empfänger zuerst schließt: `MSG_NOSIGNAL`.
- Kotlin: `use {}` auf dem Ausgabestrom schließt den Socket (derselbe Fehler wie beim `DmxLinkClient`).

## Beobachtung aus meiner Testumgebung (nicht auf deinen Rechner übertragbar)

Mit meinem Referenz-Sender und `dmx_64u_44hz_burst` (64 Rahmen je Takt, jeder in einem eigenen `send()`), 3 Sekunden:

| `TCP_NODELAY` | p50 | p99 | max |
|---|---:|---:|---:|
| an | 49 µs | 165 µs | 225 µs |
| aus | 45 µs | 22 804 µs | 43 222 µs |

Ohne `TCP_NODELAY` hält Nagle die kleinen Folge-Schreibvorgänge zurück, bis die Bestätigung des ersten da ist; das kostet
mehrere Millisekunden, während p50 gleich bleibt. Deshalb kommt in ADR 0009 sicher `TCP_NODELAY` auf alle Link-Sockets
(`LinkServer` angenommene Verbindung, `DmxLinkClient`, `GuiLinkServer` angenommene Verbindung, `GuiLinkClient`),
egal wie der Rest ausgeht. Dein `DmxLinkClient` schreibt alle Rahmen eines Takts in einem `write`, ist also kaum betroffen,
die Einstellung schützt aber die Fälle mit mehreren kleinen Schreibvorgängen (zum Beispiel Fader-Ereignisse).

## Stand der Prüfung

- **C++:** Alle Tests laufen grün gegen eine Referenzimplementierung (nicht mitgeliefert), die Zeit-Tests 6-mal ohne Ausfall.
  Gezielte Fehler in der Referenz (falsche Byte-Reihenfolge, naive Perzentile, N−1 in der Standardabweichung, aufgerundete Periode,
  falsche Grenze und fehlendes Überspringen im Planer, falsche Zählung von Duplikaten, Umsortierung, negativen Latenzen, Verlust, fehlende
  Maskierung im JSON, Nummern je Strom statt gemeinsam, fehlendes Schließen) werden von den Tests erkannt. Mit dem Gerüst
  schlagen sie als `TODO` fehl. Die Prüfung nutzte meine eigene `FrameDecoder`-Kopie mit derselben Schnittstelle wie deine.
- **Python:** `tools/test_bench_summary.py` (20 Tests) läuft. `run_bench.sh` lief mit meinen Referenzprogrammen durch (Auswertung inklusive).
- **Kotlin** (`ProbeTest`, `LinkBenchTxTest`, Gerüst), `CMake`-Block und die `Gradle`-Aufgabe sind **nicht ausgeführt**.
  `run_bench.sh` mit `TX=kotlin` ist deshalb ungeprüft.
