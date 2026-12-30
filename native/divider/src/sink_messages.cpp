#include "../include/divider/sink_messages.h"

#include "../include/divider/todo.h"

// TODO: schema/divider_link.proto in den C++-Build einbinden (protobuf_generate_cpp in native/CMakeLists.txt, Ausgabe im Build-Ordner)
//       und hier #include "divider_link.pb.h" aktivieren. Der generierte Code liegt im Namespace archx::dividerlink
//       (SinkToDivider, SinkHello, SinkUpdate, SinkType), die Domänentypen aus sink_messages.h in archx::divider. Gleiche Namen,
//       verschiedene Namespaces: schreibe beim generierten Code immer den Namespace aus, zum Beispiel
//       `namespace pb = ::archx::dividerlink;` und dann pb::SinkHello.

namespace archx::divider {

std::optional<SinkMessage> parseSinkMessage(const std::uint8_t* payload, std::size_t size) {
  // ZIEL
  //   Bytes einer SinkToDivider-Nachricht in unser SinkMessage (Hello oder Update) umwandeln.
  //
  // EIN-/AUSGABE (Beispiele; alle Bytes in schema/testdata/divider_vectors.txt)
  //   0a 15 08 01 12 0a "dmx-artnet" 18 01 22 03 00 01 02  -> SinkHello{version 1, name "dmx-artnet", type ArtNet, universes {0,1,2}}
  //   12 04 0a 02 00 05                                    -> SinkUpdate{universes {0,5}}
  //   0a 00                                                -> SinkHello mit allen Standardwerten (das oneof IST gesetzt)
  //   (leer) oder  78 01 (nur unbekanntes Feld)            -> std::nullopt (kein oneof gesetzt)
  //   ff ff ff / 0a (abgeschnitten)                        -> std::nullopt
  //
  // SCHRITTE
  //   1. pb::SinkToDivider msg; if (!msg.ParseFromArray(payload, static_cast<int>(size))) return std::nullopt;
  //   2. switch (msg.msg_case()): kHello -> SinkHello bauen (version, name, type, universes (repeated uint32 -> vector),
  //      all_remaining); kUpdate -> SinkUpdate; MSG_NOT_SET -> std::nullopt.
  //   3. Die Enum-Zahl in SinkType umwandeln: static_cast<SinkType>(static_cast<std::uint32_t>(hello.type())).
  //      Unbekannte Zahlen (zukünftige Typen) bleiben so erhalten; ValidateHello lehnt nur kUnspecified ab.
  //
  // FALLEN
  //   * ParseFromArray liefert für eine leere Nachricht TRUE (alle Felder Standard): "kein oneof" musst du über msg_case() erkennen.
  //   * Es wird NICHT inhaltlich geprüft (Version, Name, Universen): das macht der SinkServer mit ValidateHello.
  //   * size ist size_t, ParseFromArray will int.
  //
  // TEST: test_sink_messages.cpp (parse_*)
  (void)payload;
  (void)size;
  ARCHX_TODO("parseSinkMessage");
}

std::vector<std::uint8_t> serializeSinkHello(const SinkHello& hello) {
  // ZIEL: Ein Hello als kanonische proto3-Bytes schreiben (Standardwerte weglassen, Zahlenlisten gepackt).
  // SCHRITTE: SinkToDivider msg; auto* h = msg.mutable_hello(); h->set_protocol_version(...); h->set_name(...); h->set_type(...);
  //           für jedes Universum h->add_universes(u); h->set_all_remaining(...);
  //           std::vector<std::uint8_t> out(msg.ByteSizeLong()); msg.SerializeToArray(out.data(), static_cast<int>(out.size())); return out;
  // FALLEN: mutable_hello() ist WICHTIG, auch wenn alle Felder Standard sind: nur so wird das oneof gesetzt (Bytes 0a 00).
  //         Das Ergebnis darf nie leer sein (ein leerer Rahmen ist ein Protokollfehler).
  // TEST: test_sink_messages.cpp (serialize_hello_matches_the_golden_vectors, serialize_then_parse_round_trips)
  (void)hello;
  ARCHX_TODO("serializeSinkHello");
}

std::vector<std::uint8_t> serializeSinkUpdate(const SinkUpdate& update) {
  // ZIEL: Ein Update als kanonische proto3-Bytes schreiben. Ein leeres Update (keine Universen, all_remaining false) ergibt
  //       12 00, nie 0 Bytes.
  // SCHRITTE: wie serializeSinkHello, mit msg.mutable_update().
  // TEST: test_sink_messages.cpp (serialize_update_matches_the_golden_vectors)
  (void)update;
  ARCHX_TODO("serializeSinkUpdate");
}

}  // namespace archx::divider
