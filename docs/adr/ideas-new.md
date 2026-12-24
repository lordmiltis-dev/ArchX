> Markdown-Konvertierung der PDF „ArchX Ideen – aktualisiert.pdf“ (12 Seiten). Tabellen und Layout wurden soweit möglich als Textblöcke erhalten.

# ArchX – Ideensammlung & Konzeptausarbeitung
```text
           Lebendes Arbeitsdokument für Produktideen rund um ArchX / ArchXOs.
           Fokus: Konzept, Nutzen und Abläufe – keine Code-Implementierung.
           Alles hier sind Ideen. Nichts davon ist entschieden oder eingeplant, solange das
           Hauptprogramm nicht fertig ist.
           Abgestimmt auf: Roadmap (Phasen 0–11), docs/architecture.md und ADR 0001–0007 im
           Repository
           lordmiltis-dev/ArchX.
**Stand: 23.11.2026**
```


## 0. Projektkontext (Kurzfassung)
```text
         Baustein                                                         Stand laut Repo
```

```text
                           Lichtsteuerungs-Software für Linux und Windows. Ein Kotlin-Master hält den gesamten Show-Zustand im
```
  ArchX
```text
                           RAM, spezialisierte Submaster (C++, Rust) übernehmen DMX, USB, Pixel-Mapping, Library und Speichern.
```

```text
                           Eigenes Arch-basiertes Betriebssystem-Image für Konsolen (Phase 11: RT-Kernel, Autostart, Failover). Name
```
  ArchXOs
```text
                           noch zu prüfen.
```

```text
                           Alles Hardware-Spezifische läuft über Extensions (Treiber, Output, Importer/Exporter, Library, Pixel-
```
  Erweiterbarkeit
```text
                           Mapping, UI). Die Form (Prozess, Bibliothek, WASM) wird in Phase 4 entschieden.
```

```text
  Schnittstellen           Protobuf (proto3) für alle Nachrichten und .archx (ADR 0003). Hot-Path über Shared Memory, langsame
                           Pfade über ZeroMQ.
```

```text
                           Der Master schreibt nie selbst auf die Platte. Das übernimmt der Savefile-Interpreter (Rust) mit sicherem
```
  Speichern
```text
                           Speichern und Autosave-Rotation (ADR 0005, 0007).
```

```text
  Lizenz                   Vorläufig GPLv3, offene Punkte: AGPL, Dual-Licensing, CLA, Lizenz der Extension-API (ADR 0002).
```



## 1. Ideenregister
```text
                                                                                       Roadmap-
   ID                          Titel                             Kategorie                                       Status            Priorität
                                                                                         Phase
```

```text
  ARX-        ArchX Remote – Mobile Fernsteuerung                                     9 (Basis), ab
                                                            Remote / UI                                   Idee                     –
  001         (Cues, Parameter, Cues speichern)                                       5 sinnvoll
```

```text
  ARX-        Symmetrie- und Spiegelwerkzeug im             2D-Plan /                                     Idee (aus
                                                                                      ab 9                                         –
  002         2D-Plan                                       Programmierung                                ideas.md)
```

```text
  ARX-        3D-Map mit Blender-Import (Extension,                                   ganz am             Idee (aus
                                                            Visualisierung                                                         –
  003         nur lesend)                                                             Ende                ideas.md)
```

```text
  ARX-        Lichtkegel im 2D-Plan mit Scanner-                                                          Idee (aus
                                                            2D-Plan / Extension       nach 9                                       –
  004         Anbindung                                                                                   ideas.md)
```

```text
                                                                                 Roadmap-
   ID                        Titel                           Kategorie                               Status           Priorität
                                                                                   Phase
```

```text
  ARX-      DMX-Interface-Extension als eigener                                                 Idee (aus
                                                      Output / Extension     4                                        –
  005       Ausgabetyp (USB-DMX)                                                                ideas.md)
```

```text
  ARX-      Optionale Adressen für einzelne Zellen                                              Idee (aus
                                                      Patch                  bei Bedarf                               –
  006       (SubFixtureSettings)                                                                ideas.md)
  ARX-                                                                                          Idee, Zweck
            Fixture-Zonen als eigenes Konzept         Patch                  offen                                    –
  007                                                                                           unklar
```

```text
         ARX-002 bis ARX-007 stammen aus docs/adr/ideas.md. Sie sind dort bereits gut
         beschrieben und werden hier nur referenziert, bis wir sie gemeinsam vertiefen.
```

## 1.1 Gemeinsame Grundlage mehrerer Ideen
Mehrere Ideen brauchen dieselben Bausteine. Werden diese früh sauber geplant, profitieren
alle davon:

```text
                                 Baustein                                                     Benötigt von
                                                                           ARX-001 (Fokus per Plan), ARX-002, ARX-003, ARX-
```
  Position (x, y, z) und Ausrichtung pro Patch
```text
                                                                           004
```

```text
  Berechnungsdienst Zielpunkt → Pan/Tilt im Master                         ARX-001 (Fokus per Antippen), ARX-002, ARX-004
```

  Physische Fixture-Daten (Linsenwinkel, Pan/Tilt-Bereich,
```text
                                                                           ARX-002, ARX-004
```
  DMX→Winkel)

```text
  sACN-Ausgabe                                                             ARX-003 (Visualizer-Anbindung)
```

```text
                                                                           ARX-001, ARX-004 (bewegte Köpfe =
```
  Rollen- und Rechtekonzept für Eingaben
```text
                                                                           Sicherheitsrisiko)
```



## 2. Ideen im Detail

### ARX-001 – ArchX Remote (Mobile Fernsteuerung)

#### 2.1 Kernidee
Eine Smartphone- bzw. Tablet-Fernsteuerung, mit der eine laufende ArchX-Instanz gesteuert
wird, egal ob sie als Software auf einem PC (Linux/Windows) oder auf einer Konsole mit
ArchXOs läuft. Funktionen: Cues auslösen, Parameter verändern und Cues speichern bzw.
aktualisieren.
Die Roadmap sieht in Phase 9 bereits eine „Web-/Tablet-Fernsteuerung“ vor. ARX-001 präzisiert
diesen Punkt.

#### 2.2 Problem & Nutzen
```text
                                Problem                                                  Nutzen durch ArchX Remote
   Beim Einleuchten pendelt der Operator zwischen Bühne und Pult.          Scheinwerfer direkt vor Ort ausrichten und einstellen.
```

```text
   Bei Proben ist der Blick vom Pult eingeschränkt.                        Steuerung aus der Zuschauerperspektive.
```

```text
   Kleine Veranstaltungen haben keinen zweiten Operator.                   Eine Person kann Aufbau und Show allein bedienen.
```

```text
   Fehlersuche (Fixture reagiert nicht, falsche Adresse) dauert lange.     Fixtures direkt vom Handy testen („Highlight“, „Locate“).
```


#### 2.3 Zielgruppen & Rollen
```text
    Operator / Lichtdesigner: Cues, Parameter, Speichern.
    Techniker / Rigger: Fokus- und Testfunktionen, keine Show-Änderungen.
    Gast / Künstler / Veranstalter (optional): Nur freigegebene Buttons, z. B. „Go“ oder feste
    Szenen.
```

#### 2.4 Einordnung in die ArchX-Architektur
Grundsatz: Das Handy ist eine weitere Eingabequelle – wie ein Pult, nur über das Netzwerk.
Das passt direkt zu bestehenden Architekturregeln:
 1. Der Master ist die einzige Wahrheit. Das Handy hält keinen eigenen Show-Zustand,
```text
    sondern zeigt nur an, was der Master meldet, und schickt Befehle.
#### 2. Kein Umgehen des Masters. Wie beim Pixel-Mapping gilt: Kein Direktweg vom Handy zum
    DMX-Submaster. So bleiben Merging (HTP/LTP), Grandmaster und Blackout immer
    wirksam.
```
 3. Rückkanal wie bei Motorfadern. So wie der Master Fader-Stellungen an Pult und
```text
    Bildschirm zurückspiegelt, spiegelt er sie auch ans Handy (aktiver Cue, Fader, Werte).
```
 4. Speichern läuft über den bestehenden Weg. „Cue speichern“ ändert nur den Zustand im
```text
    Master. Auf die Platte schreibt weiterhin der Savefile-Interpreter per Autosave (ADR 0007).
    Das Handy schreibt nie Dateien.
```
Konzeptioneller Signalweg:

  Eingabe: Handy → Remote-Komponente (Netzwerk) → Master → GUI / Pult-Rückkanal / Hand
  Ausgabe: unverändert: Master → Divider → DMX-Submaster → DMX/Art-Net/sACN
  Speichern: unverändert: Master → Savefile-Interpreter → .archx / autosave/


Wo die Remote-Komponente sitzen kann (Entscheidung offen):

```text
              Option                                  Beschreibung                                      Bewertung
                                        Remote ist eine UI-Extension, die eine       Passt zum Extension-Gedanken, aber eine UI-
```
  A) UI-Extension
```text
                                        Netzwerk-Schnittstelle bereitstellt.         Extension als Netzwerkdienst ist unüblich.
```

```text
                 Option                     Beschreibung                                  Bewertung
```

```text
                              Eigener Prozess, der die Verbindungen     Empfohlen. Klare Trennung, kann abstürzen
```
  B) Eigener Remote-
```text
                              zu Handys verwaltet und wie der GUI-      und neu starten, ohne die Show zu berühren
```
  Submaster
```text
                              Submaster mit dem Master spricht.         (Phase 3: Supervisor/Watchdog).
```

```text
  C) Neuer Extension-Typ                                                Interessant, wenn Dritte eigene
                              Eigener Typ neben Hardware-Treiber,
  „Remote/Netzwerk-                                                     Fernsteuerungen (z. B. OSC-Apps, Stream Deck)
                              Output usw.
  Eingabe“                                                              anbinden sollen. Kombinierbar mit B.
```

Protokoll: Die Nachrichten zwischen Handy und ArchX sollten wie alles andere im schema/-
Verzeichnis als versioniertes Protobuf-Schema beschrieben werden (ADR 0003). Vorteil: Ein
öffentliches, versioniertes Remote-Protokoll erlaubt später auch Apps von Dritten.

#### 2.5 Native App oder Web-Fernsteuerung?
Die Roadmap spricht von „Web-/Tablet-Fernsteuerung“. Das ist eine echte
Grundsatzentscheidung:

```text
                            Web-Fernsteuerung (von ArchX
             Kriterium                                                          Native App (iOS/Android)
                             bereitgestellt, im Browser)
  Installation              Keine – Adresse/QR-Code öffnen      App-Store-Installation
```

```text
                            Eingeschränkter (QR-Code/IP
  Gerätesuche                                                   Automatische Suche im Netzwerk gut möglich
                            nötig)
```

  Bildschirm wach halten,
```text
                            Eingeschränkt                       Voll möglich
```
  Vibration, Hintergrund

```text
                            Etwas schwächer, Browser kann
  Verbindungsstabilität                                         Besser kontrollierbar
                            Tab pausieren
```

```text
                                                                Compose Multiplatform (bereits für die GUI gewählt)
                            Unabhängig vom Handy-
  Wiederverwendung                                              unterstützt auch Android und iOS – UI-Konzepte könnten
                            Betriebssystem
                                                                geteilt werden
```

```text
                                                                GPLv3 und App-Store-Bedingungen (vor allem iOS) gelten
  Lizenz / Vertrieb         Unproblematisch                     als Konfliktfeld – vor Veröffentlichung rechtlich prüfen
                                                                (siehe ADR 0002)
```

```text
  Pflegeaufwand             Ein Produkt                         Zwei Plattformen plus Store-Prozesse
```

Vorschlag: Zuerst eine Web-Fernsteuerung (deckt Phase 9 ab, kein Store, keine Lizenzfragen
beim Vertrieb). Eine native App später, wenn Gerätesuche, Stabilität und Komfort wichtig
werden – auf demselben Remote-Protokoll.

#### 2.5.1 Kosten: Braucht die Web-Fernsteuerung einen Server?
Nein – kein gemieteter Server, keine Hosting-Kosten. Der „Server“ ist die ArchX-Instanz selbst,
die ohnehin läuft (PC oder Konsole mit ArchXOs). Sie stellt die Bedienseite im lokalen Netzwerk
bereit, ähnlich wie ein Router seine Einstellungsseite oder ein Netzwerkdrucker seine
Statusseite. Das Handy öffnet per QR-Code die lokale Adresse, z. B. http://<IP-des-PCs>:
<Port>.

```text
                    Was                          Kosten                                     Wer stellt es bereit
```

```text
    Bedienseite (HTML, Grafiken, Logik)          0€             Wird mit ArchX ausgeliefert und liegt lokal auf dem PC/der Konsole
```

```text
    „Webserver“                                  0€             Teil der Remote-Komponente in ArchX, läuft auf dem Rechner des Nutzers
```

```text
    Netzwerk                                     0€             Vorhandenes WLAN oder Hotspot des Geräts
```

```text
    Internet / Domain / Cloud                    entfällt       Wird nicht gebraucht, funktioniert auch komplett offline
```

Wann doch Kosten entstehen würden:
```text
    Fernzugriff übers Internet (Variante D in 2.8) bräuchte einen Vermittlungsserver → bleibt
    deshalb bewusst eine spätere, optionale Stufe.
    Native App im Store: Apple verlangt 99 USD pro Jahr, Google Play einmalig 25 USD. Unter
    Android kann man eine App zusätzlich kostenlos als Installationsdatei (APK) direkt
    verteilen.
```
Folgerung: Die Web-Fernsteuerung ist die günstigste Variante (0 € laufende Kosten) und damit
für ArchX als Ein-Personen-Projekt die passende erste Lösung.
Einschränkungen, die man dafür akzeptiert:
```text
    Verschlüsselung (HTTPS) im lokalen Netz ist ohne öffentliche Domain umständlicher –
    Browser warnen bei selbst erstellten Zertifikaten. Lösung (z. B. Kopplung per QR-Code mit
    hinterlegtem Schlüssel) wird in der ADR „Fernsteuerung“ festgelegt.
    Manche Browser-Funktionen (Bildschirm wach halten, Vibration) sind teilweise erst über
    HTTPS verfügbar.
    Keine automatische Gerätesuche – Verbindung per QR-Code, der in ArchX angezeigt wird.
```

#### 2.6 Funktionaler Umfang
Der Umfang hängt an den Roadmap-Phasen, weil Cues und Programmer erst in Phase 5
entstehen.

```text
          Stufe                       Ab Phase                                                   Inhalt
```

```text
  Stufe 0 – Test-                                           Ein Fader / Grandmaster und Blackout vom Handy. Dient vor allem dazu,
                                2–3
  Remote                                                    Rückkanal und Verbindungsabbrüche früh zu testen.
```

```text
                                                            Cue-Liste anzeigen, aktiven Cue hervorheben, Go / Back / Pause / Goto.
  Stufe 1 – MVP                 5
                                                            Fixture wählen, Intensität, Farbe, Pan/Tilt. Highlight/Locate. Verbindungsstatus.
```

```text
  Stufe 2 –                     5 (nach Tracking            Cue speichern, aktualisieren, benennen, Paletten abrufen, Playbacks
  Programmieren                 und Undo)                   bedienen, mehrere Geräte mit Rollen.
```

```text
  Stufe 3 – Plan-                                           2D-Plan auf dem Handy: Fixtures im Plan antippen, Zielpunkt antippen →
                                9
  gestützt                                                  Moving Head fährt hin (nutzt den Pan/Tilt-Berechnungsdienst aus ARX-004).
```

```text
                                                            Native App, Failover-Unterstützung, frei konfigurierbare Button-Seiten, optional
  Stufe 4 – Ausbau              11+
                                                            Fernzugriff übers Internet.
```

Zu „Cues speichern, falls möglich“: Ja, das ist möglich und passt gut zur Architektur, weil das
Handy nur den Befehl „Record“ an den Master schickt. Voraussetzungen:

```text
    Programmer, Cues und Tracking aus Phase 5.
    Undo/Redo – laut ADR 0007 ist das Journal bis Phase 5 zurückgestellt. Speichern vom
    Handy aus sollte erst kommen, wenn es Undo gibt, sonst ist ein versehentliches
    Überschreiben nicht rückgängig zu machen.
```

#### 2.7 Nicht-Ziele (vorerst)
```text
    Kein vollständiger Ersatz der Konsole.
    Kein Patchen, keine Library-Verwaltung, kein Import/Export über das Handy.
    Keine Cloud-Pflicht – alles funktioniert rein lokal.
    Keine eigene Datenhaltung auf dem Handy.
```

#### 2.8 Netzwerk & Verbindung
Müssen Handy und PC im selben Netzwerk sein? Für den Normalbetrieb ja – das ist der
empfohlene Standard. Zwingend ist es technisch nicht.

```text
           Variante                    Beschreibung                               Bewertung
```

```text
  A) Gleiches lokales        Handy und ArchX am selben
                                                             Standard. Geringe Latenz, kein Internet nötig.
  Netzwerk                   Router/Access Point.
```

```text
  B) Hotspot von             ArchX-Gerät spannt selbst ein   Gut für Locations ohne Netz. Bei ArchXOs als Funktion
  PC/Konsole                 WLAN auf.                       des Images denkbar (Phase 11).
```

  C) Eigener Access Point
```text
                             WLAN nur für Lichttechnik.      Best Practice: trennt Show-Netz vom Gäste-WLAN.
```
  fürs Show-Netz

```text
  D) Fernzugriff übers                                       Für Wartung/Support, nicht für Live-Betrieb. Spätere
                             VPN oder Vermittlungsdienst.
  Internet                                                   Ausbaustufe.
```

```text
  E) Kabel (USB-Tethering)   Handy per Kabel am PC.          Nischen-Fallback.
```

Wichtig für die Praxis:
```text
    Gäste-WLANs blockieren oft die Verbindung zwischen Geräten. Das muss die Oberfläche
    erkennbar machen und erklären.
    Art-Net/sACN im selben WLAN: Viel DMX-Netzwerkverkehr kann ein WLAN belasten.
    Empfehlung: DMX-Ausgabe kabelgebunden, WLAN nur für die Fernsteuerung – oder
    getrennte Netze.
    Fallback-Verbindung per QR-Code oder IP-Adresse, falls die automatische Suche
    fehlschlägt.
    Failover (Phase 11): Gibt es zwei ArchX-Instanzen, sollte die Fernsteuerung automatisch
    zur aktiven Instanz wechseln.
```

#### 2.9 Sicherheit
```text
   Fernzugriff standardmäßig aus. Muss in ArchX bewusst eingeschaltet werden.
   Kopplung (Pairing) per QR-Code oder PIN, Bestätigung am Gerät.
   Rollen pro gekoppeltem Gerät (Operator, Techniker, Gast) – angelehnt an das
   Berechtigungskonzept der Extensions (Phase 4: Manifest und Berechtigungen).
   Show-Modus: Sperrt alle Änderungen während der Vorstellung, nur Wiedergabe erlaubt.
   Bewegungssicherheit: Pan/Tilt vom Handy nur mit aktiver Bestätigung bzw.
   Geschwindigkeitsbegrenzung – derselbe Punkt wie bei ARX-004 („echte Moving Heads
   bewegen sich“).
   Verschlüsselte Verbindung, auch im lokalen Netz.
   Geräteliste in ArchX: Verbundene Handys sehen und sofort trennen.
   Aktionen-Log: Wer hat wann welchen Cue ausgelöst oder gespeichert.
```

#### 2.10 Verhalten bei Fehlern
```text
          Situation                                                      Verhalten
```

```text
                            Show läuft auf dem Master unverändert weiter. Handy zeigt deutlich „getrennt“ und verbindet
```
 WLAN bricht ab
```text
                            sich automatisch neu.
```

 Handy-Akku leer / App      Keine Auswirkung auf die Show. Gehaltene Werte (z. B. Highlight) werden nach einer Zeit
 geschlossen                automatisch freigegeben – Regel festlegen.

 Remote-Komponente stürzt
```text
                            Supervisor startet sie neu (Phase 3), Ausgabe läuft weiter.
```
 ab

 Versionen passen nicht
```text
                            Handy zeigt klare Meldung, Protokollversion wird beim Verbinden geprüft.
```
 zusammen

 Zwei Geräte ändern
```text
                            Regel nötig: z. B. „letzte Eingabe gewinnt“ wie LTP, mit Anzeige, wer gerade steuert.
```
 denselben Wert


#### 2.11 User Flow (MVP)
 1. In ArchX „Fernsteuerung erlauben“ einschalten.
#### 2. Handy: Fernsteuerung öffnen (Web: QR-Code scannen, App: automatische Suche).
 3. Kopplung per PIN/QR bestätigen, Rolle zuweisen.
 4. Startansicht: Cue-Liste mit aktivem Cue und großen Go/Back-Buttons.
 5. „Fixtures“: Fixture wählen → Intensität, Farbe, Pan/Tilt per Slider/Farbwähler.
 6. (Stufe 2) „Cue speichern“ → Nummer/Name → Bestätigung → Master übernimmt, Autosave
```text
    sichert.
```
 7. Bei Abbruch: Warnung, automatischer Neuaufbau, Show unbeeinflusst.

#### 2.12 Daten & Objekte (konzeptionell)
```text
   ArchX-Instanz: Name, Kennung, Version, Protokollversion, Rolle (aktiv/Backup).
   Gekoppeltes Gerät: Name, Rolle, letzter Zugriff, Status.
   Cue-Liste / Cue: Nummer, Name, Zeiten, Status (aktiv/nächster), ggf. „Medium fehlt“ (ADR
   0005).
   Fixture / Patch: Nummer, Typ, Parameter, später Position im Plan.
   Aktionen-Log: Zeit, Gerät, Aktion.
        Das Handy speichert keine Show-Daten. Gekoppelte Geräte und Remote-Einstellungen
        gehören in die Einstellungen (ADR 0006), nicht ins Showfile – so bleiben Showfiles
        zwischen Rechnern übertragbar.
```

#### 2.13 UI/UX-Grundsätze
```text
   Dark Mode als Standard.
   Große Touch-Flächen für Go/Back.
   Schutz vor Fehlbedienung (optional „Halten zum Auslösen“).
   Verbindungsstatus immer sichtbar.
   Bildschirm wach halten während der Nutzung.
   Begriffe und Ansichten an die Desktop-GUI anlehnen (Onyx-ähnliche Ansichten aus Phase
   9), damit man sich sofort zurechtfindet.
```

#### 2.14 Risiken & Abhängigkeiten
```text
             Risiko / Abhängigkeit                                             Gegenmaßnahme
```
 Cues und Programmer existieren erst ab Phase
```text
                                                Stufenplan (2.6), Stufe 0 als frühe Test-Remote
```
 5

 Kein Undo vor Phase 5                          Speichern vom Handy erst nach Undo/Redo

 WLAN-Latenz und Abbrüche                       Master führt, Auto-Reconnect, eigenes Show-WLAN empfehlen

 Unbefugter Zugriff                             Standardmäßig aus, Pairing, Rollen, Verschlüsselung

 Bewegte Moving Heads gefährden Personen        Bestätigung, Geschwindigkeitsbegrenzung, Rolle „Techniker“ nur mit Freigabe

 GPL und App-Stores                             Erst Web-Fernsteuerung; vor nativer App rechtlich prüfen (ADR 0002)

```text
                                                Versioniertes Protobuf-Schema, Feldnummern nie wiederverwenden (ADR
```
 Protokolländerungen brechen alte Apps
```text
                                                0003)
```

 Name „ArchXOs“ noch nicht geprüft              App-Name erst nach Markenrecherche festlegen

#### 2.15 Geklärte Fragen (aus den Repo-Dokumenten)
```text
    ArchX vs. ArchXOs: ArchX ist die Software (Linux/Windows), ArchXOs das Konsolen-
    Image. Die Fernsteuerung zielt auf jede ArchX-Instanz.
    Speichern: Über den Master und den Savefile-Interpreter, nicht über das Handy.
    Einordnung in die Roadmap: Phase 9 sieht eine Web-/Tablet-Fernsteuerung bereits vor.
```

#### 2.16 Offene Fragen
 1. Web zuerst oder direkt native App? (Vorschlag: Web zuerst.)
#### 2. Remote-Submaster, UI-Extension oder eigener Extension-Typ? (Vorschlag: eigener
```text
    Submaster, optional plus Extension-Typ für Dritte.)
```
 3. Soll das Remote-Protokoll öffentlich sein, damit Dritte (OSC-Apps, Stream Deck usw.)
```text
    andocken können?
```
 4. Soll es eine frühe Test-Remote (Stufe 0) schon in Phase 2–3 geben?
 5. Wie viele Geräte gleichzeitig, und welche Regel gilt bei gleichzeitigen Eingaben?
 6. Ist Fernzugriff übers Internet gewünscht oder bewusst ausgeschlossen?
 7. Kostenlos oder Teil eines späteren kommerziellen Angebots (Dual-Licensing, ADR 0002)?

#### 2.17 Wann relevant
Frühestens, wenn Cues und Programmer stehen (Phase 5), eigentlich erst mit dem UI-Ausbau in
Phase 9. Bis dahin bleibt ARX-001 eine Idee.


### ARX-002 bis ARX-007 – Kurzreferenz
Ausführliche Beschreibung in docs/adr/ideas.md. Bezug zu ARX-001:
```text
    ARX-002 Symmetriewerkzeug: Auf dem Handy nur Anzeige/Abruf, Programmierung bleibt
    am Hauptbildschirm.
    ARX-003 3D-Map: Kein direkter Bezug, nutzt aber wie ARX-001 das Prinzip „Extension liest
    nur, verändert die Show nicht“.
    ARX-004 Lichtkegel/Scanner: Starke Synergie – der Pan/Tilt-Berechnungsdienst ermöglicht
    „Zielpunkt antippen“ auf dem Handy (ARX-001 Stufe 3).
    ARX-005 USB-DMX-Extension: Kein direkter Bezug; zusammen erlauben sie Setups ganz
    ohne Pult (Laptop + USB-DMX + Handy).
    ARX-006 / ARX-007: Kein direkter Bezug.
```

## 3. Notizen
Erste Überlegungen zu ARX-001, ausdrücklich keine Entscheidungen:
```text
   Normalbetrieb im lokalen Netzwerk, ohne externen Server (die ArchX-Instanz stellt die
   Bedienseite selbst bereit, keine Kosten).
   Handy nur als Eingabequelle, der Master bleibt die einzige Wahrheit.
   Cues speichern nur über den Master, frühestens wenn es Undo/Redo gibt.
   Web-Fernsteuerung wäre günstiger als eine native App.
```

# Ergänzung zur ArchX-Ideensammlung
**Nachtrag vom 25.11.2026 – Ergänzung des Ideenregisters**



## 1. Ergänzung des Ideenregisters
ID            Titel                                      Kategorie                Roadmap-Phase   Status   Priorität

ARX-008       AI Integration – KI-gestützter Show-AssistentKI / Showprogrammierung Noch offen     Idee     –



Wie die übrigen Einträge ist ARX-008 zunächst eine unverbindliche Idee. Es ist weder eine beschlossene Funktion
noch einer Roadmap-Phase verbindlich zugeordnet.

## 2. ARX-008 – AI Integration (KI-gestützter Show-Assistent)
#### 2.1 Kernidee

Eine in ArchX integrierte KI unterstützt den Lichtdesigner bzw. Operator dabei, Shows schneller, effizienter und
dynamischer zu erstellen und zu programmieren. Die KI ist ausschließlich ein Assistent. Sie ist keine autonome
Lichtsteuerung.

#### 2.2 Denkbare Anwendungsbereiche

- Show Creation: Cue-Strukturen anhand natürlicher Sprache entwerfen.

- Effect Generation: Bewegungs-, Farb- und Intensitätseffekte anhand einer Beschreibung vorschlagen bzw.
erzeugen.

- Cue Assistant: Vorschläge für Übergänge, Farben, Intensitäten und Bewegungen machen.

- Music Assistant: Musik analysieren und daraus passende Lichtkonzepte, Wechsel, Akzente oder Effekte
ableiten.

- Show Analysis: Bestehende Shows analysieren und mögliche Verbesserungen vorschlagen.

- Programming Assistant: Bei der Bedienung und Programmierung von ArchX unterstützen.

#### 2.3 Bedienprinzip

Der Nutzer beschreibt in natürlicher Sprache, was er erreichen möchte. Die KI erstellt daraufhin einen
Programmierentwurf oder konkrete Vorschläge. Der Nutzer kann diese prüfen, verändern und anschließend selbst
übernehmen.

Beispiel: „Erstelle mir einen dynamischen, überwiegend blauen Bewegungslichteffekt mit gegenläufigen
Bewegungen und einem langsamen Intensitätsanstieg über 16 Beats.“

#### 2.4 Abgrenzung und Grundsatz

Die KI trifft keine eigenständigen Entscheidungen während einer laufenden Show und übernimmt keine autonome
Kontrolle über ArchX. Änderungen am Showzustand erfolgen nur durch eine bewusste Übernahme bzw.
Bestätigung durch den Nutzer. Die Kontrolle bleibt beim Operator; die bestehenden Zuständigkeiten des
ArchX-Masters werden dadurch nicht ersetzt.

#### 2.5 Offener Konzeptstand

Noch offen sind unter anderem die konkrete technische Einbindung, die verfügbaren Kontextdaten (z. B. Patch,
Fixtures, Cues und Programmer), die Frage nach lokaler oder externer KI-Verarbeitung sowie die genaue
Abgrenzung der Funktionen. Diese Punkte sind nicht entschieden und sollen erst bei einer späteren Ausarbeitung

festgelegt werden.
