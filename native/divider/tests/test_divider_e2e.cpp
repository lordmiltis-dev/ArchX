// Ende-zu-Ende: Master (TCP) -> Divider -> DmxDividerSubmaster -> DmxOutput -> UDP/Art-Net.
// Master = Peer, Art-Net-Ziel = UdpReceiver, alles auf 127.0.0.1.
#include <memory>

#include "../include/divider/divider.h"
#include "../include/divider/dmx_divider_submaster.h"
#include "divider_test.h"

using namespace archx::divider;
using namespace archx::divtest;

namespace {
DividerConfig dcfg() { DividerConfig c; c.master_port = 0; c.sink_port = 0; return c; }

DmxSinkConfig scfg(std::uint16_t dividerPort, std::uint16_t artnetPort, const std::string& name, std::vector<std::uint16_t> universes, bool all) {
  DmxSinkConfig c;
  c.divider_port = dividerPort;
  c.name = name;
  c.universes = std::move(universes);
  c.all_remaining = all;
  c.output.target_ip = "127.0.0.1";
  c.output.artnet_port = artnetPort;
  c.output.frames_per_second = 50.0;
  return c;
}

std::unique_ptr<DmxDividerSubmaster> startSink(Divider& d, UdpReceiver& rx, const std::string& name, std::vector<std::uint16_t> u, bool all) {
  auto s = std::make_unique<DmxDividerSubmaster>(scfg(d.sink_port(), rx.port(), name, std::move(u), all), testParseDmx, testSerializeHello, testSerializeUpdate);
  s->Start();
  if (!waitFor([&] { return s->connected(); })) ARCHX_FAIL_AT("DMX-Ziel verbindet sich nicht mit dem Divider");
  return s;
}
bool sees(UdpReceiver& rx, std::uint16_t universe, std::uint8_t fill, int ms = 2000) {
  return rx.waitForPacket([&](const ArtDmx& a) { return a.universe == universe && allEqual(a.data, fill); }, ms);
}
bool seesUniverse(const std::vector<ArtDmx>& v, std::uint16_t u) { for (auto& a : v) if (a.universe == u) return true; return false; }
}  // namespace

TEST(a_master_frame_becomes_an_artnet_packet_through_the_divider) {
  Divider d(dcfg(), testParseDmx, testParseSink); d.Start();
  UdpReceiver rx;
  auto s = startSink(d, rx, "dmx-artnet", {}, true);
  Peer m; CHECK(m.connect(d.master_port()));
  CHECK(m.sendAll(dmxMessage(0, 0x42)));
  CHECK(sees(rx, 0, 0x42));
}
TEST(frames_sent_before_the_sink_connects_arrive_when_it_connects) {
  Divider d(dcfg(), testParseDmx, testParseSink); d.Start();
  Peer m; CHECK(m.connect(d.master_port()));
  CHECK(m.sendAll(concat({dmxMessage(0, 0x10), dmxMessage(1, 0x11)})));
  CHECK(waitFor([&] { return d.Stats().router.frames_in == 2; }));
  UdpReceiver rx;
  auto s = startSink(d, rx, "dmx-artnet", {}, true);
  CHECK(sees(rx, 0, 0x10));
  CHECK(sees(rx, 1, 0x11));
}
TEST(the_output_keeps_running_after_the_master_disconnects) {
  Divider d(dcfg(), testParseDmx, testParseSink); d.Start();
  UdpReceiver rx;
  auto s = startSink(d, rx, "dmx-artnet", {}, true);
  { Peer m; CHECK(m.connect(d.master_port())); CHECK(m.sendAll(dmxMessage(0, 0x42))); CHECK(sees(rx, 0, 0x42)); }
  sleepMs(50); rx.flush();
  auto packets = rx.collect(300);
  CHECK(packets.size() >= 5);
  for (auto& a : packets) CHECK(allEqual(a.data, 0x42));
}
TEST(the_output_keeps_running_after_the_divider_stops) {
  auto d = std::make_unique<Divider>(dcfg(), testParseDmx, testParseSink); d->Start();
  UdpReceiver rx;
  auto s = startSink(*d, rx, "dmx-artnet", {}, true);
  { Peer m; CHECK(m.connect(d->master_port())); CHECK(m.sendAll(dmxMessage(0, 0x42))); CHECK(sees(rx, 0, 0x42)); }
  d->Stop();
  CHECK(waitFor([&] { return !s->connected(); }));
  sleepMs(50); rx.flush();
  CHECK(rx.collect(300).size() >= 5);                                  // die Lampen bleiben an
}
TEST(a_restarted_sink_gets_the_current_state_again_without_the_master_doing_anything) {
  Divider d(dcfg(), testParseDmx, testParseSink); d.Start();
  UdpReceiver rx;
  auto s1 = startSink(d, rx, "dmx-artnet", {}, true);
  Peer m; CHECK(m.connect(d.master_port()));
  CHECK(m.sendAll(dmxMessage(2, 0x22)));
  CHECK(sees(rx, 2, 0x22));
  s1.reset();                                                          // DMX-Submaster stürzt ab
  UdpReceiver rx2;
  auto s2 = startSink(d, rx2, "dmx-artnet", {}, true);                 // neuer Prozess, gleicher Name
  CHECK(sees(rx2, 2, 0x22));                                           // Stand kommt aus dem Cache des Dividers
}
TEST(a_divider_restart_is_survived_by_the_sink_which_reconnects) {
  auto d = std::make_unique<Divider>(dcfg(), testParseDmx, testParseSink); d->Start();
  std::uint16_t sinkPort = d->sink_port();
  UdpReceiver rx;
  DmxSinkConfig c = scfg(sinkPort, rx.port(), "dmx-artnet", {}, true);
  DmxDividerSubmaster s(c, testParseDmx, testSerializeHello, testSerializeUpdate);
  s.Start();
  CHECK(waitFor([&] { return s.connected(); }));
  d.reset();                                                           // Divider weg
  CHECK(waitFor([&] { return !s.connected(); }));
  DividerConfig dc = dcfg(); dc.sink_port = sinkPort;
  Divider d2(dc, testParseDmx, testParseSink); d2.Start();             // gleicher Ziel-Port
  CHECK(waitFor([&] { return s.connected(); }, 4000));
  Peer m; CHECK(m.connect(d2.master_port()));
  CHECK(m.sendAll(dmxMessage(0, 0x77)));
  CHECK(sees(rx, 0, 0x77));
}
TEST(two_sinks_split_the_universes_between_them) {
  Divider d(dcfg(), testParseDmx, testParseSink); d.Start();
  UdpReceiver rx0, rx1;
  auto a = startSink(d, rx0, "a", {0}, false);
  auto b = startSink(d, rx1, "b", {1}, false);
  Peer m; CHECK(m.connect(d.master_port()));
  CHECK(m.sendAll(concat({dmxMessage(0, 0xA0), dmxMessage(1, 0xA1)})));
  CHECK(sees(rx0, 0, 0xA0));
  CHECK(sees(rx1, 1, 0xA1));
  CHECK(!seesUniverse(rx0.collect(200), 1));
  CHECK(!seesUniverse(rx1.collect(200), 0));
}
TEST(a_claiming_device_takes_a_universe_away_from_the_network_output_and_gives_it_back) {
  Divider d(dcfg(), testParseDmx, testParseSink); d.Start();
  UdpReceiver rx;
  auto net = startSink(d, rx, "net", {}, true);
  Peer m; CHECK(m.connect(d.master_port()));
  CHECK(m.sendAll(dmxMessage(3, 0x33)));
  CHECK(sees(rx, 3, 0x33));
  auto wing = std::make_unique<Peer>();                                // ein "Wing", das Universum 3 beansprucht
  CHECK(wing->connect(d.sink_port()));
  CHECK(wing->sendAll(framed(testHelloBytes("wing", 1, 3, {3}, false))));
  CHECK(waitFor([&] { return d.SinkCount() == 2; }));
  CHECK(m.sendAll(concat({dmxMessage(3, 0x34), dmxMessage(4, 0x44)})));
  CHECK(sees(rx, 4, 0x44));                                            // Universum 4 geht weiter ans Netzwerk
  bool got34 = false;
  for (auto& g : wing->readFramesUntilQuiet(300)) if (g.universe == 3 && g.first == 0x34) got34 = true;
  CHECK(got34);                                                        // das Wing bekommt Universum 3
  wing.reset();                                                        // Wing abgezogen
  CHECK(sees(rx, 3, 0x34, 3000));                                      // Rückfall: das Netzwerk bekommt den letzten Stand
}
TEST(the_highest_universe_reaches_artnet_unchanged) {
  Divider d(dcfg(), testParseDmx, testParseSink); d.Start();
  UdpReceiver rx;
  auto s = startSink(d, rx, "net", {}, true);
  Peer m; CHECK(m.connect(d.master_port()));
  CHECK(m.sendAll(dmxMessage(32767, 0x7E)));
  CHECK(sees(rx, 32767, 0x7E));
}
TEST(it_also_works_with_the_real_parsers_and_serializers) {
  Divider d(dcfg());                                                   // Standard: Protobuf-Parser
  d.Start();
  UdpReceiver rx;
  DmxDividerSubmaster s(scfg(d.sink_port(), rx.port(), "net", {}, true));
  s.Start();
  CHECK(waitFor([&] { return s.connected(); }));
  Peer m; CHECK(m.connect(d.master_port()));
  CHECK(m.sendAll(concat({dmxMessage(0, 0x42), dmxMessage(5, 0x55)})));
  CHECK(sees(rx, 0, 0x42));
  CHECK(sees(rx, 5, 0x55));
}
TEST(everything_stops_quickly_in_the_right_order) {
  Divider d(dcfg(), testParseDmx, testParseSink); d.Start();
  UdpReceiver rx;
  auto s = startSink(d, rx, "net", {}, true);
  auto t0 = std::chrono::steady_clock::now();
  s->Stop();
  d.Stop();
  CHECK(std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - t0).count() < 1500);
}

ARCHX_TEST_MAIN()
