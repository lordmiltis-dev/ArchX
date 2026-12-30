// Tests für DividerClient gegen einen Test-Server, der den Divider nachspielt (echte Sockets, Test-Serialisierung statt Protobuf).
#include <map>
#include <memory>

#include "../include/divider/divider_client.h"
#include "divider_test.h"

using namespace archx::divider;
using namespace archx::divtest;
using archx::dmx::link::FrameSink;
using archx::dmx::link::UniverseData;

namespace {
class RecordingSink : public FrameSink {
 public:
  void setFrame(std::uint16_t u, const UniverseData& d) override { std::lock_guard<std::mutex> lk(m); last[u] = d[0]; ++count; }
  bool has(std::uint16_t u, std::uint8_t fill) { std::lock_guard<std::mutex> lk(m); auto it = last.find(u); return it != last.end() && it->second == fill; }
  int total() { std::lock_guard<std::mutex> lk(m); return count; }
  std::mutex m; std::map<std::uint16_t, std::uint8_t> last; int count = 0;
};

DividerClientConfig cfg(std::uint16_t port, int delayMs = 50) {
  DividerClientConfig c;
  c.port = port;
  c.name = "n1";
  c.type = SinkType::kArtNet;
  c.universes = {1, 2};
  c.all_remaining = false;
  c.reconnect_delay_ms = delayMs;
  return c;
}

struct Rig {
  RecordingSink sink;
  DividerClient client;
  explicit Rig(DividerClientConfig c) : client(std::move(c), sink, testParseDmx, testSerializeHello, testSerializeUpdate) {}
};

// Liest ein Hello vom Client (erste Nachricht nach dem Verbinden).
SinkHello readHello(Peer& p) {
  Bytes payload = p.readFrame(2000);
  if (payload.empty()) ARCHX_FAIL_AT("kein Hello angekommen");
  auto m = testParseSink(payload.data(), payload.size());
  if (!m || !std::holds_alternative<SinkHello>(*m)) ARCHX_FAIL_AT("erste Nachricht ist kein Hello");
  return std::get<SinkHello>(*m);
}

// Nimmt eine Verbindung an und gibt sie als Peer zurück.
std::unique_ptr<Peer> accept(TestServer& s, int timeoutMs = 3000) {
  int fd = s.accept(timeoutMs);
  if (fd < 0) ARCHX_FAIL_AT("der Client hat sich nicht verbunden");
  auto p = std::make_unique<Peer>();
  p->adopt(fd);
  return p;
}
}  // namespace

TEST(the_first_message_is_a_hello_with_the_configured_subscription) {
  TestServer srv;
  Rig r(cfg(srv.port()));
  r.client.Start();
  auto p = accept(srv);
  SinkHello h = readHello(*p);
  CHECK_EQ(h.protocol_version, kProtocolVersion);
  CHECK_EQ(h.name, std::string("n1"));
  CHECK(h.type == SinkType::kArtNet);
  CHECK((h.universes == std::vector<std::uint32_t>{1, 2}));
  CHECK(!h.all_remaining);
}
TEST(exactly_one_hello_is_sent_per_connection_and_nothing_unsolicited_after_it) {
  TestServer srv;
  Rig r(cfg(srv.port()));
  r.client.Start();
  auto p = accept(srv);
  readHello(*p);
  CHECK(p->recvExact(1, 300).empty());
  CHECK(waitFor([&] { return r.client.connected(); }));
  CHECK_EQ(r.client.connections(), std::uint64_t{1});
}
TEST(frames_from_the_server_reach_the_sink) {
  TestServer srv;
  Rig r(cfg(srv.port()));
  r.client.Start();
  auto p = accept(srv);
  readHello(*p);
  CHECK(p->sendAll(concat({dmxMessage(1, 0x11), dmxMessage(2, 0x22)})));
  CHECK(waitFor([&] { return r.sink.has(1, 0x11) && r.sink.has(2, 0x22); }));
}
TEST(frames_sent_byte_by_byte_are_reassembled) {
  TestServer srv;
  Rig r(cfg(srv.port()));
  r.client.Start();
  auto p = accept(srv);
  readHello(*p);
  CHECK(p->sendBytewise(dmxMessage(3, 0x33)));
  CHECK(waitFor([&] { return r.sink.has(3, 0x33); }));
}
TEST(invalid_frames_are_skipped_and_the_connection_stays_up) {
  TestServer srv;
  Rig r(cfg(srv.port()));
  r.client.Start();
  auto p = accept(srv);
  readHello(*p);
  CHECK(p->sendAll(concat({framed(dmxWire(1, Bytes(100, 1))), framed(Bytes{0xFF}), dmxMessage(32768, 2), dmxMessage(4, 0x44)})));
  CHECK(waitFor([&] { return r.sink.has(4, 0x44); }));
  CHECK(r.client.connected());
  CHECK_EQ(r.sink.total(), 1);
  CHECK_EQ(r.client.connections(), std::uint64_t{1});
}
TEST(a_framing_error_makes_the_client_reconnect_and_announce_itself_again) {
  TestServer srv;
  Rig r(cfg(srv.port()));
  r.client.Start();
  auto first = accept(srv);
  readHello(*first);
  CHECK(first->sendAll(Bytes{0, 0, 0, 0}));                        // Länge 0
  CHECK(first->waitForClose());
  auto second = accept(srv);
  SinkHello h = readHello(*second);
  CHECK_EQ(h.name, std::string("n1"));
  CHECK(waitFor([&] { return r.client.connections() == 2; }));
}
TEST(when_the_server_closes_the_client_reconnects_after_the_delay) {
  TestServer srv;
  Rig r(cfg(srv.port(), 150));
  r.client.Start();
  auto first = accept(srv);
  readHello(*first);
  CHECK(waitFor([&] { return r.client.connected(); }));
  auto t0 = std::chrono::steady_clock::now();
  first.reset();                                                   // Divider "stürzt ab"
  CHECK(waitFor([&] { return !r.client.connected(); }));
  auto second = accept(srv);
  auto ms = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - t0).count();
  CHECK(ms >= 120);                                                // die Pause wird eingehalten (kein Busy-Loop)
  readHello(*second);
  CHECK(waitFor([&] { return r.client.connected() && r.client.connections() == 2; }));
}
TEST(the_pause_prevents_a_busy_loop_when_the_server_closes_every_connection_at_once) {
  TestServer srv;
  Rig r(cfg(srv.port(), 200));
  r.client.Start();
  int accepts = 0;
  auto end = std::chrono::steady_clock::now() + std::chrono::milliseconds(1000);
  while (std::chrono::steady_clock::now() < end) {
    int fd = srv.accept(50);
    if (fd >= 0) { ++accepts; ::close(fd); }
  }
  CHECK(accepts >= 2 && accepts <= 10);                            // etwa 5 bei 200 ms Pause
}
TEST(the_client_keeps_trying_until_the_server_appears) {
  std::uint16_t port;
  { TestServer tmp; port = tmp.port(); }                           // Port wieder frei, niemand lauscht
  RecordingSink sink;
  DividerClient client(cfg(port, 50), sink, testParseDmx, testSerializeHello, testSerializeUpdate);
  client.Start();
  sleepMs(200);
  CHECK(!client.connected());
  TestServer srv(port);
  auto p = accept(srv);
  readHello(*p);
  CHECK(waitFor([&] { return client.connected(); }));
}
TEST(update_subscription_sends_an_update_when_connected) {
  TestServer srv;
  Rig r(cfg(srv.port()));
  r.client.Start();
  auto p = accept(srv);
  readHello(*p);
  CHECK(waitFor([&] { return r.client.connected(); }));
  r.client.UpdateSubscription({7, 8}, true);
  Bytes payload = p->readFrame(2000);
  CHECK(!payload.empty());
  auto m = testParseSink(payload.data(), payload.size());
  CHECK(m.has_value() && std::holds_alternative<SinkUpdate>(*m));
  CHECK((std::get<SinkUpdate>(*m).universes == std::vector<std::uint32_t>{7, 8}));
  CHECK(std::get<SinkUpdate>(*m).all_remaining);
}
TEST(a_subscription_changed_while_disconnected_is_used_in_the_next_hello) {
  TestServer srv;
  Rig r(cfg(srv.port(), 150));
  r.client.Start();
  auto first = accept(srv);
  readHello(*first);
  first.reset();
  CHECK(waitFor([&] { return !r.client.connected(); }));
  r.client.UpdateSubscription({9}, true);                          // getrennt: nichts zu senden, nur merken
  auto second = accept(srv);
  SinkHello h = readHello(*second);
  CHECK((h.universes == std::vector<std::uint32_t>{9}));
  CHECK(h.all_remaining);
}
TEST(an_update_before_the_first_connect_changes_the_first_hello) {
  TestServer srv;
  Rig r(cfg(srv.port()));
  r.client.UpdateSubscription({4}, false);
  r.client.Start();
  auto p = accept(srv);
  CHECK((readHello(*p).universes == std::vector<std::uint32_t>{4}));
}
TEST(the_sink_keeps_its_last_frames_when_the_connection_drops) {
  TestServer srv;
  Rig r(cfg(srv.port()));
  r.client.Start();
  auto first = accept(srv);
  readHello(*first);
  CHECK(first->sendAll(dmxMessage(1, 0x11)));
  CHECK(waitFor([&] { return r.sink.has(1, 0x11); }));
  first.reset();
  CHECK(waitFor([&] { return !r.client.connected(); }));
  CHECK(r.sink.has(1, 0x11));                                      // der Client räumt nichts weg
  auto second = accept(srv);
  readHello(*second);
  CHECK(second->sendAll(dmxMessage(1, 0x12)));
  CHECK(waitFor([&] { return r.sink.has(1, 0x12); }));
}
TEST(connected_follows_the_connection) {
  TestServer srv;
  Rig r(cfg(srv.port()));
  CHECK(!r.client.connected());
  CHECK_EQ(r.client.connections(), std::uint64_t{0});
  r.client.Start();
  auto p = accept(srv);
  CHECK(waitFor([&] { return r.client.connected(); }));
  p.reset();
  CHECK(waitFor([&] { return !r.client.connected(); }));
}
TEST(start_twice_throws_and_stop_without_start_is_safe) {
  TestServer srv;
  Rig r(cfg(srv.port()));
  r.client.Stop();
  r.client.Start();
  CHECK_THROWS(r.client.Start(), std::logic_error);
}
TEST(stop_is_quick_while_connected_while_connecting_and_while_waiting) {
  {
    TestServer srv;
    Rig r(cfg(srv.port()));
    r.client.Start();
    auto p = accept(srv);
    readHello(*p);
    auto t0 = std::chrono::steady_clock::now();
    r.client.Stop();
    r.client.Stop();
    CHECK(std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - t0).count() < 1000);
    CHECK(p->waitForClose(500));                                   // der Socket wurde geschlossen
  }
  {
    std::uint16_t port;
    { TestServer tmp; port = tmp.port(); }
    Rig r(cfg(port, 5000));                                        // lange Pause: Stop() muss sie abbrechen
    r.client.Start();
    sleepMs(150);
    auto t0 = std::chrono::steady_clock::now();
    r.client.Stop();
    CHECK(std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - t0).count() < 1000);
  }
}
TEST(destructor_stops_the_thread) {
  TestServer srv;
  {
    RecordingSink sink;
    DividerClient c(cfg(srv.port()), sink, testParseDmx, testSerializeHello, testSerializeUpdate);
    c.Start();
    auto p = accept(srv);
    readHello(*p);
  }
  CHECK(true);
}

ARCHX_TEST_MAIN()
