# ADR 0009: Transport zwischen den Prozessen - Ergebnis der Messung (Schritt 3.1)

- **Status:** Entwurf (die Abschnitte "Ergebnisse" und "Entscheidung" füllst du nach der Messung aus)
- **Datum:** TODO

## Kontext

ADR 0003 und ADR 0008 legen für Phase 2 TCP auf `127.0.0.1` fest und sagen: Shared Memory (FFM API, Ringpuffer) oder
ZeroMQ kommen erst, wenn eine Messung sie rechtfertigt. Phase 3 führt den Divider/Assembler ein und damit weitere Hops
zwischen Master, Divider und den Submastern. Schritt 3.1 misst, was die heutige Leitung leistet.

## Anforderungen (Vorschlag, bitte prüfen und anpassen)

Einseitige Latenz Sender → Empfänger auf demselben Rechner, gemessen über 10 s je Szenario (Werte in Mikrosekunden):

| Szenario | p99 höchstens | Maximum höchstens | Warum |
|---|---:|---:|---|
| `dmx_1u_44hz` | 500 | 5 000 | Ein Universum in der DMX-Rate |
| `dmx_64u_44hz_burst` | 2 000 | 10 000 | 64 Universen je Takt, jedes in einem eigenen `send()` |
| `dmx_64u_44hz_batched` | 1 000 | 5 000 | Dasselbe, alles in einem `send()` (so schreibt der `DmxLinkClient`) |
| `events_1khz` | 500 | 5 000 | Fader und Tasten |
| `events_10khz` | 1 000 | 10 000 | Lastgrenze, nur zur Information |
| `mixed_dmx64_events1khz` | 2 000 | 10 000 | DMX-Stoß und Ereignisse auf derselben Leitung (Kopf-der-Schlange) |

Zusätzlich gilt für jede Messung: kein Verlust, keine Duplikate, keine Umsortierung, kein Framing-Fehler. Der Gesamtweg
GUI-Regler → Art-Net-Paket soll für den Menschen nicht spürbar sein; die Leitung darf davon nur einen kleinen Teil
beanspruchen. (Die Grenzwerte stehen in `tools/bench_summary.py`.)

## Messmethode

- Sender und Empfänger sind eigene Prozesse (`link_bench_tx` in C++ oder `LinkBenchTx` in Kotlin, `link_bench_rx` in C++),
  verbunden über TCP auf `127.0.0.1` mit dem Rahmenformat der Link-Leitung (4 Bytes Länge + Payload).
- Jede Nachricht trägt eine laufende Nummer und den Sendezeitpunkt (Monotone Uhr: `CLOCK_MONOTONIC`, unter Linux in C++
  und JVM dieselbe). Der Empfänger nimmt die Zeit direkt nach `recv()`.
- Der Sender taktet ohne Drift (Sollzeit aus der Takt-Nummer berechnet). Übersprungene Takte werden gezählt; eine Messung mit
  übersprungenen Takten ist **ungültig**, weil sie den Sender misst statt der Leitung.
- Jedes Szenario mit `TCP_NODELAY` an und aus, um den Einfluss des Nagle-Algorithmus zu sehen.
- Rechner: TODO (CPU, Linux oder WSL2, Last während der Messung).

## Ergebnisse

TODO: Ausgabe von `tools/run_bench.sh` hier als Tabelle einfügen (je Sender `cpp` und `kotlin`).

## Entscheidung

TODO. Mögliche Ausgänge:

1. **TCP bleibt.** Alle Szenarien bis auf `events_10khz` bestehen mit `TCP_NODELAY`. Shared Memory und ZeroMQ entfallen
   vorerst; der Aufwand wäre ohne Gewinn.
2. **Nur der Hot-Path wechselt** (zum Beispiel Master ↔ Divider für DMX-Rahmen auf Shared Memory), wenn dort Grenzwerte
   verfehlt werden und der Sender selbst kein Engpass war.
3. **Anderes**, wenn die Messung etwas Unerwartetes zeigt (zum Beispiel GC-Pausen auf der JVM-Seite).

## Konsequenzen

- **`TCP_NODELAY` auf allen Link-Sockets** (unabhängig vom Ausgang, die Messung beweist den Nutzen): `LinkServer`
  (C++, angenommene Verbindung), `DmxLinkClient`, `GuiLinkServer` (angenommene Verbindung) und `GuiLinkClient` (`socket.tcpNoDelay = true`).
- TODO: weitere Folgen aus der Entscheidung.

## Offene Punkte

- Messung unter Last (Master rechnet, GUI zeichnet) und auf dem Zielgerät (ArchXOs, Phase 11).
- Latenz über mehrere Hops (Divider) in Schritt 3.2 erneut messen.
