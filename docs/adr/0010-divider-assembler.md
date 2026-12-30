# ADR 0010: Divider/Assembler: Aufbau, Protokoll und Routing (Schritt 3.2)

- **Status:** Entwurf (der Teil "Entscheidung" wird mit dem Handtest aus Schritt 3.2 bestätigt)
- **Datum:** 2026-12-29

## Kontext

Laut Architektur geht alles, was an DMX- und USB-Geräte geht, vom Master an den Divider/Assembler, der es auf die
Submaster verteilt. In Phase 2 gab es nur eine Abkürzung: Der Master sprach direkt mit dem DMX-Submaster (ADR 0008).
Schritt 3.1 hat gezeigt, dass TCP auf localhost für diese Leitung genügt (ADR 0009, Messung); `TCP_NODELAY` ist Pflicht.
Der NX Wing und ähnliche Geräte haben mehrere analoge DMX-Ausgänge und einen Netzwerk-Ausgang, die einem Universum
zugeordnet werden und von denen mehrere dasselbe Universum ausgeben dürfen.

## Entscheidung

1. **Der Divider lauscht auf zwei Ports** (nur `127.0.0.1`): `46101` für den Master (derselbe Port wie bisher beim DMX-Submaster,
   der Master bleibt unverändert; Nachrichten `dmx_link.proto`) und `46102` für die Ziele (Sinks).
2. **Ziele verbinden sich mit dem Divider** und melden sich mit `SinkHello` an (`schema/divider_link.proto`: Version 1,
   Name, Typ, gewünschte Universen, `all_remaining`). Danach schickt der Divider `DmxFrame`-Nachrichten wie in Phase 2.
   Ungültiges Hello, fehlendes Hello (Frist 5 s) oder jede spätere Regelverletzung schließt die Verbindung. Ein Ziel kann
   seine Zuordnung mit `SinkUpdate` ändern.
3. **Routing:** Ein Universum ist *beansprucht*, wenn mindestens ein Ziel es ausdrücklich nennt. Beanspruchte Universen gehen
   nur an die Ziele, die sie nennen; alle anderen an die Ziele mit `all_remaining`. Mehrere Ziele dürfen dasselbe Universum nennen.
4. **Cache und Nachlieferung:** Der Divider merkt sich den neuesten Rahmen je Universum. Ein Ziel bekommt bei der Anmeldung und
   nach jeder Änderung der Zuordnung den Stand aller Universen, die es *neu* bekommt. Verschwindet ein beanspruchendes Ziel,
   fallen seine Universen mit dem letzten Stand an die `all_remaining`-Ziele zurück.
5. **Gleicher Name ersetzt:** Meldet sich ein Ziel mit einem schon angemeldeten Namen, wird die alte Verbindung geschlossen
   und das neue Ziel übernimmt (Neustart eines Ziels, halb offene alte Verbindung).
6. **Ein langsames Ziel hält nichts auf:** Jedes Ziel hat eine eigene Verbindung und einen eigenen Thread mit einem Speicher
   "neuester Rahmen je Universum". Alles, was sich angesammelt hat, geht in *einem* `send()` hinaus. `TCP_NODELAY` auf allen Sockets.
7. **Der DMX-Submaster wird Client:** Das Programm `dmx_sink` meldet sich mit `all_remaining` (oder ausdrücklichen Universen) an.
   Bricht die Verbindung ab, sendet es die letzten Rahmen weiter und verbindet sich mit Pause neu. Der Server-Modus aus Phase 2
   (`dmx_submaster`) entfällt, sobald der Handtest bestanden ist. Auf dem Master-Port darf immer nur eines von beiden laufen.

## Begründung

- Der Master braucht keine Änderung (anderer Prozess hinter demselben Port), und `OutputLink` bleibt die Nahtstelle.
- "Zentrale Seite lauscht" erlaubt das Neustarten jedes Prozesses in beliebiger Reihenfolge und das Ein- und Ausklinken von
  USB-Geräten zur Laufzeit (Phase 7), ohne dass der Divider seine Ziele suchen muss.
- Die Regel "beansprucht / übrige" bildet das Verhalten des NX Wing ab (Ports nehmen ihre Universen, der Netzwerk-Ausgang den Rest).
- Der Cache macht Neustarts auf beiden Seiten unsichtbar: Der Master muss nach dem Neustart eines Ziels nichts neu schicken.

## Verworfene Alternativen

- **Divider verbindet sich mit festen Zielen** (Variante B): kein Hotplug ohne Umbau.
- **Zweiter Divider zwischen DMX- und USB-Submaster:** siehe ADR 0008 (zusätzlicher Hop, doppelte Wege).
- **Ein gemeinsamer Warteschlangen-Puffer für alle Ziele:** Ein totes Ziel würde den Speicher füllen oder die anderen aufhalten.

## Offene Punkte

- **Entzug:** Verliert ein Ziel ein Universum (ein anderes Ziel beansprucht es, oder es ändert seine Zuordnung), bekommt es dazu
  keine Rahmen mehr, behält aber seinen letzten. `DmxOutput` wiederholt ihn weiter. Beobachtet mit `tools/fake_sink.py`:
  Das Netzwerk-Ziel behält Universum 4 auf dem Stand von vor dem Update des Wings. Nötig wären eine Entzugs-Nachricht
  (`SinkDrop {universe}`) und eine Funktion `DmxOutput::ClearFrame(universe)`.
- Verhalten beim Abziehen eines Geräts mit Rückfall: gewollt ("halten"), aber noch nicht für Universen, die zusätzlich
  ausgeblendet werden sollen.
- Mehrere Master gleichzeitig (heute ersetzt eine neue Master-Verbindung die alte).
- Rückkanal vom Ziel zum Master (RDM, Status): neue Nachrichten in `divider_link.proto` in Phase 7.
- Zuordnung Port → Universum für USB-Geräte (Typ `SINK_TYPE_DMX_PORT`, ein Ziel je Port, Name `wing-1-port-2`) und wo sie
  konfiguriert wird (Systemeinstellungen, ADR 0006).
- Messung Master → Divider → Ziel (zwei Hops) mit `tools/run_bench.sh` wiederholen.
- Zugriffsschutz auf localhost.

## Konsequenzen

- Neue Programme: `archx_divider` (C++) und `dmx_sink` (C++). `master`, `gui` und die Link-Klassen aus Phase 2 bleiben unverändert.
- `schema/divider_link.proto` und `schema/testdata/divider_vectors.txt` sind neu und werden in CMake erzeugt bzw. von den Tests gelesen.
