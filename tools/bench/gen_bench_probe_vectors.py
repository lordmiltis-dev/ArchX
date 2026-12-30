#!/usr/bin/env python3
"""Erzeugt schema/testdata/bench_probe_vectors.txt (Referenzwerte für C++ und Kotlin).

Zeilenformat ('#' = Kommentar):
  probe|name|seq|send_ns|size|hex

Aufbau einer Probe (alles little-endian):
  Byte  0..7   seq      (uint64)
  Byte  8..15  send_ns  (int64, Zeitstempel der Steady-/Monotonic-Uhr in Nanosekunden)
  Byte 16..    Füllbytes 0xA5 bis zur gewünschten Gesamtgröße
"""
import pathlib
import struct

CASES = [
    ("zero_min_size", 0, 0, 16),
    ("seq_1_small_ts", 1, 1_000_000, 16),
    ("dmx_sized_520", 42, 123_456_789_012, 520),
    ("seq_two_byte_boundary", 256, 5_000_000_000, 24),
    ("seq_max_uint64", 2**64 - 1, 7, 16),
    ("send_ns_max_int64", 3, 2**63 - 1, 17),
    ("send_ns_negative", 9, -1, 16),
    ("max_payload_65536", 100, 99, 65536),
]


def probe(seq: int, send_ns: int, size: int) -> bytes:
    return struct.pack("<Qq", seq, send_ns) + bytes([0xA5]) * (size - 16)


def main() -> None:
    root = pathlib.Path(__file__).resolve().parent.parent
    lines = [
        "# GENERIERT von tools/gen_bench_probe_vectors.py - nicht von Hand ändern.",
        "# probe|name|seq|send_ns|size|hex",
    ]
    for name, seq, ts, size in CASES:
        lines.append(f"probe|{name}|{seq}|{ts}|{size}|{probe(seq, ts, size).hex()}")
    out = root / "schema" / "testdata" / "bench_probe_vectors.txt"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text("\n".join(lines) + "\n")
    print(f"geschrieben: {out} ({len(CASES)} Vektoren)")


if __name__ == "__main__":
    main()
