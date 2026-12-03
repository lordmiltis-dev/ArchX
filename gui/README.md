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

- `ui/theme/Palette.kt` – alle Farben an einer Stelle
- `ui/components/` – dumme Bausteine ohne Show-Wissen (Fader, Knob, XYPad, ColorPicker, PadButton, SplitPane, ...)
- `ui/modules/` – Panels, die sich selbst ins Layout hängen (`PanelModule`)
- `ui/Layout.kt`, `ui/LayoutCodec.kt` – Layouts als Baum, frei editierbar (Panel-Menü "⋯": teilen, schließen, Modul wählen; Tab doppelt klicken: umbenennen). Gespeichert in `~/.config/archx/gui-workspaces.txt`
- Panels lassen sich an der Titelzeile greifen und per Drag & Drop umordnen: Mitte tauscht, an den Rändern wird geteilt (`ui/Dock.kt`)
- Aktionen laufen über Rechtsklick (`components/ContextMenu.kt`, gemeinsame Auswahl-Einträge in `modules/Actions.kt`); Fixtures lassen sich so auf die Fader-Fläche legen (`panel/FaderBank.kt`)
- Master: frei belegbares Kachel-Board (Grand Master, Blackout, Voll, Alles 0, Auswahl, Gruppen-Master, Tap, Uhr, Status), Rechtsklick/"+ Kachel" zum Anpassen, gespeichert in `~/.config/archx/gui-master.txt`. Grand Master und Blackout rechnet die GUI selbst und skaliert nur Dimmer; Werte, die ein Pult setzt, gelten erst beim nächsten Fader-Zug als neue Basis
- Patch: Liste nach Universe gruppiert, Direktbearbeitung per Doppelklick, Patchen-Dialog mit Vorschau, Neu adressieren/nummerieren, Duplizieren, Undo (Strg+Z) und Universe-Raster. Funktioniert im Demo-Modus (`PatchService`); mit echtem Master ist es nur eine Anzeige, bis es dafür Protokoll gibt
- Workspaces: Doppelklick benennt um, Rechtsklick auf den Tab (Duplizieren, Verschieben, Löschen), "+ Neu" bietet Vorlagen
- `panel/` – reine Logik ohne UI (Auswahl, Kommandozeile, Farbmathe), mit Tests

## Neues Modul

1. `PanelModule` implementieren (`id`, `title`, `Content(ctx)`)
2. In `Modules.all` eintragen
3. Fertig, es taucht im Modul-Dropdown jedes Panels auf (Start-Layouts stehen in `DefaultWorkspaces`)

## Wichtig

Das GUI-Protokoll kennt aktuell nur `SetValue`. Auswahl, Gruppen, Executors und die
Kommandozeile laufen deshalb nur lokal im GUI und sind nicht im Master gespeichert.
Ein Executor setzt zum Beispiel einfach den Dimmer der Gruppe.
