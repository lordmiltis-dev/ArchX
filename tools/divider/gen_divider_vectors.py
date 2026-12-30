#!/usr/bin/env python3
"""Erzeugt schema/testdata/divider_vectors.txt (Referenzwerte für die C++-Tests von parse/serialize der Divider-Nachrichten).

Zeilenformat ('#' = Kommentar):
  hello|name|version|type|universes|all_remaining|wire_hex     universes: Liste durch Komma oder '-' (leer); all_remaining: 0/1
  update|name|universes|all_remaining|wire_hex
type: 0 unspecified, 1 artnet, 2 sacn, 3 dmx_port.  'name' bei hello ist der Zielname im Hello ('-' = leer), bei update nur eine Beschriftung.
"""
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import divider_link_wire as w  # noqa: E402

HELLOS = [  # (case, version, name, type, universes, all_remaining)
    ("hello_basic", 1, "dmx-artnet", 1, [0, 1, 2], False),
    ("hello_all_remaining_only", 1, "net", 1, [], True),
    ("hello_defaults_omitted", 0, "", 0, [], False),
    ("hello_varint_boundaries", 1, "x", 2, [127, 128, 16384, 32767], False),
    ("hello_dmx_port", 1, "wing-1-port-2", 3, [5], False),
    ("hello_everything", 1, "all", 1, [0, 7], True),
]
UPDATES = [
    ("update_basic", [0, 5], False),
    ("update_all_remaining", [], True),
    ("update_empty_clears_everything", [], False),
    ("update_both", [3, 4], True),
]


def csv(values):
    return ",".join(str(v) for v in values) if values else "-"


def main() -> None:
    root = pathlib.Path(__file__).resolve().parent.parent
    lines = [
        "# GENERIERT von tools/gen_divider_vectors.py - nicht von Hand ändern.",
        "# hello|name|version|type|universes|all_remaining|wire_hex",
        "# update|name|universes|all_remaining|wire_hex",
    ]
    for case, ver, name, typ, unis, allr in HELLOS:
        wire = w.encode_hello(ver, name, typ, unis, allr)
        lines.append(f"hello|{name or '-'}|{ver}|{typ}|{csv(unis)}|{1 if allr else 0}|{wire.hex()}")
    for case, unis, allr in UPDATES:
        lines.append(f"update|{case}|{csv(unis)}|{1 if allr else 0}|{w.encode_update(unis, allr).hex()}")
    out = root / "schema" / "testdata" / "divider_vectors.txt"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text("\n".join(lines) + "\n")
    print(f"geschrieben: {out} ({len(HELLOS)} hello, {len(UPDATES)} update)")


if __name__ == "__main__":
    main()
