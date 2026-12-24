# ADR 0008: Verbindungen zwischen den Prozessen und Ausgabe (Phase 2, Zielbild Phase 3 und 7)

- **Status:** Angenommen (Handtest Schritt 2.6 bestätigt; Zielbild bleibt Vorschlag für Phase 3/7)
- **Datum:** 2026-12-06 (überarbeitet), Status aktualisiert nach Handtest Schritt 2.6

## Kontext

Phase 2 ("Erste Lampe") braucht einen durchgehenden Weg: Regler in der GUI → Master → DMX-Ausgabe → Art-Net.
Die Architektur (siehe [Architektur](../architecture.md)) trennt die Aufgaben in eigene Prozesse: Jeder Submaster hat genau
eine spezialisierte Aufgabe. Die GUI ist ein eigener Submaster und hängt direkt am Master. DMX- und USB-Signale gehen vom
Master an den Divider/Assembler, der sie auf den DMX- und den USB-Submaster verteilt. Der Divider/Assembler entsteht
erst in Phase 3.

Zwei Eigenschaften der Hardware beeinflussen die Planung:

- **USB-Wings** (zum Beispiel NX Touch, NX Wing) hängen per USB am Rechner. Fader, Tasten und LEDs laufen über dieselbe USB-Leitung
  wie der DMX-Ausgang des Geräts. Ein solcher analoger Ausgang ist daher **nicht** über Art-Net erreichbar, sondern nur über den
  USB-Treiber (Phase 7).
- Geräte wie der NX Wing haben mehrere analoge DMX-Ausgänge und einen Art-Net-/sACN-Ausgang. Jeder analoge Port gibt ein
  Universum aus, der Netzwerk-Ausgang die übrigen. Welcher Port welches Universum ausgibt, ist in der Software einstellbar,
  mehrere Ports dürfen dasselbe Universum ausgeben. Ports können später als RDM-Eingang konfiguriert werden.

## Entscheidung (Phase 2)

1. **Transport:** TCP auf `127.0.0.1`. Jede Nachricht ist ein Rahmen aus 4 Bytes Länge (little-endian, vorzeichenlos,
   gültig 1 bis 65 536) und einem Protobuf-Block. Länge 0 oder größer ist ein Protokollfehler (ADR 0003 bestätigt für
   Phase 2; Shared Memory oder ZeroMQ erst, wenn eine Messung sie rechtfertigt).
2. **Wer lauscht:** Die zentralere Seite lauscht, die Außenseite verbindet sich und baut die Verbindung nach einem
   Abbruch selbst wieder auf (mit Pause, ohne Busy-Loop). Dadurch ist die Startreihenfolge egal.
3. **Verbindungen und Standardports** (alle konfigurierbar, nur Loopback):

   | Verbindung | Lauscht | Port |
   |---|---|---|
   | GUI → Master | Master | 46100 |
   | Master → DMX-Submaster (Phase 2) | DMX-Submaster | 46101 |

4. **Nachrichten:** `schema/dmx_link.proto` (`DmxFrame`: Universum + 512 Bytes) für Master → DMX-Submaster und
   `schema/gui_link.proto` (`GuiToMaster`, `MasterToGui`) für die GUI. Die GUI kennt das Showfile-Format nicht: Sie bekommt
   vom Master eine Sicht (`ShowView`) und schickt nur Bedienbefehle (`SetValue`).
5. **Universen-Zählung:** In der Show zählen Universen ab 1. Auf der Leitung zählen sie ab 0 (0..32767) und sind damit
   identisch mit der Nummer im Art-Net-Paket. `DmxOutput` zählt intern ab 1 und zieht beim Senden 1 ab. Umgerechnet wird
   an genau zwei Stellen: `GuiBridge.linkUniverseOf` (Show − 1) und `DmxOutputSink` (Leitung + 1).
6. **Ausgabe in Phase 2:** nur Art-Net per UDP über `DmxOutput`. Für echte Lampen genügt ein Art-Net-Node oder ein
   USB-DMX-Interface mit OLA. Der analoge Ausgang eines USB-Wings ist nicht Teil von Phase 2.
7. **Verhalten bei Abbruch:**
   - Der DMX-Submaster behält die letzten Rahmen, die Ausgabe läuft weiter (die Lampen bleiben an).
   - Nach jedem (Wieder-)Verbinden schickt der Master den vollen Stand aller Universen.
   - Die GUI bekommt nach jedem Verbinden die komplette Sicht; der Master ist die Wahrheit. Befehle ohne Verbindung
     werden verworfen. Werte vom Master lösen nie einen Befehl zurück an den Master aus.
8. **Fehlerbehandlung:** Ungültiger Inhalt (nicht lesbar, Universum > 32767, Daten ≠ 512 Bytes, unbekannter Patch oder
   Attribut) wird gezählt und übersprungen, die Verbindung bleibt offen. Ein Fehler im Framing schließt nur diese
   Verbindung, der Server läuft weiter. Höchstens eine aktive Verbindung je Server, eine neue ersetzt die alte.
9. **Direkte Leitung ist ein Zwischenschritt:** Master → DMX-Submaster ist nur die Abkürzung von Phase 2. Im Master hängt
   alles hinter `OutputLink`; in Phase 3 steht dahinter die Leitung zum Divider/Assembler, `GuiBridge` und `ValueEngine`
   ändern sich dafür nicht. Auf der DMX-Seite bleiben `LinkSession` und `FrameDecoder`, nur die Gegenstelle wechselt.
10. **Showfiles:** Der Master liest und schreibt keine Dateien. Laden und Speichern übernimmt der Savefile-Interpreter
    (Rust, Phase 8). Bis dahin startet der Master mit einer eingebauten Beispielshow.

## Zielbild für Phase 3 und 7 (Vorschlag, noch nicht entschieden)

Dieser Abschnitt hält die Richtung fest, damit die Entscheidungen von Phase 2 dazu passen. Die Einzelheiten gehören in eine
eigene ADR, wenn Phase 3 beginnt.

1. **Ziele (Sinks) und Zuordnung.** Ein Ziel ist ein Port eines Geräts mit Typ (analoger DMX-Ausgang, Art-Net, sACN) und
   Richtung (Ausgang, später RDM-Eingang). Die Zuordnung ordnet Ports Universen zu, mehrere Ports dürfen dasselbe Universum
   ausgeben. Ein Netzwerk-Ausgang übernimmt die Universen, die kein analoger Port beansprucht (Regel mit niedrigster
   Priorität), oder eine feste Liste.
2. **Routing-Tabelle im Divider/Assembler.** Der Divider führt `Universum → Liste der Ziele` und gibt jeden Rahmen nur an die
   Ziele, die ihn brauchen. Ziele melden sich zur Laufzeit an und ab. Das ersetzt die Idee eines zweiten Dividers zwischen
   DMX- und USB-Submaster: ein zusätzlicher Prozess brächte einen weiteren Hop (Latenz der Motorfader), doppelte Wege zum selben
   Ziel (doppelte oder kreisende Rahmen) und mehr Aufwand für den Supervisor.
3. **Jedes Gerät bekommt nur, was es braucht.** Ein USB-Wing erhält nur die Rahmen der Universen, die auf seine Ports gemappt
   sind, und nur LED- und Motorfaderzustand der ihm zugeordneten Playbacks. Das spart Bandbreite, hält die Latenz niedrig und
   verhindert, dass ein Port ein falsches Universum ausgibt.
4. **Automatische Erkennung.** Der USB-Submaster erkennt ein angeschlossenes Gerät über Hersteller- und Produktnummer und
   wählt die passende Treiber-Extension. Die Extension meldet ihre Fähigkeiten (zum Beispiel "10 Fader, 4 DMX-Ausgänge"). Daraus
   entsteht beim Einstecken ein neuer Eintrag in der Routing-Tabelle, beim Abziehen fällt er weg. Die Tabelle der Geräte sagt
   nur, welches Gerät es ist: Das Protokoll, mit dem das Gerät DMX ausgibt, braucht je Gerät einen eigenen Treiber.
5. **Ein Besitzer pro USB-Gerät.** Ein USB-Gerät wird von einem Prozess geöffnet, dem USB-Submaster. Die DMX-Rahmen für den
   Wing laufen über den Divider zu ihm, nicht über den DMX-Submaster. Der DMX-Submaster bleibt für Netzwerk-Ausgaben
   (Art-Net, sACN) zuständig. Falls ein Gerät getrennte Schnittstellen anbietet, ist eine Aufteilung möglich; das zeigt der
   USB-Mitschnitt in Phase 7.
6. **Wo die Zuordnung liegt:** in den Systemeinstellungen (ADR 0006), nicht im Showfile, weil sie zur Hardware am jeweiligen
   Rechner gehört und Shows zwischen Rechnern weitergegeben werden sollen.

## Begründung

- TCP auf localhost braucht keine Bibliothek, läuft unter Linux und über die Weiterleitung von WSL2 und lässt sich mit
  Standardwerkzeugen prüfen.
- "Zentrale Seite lauscht" erlaubt, jeden Prozess einzeln neu zu starten, ohne dass der Rest ihn suchen muss.
- Eine Sicht statt des Showfiles hält die GUI unabhängig vom Dateiformat (Modularität).
- Rahmenformat und Referenzwerte (`dmx_link_vectors.txt`, `gui_link_vectors.txt`) sind für C++ und Kotlin gleich und
  werden von beiden Seiten getestet.
- Das Zielbild bleibt bei der Regel "Der Divider verteilt": Zusätzliche Ziele bedeuten zusätzliche Einträge, nicht zusätzliche
  Prozesse oder neue Wege im Master.

## Verworfene Alternativen

- **Shared Memory oder ZeroMQ jetzt:** Mehr Aufwand ohne Messwert, der es braucht.
- **Protobuf-Längenpräfix (`writeDelimitedTo`):** Ein zweites Rahmenformat neben dem der DMX-Verbindung, keine
  Längenobergrenze, schwerer mit nebenläufigem Lesen zu verbinden.
- **GUI im Master-Prozess:** Widerspricht dem Architekturprinzip "ein Submaster, eine Aufgabe".
- **Gemeinsames Kotlin-Modul für Codec und Decoder:** Erst bei einem dritten Nutzer; bis dahin Kopien, die dieselben
  Referenzwerte prüfen.
- **Zweiter Divider/Assembler zwischen DMX- und USB-Submaster** (für USB-Geräte mit DMX-Ausgang): siehe Zielbild 2. Die
  Routing-Tabelle erreicht dasselbe ohne zusätzlichen Prozess.

## Offene Punkte

- Protokoll und Ports zwischen Master, Divider und den Hardware-Submastern; Steuernachricht zum An- und Abmelden von Zielen (Phase 3, eigene ADR).
- Fähigkeiten der Treiber-Extensions im Manifest (Phase 4).
- Netzwerk-Ausgang: nur die übrigen Universen oder zusätzlich eine feste Liste?
- Verhalten beim Abziehen eines Geräts: Ausgabe halten, ausblenden oder auf Art-Net zurückfallen? (Für den Live-Betrieb ist
  "halten" meist sicherer als "löschen".)
- Mehrere Ziele pro Universum gleichzeitig und die Priorität der Regeln.
- Fail-Safe: Soll die Ausgabe nach langem Verlust des Masters gehalten oder ausgeblendet werden?
- Mehrere GUIs gleichzeitig (heute ersetzt die neue Verbindung die alte) und Zugriffsschutz auf localhost.
- Zellen von Pixel-Fixtures in der GUI (dafür braucht `gui_link.proto` ein `cell`-Feld).
- Ports und Ziel-IP in die Einstellungsdatei (ADR 0006) statt nur in die Kommandozeile.
- Rückkanal (RDM, Status) und `ValueChanged` durch Pulte (Phase 7).
- Windows-native Sockets (heute POSIX; Linux und WSL2).

## Konsequenzen

- Neue Programme: `master` (Kotlin, `MasterMain`) und `dmx_submaster` (C++), dazu die GUI aus `gui/`.
- Fehler bei Port, Ziel-IP und Argumenten werden beim Start gemeldet statt erst in einem Thread (`ParseSubmasterArgs`,
  `MasterConfig.parse`).
- `OutputLink` im Master und `DmxOutputSink` im DMX-Submaster bleiben die Nahtstellen: Beim Übergang auf Divider und
  mehrere Ziele ändert sich, was dahinter hängt, nicht die Logik darüber.
