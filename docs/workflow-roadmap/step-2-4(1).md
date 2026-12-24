# Schritt 2.4: Verbindung Master → DMX-Submaster

Ziel: Der Master schickt DMX-Rahmen (512 Bytes pro Universum) über TCP an den
DMX-Submaster. Der Submaster legt sie als "letzten Rahmen" ab, die 44-Hz-Schleife aus 2.3
sendet sie weiter. Das hier ist das Gerüst: Tests, Header, Hilfen und TODOs liegen bereit,
die Implementierung (alles mit `TODO` / `ARCHX_TODO`) füllst du aus.

## Dateien

| Pfad | Inhalt |
|---|---|
| `schema/dmx_link.proto` | Nachricht `DmxFrame { uint32 universe; bytes data; }` |
| `schema/testdata/dmx_link_vectors.txt` | Referenzwerte für Kotlin UND C++ (erzeugt von `tools/gen_dmx_link_vectors.py`) |
| `native/dmx-submaster/include/archx/dmx/link/` | Header: `frame_codec.h`, `dmx_frame_proto.h`, `link_session.h`, `link_server.h`, `frame_sink.h`; Hilfen `todo.h`, `unique_fd.h` |
| `native/dmx-submaster/src/link/*.cpp` | Gerüst mit TODO-Hinweisen (hier schreibst du) |
| `native/dmx-submaster/tests/link/` | Tests + `test_support.h` (Mini-Testrahmen, Test-Client, FakeSink) |
| `native/dmx-submaster/link.cmake`, `run_link_tests.sh` | Bauen und Testen (CMake bzw. direkt g++) |
| `master/src/main/kotlin/.../dmxlink/` | `FrameCodec.kt`, `DmxFrameProto.kt`, `DmxLinkClient.kt` (Gerüst) |
| `master/src/test/kotlin/.../dmxlink/` | Tests für alle drei + `TestVectors.kt` |
| `tools/dmx_link_send.py` | Handtest: spielt den Master nach, inklusive absichtlich kaputter Daten |

Pfade ggf. an deine Repo-Struktur anpassen (ich kannte nur die Ordnernamen aus dem Konzept).

## Festgelegte Entscheidungen (bitte prüfen, gehören später in ADR 0008)

1. **Framing:** 4 Bytes Länge, little-endian, vorzeichenlos + Protobuf-Block (wie im `.archx`-Kopf).
   Gültig: 1 bis 65 536 Bytes. Länge 0 oder größer = Protokollfehler → Verbindung schließen.
2. **Zwei Fehlerklassen:** kaputtes *Framing* beendet die Verbindung; ungültiger *Inhalt*
   (nicht lesbar, Universum > 32767, Daten ≠ 512 Bytes) wird gezählt und übersprungen, der Strom
   bleibt synchron.
3. **Universum 15 Bit (0..32767)**, Protobuf-Feld `uint32`, damit zu große Werte erkannt statt
   abgeschnitten werden.
4. **Nur 127.0.0.1**, eine aktive Verbindung, eine neue ersetzt die alte.
5. **Verbindungsabbruch löscht nichts:** Die Ausgabe läuft mit den letzten Rahmen weiter.
6. **Master-Seite:** nie blockieren, nur der neueste Rahmen pro Universum zählt, nach jedem
   Verbinden wird der volle Stand erneut gesendet, Abbrüche werden auch im Leerlauf bemerkt.
7. **Kein Sequenzfeld:** TCP ist geordnet. Ein Sequenzfeld wäre erst für UDP/Shared Memory nötig.

## Empfohlene Reihenfolge

1. `frame_codec.cpp` (reine Bytes) → `./run_link_tests.sh frame_codec`
2. Proto in beiden Builds einbinden, `dmx_frame_proto.cpp`, `DmxFrameProto.kt`, `FrameCodec.kt`
3. `link_session.cpp` (Logik ohne Netzwerk)
4. FrameSink-Adapter zu deinem Code aus 2.3 (siehe Kommentar in `frame_sink.h`, Thread-Sicherheit!)
5. `link_server.cpp` → Tool `dmx_link_send.py` aus WSL2 gegen den Server
6. `DmxLinkClient.kt` (am schwierigsten: Threads, Leerlauf-Erkennung, close)
7. Alles zusammen mit dem Master verdrahten, ADR 0008 schreiben

## Fallen, auf die die Tests zielen

- TCP liefert Bytes in beliebigen Stücken: Header und Payload können getrennt ankommen.
- `uint16_t` abschneiden: Universum 65 539 würde sonst still zu Universum 3.
- Beim Fehler im Framing werden Rahmen *vor* dem Fehler trotzdem angewendet, danach nichts mehr.
- Angekündigte Länge 4 GiB: nie Speicher dafür anlegen.
- `stop()` / `close()` dürfen nicht hängen, auch wenn ein Thread in `recv`, `accept` oder `connect` steckt.
- Ein toter Peer fällt beim *Schreiben* erst beim zweiten Mal auf. Deshalb muss der Client
  zusätzlich lesen (EOF) und beim Verbinden den vollen Stand neu senden.
- Der Sink wird vom Netzwerk-Thread befüllt, die Sendeschleife liest woanders: Mutex/Doppelpuffer.

## Stand der Prüfung

- C++: Alle Tests laufen grün gegen eine Referenzimplementierung (nicht mitgeliefert) und schlagen
  mit dem Gerüst wie gewünscht als `TODO` fehl. Gegen gezielte Fehler in der Referenz (falsche
  Byte-Reihenfolge, Grenzwerte, Bindung an 0.0.0.0, keine Ersetzung alter Verbindungen u. a.) schlagen sie an.
  Die Server-Tests liefen 15-mal hintereinander ohne Ausfall.
- **Kotlin-Tests und `link.cmake` sind nicht ausgeführt** (kein Kotlin-Compiler/CMake verfügbar).
  Eventuelle Tippfehler bitte melden; die Test-Logik ist wie bei C++ aufgebaut.
- Nicht getestet: Windows-native Sockets (das Gerüst nutzt POSIX, läuft unter Linux/WSL2).

## Offen / später

- Rückrichtung (RDM, Status) vom Submaster zum Master: Rahmenformat ist dafür vorbereitet, Nachrichtentyp fehlt.
- Verbindungsstatus in der UI anzeigen (`DmxLinkClient.isConnected`).
- Ob der Submaster bei langem Verbindungsverlust die Ausgabe ausblenden soll (Fail-Safe): Entscheidung für Phase 3.
