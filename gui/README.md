# ArchX GUI

Compose Desktop. Alles ist in kleine Bausteine geteilt, damit man das Aussehen schnell umbauen kann.

## Starten

```
cd gui
./gradlew run --args="46100"      # mit Master bzw. tools/fake_master.py
./gradlew run --args="--demo"     # lokale Demo-Show, kein Master nötig
./gradlew run --args="--gallery"  # alle Bausteine einzeln
```

## Aufbau

- `ui/theme/Palette.kt` – alle Farben und Formen an einer Stelle. Flächen sind grau. Farbe gibt es nur, wenn sie etwas aussagt: das Licht der Lampen, die Farbkanäle (`Palette.attribute()`), Zustände (`Ok`, `Warn`, `Danger`, `Blind`), ein gedämpfter Ton je Parametergruppe an Reglern und Reitern (`Palette.group()`) und Markierungen, die man Cuelists selbst gibt (`Palette.mark()`). `Primary` ist die helle Fläche für Haupttasten und Auswahl, `Mixed` steht für unterschiedliche Werte
- Gestaltung: durchscheinende Karten (`Modifier.card()`) auf dunklem Grund mit Lichtflecken (`Backdrop`), einer davon hat schwach die Farbe des Lichts, das gerade brennt. Drei Formen: `CardShape`, `InnerShape` für Flächen in einer Karte, `ControlShape` (Pille) für Tasten und Eingaben. Schrift ist Geist (OFL, Lizenz liegt bei `resources/fonts`), Outfit nur im Schriftzug
- `ui/components/Icons.kt` – gezeichnete Symbole (`Glyph`) statt Schriftzeichen
- Aufbau wie an einem Lichtpult: `ui/TopBar.kt` oben mit Grand Master, Blackout und den ausklappbaren Teilen, `ui/ViewBar.kt` links mit nummerierten Ansichten (F1 bis F12), `ui/Belts.kt` rechts mit Reglern für die Auswahl, `ui/CommandBar.kt` und `ui/PlaybackBar.kt` unten. Nur die Mitte wechselt mit der Ansicht
- Pools (`components/Pool.kt`): feste, nummerierte Plätze für Fixtures, Gruppen und Presets. Tippen nimmt dazu oder heraus. Record, Kopieren, Verschieben oder Löschen vorwählen, dann auf den Platz tippen (`Verb` in `ui/Console.kt`, Verhalten der Gruppenplätze in `modules/Actions.kt`)
- Programmer (`panel/Programmer.kt`): jeder von Hand gesetzte Wert merkt sich, was vorher galt. Clear hebt erst die Auswahl auf, dann gibt es die Werte zurück. Alles in der Oberfläche setzt Werte über `ctx.programmer`, nie direkt am Model
- Presets (`panel/Presets.kt`) je Parametergruppe (Intensität, Position, Farbe, Beam). Cues merken sich den Verweis: Preset überschreiben ändert alle Cues, die es benutzen
- Blind: der Programmer ändert nichts am Licht, Bühne und Kacheln zeigen, was er vorhat
- Cuelists (`panel/Cues.kt`): `CueStore` hält Listen und Cues, `PlaybackEngine` rechnet rund 30-mal je Sekunde Blenden, Delay, Auto-Follow und Effekte aus und schickt fertige Werte. Cues enthalten nur Änderungen, der Rest läuft weiter (Tracking). Dimmer mehrerer Listen: der höchste gewinnt, alles andere: die zuletzt gestartete. Der Programmer liegt immer darüber, Highlight noch darüber
- Effekte (`panel/Effects.kt`): Schwingung um einen Wert, im Programmer oder in einem Cue. Das Tempo kommt aus einem gemeinsamen BPM-Wert. Die Taste FX im rechten Feld (`ui/FxBelts.kt`) und die Ansicht Effekte teilen sich `FxEditor`
- Bühne (`panel/Stage.kt`): Lampen von oben, antippen oder aufziehen wählt aus, "Einrichten" verschiebt. Dieselben Plätze zeichnen die Vorschau in der Cuelist: was läuft und was als Nächstes kommt
- Farbideen (`panel/ColorIdeas.kt`): passende Farben zur Auswahl oder fertige Stimmungen. Morph (`panel/Morph.kt`): vier Bilder in den Ecken, stufenlos dazwischen, auf Wunsch wandert der Punkt im Takt
- Makros (`panel/Macros.kt`): Befehle der Befehlszeile auf einer Taste, auf Wunsch täglich zu einer Uhrzeit (nur solange die GUI läuft)
- MIDI und OSC (`panel/Control.kt`): beides ist aus, bis man es einschaltet. MIDI wird angelernt, OSC hat feste Adressen (`/archx/grand`, `/archx/list/1/go`, `/archx/cmd "1 @ 50"`). OSC hört nur auf diesen Rechner und, wenn eingetragen, auf eine IP-Adresse im Netz. Direkt aufnehmen und leeren geht darüber nicht, wohl aber selbst angelegte Makros starten, die das tun. Es gibt keine Anmeldung und Absender lassen sich fälschen, also nur in einem Netz nutzen, dem man vertraut
- Rückgängig (`panel/History.kt`): Strg+Z und Strg+Y über Gruppen, Presets, Cuelists, Makros, Bühne, Morph-Ecken, MIDI-Zuordnung und Programmer, bis zu 100 Schritte. Neue Funktionen müssen sich nicht anmelden: der Verlauf vergleicht den Stand. Meldungen mit Rückgängig laufen über `undoable()` in `modules/Actions.kt`. Nicht dabei sind laufende Cues, Master und Tempo. Der Patch hat einen eigenen Verlauf, der in der Patch-Ansicht gilt. Eine andere Show beginnt mit leerem Verlauf
- Kopieren und Verschieben (`panel/Transfer.kt`): Taste vorwählen, Quelle antippen, Ziel antippen, oder per Rechtsklick. Kopieren überschreibt ein belegtes Ziel, Verschieben tauscht. Verweise auf Presets ziehen mit. MIDI und OSC meinen weiter den Platz, und Makros behalten ihre Nummern, darauf weist die Meldung hin. Cues gehen in der Tabelle mit Strg+C, Strg+X und Strg+V, auch in eine andere Cuelist; "Ganzes Bild kopieren" nimmt mit, was aus den Cues davor weiterläuft
- Playback-Leiste: umschaltbar zwischen Cuelists (Master, Go, Zurück, Stopp) und Gruppen (Master, Flash), Platz für Platz dieselben wie in den Pools. Mehrere Gruppen-Master auf einer Fixture multiplizieren sich, Flash geht am Gruppen-Master vorbei. Leertaste ist Go für die gewählte Liste
- Shows (`panel/ShowStore.kt`): Gruppen, Presets, Cuelists, Makros, Bühnenplan, Morph-Ecken, MIDI-Zuordnung und BPM, laufend gesichert unter `~/.config/archx/gui-shows/` (Demo: `gui-shows-demo/`). Textformat mit Versionsnummer, eine neuere oder fremde Datei wird nie überschrieben. Der Patch gehört nicht dazu, Fixtures werden über die Patch-Id gefunden
- Befehlszeile (`panel/CommandParser.kt`): `1 thru 10 - 8`, `group 2`, `@ 50`, `@ + 10`, `@ 0 thru 100`, `.` (alles im Programmer), `. 0` (alle), `/` (umkehren). Dazu `go 2`, `release`, `cue 3`, `record cue 2.5`, `copy cue 1 @ 5`, `move group 2 @ 7` (auch `list` und `macro`), `undo`, `redo`, `macro 1`, `grand 80`, `bpm 128`, `blackout`, `blind`, `tap` und `clear`. Ziffern landen von überall dort
- Tabellen (`components/DataGrid.kt`): Zellen aufziehen, Pfeiltasten, lostippen, Enter setzt alle gewählten Zeilen, Entf gibt frei. Neue Tabellen beschreiben nur ihre Spalten (`GridCol`)
- Werte: Griff oder Regler ziehen, mit Shift fein. Klick auf die Zahl öffnet die genaue Eingabe (`VerticalFader`, `ValueText`)
- `ui/components/` – dumme Bausteine ohne Show-Wissen (Fader, Knob, XYPad, ColorPicker, PadButton, SplitPane, ...)
- `ui/modules/` – Panels, die sich selbst ins Layout hängen (`PanelModule`)
- `ui/Views.kt` – feste Ansichten (`BuiltinViews`), Vorlagen und die Dialoge zum Anlegen und Verwalten eigener Ansichten. Eigene liegen in `~/.config/archx/gui-workspaces.txt`; unveränderte Start-Workspaces älterer Versionen fallen beim Laden weg, angepasste bleiben
- `ui/Layout.kt`, `ui/LayoutCodec.kt` – Aufteilung als Baum und ihr Textformat. Die Aufteilung fester Ansichten gilt bis zum Beenden
- `ui/LayoutHost.kt` – zeichnet die Aufteilung. Umgebaut wird nur im Bearbeitungsmodus (Menü der Ansicht, "Felder bearbeiten"): Inhalt wählen, teilen, entfernen, ziehen. Mitte tauscht, an den Rändern wird geteilt (`ui/Dock.kt`). "Fertig" übernimmt, "Verwerfen" oder Esc nicht
- Aktionen laufen über Rechtsklick (`components/ContextMenu.kt`, gemeinsame Auswahl-Einträge in `modules/Actions.kt`); Fixtures lassen sich so auf die Fader-Fläche legen (`panel/FaderBank.kt`)
- Schnellzugriff (`MasterModule`): frei belegbares Kachel-Board (Grand Master, Blackout, Voll, Alles 0, Auswahl, Gruppen-Master, Tap, Uhr, Status), Rechtsklick oder Plus zum Anpassen, gespeichert in `~/.config/archx/gui-master.txt`. Grand Master und Blackout rechnet die GUI selbst und skaliert nur Dimmer; Werte, die ein Pult setzt, gelten erst beim nächsten Fader-Zug als neue Basis
- Patch: Tabelle mit Direktbearbeitung, rechts Typ-Filter und Aktionen für die Auswahl, Dialog für neue Fixtures mit Bibliothek und Belegung (`modules/AddFixturesDialog.kt`), Undo (Strg+Z) und DMX-Belegung. Funktioniert im Demo-Modus (`PatchService`); mit echtem Master ist es nur eine Anzeige, bis es dafür Protokoll gibt
- `panel/` – reine Logik ohne UI (Auswahl, Kommandozeile, Farbmathe), mit Tests. `ConsoleTest`, `CuelistUiTest`, `ShowToolsUiTest` und `UndoUiTest` bedienen die ganze Oberfläche mit simulierter Maus und Tastatur

## Aussehen prüfen ohne Fenster

`RenderTest` zeichnet alle Ansichten und die Galerie. Mit Zielordner werden daraus PNGs:

```
ARCHX_RENDER_DIR=/tmp/archx ./gradlew test --tests '*RenderTest*'
```

## Neues Modul

1. `PanelModule` implementieren (`id`, `title`, `Content(ctx)`)
2. In `Modules.all` eintragen
3. Fertig, es taucht im Bearbeitungsmodus in der Auswahl jedes Feldes auf (feste Ansichten stehen in `BuiltinViews`)

## Wichtig

Das GUI-Protokoll kennt aktuell nur `SetValue`. Auswahl, Gruppen, Presets, Cuelists und Effekte
laufen deshalb nur in der GUI. Ist sie zu, bleibt das Licht auf den zuletzt geschickten Werten stehen,
Blenden, Chaser und Effekte laufen dann nicht weiter.
