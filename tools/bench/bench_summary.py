#!/usr/bin/env python3
"""Wertet Messergebnisse der Link-Messung (Schritt 3.1) aus und bewertet sie gegen Grenzwerte.

Eingabe: Zeilen-JSON (eine Messung je Zeile), wie tools/run_bench.sh sie schreibt:
  {"label":"cpp","tx":{"sent":N,"skipped_ticks":N,"nodelay":true,...}, ...Bericht von link_bench_rx...}

Aufruf:
  tools/bench_summary.py bench-results/20261212-101500.jsonl [weitere Dateien]
  tools/bench_summary.py --factor 2 datei.jsonl      # Grenzwerte lockern (z. B. 2 = doppelt so großzügig)

Die Grenzwerte (Mikrosekunden) sind VORSCHLÄGE für eine einseitige Latenz Sender -> Empfänger auf demselben Rechner.
Sie gehören in ADR 0009 begründet und bei Bedarf hier angepasst.
"""
import argparse
import json
import sys
from typing import Dict, Iterable, List, Optional, Tuple

# Vorschläge. p99: Überschreitung = FAIL, max: Überschreitung = WARN.
THRESHOLDS: Dict[str, Dict[str, float]] = {
    "dmx_1u_44hz": {"p99": 500, "max": 5_000},
    "dmx_64u_44hz_burst": {"p99": 2_000, "max": 10_000},
    "dmx_64u_44hz_batched": {"p99": 1_000, "max": 5_000},
    "events_1khz": {"p99": 500, "max": 5_000},
    "events_10khz": {"p99": 1_000, "max": 10_000},
    "mixed_dmx64_events1khz": {"p99": 2_000, "max": 10_000},
}

OK, WARN, FAIL, INVALID, UNKNOWN = "OK", "WARN", "FAIL", "UNGUELTIG", "UNBEKANNT"


def evaluate(report: dict, factor: float = 1.0, thresholds: Optional[Dict[str, Dict[str, float]]] = None) -> Tuple[str, List[str]]:
    """Bewertet EINE Messung. Rückgabe: (Status, Gründe).

    Reihenfolge der Prüfung (die erste zutreffende Stufe zählt):
      UNGUELTIG  Die Messung sagt nichts über die Leitung: der Sender kam nicht hinterher (skipped_ticks > 0), die
                 Uhren passen nicht (negative_latency > 0) oder es kam gar nichts an (received == 0).
      FAIL       Etwas ging schief: lost, duplicates, reordered, framing_errors oder bad_probes > 0, oder p99 über dem Grenzwert.
      WARN       Nur das Maximum liegt über dem Grenzwert.
      UNBEKANNT  Kein Grenzwert für das Szenario hinterlegt (und sonst alles in Ordnung).
      OK
    """
    table = THRESHOLDS if thresholds is None else thresholds
    reasons: List[str] = []
    tx = report.get("tx") or {}
    lat = report.get("latency_us") or {}

    if tx.get("skipped_ticks", 0) > 0:
        reasons.append(f"Sender hat {tx['skipped_ticks']} Takte übersprungen")
    if report.get("negative_latency", 0) > 0:
        reasons.append(f"{report['negative_latency']} negative Latenzen (Uhren nicht vergleichbar)")
    if report.get("received", 0) == 0:
        reasons.append("nichts empfangen")
    if reasons:
        return INVALID, reasons

    for key in ("lost", "duplicates", "reordered", "framing_errors", "bad_probes"):
        if report.get(key, 0) > 0:
            reasons.append(f"{key} = {report[key]}")

    limit = table.get(report.get("scenario", ""))
    status = OK
    if limit is not None:
        p99_limit, max_limit = limit["p99"] * factor, limit["max"] * factor
        if lat.get("p99", 0.0) > p99_limit:
            reasons.append(f"p99 {lat['p99']:.0f} µs > {p99_limit:.0f} µs")
        elif lat.get("max", 0.0) > max_limit:
            status = WARN
            reasons.append(f"max {lat['max']:.0f} µs > {max_limit:.0f} µs")
    else:
        status = UNKNOWN
        reasons.append("kein Grenzwert hinterlegt")

    if any(not r.startswith("kein Grenzwert") and not r.startswith("max ") for r in reasons):
        return FAIL, reasons
    return status, reasons


def load_lines(text: str) -> List[dict]:
    """Liest Zeilen-JSON; leere Zeilen und Zeilen, die mit # beginnen, werden übersprungen. Kaputte Zeilen: ValueError mit Zeilennummer."""
    out = []
    for n, line in enumerate(text.splitlines(), 1):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        try:
            out.append(json.loads(line))
        except json.JSONDecodeError as e:
            raise ValueError(f"Zeile {n}: kein gültiges JSON ({e.msg})") from e
    return out


def format_table(reports: Iterable[dict], factor: float = 1.0) -> str:
    """Markdown-Tabelle, eine Zeile je Messung."""
    rows = ["| Szenario | Sender | nodelay | gesendet | lost | p50 µs | p99 µs | max µs | Jitter µs | Ergebnis |",
            "|---|---|---|---:|---:|---:|---:|---:|---:|---|"]
    for r in reports:
        status, reasons = evaluate(r, factor)
        lat = r.get("latency_us") or {}
        tx = r.get("tx") or {}
        nd = tx.get("nodelay")
        rows.append("| {sc} | {lb} | {nd} | {sent} | {lost} | {p50:.0f} | {p99:.0f} | {mx:.0f} | {jit:.0f} | {st}{why} |".format(
            sc=r.get("scenario", "?"), lb=r.get("label", "?"),
            nd="-" if nd is None else ("an" if nd else "aus"),
            sent=r.get("sent", 0), lost=r.get("lost", 0),
            p50=lat.get("p50", 0.0), p99=lat.get("p99", 0.0), mx=lat.get("max", 0.0), jit=r.get("jitter_us", 0.0),
            st=status, why=("" if not reasons else " (" + "; ".join(reasons) + ")")))
    return "\n".join(rows)


def main(argv: Optional[List[str]] = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("files", nargs="+")
    ap.add_argument("--factor", type=float, default=1.0, help="Grenzwerte mit diesem Faktor multiplizieren")
    a = ap.parse_args(argv)
    reports: List[dict] = []
    for f in a.files:
        with open(f, encoding="utf-8") as fh:
            reports += load_lines(fh.read())
    print(format_table(reports, a.factor))
    bad = [r for r in reports if evaluate(r, a.factor)[0] in (FAIL, INVALID)]
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
