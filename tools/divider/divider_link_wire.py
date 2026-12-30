"""Handgeschriebene Protobuf-Kodierung für schema/divider_link.proto (nur für Tools und Referenzwerte).

Bewusst unabhängig von protobuf: Die Werte dienen als unabhängiges Orakel für die Tests.
proto3: Standardwerte (0, "", false, leere Liste) werden nicht geschrieben; wiederholte Zahlen sind "packed"
(ein Feld mit Länge und aneinandergehängten Varints).
"""
import struct

TYPES = {"UNSPECIFIED": 0, "ARTNET": 1, "SACN": 2, "DMX_PORT": 3}


def varint(n: int) -> bytes:
    out = bytearray()
    while True:
        b = n & 0x7F
        n >>= 7
        if n:
            out.append(b | 0x80)
        else:
            out.append(b)
            return bytes(out)


def tag(field: int, wire_type: int) -> bytes:
    return varint((field << 3) | wire_type)


def ld(field: int, payload: bytes) -> bytes:
    return tag(field, 2) + varint(len(payload)) + payload


def packed(field: int, values) -> bytes:
    return ld(field, b"".join(varint(v) for v in values)) if values else b""


def encode_hello(version: int, name: str, sink_type: int, universes, all_remaining: bool) -> bytes:
    body = b""
    if version:
        body += tag(1, 0) + varint(version)
    if name:
        body += ld(2, name.encode())
    if sink_type:
        body += tag(3, 0) + varint(sink_type)
    body += packed(4, universes)
    if all_remaining:
        body += tag(5, 0) + varint(1)
    return ld(1, body)                       # SinkToDivider.hello


def encode_update(universes, all_remaining: bool) -> bytes:
    body = packed(1, universes)
    if all_remaining:
        body += tag(2, 0) + varint(1)
    return ld(2, body)                       # SinkToDivider.update


def framed(payload: bytes) -> bytes:
    return struct.pack("<I", len(payload)) + payload
