#!/usr/bin/env python3
"""Fake-Ziel zum Handtesten des Dividers (ohne DMX-Submaster): meldet sich an und druckt jeden empfangenen Rahmen.

Aufruf:
  tools/fake_sink.py 46102 --name wing-1 --universes 3          # beansprucht Universum 3
  tools/fake_sink.py 46102 --name net --all-remaining           # bekommt alle nicht vergebenen Universen
  tools/fake_sink.py 46102 --name wing-1 --universes 3 --update-after 5 --update-universes 4,5
                                                                # nach 5 s Zuordnung auf 4 und 5 umstellen (SinkUpdate)
Strg+C beendet (schließt die Verbindung: der Divider fällt zurück).
"""
import argparse
import socket
import struct
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import divider_link_wire as w  # noqa: E402


def parse_ints(text: str):
    return [int(x) for x in text.split(",") if x] if text else []


def parse_dmx_frame(payload: bytes):
    """Liest universe und data aus einer DmxFrame-Nachricht (dmx_link.proto)."""
    i, universe, data = 0, 0, b""
    while i < len(payload):
        tag, i = w_read_varint(payload, i)
        field, wt = tag >> 3, tag & 7
        if field == 1 and wt == 0:
            universe, i = w_read_varint(payload, i)
        elif field == 2 and wt == 2:
            n, i = w_read_varint(payload, i)
            data = payload[i:i + n]
            i += n
        else:
            raise ValueError("unerwartetes Feld")
    return universe, data


def w_read_varint(buf: bytes, i: int):
    v, shift = 0, 0
    while True:
        b = buf[i]
        i += 1
        v |= (b & 0x7F) << shift
        if not b & 0x80:
            return v, i
        shift += 7


def recv_exact(sock: socket.socket, n: int):
    buf = b""
    while len(buf) < n:
        chunk = sock.recv(n - len(buf))
        if not chunk:
            return None
        buf += chunk
    return buf


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("port", type=int, help="Ziel-Port des Dividers (Standard 46102)")
    ap.add_argument("--host", default="127.0.0.1")
    ap.add_argument("--name", default="fake-sink")
    ap.add_argument("--type", choices=sorted(w.TYPES), default="ARTNET")
    ap.add_argument("--universes", default="", help="z. B. 0,1,5 (Leitungsnummern ab 0)")
    ap.add_argument("--all-remaining", action="store_true")
    ap.add_argument("--update-after", type=float, default=0.0, help="nach so vielen Sekunden ein SinkUpdate senden")
    ap.add_argument("--update-universes", default="")
    ap.add_argument("--update-all-remaining", action="store_true")
    a = ap.parse_args()

    s = socket.create_connection((a.host, a.port), timeout=3)
    s.settimeout(0.2)
    hello = w.encode_hello(1, a.name, w.TYPES[a.type], parse_ints(a.universes), a.all_remaining)
    s.sendall(w.framed(hello))
    print(f"angemeldet als '{a.name}' (universes={parse_ints(a.universes)}, all_remaining={a.all_remaining})")
    t0, updated = time.monotonic(), False
    try:
        while True:
            if a.update_after and not updated and time.monotonic() - t0 >= a.update_after:
                s.sendall(w.framed(w.encode_update(parse_ints(a.update_universes), a.update_all_remaining)))
                print(f"Update gesendet: universes={parse_ints(a.update_universes)}, all_remaining={a.update_all_remaining}")
                updated = True
            try:
                header = recv_exact(s, 4)
            except socket.timeout:
                continue
            if header is None:
                print("Verbindung vom Divider geschlossen")
                return 0
            (length,) = struct.unpack("<I", header)
            s.settimeout(3)
            payload = recv_exact(s, length)
            s.settimeout(0.2)
            if payload is None:
                print("Verbindung vom Divider geschlossen")
                return 0
            universe, data = parse_dmx_frame(payload)
            uniform = len(set(data)) == 1
            print(f"Rahmen: Universum {universe}, {len(data)} Bytes, " + (f"alle = {data[0]}" if uniform else f"erste Bytes {list(data[:4])}"))
    except KeyboardInterrupt:
        return 0


if __name__ == "__main__":
    sys.exit(main())
