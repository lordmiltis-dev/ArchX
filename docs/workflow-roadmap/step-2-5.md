# Schritt 2.5: GUI-Submaster (eigenes Projekt in `gui/`)

Ziel: Ein Fenster mit Reglern pro Fixture. Die GUI ist ein **eigener Submaster** (eigenes Gradle-Projekt,
eigener Prozess) und spricht nur das Protokoll `schema/gui_link.proto` mit dem Master. Sie kennt weder
Showfile-Format noch DMX, Art-Net oder USB. Dieses Gerüst enthält Teil **2.5b/2.5c** (GUI-Seite). Teil
**2.5a** (Master-Seite: `GuiLinkServer`, Anbindung an `ValueEngine`) folgt, sobald ich `ValueEngine.kt`,
`ShowBuilder.kt`, `Main.kt`, `master/build.gradle.kts` und `schema/showfile.proto` gesehen habe.

## Dateien

| Pfad | Inhalt |
|---|---|
| `schema/gui_link.proto` | Nachrichten: `GuiToMaster{SetValue}`, `MasterToGui{ShowView, ValueChanged}` |
| `schema/testdata/gui_link_vectors.txt` | Referenzwerte (erzeugt von `tools/gen_gui_link_vectors.py`) |
| `tools/gui_link_wire.py` | handgeschriebene Wire-Kodierung für Tools/Referenzwerte (Orakel) |
| `tools/fake_master.py` | Fake-Master zum Handtesten der GUI (`--echo`, `--drop-after N`, `--wiggle`, `--garbage`) |
| `gui/build.gradle.kts`, `settings.gradle.kts` | Compose Desktop, Protobuf, JUnit 5 (ungetestet, Versionen angleichen) |
| `gui/src/main/kotlin/guilink/` | `GuiMessages.kt` (fertig), `FrameCodec.kt`, `FrameDecoder.kt`, `GuiProto.kt`, `GuiLinkClient.kt` (TODO) |
| `gui/src/main/kotlin/panel/FaderPanelModel.kt` | Zustand ohne Compose (TODO) |
| `gui/src/main/kotlin/ui/` | `Main.kt`, `FaderPanel.kt` (dünnes Compose-Gerüst, von Hand getestet) |
| `gui/src/test/kotlin/` | Tests für alles außer dem Fenster, plus `TestVectors.kt` |

## Festgelegte Entscheidungen (bitte prüfen, gehören später in ADR 0008)

1. **Die GUI bekommt eine Sicht, kein Showfile.** `ShowView` enthält pro Fixture Patch-ID, Name, Universum,
   Adresse und Attribute mit Werten. So kann sich das Showfile-Format ändern, ohne die GUI anzufassen.
2. **Master ist die Wahrheit.** Nach jedem Verbinden schickt er eine komplette `ShowView`. Befehle der GUI
   ohne Verbindung werden **verworfen** (`sendCommand` gibt `false`), nicht nachgeholt.
3. **Kein Echo-Zyklus:** Werte vom Master (`ValueChanged`) lösen im Modell nie einen `SetValue` aus.
4. **Zusammenfassen:** pro Regler (patchId + Attribut) zählt nur der neueste Wert; Ziehen erzeugt viele Befehle.
5. **Gleiches Rahmenformat wie 2.4** (4 Bytes Länge little-endian + Protobuf, 1..65 536 Bytes). `FrameCodec`
   steht absichtlich **doppelt** (Master und GUI), beide prüfen gegen `dmx_link_vectors.txt`. Ein gemeinsames
   Modul lohnt sich erst bei einem dritten Nutzer.
6. **Werte** sind `float` 0.0..1.0 (wie im ValueEngine); Attribute werden über ihren Namen (`"Rot"`) angesprochen.
7. **Die GUI hängt direkt am Master**, nicht am Divider (Architektur: nur DMX und USB laufen über den Divider).

## Empfohlene Reihenfolge

1. Gradle-Wrapper aus `master/` kopieren, Versionen in `gui/build.gradle.kts` angleichen, `./gradlew build`.
2. `FrameCodec.kt` (aus `master/.../dmxlink/FrameCodec.kt` übernehmen), dann `FrameDecoder.kt`.
3. `GuiProto.kt` mit dem generierten Protobuf-Code (Tests gegen `gui_link_vectors.txt`).
4. `FaderPanelModel.kt` (reine Logik, schnelle Tests).
5. `GuiLinkClient.kt` (Threads: Reader, Writer, Wiederverbinden; Vorlage: dein `DmxLinkClient`).
6. `FaderPanel.kt` / `Main.kt`, dann Handtest: `python3 tools/fake_master.py 46100 --echo` und `./gradlew run --args=46100`.

## Fallen, auf die die Tests zielen

- TCP liefert Bytes in beliebigen Stücken (Header/Payload getrennt, mehrere Rahmen pro `read`).
- Nie `onChanged` oder den Listener unter einem Lock aufrufen (Deadlock, wenn er ins Modell greift).
- Ein toter Master fällt im Leerlauf nur durch **Lesen** auf; die Pause bis zum Wiederverbinden gilt bis zum
  Zeitpunkt, nicht bis zum nächsten `notifyAll` (siehe `waitReconnectDelay` im `DmxLinkClient`).
- Wirft der Listener, darf der Reader-Thread nicht sterben; nach `close()` kommen keine Aufrufe mehr.
- Protobuf: Standardwerte (`0`, `""`, `0.0`) stehen nicht auf dem Draht; ein leeres `show_view` ist trotzdem ein Ereignis.
- Compose: `onChanged` kommt aus dem Netzwerk-Thread. Einen `mutableStateOf` darf man von dort schreiben,
  Fenster und Composables nicht anfassen.

## Stand der Prüfung

- Die Python-Werkzeuge liefen (Referenzwerte erzeugt, Fake-Master mit einem Probe-Client getestet).
- **Alle Kotlin-Tests, `build.gradle.kts` und das Compose-Gerüst sind nicht ausgeführt** (kein Kotlin-Compiler/Gradle
  in der Entwicklungsumgebung). Bei 2.4 waren die Tests nach deiner Implementierung grün; hier gibt es mehr
  neue Konstruktionen. Compilerfehler oder Tests, die sich widersprechen, bitte melden.
- Nicht getestet: das Fenster selbst (von Hand).
