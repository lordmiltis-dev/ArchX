// Tests für DmxOutputSink: Leitung (nullbasiert) -> DmxOutput (einsbasiert) -> Art-Net.
// Echte UDP-Pakete auf 127.0.0.1 statt Attrappen: DmxOutput hat keinen Lese-Zugriff auf seine Rahmen.
#include <memory>

#include "../../include/link/dmx_output_sink.h"
#include "test_udp.h"

using namespace archx::dmx::link;
using namespace archx::test;

namespace {
struct Rig {
  UdpReceiver rx;
  archx::DmxOutput output;
  DmxOutputSink sink;
  Rig()
      : output([&] {
          archx::DmxOutputConfig c;
          c.target_ip = "127.0.0.1";
          c.port = rx.port();
          c.frames_per_second = 100.0;
          return c;
        }()),
        sink(output) {
    output.Start();
  }
  ~Rig() { output.Stop(); }
};

UniverseData filled(std::uint8_t v) {
  UniverseData d;
  d.fill(v);
  return d;
}
}  // namespace

TEST(maps_link_universe_to_the_same_artnet_universe) {
  Rig r;
  struct Case { std::uint16_t link; std::uint8_t fill; };
  for (Case c : {Case{0, 0x10}, Case{1, 0x11}, Case{32767, 0x12}}) {   // Min, nächstes, Maximum
    r.sink.setFrame(c.link, filled(c.fill));
    bool ok = r.rx.waitForPacket([&](const ArtDmx& a) { return a.universe == c.link && allEqual(a.data, c.fill); });
    if (!ok) ARCHX_FAIL_AT("kein Art-Net-Paket mit Universum " + std::to_string(c.link) + " und den gesendeten Daten");
  }
  CHECK_EQ(r.sink.rejectedFrames(), std::uint64_t{0});
}

TEST(forwards_all_512_bytes_unchanged) {
  Rig r;
  UniverseData d;
  for (std::size_t i = 0; i < d.size(); ++i) d[i] = static_cast<std::uint8_t>(i * 7 + 1);
  Bytes expected(d.begin(), d.end());
  r.sink.setFrame(3, d);
  CHECK(r.rx.waitForPacket([&](const ArtDmx& a) { return a.universe == 3 && a.data == expected; }));
}

TEST(a_newer_frame_replaces_the_older_one) {
  Rig r;
  r.sink.setFrame(0, filled(0x11));
  CHECK(r.rx.waitForPacket([](const ArtDmx& a) { return allEqual(a.data, 0x11); }));
  r.sink.setFrame(0, filled(0x22));
  CHECK(r.rx.waitForPacket([](const ArtDmx& a) { return allEqual(a.data, 0x22); }));
  sleepMs(30);       // Pakete, die schon unterwegs waren
  r.rx.flush();
  for (auto& a : r.rx.collect(150)) {
    if (!allEqual(a.data, 0x22)) ARCHX_FAIL_AT("nach dem Ersetzen kam noch der alte Rahmen");
  }
}

TEST(universes_are_independent_and_keep_their_own_data) {
  Rig r;
  r.sink.setFrame(0, filled(0xA0));
  r.sink.setFrame(1, filled(0xA1));
  bool saw0 = false, saw1 = false;
  for (auto& a : r.rx.collect(300)) {
    if (a.universe == 0) { saw0 = true; CHECK(allEqual(a.data, 0xA0)); }
    if (a.universe == 1) { saw1 = true; CHECK(allEqual(a.data, 0xA1)); }
  }
  CHECK(saw0);
  CHECK(saw1);
}

TEST(out_of_range_universes_are_dropped_and_counted_without_throwing) {
  Rig r;
  r.sink.setFrame(32768, filled(1));   // Leitung + 1 = 32769 > 32768
  r.sink.setFrame(65535, filled(2));   // 65535 + 1 in uint16_t wäre 0
  CHECK_EQ(r.sink.rejectedFrames(), std::uint64_t{2});
  CHECK_EQ(r.rx.collect(200).size(), std::size_t{0});   // es wurde nie etwas Gültiges gesetzt
}

TEST(valid_frames_after_a_rejected_one_still_work) {
  Rig r;
  r.sink.setFrame(65535, filled(9));
  r.sink.setFrame(2, filled(0x33));
  CHECK(r.rx.waitForPacket([](const ArtDmx& a) { return a.universe == 2 && allEqual(a.data, 0x33); }));
  CHECK_EQ(r.sink.rejectedFrames(), std::uint64_t{1});
}

ARCHX_TEST_MAIN()
