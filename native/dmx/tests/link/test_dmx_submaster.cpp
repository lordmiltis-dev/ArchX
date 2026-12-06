// Ende-zu-Ende-Tests für DmxSubmaster: TCP-Rahmen vom "Master" -> LinkServer -> DmxOutput -> UDP/Art-Net.
// Der Master wird durch einen TcpClient ersetzt, das Art-Net-Ziel durch einen UdpReceiver (beides auf 127.0.0.1).
#include <memory>

#include "../../include/link/dmx_submaster.h"
#include "test_udp.h"

using namespace archx::dmx::link;
using namespace archx::test;

namespace {
struct Rig {
  UdpReceiver rx;
  SubmasterConfig cfg;
  std::unique_ptr<DmxSubmaster> sm;

  // parser: Standard ist der echte Protobuf-Parser (parseDmxFrame); die meisten Tests nutzen testParse,
  // damit sie unabhängig vom generierten Code laufen.
  explicit Rig(PayloadParser parser = testParse, double fps = 50.0) {
    cfg.link_port = 0;
    cfg.target_ip = "127.0.0.1";
    cfg.artnet_port = rx.port();
    cfg.frames_per_second = fps;
    sm = std::make_unique<DmxSubmaster>(cfg, std::move(parser));
    sm->Start();
  }
  bool sees(std::uint16_t universe, std::uint8_t fill, int ms = 2000) {
    return rx.waitForPacket([&](const ArtDmx& a) { return a.universe == universe && allEqual(a.data, fill); }, ms);
  }
};
}  // namespace

TEST(start_and_stop_are_quick_and_idempotent) {
  Rig r;
  CHECK(r.sm->link_port() != 0);
  auto t0 = std::chrono::steady_clock::now();
  r.sm->Stop();
  r.sm->Stop();
  auto ms = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - t0).count();
  CHECK(ms < 1000);
}

TEST(start_twice_throws) {
  Rig r;
  CHECK_THROWS(r.sm->Start(), std::logic_error);
}

TEST(stop_and_destructor_without_start_are_safe) {
  SubmasterConfig cfg;
  cfg.link_port = 0;
  DmxSubmaster a(cfg, testParse);
  a.Stop();
  { DmxSubmaster b(cfg, testParse); }
  CHECK(true);
}

TEST(start_on_a_busy_link_port_throws_and_leaves_nothing_running) {
  Rig first;
  UdpReceiver rx2;
  SubmasterConfig cfg;
  cfg.link_port = first.sm->link_port();          // schon belegt
  cfg.artnet_port = rx2.port();
  DmxSubmaster second(cfg, testParse);
  CHECK_THROWS(second.Start(), std::runtime_error);
  second.Stop();                                   // trotzdem harmlos
  CHECK_EQ(second.PacketsSent(), std::uint64_t{0});
  CHECK_EQ(rx2.collect(150).size(), std::size_t{0});
  // Ein Start mit freiem Port ist danach möglich (started_ blieb false):
  // (hier nur geprüft, dass es nicht hängt oder wirft)
}

TEST(a_link_frame_becomes_an_artnet_packet) {
  Rig r;
  TcpClient c;
  CHECK(c.connect(r.sm->link_port()));
  CHECK(c.sendAll(wireMessage(0, 0x42)));
  CHECK(r.sees(0, 0x42));
}

TEST(frames_are_repeated_at_the_configured_rate) {
  Rig r(testParse, 44.0);
  TcpClient c;
  CHECK(c.connect(r.sm->link_port()));
  CHECK(c.sendAll(wireMessage(0, 0x42)));
  CHECK(r.sees(0, 0x42));
  r.rx.flush();
  auto n = r.rx.collect(500).size();
  if (n < 10 || n > 40) ARCHX_FAIL_AT("in 500 ms kamen " + std::to_string(n) + " Pakete (erwartet etwa 22 bei 44 Hz)");
}

TEST(output_continues_after_the_master_disconnects) {
  Rig r;
  {
    TcpClient c;
    CHECK(c.connect(r.sm->link_port()));
    CHECK(c.sendAll(wireMessage(0, 0x42)));
    CHECK(r.sees(0, 0x42));
  }                                                // Master weg
  sleepMs(50);
  r.rx.flush();
  auto packets = r.rx.collect(300);
  CHECK(packets.size() >= 5);                      // die Lampen bleiben an
  for (auto& a : packets) CHECK(allEqual(a.data, 0x42));
}

TEST(a_newer_frame_replaces_the_older_one) {
  Rig r;
  TcpClient c;
  CHECK(c.connect(r.sm->link_port()));
  CHECK(c.sendAll(wireMessage(0, 0x11)));
  CHECK(r.sees(0, 0x11));
  CHECK(c.sendAll(wireMessage(0, 0x22)));
  CHECK(r.sees(0, 0x22));
  sleepMs(50);
  r.rx.flush();
  for (auto& a : r.rx.collect(150)) CHECK(allEqual(a.data, 0x22));
}

TEST(two_universes_each_keep_their_own_data) {
  Rig r;
  TcpClient c;
  CHECK(c.connect(r.sm->link_port()));
  CHECK(c.sendAll(concat({wireMessage(0, 0xA0), wireMessage(1, 0xA1)})));
  CHECK(r.sees(0, 0xA0));
  CHECK(r.sees(1, 0xA1));
}

TEST(the_maximum_link_universe_reaches_artnet) {
  Rig r;
  TcpClient c;
  CHECK(c.connect(r.sm->link_port()));
  CHECK(c.sendAll(wireMessage(32767, 0x7E)));
  CHECK(r.sees(32767, 0x7E));
}

TEST(invalid_content_is_skipped_and_valid_frames_still_work) {
  Rig r;
  TcpClient c;
  CHECK(c.connect(r.sm->link_port()));
  CHECK(c.sendAll(concat({wireMessage(0, 1, 100),            // falsche Größe
                          framed(Bytes{0xFF}),               // kein gültiger Inhalt
                          wireMessage(32768, 2),             // Universum zu groß (Session lehnt ab)
                          wireMessage(5, 0x55)})));
  CHECK(r.sees(5, 0x55));
  for (auto& a : r.rx.collect(150)) CHECK(a.universe == 5);   // nichts anderes wurde je ausgegeben
  CHECK(!c.waitForClose(200));                                // Verbindung ist noch offen
}

TEST(a_protocol_error_closes_only_that_connection_and_the_output_continues) {
  Rig r;
  TcpClient bad;
  CHECK(bad.connect(r.sm->link_port()));
  CHECK(bad.sendAll(wireMessage(0, 0x42)));
  CHECK(r.sees(0, 0x42));
  CHECK(bad.sendAll(Bytes{0, 0, 0, 0}));                      // Länge 0
  CHECK(bad.waitForClose());
  r.rx.flush();
  CHECK(r.rx.collect(200).size() >= 3);                       // Ausgabe läuft weiter
  TcpClient good;
  CHECK(good.connect(r.sm->link_port()));
  CHECK(good.sendAll(wireMessage(1, 0x66)));
  CHECK(r.sees(1, 0x66));
}

TEST(a_new_master_connection_takes_over) {
  Rig r;
  TcpClient a, b;
  CHECK(a.connect(r.sm->link_port()));
  CHECK(a.sendAll(wireMessage(0, 0x01)));
  CHECK(r.sees(0, 0x01));
  CHECK(b.connect(r.sm->link_port()));
  CHECK(a.waitForClose());
  CHECK(b.sendAll(wireMessage(0, 0x02)));
  CHECK(r.sees(0, 0x02));
}

TEST(stop_returns_quickly_closes_the_master_and_silences_the_output) {
  Rig r;
  TcpClient c;
  CHECK(c.connect(r.sm->link_port()));
  CHECK(c.sendAll(wireMessage(0, 0x42)));
  CHECK(r.sees(0, 0x42));
  auto t0 = std::chrono::steady_clock::now();
  r.sm->Stop();
  auto ms = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - t0).count();
  CHECK(ms < 1000);
  CHECK(c.waitForClose(500));
  sleepMs(50);
  r.rx.flush();
  CHECK_EQ(r.rx.collect(200).size(), std::size_t{0});         // nach dem Stoppen kommt nichts mehr
}

TEST(golden_proto_vectors_reach_artnet_with_the_real_parser) {
  Rig r(parseDmxFrame);                                       // echter Protobuf-Parser
  TcpClient c;
  CHECK(c.connect(r.sm->link_port()));
  Bytes all;
  for (auto& v : vectors().protos) {
    Bytes m = framed(v.wire);
    all.insert(all.end(), m.begin(), m.end());
  }
  CHECK(c.sendAll(all));
  for (auto& v : vectors().protos) {
    if (!r.sees(static_cast<std::uint16_t>(v.universe), v.fill))
      ARCHX_FAIL_AT("Vektor " + v.name + " kam nicht als Art-Net-Universum " + std::to_string(v.universe) + " an");
  }
}

ARCHX_TEST_MAIN()
