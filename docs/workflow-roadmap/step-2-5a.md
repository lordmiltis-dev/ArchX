# Schritt 2.5a: Master-Seite der GUI-Verbindung

Ziel: Die GUI (Schritt 2.5b/c) kann Regler bewegen: Der Master nimmt `SetValue`-Befehle an, gibt sie an die
`ValueEngine` und schickt den berechneten DMX-Rahmen an die Ausgabe. Nach jedem Verbinden bekommt die GUI die
komplette Sicht auf die Show. Alles mit `TODO` füllst du aus; Tests, Hilfen und Hinweise liegen bereit.

## Dateien (Pfade relativ zum Repo-Hauptordner)

| Pfad | Inhalt |
|---|---|
| `master/src/main/kotlin/dmxlink/OutputLink.kt` | **fertig:** `fun interface OutputLink { sendFrame(universe, data) }`, Ausgabeleitung des Masters |
| `master/src/main/kotlin/dmxlink/FrameDecoder.kt` | Gerüst; deine Lösung aus `gui/` kopieren (nur Package ändern) |
| `master/src/main/kotlin/guilink/GuiLinkHandler.kt` | **fertig:** Schnittstelle Server ↔ Logik |
| `.../guilink/AttributeNames.kt` | Gerüst: Attribut-Enum ↔ Namen der GUI ("Rot", "Dimmer", ...) |
| `.../guilink/GuiViewBuilder.kt` | Hilfen `isOutputPatch`, `maxRawValue` **fertig**; `controllableAttributes`, `buildShowView` Gerüst |
| `.../guilink/GuiBridge.kt` | Gerüst: Befehl → `ValueEngine` → Rahmen → `OutputLink`; `linkUniverseOf` **fertig** |
| `.../guilink/GuiLinkServer.kt` | Gerüst: TCP-Server (nur Loopback, eine Verbindung, ersetzen) |
| `master/src/test/kotlin/` | Tests: `FrameDecoderTest`, `AttributeNamesTest`, `GuiViewBuilderTest`, `GuiBridgeTest`, `GuiLinkServerTest`, `GuiLinkWireTest`; Hilfen `GuiTestShows`, `GuiLinkVectors` |

Neue Tests liegen im Package `archx.master.guilink` (`FrameDecoderTest` in `archx.master.dmxlink`). Das Package
von `FrameDecoderTest` muss zu deinen vorhandenen dmxlink-Tests passen, weil er `TestVectors.frames` von dort nutzt.
Die Show-Typen und `ValueEngine` kommen aus `dev.archx.schema` bzw. `dev.archx.master`, `ShowBuilder` aus `patchbuilding`.

## Was du an bestehenden Dateien NICHT ändern musst

`ValueEngine`, `ShowBuilder` und `DmxLinkClient` bleiben unverändert. `OutputLink` wird in `Main` mit einem
Lambda auf `client.sendFrame` gesetzt. Dein Master baut `gui_link.proto` schon mit (`srcDir("../schema")`), die Klassen
`GuiToMaster`, `MasterToGui` & Co. (Package `archx.guilink.proto`) gibt es also.

## Entscheidungen von mir (bitte prüfen, gehören in ADR 0008)

1. **Universum-Zählung:** In der Show zählt Universum ab 1 (`ShowBuilder`), auf der Leitung (Art-Net, `DmxLinkClient`)
   ab 0. `linkUniverseOf(show) = show - 1`, an genau einer Stelle (`GuiBridge.kt`). **Prüfe, was deine
   `dmx_output` aus 2.3 erwartet**, und ändere nur diese eine Funktion plus `linkUniverseIsShowUniverseMinusOne`, falls es anders ist.
2. **Nur Zelle 0:** Die GUI bietet Regler für die gemeinsamen Kanäle eines Fixtures an. Pixel-Fixtures mit Zellen
   (`SubFixtureDef`) tauchen mit ihrem gemeinsamen Dimmer auf, ihre Zellen nicht. Dafür bräuchte das Protokoll ein `cell`-Feld.
3. **Nur Patches mit Ausgabe** (Universum ≥ 1, Adresse 1..512, Typ vorhanden) erscheinen in der Sicht und werden angenommen.
4. **GUI = Quelle 1** (`GUI_SOURCE_ID`) in der Engine; andere Quellen werden weiter mit HTP/LTP gemischt.
5. **Ein Rahmen pro Befehl**, nur für das betroffene Universum. Beim Laden einer Show schickt `publishAll()` alle Universen
   einmal (damit Standardwerte wie Pan-Mitte sofort ausgegeben werden).
6. **Attributnamen für die GUI** sind ASCII: Dimmer, Rot, Gruen, Blau, Weiss, Amber, UV, Pan, Tilt, sonst lesbar aus dem Enum.
7. **Standardport 46100** (`GuiLinkServer.DEFAULT_GUI_PORT`), nur Loopback.

## Empfohlene Reihenfolge

1. `FrameDecoder.kt` (aus `gui/` übernehmen) → `./gradlew test --tests '*FrameDecoderTest'`
2. `AttributeNames.kt` → `AttributeNamesTest`
3. `GuiViewBuilder.kt` (`controllableAttributes`, dann `buildShowView`) → `GuiViewBuilderTest`
4. `GuiBridge.kt` → `GuiBridgeTest`; `GuiLinkWireTest` läuft schon ab Schritt 0 (prüft nur generierten Code)
5. `GuiLinkServer.kt` → `GuiLinkServerTest` (Vorlage: dein `DmxLinkClient`, aber Server-Seite)
6. Verdrahten (Schritt 2.6): in einer neuen `main` die Show laden, `ValueEngine(show)`, `engine.load()`,
   `DmxLinkClient(...)` starten, `GuiBridge(engine, OutputLink { u, d -> client.sendFrame(u, d) })`,
   `bridge.publishAll()`, `GuiLinkServer(bridge).start()`. Dein heutiges `Main.kt` (FaderMoved-Demo) bleibt davon unberührt.

## Fallen, auf die die Tests zielen

- `ValueEngine.setValue` akzeptiert auch Patches ohne Ausgabe (Universum 0) → Leitungsuniversum −1. Die Bridge muss vorher ablehnen.
- `Float.NaN.coerceIn(0f..1f)` bleibt NaN, `Math.round(NaN)` ist 0: NaN/Unendlich vor der Engine abfangen.
- `ValueEngine` ist nicht thread-sicher (mutableMaps): Zugriff unter einem Lock.
- Eine Show ohne Fixtures serialisiert zu `0a 00`, nicht zu 0 Bytes (leere Rahmen sind ein Protokollfehler).
- Ein Framing-Fehler schließt nur die eine Verbindung; ungültiger Inhalt und Handler-Ausnahmen nicht.
- Der Server darf nie unter einem Lock lesen oder den Handler rufen; `send` darf sich nicht mit Schreiben der Sicht vermischen.
- `ShowView` enthält die Show-Nummern (einsbasiert), die GUI zeigt sie unverändert an.

## Stand der Prüfung

Nichts davon ist ausgeführt (kein Kotlin-Compiler/Gradle in der Entwicklungsumgebung). Die Tests wurden gegen die
Typen aus `ValueEngine.kt`, `ShowBuilder.kt` und `showfile.proto` geschrieben; was dort nicht zu sehen war
(`PatchBuilderHelper.buildPatchEntry`, `validateShow`), ist angenommen. Wenn ein Test an Show-Aufbau scheitert (z. B. weil `ShowBuilder`
Typen/Patches anders validiert), melde die Fehlermeldung: dann ist `GuiTestShows.kt` anzupassen, nicht dein Code.
