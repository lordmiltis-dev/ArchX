# Schritt 2.6: Alles zusammen (Master-Programm, DMX-Submaster-Programm, Handtest)

Ziel: Ein Regler in der GUI bewegt eine Lampe oder den Art-Net-Monitor. Dieses Paket enthält Tests, Hilfen und Gerüst
für die letzten Teile; alles mit `TODO` füllst du aus. Die TODO-Beschreibungen sind diesmal ausführlicher: Ziel,
Beispiele, Schritte, Fallen und der Test, der es prüft.

## Schritt 0 (Vorbereitung, 5 Minuten)

1. **`ExampleShow.kt` verschieben:** von `master/src/test/kotlin/` nach `master/src/main/kotlin/patchbuilding/`, dort
   `package patchbuilding` an den Anfang setzen. Grund: Das Programm im Hauptordner kann keine Klasse aus dem Testordner
   benutzen. Die Tests, die sie nutzen, bekommen `import patchbuilding.ExampleShow` (`MasterAppTest` hat ihn schon).
2. **Gradle:** `application`-Plugin in `master/build.gradle.kts` ergänzen:
   ```kotlin
   plugins {
       kotlin("jvm") version "2.3.0"
       id("com.google.protobuf") version "0.9.4"
       application
   }
   application {
       mainClass.set("archx.master.app.MasterMainKt")
   }
   ```
3. **CMake:** diesen Block ans Ende von `native/CMakeLists.txt` (nach der Schleife der `link_*`-Tests):
   ```cmake
   # --- 2.6: DMX-Submaster ---
   target_sources(archx_dmx_link PRIVATE
       dmx/link/dmx_output_sink.cpp
       dmx/link/submaster_config.cpp
       dmx/link/dmx_submaster.cpp)
   target_link_libraries(archx_dmx_link PUBLIC archx_dmx)

   add_executable(dmx_submaster dmx/submaster/dmx_submaster_main.cpp)
   target_link_libraries(dmx_submaster PRIVATE archx_dmx_link)

   foreach(t dmx_output_sink submaster_config dmx_submaster)
       add_executable(test_${t} dmx/tests/link/test_${t}.cpp)
       target_link_libraries(test_${t} PRIVATE archx_dmx_link)
       target_compile_definitions(test_${t} PRIVATE ARCHX_VECTORS_PATH="${ARCHX_VECTORS_FILE}")
       add_test(NAME link_${t} COMMAND test_${t})
   endforeach()
   ```
   Nebenbei: `dmx/ArtNet/dmx_output.cpp` steht in deiner CMake-Datei doppelt (in `add_library(archx_dmx ...)` und in
   `target_sources(archx_dmx ...)`). Eine der beiden Zeilen kann weg.
4. **Include-Pfade:** Meine neuen Dateien binden die anderen Header relativ ein (`"../include/link/..."`,
   `"../../ArtNet/dmx_output.h"`), damit sie unabhängig von deinen Include-Verzeichnissen übersetzen. Wenn du in den
   bisherigen Link-Dateien einen anderen Stil nutzt, gleiche sie an.

## Dateien

| Pfad | Inhalt |
|---|---|
| `native/dmx/include/link/dmx_output_sink.h`, `link/dmx_output_sink.cpp` | Adapter `FrameSink` → `DmxOutput` (Leitung + 1), Gerüst |
| `.../submaster_config.h`, `.cpp` | Kommandozeile des DMX-Submasters; `SubmasterUsage()` fertig, Parser Gerüst |
| `.../dmx_submaster.h`, `.cpp` | Alles in einer Klasse (testbar): Ausgabe + Sink + Server; Hilfe `ToOutputConfig` fertig, `Start`/`Stop` Gerüst |
| `native/dmx/submaster/dmx_submaster_main.cpp` | Programm: Argumente, Signale, warten (Gerüst, kein Test) |
| `native/dmx/tests/link/` | `test_udp.h` (UDP-Empfänger, Art-Net lesen), `test_dmx_output_sink.cpp`, `test_submaster_config.cpp`, `test_dmx_submaster.cpp` |
| `master/src/main/kotlin/app/` | `MasterConfig.kt` (Parser Gerüst), `MasterApp.kt` (Verdrahtung Gerüst), `MasterMain.kt` (Programm Gerüst) |
| `master/src/test/kotlin/` | `MasterConfigTest.kt`, `MasterAppTest.kt` |
| `docs/adr/0008-verbindungen-und-ausgabe.md` | Entwurf des ADR (bitte lesen und anpassen) |

## Festgelegte Entscheidungen (stehen im ADR 0008)

1. Universum auf der Leitung ab 0, entspricht der Art-Net-Nummer; `DmxOutput` zählt intern ab 1. Der Adapter rechnet +1,
   `GuiBridge` rechnet −1 (Show ab 1).
2. Zuerst die Ausgabe starten, dann den LinkServer; bei einem Fehler nichts laufen lassen.
3. Master und DMX-Submaster beenden sich bei Strg+C sauber (Signalhandler bzw. Shutdown-Hook).
4. Verbindungsabbruch lässt die DMX-Ausgabe unverändert weiterlaufen.
5. Der Master liest keine Dateien: Laden/Speichern übernimmt der Rust-Interpreter (Phase 8), bis dahin die Beispielshow.

## Empfohlene Reihenfolge

1. `submaster_config.cpp` → `./run_link_tests.sh submaster_config` bzw. `ctest -R submaster_config`
2. `dmx_output_sink.cpp` → `test_dmx_output_sink`
3. `dmx_submaster.cpp` → `test_dmx_submaster` (der Test mit den Referenzwerten braucht den echten Protobuf-Parser)
4. `MasterConfig.kt` → `MasterConfigTest`; `MasterApp.kt` → `MasterAppTest` (Schritt 0.1 zuerst!)
5. `dmx_submaster_main.cpp` und `MasterMain.kt` (kein Test, Handtest)
6. Handtest, danach ADR 0008 lesen, anpassen und nach `docs/adr/` übernehmen

## Handtest (WSL2, alles auf einem Rechner)

Fünf Terminals. Die Reihenfolge ist egal, jeder Teil verbindet sich selbst neu.

1. **Art-Net-Monitor** aus 2.3 starten (Aufruf wie dort, z. B. `native/build-wsl/artnet_monitor`).
2. **DMX-Submaster:** `./dmx_submaster --target-ip 127.0.0.1` (Art-Net an den Monitor; für echte Lampen die
   Broadcast-/Geräte-Adresse einsetzen).
3. **Master:** `cd master && ./gradlew run`
4. **GUI:** `cd gui && ./gradlew run --args="46100"`
5. Optional: `python3 tools/dmx_link_send.py 46101 --universe 0 --fill 255` als Ersatz für den Master.

Prüfpunkte:

- [ ] Die GUI zeigt "Par 1" und "Par 2" mit Dimmer, Rot, Gruen, Blau, Effect, Strobe.
- [ ] Rot von Par 1 ziehen: Der Monitor zeigt Universum 0, Kanal 2 (Index 1) wechseln.
- [ ] Par 2 liegt bei Adresse 7: Blau von Par 2 ändert Kanal 10 (Index 9).
- [ ] Master beenden (Strg+C): GUI zeigt den Ladebildschirm, der Monitor sendet **weiter** dieselben Werte.
- [ ] Master neu starten: GUI verbindet sich selbst wieder (Werte sind wieder die vom Start, der Master ist die Wahrheit).
- [ ] DMX-Submaster beenden und neu starten, dann **keinen** Regler bewegen: Der Master schickt den vollen Stand, der
      Monitor zeigt wieder die letzten Werte.
- [ ] GUI schließen und neu öffnen: Der Master läuft weiter, die Werte stehen noch.
- [ ] Falscher Port: `./dmx_submaster --link-port 99999` meldet einen Fehler mit Hilfe, ohne Absturz.
- [ ] Zweites `master` starten: meldet "Port belegt", ohne Leichen-Prozess.

## Fallen, auf die die Tests zielen

- `DmxOutput` wirft bei ungültiger Ziel-IP erst in seinem Sende-Thread (das beendet das Programm): Deshalb prüft `ParseSubmasterArgs` die Adresse vorher.
- `uint16_t`-Überlauf: Leitung 65535 + 1 wäre 0. Der Adapter muss ohne Ausnahme verwerfen und zählen.
- Fehlgeschlagener Start darf nichts laufen lassen (Sendeschleife stoppen, Port wieder frei, DMX-Client nicht starten).
- Ausnahmen aus `setFrame` würden den Netzwerk-Thread des `LinkServer` beenden (std::terminate).
- Ohne Signalhandler beendet Strg+C das Programm ohne Destruktoren.
- Alle Threads im Master sind Daemon-Threads: `MasterMain` muss den Haupt-Thread blockieren.

## Stand der Prüfung

- **C++:** `test_dmx_output_sink`, `test_submaster_config` und `test_dmx_submaster` laufen grün gegen eine
  Referenzimplementierung (nicht mitgeliefert) **und gegen deine echte `dmx_output.cpp`**, 8-mal ohne Ausfall; sie schlagen
  an bei falscher Universen-Zuordnung (+0, +2), fehlender Zahlenprüfung, fehlender IP-Prüfung, falschem fps-Bereich, fehlendem
  Fehler bei belegtem Port und doppeltem Start. Mit dem Gerüst schlagen sie als `TODO` fehl. Für `artnet_packet` habe ich
  eine eigene Minimalversion nach dem Art-Net-4-Layout benutzt (Universum niedriges Byte zuerst, Länge hohes Byte zuerst);
  `test_udp.h` liest genau dieses Layout. Weicht dein `BuildArtDmx` ab, passt `parseArtDmx` in `test_udp.h` an.
- **Kotlin:** `MasterConfigTest`, `MasterAppTest` und das Gerüst sind **nicht ausgeführt** (kein Compiler/Gradle).
  `MasterAppTest` setzt voraus, dass der generierte Code für `dmx_link.proto` als `archx.dmxlink.DmxLink.DmxFrame`
  vorliegt (so wie dein `DmxLinkClient` `archx.dmxlink.DmxLink` importiert). Heißt er anders, passe den Import und die
  Zeile `DmxLink.DmxFrame.parseFrom(p)` in `MasterAppTest.kt` an.
- **Handtest** und beide `main`-Programme habe ich nicht ausgeführt.
