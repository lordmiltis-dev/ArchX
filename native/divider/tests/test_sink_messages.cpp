// Tests für parseSinkMessage / serializeSink* (gegen den GENERIERTEN Protobuf-Code, Referenzwerte aus tools/gen_divider_vectors.py)
// und für die fertigen Prüf-Hilfen ValidateHello / ValidateUniverses.
#include "../include/divider/sink_messages.h"
#include "divider_test.h"

using namespace archx::divider;
using namespace archx::divtest;

namespace {
std::optional<SinkMessage> parse(const Bytes& b) { return parseSinkMessage(b.data(), b.size()); }
SinkHello hello(const std::string& name = "x", std::uint32_t v = 1, SinkType t = SinkType::kArtNet) { SinkHello h; h.protocol_version = v; h.name = name; h.type = t; return h; }
}  // namespace

TEST(serialize_hello_matches_the_golden_vectors) {
  for (auto& v : vectors().hellos) {
    SinkHello h; h.protocol_version = v.version; h.name = v.name; h.type = static_cast<SinkType>(v.type); h.universes = v.universes; h.all_remaining = v.all_remaining;
    Bytes got = serializeSinkHello(h);
    if (!(got == v.wire)) ARCHX_FAIL_AT("hello '" + v.name + "': " + show(got) + " != " + show(v.wire));
  }
}
TEST(serialize_update_matches_the_golden_vectors) {
  for (auto& v : vectors().updates) {
    SinkUpdate u; u.universes = v.universes; u.all_remaining = v.all_remaining;
    Bytes got = serializeSinkUpdate(u);
    if (!(got == v.wire)) ARCHX_FAIL_AT("update '" + v.label + "': " + show(got) + " != " + show(v.wire));
  }
}
TEST(parse_reads_the_golden_hellos) {
  for (auto& v : vectors().hellos) {
    auto m = parse(v.wire);
    if (!m || !std::holds_alternative<SinkHello>(*m)) ARCHX_FAIL_AT("hello '" + v.name + "' nicht als Hello gelesen");
    const SinkHello& h = std::get<SinkHello>(*m);
    CHECK_EQ(h.protocol_version, v.version);
    CHECK_EQ(h.name, v.name);
    CHECK_EQ(static_cast<std::uint32_t>(h.type), v.type);
    CHECK(h.universes == v.universes);
    CHECK_EQ(h.all_remaining, v.all_remaining);
  }
}
TEST(parse_reads_the_golden_updates) {
  for (auto& v : vectors().updates) {
    auto m = parse(v.wire);
    if (!m || !std::holds_alternative<SinkUpdate>(*m)) ARCHX_FAIL_AT("update '" + v.label + "' nicht als Update gelesen");
    const SinkUpdate& u = std::get<SinkUpdate>(*m);
    CHECK(u.universes == v.universes);
    CHECK_EQ(u.all_remaining, v.all_remaining);
  }
}
TEST(an_empty_hello_is_still_a_hello_and_not_nothing) {
  auto m = parse(Bytes{0x0A, 0x00});                      // oneof gesetzt, alle Felder Standard
  CHECK(m.has_value());
  CHECK(std::holds_alternative<SinkHello>(*m));
}
TEST(parse_returns_nullopt_for_empty_or_unset_or_broken_input) {
  CHECK(!parse(Bytes{}).has_value());                      // kein oneof gesetzt
  CHECK(!parse(Bytes{0x78, 0x01}).has_value());            // nur ein unbekanntes Feld: auch kein oneof
  CHECK(!parse(Bytes{0xFF, 0xFF, 0xFF}).has_value());
  CHECK(!parse(Bytes{0x0A}).has_value());                  // Tag ohne Länge
  CHECK(!parse(Bytes{0x0A, 0x05, 0x08}).has_value());      // Länge größer als der Rest
}
TEST(parse_ignores_unknown_fields) {
  Bytes w = vectors().hellos.front().wire;
  w.push_back(0x78); w.push_back(0x01);                    // Feld 15, Varint
  auto m = parse(w);
  CHECK(m.has_value());
  CHECK(std::holds_alternative<SinkHello>(*m));
}
TEST(parse_accepts_unpacked_universe_lists_too) {
  // hello { name "u"  universes 1, 2 als einzelne Varints (nicht gepackt) }: Protobuf-Leser müssen das akzeptieren
  Bytes inner{0x12, 0x01, 'u', 0x20, 0x01, 0x20, 0x02};
  Bytes w{0x0A, static_cast<std::uint8_t>(inner.size())};
  w.insert(w.end(), inner.begin(), inner.end());
  auto m = parse(w);
  CHECK(m.has_value());
  CHECK((std::get<SinkHello>(*m).universes == std::vector<std::uint32_t>{1, 2}));
}
TEST(serialize_then_parse_round_trips) {
  SinkHello h = hello("wing-1-port-2", 1, SinkType::kDmxPort);
  h.universes = {0, 1, 32767}; h.all_remaining = true;
  auto m = parse(serializeSinkHello(h));
  CHECK(m.has_value());
  const SinkHello& r = std::get<SinkHello>(*m);
  CHECK_EQ(r.name, h.name); CHECK(r.universes == h.universes); CHECK_EQ(r.all_remaining, true);
  CHECK(r.type == SinkType::kDmxPort);
}
TEST(validate_hello_accepts_a_good_hello) {
  CHECK(!ValidateHello(hello()).has_value());
  SinkHello h = hello("a"); h.universes = {0, 32767};
  CHECK(!ValidateHello(h).has_value());
  CHECK(!ValidateHello(hello(std::string(64, 'n'))).has_value());
}
TEST(validate_hello_rejects_every_kind_of_bad_input_with_a_message) {
  CHECK(ValidateHello(hello("x", 0)).has_value());
  CHECK(ValidateHello(hello("x", 2)).has_value());
  CHECK(ValidateHello(hello("")).has_value());
  CHECK(ValidateHello(hello(std::string(65, 'n'))).has_value());
  CHECK(ValidateHello(hello("x", 1, SinkType::kUnspecified)).has_value());
  SinkHello h = hello(); h.universes = {1, 32768};
  CHECK(ValidateHello(h).has_value());
}
TEST(validate_universes) {
  CHECK(!ValidateUniverses({}).has_value());
  CHECK(!ValidateUniverses({0, 32767}).has_value());
  CHECK(ValidateUniverses({32768}).has_value());
}

ARCHX_TEST_MAIN()
