# Schritt 3.2: Divider/Assembler (Variante A)

Ziel: Der Master spricht nicht mehr direkt mit dem DMX-Submaster, sondern mit dem Divider/Assembler, der Rahmen nach einer
Routing-Tabelle an angemeldete Ziele verteilt. Der DMX-Submaster wird dabei zum Ziel (Programm `dmx_sink`). Der Master und die
GUI bleiben unverändert: Der Divider nimmt den Port des alten DMX-Submasters (46101) ein. Alles mit `TODO` füllst du aus; die
TODOs haben Ziel, Beispiele, Schritte, Fallen und Test.

```
Master --46101--> Divider --46102 (Ziele melden sich an)--> dmx_sink --UDP--> Art-Net
                    |  Routing-Tabelle: Universum -> Ziele, Cache des neuesten Rahmens je Universum
                    +--> weitere Ziele (später: USB-Submaster mit Wing-Ports)
```

## Schritt 0

1. **Neuer Ordner `native/divider/`** (Quelle, Header, Tests, Programme). Er benutzt dein `native/dmx/` über relative Pfade
   (`../../dmx/include/link/...`, `../../../dmx/ArtNet/dmx_output.h`); passe sie an, falls du es anders eingebunden hast.
2. **CMake:** In `native/CMakeLists.txt` bei `protobuf_generate_cpp` die Datei `${CMAKE_CURRENT_SOURCE_DIR}/../schema/divider_link.proto`
   ergänzen und diesen Block ans Ende hängen:
   ```cmake
   # --- 3.2: Divider/Assembler ---
   add_library(archx_divider_lib STATIC
       divider/src/routing_table.cpp divider/src/pending_frames.cpp divider/src/router.cpp divider/src/sink_messages.cpp
       divider/src/sink_server.cpp divider/src/divider.cpp divider/src/divider_client.cpp divider/src/universe_list.cpp
       divider/src/dmx_sink_config.cpp divider/src/dmx_divider_submaster.cpp)
   target_compile_features(archx_divider_lib PUBLIC cxx_std_20)
   target_link_libraries(archx_divider_lib PUBLIC archx_dmx_link archx_dmx archx_schema Threads::Threads)
   target_compile_options(archx_divider_lib PRIVATE -Wall -Wextra -pedantic)

   get_filename_component(ARCHX_DIVIDER_VECTORS_FILE
       ${CMAKE_CURRENT_LIST_DIR}/../schema/testdata/divider_vectors.txt ABSOLUTE)
   foreach(t routing_table pending_frames router sink_messages universe_list dmx_sink_config divider divider_client divider_e2e)
       add_executable(test_${t} divider/tests/test_${t}.cpp)
       target_link_libraries(test_${t} PRIVATE archx_divider_lib)
       target_compile_definitions(test_${t} PRIVATE ARCHX_DIVIDER_VECTORS_PATH="${ARCHX_DIVIDER_VECTORS_FILE}")
       add_test(NAME divider_${t} COMMAND test_${t})
   endforeach()
   set_tests_properties(divider_divider divider_divider_client divider_divider_e2e PROPERTIES LABELS timing)

   add_executable(archx_divider divider/tools/divider_main.cpp)
   target_link_libraries(archx_divider PRIVATE archx_divider_lib)
   add_executable(dmx_sink divider/tools/dmx_sink_main.cpp)
   target_link_libraries(dmx_sink PRIVATE archx_divider_lib)
   ```
   (Die Bibliothek heißt `archx_divider_lib`, weil das Programm `archx_divider` heißt: Ziele müssen eindeutig sein.)
   Die drei Tests mit echter Zeit laufen mehrere Sekunden; in der CI mit `ctest -LE timing` auslassen oder erlauben.

## Dateien

| Pfad | Inhalt |
|---|---|
| `schema/divider_link.proto` | `SinkToDivider { SinkHello, SinkUpdate }` (Ziel → Divider); Richtung Divider → Ziel bleibt `DmxFrame` |
| `schema/testdata/divider_vectors.txt`, `tools/gen_divider_vectors.py`, `tools/divider_link_wire.py` | Referenzwerte für die Protobuf-Nachrichten (von Hand kodiert, unabhängig von protobuf) |
| `native/divider/include/divider/` | Header; **fertig:** `todo.h`, `scenario`-artige Hilfen `ValidateHello`/`ValidateUniverses` in `sink_messages.h`, `RouterSink` in `divider.h`, `DmxSinkUsage()` |
| `native/divider/src/` | Gerüst: `routing_table`, `pending_frames`, `router`, `sink_messages` (Protobuf), `sink_server`, `divider`, `divider_client`, `universe_list`, `dmx_sink_config`, `dmx_divider_submaster`; fertig: Konstruktoren und Verdrahtung |
| `native/divider/tools/` | `divider_main.cpp`, `dmx_sink_main.cpp` (Programme, Gerüst ohne eigenen Test) |
| `native/divider/tests/` | `divider_test.h` und neun Testdateien |
| `native/divider/run_divider_tests.sh` | Bauen und Testen mit g++ |
| `tools/fake_sink.py` | Fake-Ziel zum Handtesten (**fertig**) |
| `docs/adr/0010-divider-assembler.md` | Entwurf des ADR |

## Festgelegte Entscheidungen (stehen in ADR 0010, bitte prüfen)

1. Der Divider lauscht auf **46101** (Master, unverändert) und **46102** (Ziele). Ein Ziel meldet sich mit `SinkHello` (Version 1).
2. **Routing:** beanspruchte Universen nur an die ausdrücklich nennenden Ziele, die übrigen an `all_remaining`-Ziele.
3. **Cache + Nachlieferung** bei Anmeldung, Update und Abmeldung (Rückfall).
4. **Gleicher Name ersetzt** das alte Ziel.
5. **Strenge Regeln bei Steuernachrichten:** ungültiges oder fehlendes Hello, unlesbare Nachricht oder zweites Hello schließt die Verbindung
   (anders als bei Rahmen vom Master, wo ungültiger Inhalt nur übersprungen wird).
6. Pro Ziel ein Thread und ein Speicher "neuester Rahmen je Universum", ein `send()` je Stapel, `TCP_NODELAY`.

## Empfohlene Reihenfolge

1. `routing_table.cpp` → `./run_divider_tests.sh routing_table`; `pending_frames.cpp`; `universe_list.cpp`
2. `router.cpp` → `router`
3. `sink_messages.cpp` (mit dem generierten Protobuf-Code) → `sink_messages`
4. `sink_server.cpp` und `divider.cpp` → `divider` (das ist der größte Teil: Thread je Verbindung)
5. `divider_client.cpp` → `divider_client`
6. `dmx_sink_config.cpp`, `dmx_divider_submaster.cpp` → `dmx_sink_config`, `divider_e2e`
7. `divider_main.cpp`, `dmx_sink_main.cpp` (kein Test), dann Handtest

## Handtest (alles auf 127.0.0.1; den alten `dmx_submaster` im Server-Modus NICHT gleichzeitig starten)

1. Art-Net-Monitor aus 2.3 starten.
2. `archx_divider`
3. `dmx_sink --target-ip 127.0.0.1` (nimmt alle Universen)
4. Master (`./gradlew run` in `master/`) und GUI (`./gradlew run` in `gui/`): Regler bewegen, der Monitor zeigt die Werte.
5. Routing ausprobieren: `python3 tools/fake_sink.py 46102 --name wing --universes 0` meldet ein "Wing" für Universum 0 an. Der Monitor
   bekommt Universum 0 nicht mehr, das Fake-Ziel druckt die Rahmen; Strg+C am Fake-Ziel gibt Universum 0 an `dmx_sink` zurück (Rückfall).
6. Neustarts: `dmx_sink` beenden und neu starten (der Monitor bekommt den Stand sofort, ohne dass du einen Regler bewegst), danach
   den Divider (alle Teile verbinden sich selbst neu, die Werte stehen im Master).

## Fallen, auf die die Tests zielen

- Verdrängung per Name ist **vor** dem Hinzufügen des neuen Ziels zu prüfen, ein ungültiges Hello darf das alte Ziel nicht verlieren.
- Der Router ruft `Deliver` unter seinem Lock: Ein blockierendes `send()` dort würde den ganzen Divider einfrieren.
- Ein totes Ziel (liest nie): nicht blockierend senden, Speicher durch "neuester Rahmen je Universum" begrenzen.
- Beim Beenden einer Verbindung muss sich das Ziel beim Router abmelden, sonst läuft ein Zeiger auf ein zerstörtes Ziel weiter.
- `uint16_t`-Überlauf und Zahlen aus Text: erst in großen Typ lesen, dann Bereich prüfen (`ParseUniverseList`).
- `mutable_hello()` auch bei lauter Standardwerten aufrufen, sonst fehlt das oneof (Bytes `0a 00`).
- Proto-Package: Der generierte Code liegt in `archx::dividerlink`, die Domänentypen in `archx::divider`.

## Offen (steht auch im ADR)

**Entzug:** Verliert ein Ziel ein Universum, bekommt es dazu keine Rahmen mehr, behält und wiederholt aber den letzten (`DmxOutput` hat keine
Funktion zum Entfernen). Beim Handtest mit `fake_sink.py --update-after 3 --update-universes 4` sieht man es am Monitor: Universum 4 bleibt
auf dem alten Stand. Lösung später: eine Nachricht `SinkDrop` vom Divider und `DmxOutput::ClearFrame`.

## Stand der Prüfung

- **C++:** Alle neun Testdateien (rund 130 Tests) laufen grün gegen eine Referenzimplementierung (nicht mitgeliefert), die Integrationstests
  mehrfach ohne Ausfall. Gezielte Fehler in der Referenz (Routing-Regel, fehlende Nachlieferung, fehlender Cache, fehlende Verdrängung,
  fehlende Prüfung von Hello und Update, fehlendes Abmelden, fehlendes Schließen des verdrängten Ziels, fehlende Hello-Frist, veraltetes Hello
  im Client, fehlende Wiederverbindungspause, fehlendes Wiederverbinden, rückwärtige Bereiche, ungepackte Listen) werden erkannt. Nicht erkannt wird
  die **Reihenfolge** beim Stoppen des Dividers (von außen nicht sichtbar). Mit dem Gerüst schlagen die Tests als `TODO` fehl, nichts hängt.
  Geprüft wurde mit deiner echten `dmx_output.cpp`/`artnet_packet.cpp` (Header rekonstruiert), `parseDmxFrame`/`LinkServer` usw. als meine
  eigenen Kopien mit derselben Schnittstelle wie deine.
- **Protobuf:** `sink_messages.cpp` mit dem generierten Code und die Einbindung von `divider_link.proto` in CMake sind **nicht** ausgeführt.
- **Python:** `fake_sink.py` lief gegen den Referenz-Divider.
- **Nicht ausgeführt:** `divider_main.cpp`, `dmx_sink_main.cpp` und der Handtest.
