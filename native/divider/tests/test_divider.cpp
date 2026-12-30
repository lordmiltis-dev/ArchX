// Integrationstests für den Divider mit echten Sockets auf 127.0.0.1: ein "Master" (Peer) und mehrere "Ziele" (Peers).
// Geprüft werden Routing, Anmeldung, Fehlerfälle und Isolation der Ziele voneinander. Test-Parser statt Protobuf.
#include <atomic>
#include <memory>
#include <thread>

#include "../include/divider/divider.h"
#include "divider_test.h"

using namespace archx::divider;
using namespace archx::divtest;

namespace {
DividerConfig config(int helloTimeoutMs = 5000) {
  DividerConfig c;
  c.master_port = 0;
  c.sink_port = 0;
  c.hello_timeout_ms = helloTimeoutMs;
  return c;
}
Bytes helloMsg(const std::string& name, const std::vector<std::uint32_t>& u, bool all = false, std::uint32_t type = 1, std::uint32_t ver = 1) {
  return framed(testHelloBytes(name, ver, type, u, all));
}

struct Rig {
  Divider d;
  explicit Rig(int helloTimeoutMs = 5000) : d(config(helloTimeoutMs), testParseDmx, testParseSink) { d.Start(); }

  // Verbindet ein Ziel und wartet, bis es angemeldet ist.
  std::unique_ptr<Peer> sink(const std::string& name, const std::vector<std::uint32_t>& u, bool all = false) {
    auto p = std::make_unique<Peer>();
    if (!p->connect(d.sink_port())) ARCHX_FAIL_AT("Ziel kann sich nicht verbinden");
    if (!p->sendAll(helloMsg(name, u, all))) ARCHX_FAIL_AT("Hello nicht gesendet");
    if (!waitFor([&] { auto n = d.SinkNames(); return std::find(n.begin(), n.end(), name) != n.end(); })) ARCHX_FAIL_AT("Ziel " + name + " wurde nicht angemeldet");
    return p;
  }
  std::unique_ptr<Peer> master() {
    auto p = std::make_unique<Peer>();
    if (!p->connect(d.master_port())) ARCHX_FAIL_AT("Master kann sich nicht verbinden");
    return p;
  }
};

bool onlyUniverses(const std::vector<Peer::Got>& got, std::initializer_list<std::uint32_t> allowed) {
  for (auto& g : got) { bool ok = false; for (auto a : allowed) ok = ok || g.universe == a; if (!ok) return false; }
  return true;
}
bool hasFrame(const std::vector<Peer::Got>& got, std::uint32_t universe, std::uint8_t fill) {
  for (auto& g : got) if (g.universe == universe && g.first == fill && g.size == 512 && g.uniform) return true;
  return false;
}
}  // namespace

// ------------------------------------------------------------------ Start und Stopp
TEST(start_picks_two_distinct_ports_and_stop_is_idempotent) {
  Rig r;
  CHECK(r.d.master_port() != 0);
  CHECK(r.d.sink_port() != 0);
  CHECK(r.d.master_port() != r.d.sink_port());
  r.d.Stop();
  r.d.Stop();
}
TEST(start_twice_throws) {
  Rig r;
  CHECK_THROWS(r.d.Start(), std::logic_error);
}
TEST(stop_and_destructor_without_start_are_safe) {
  Divider a(config(), testParseDmx, testParseSink);
  a.Stop();
  { Divider b(config(), testParseDmx, testParseSink); }
  CHECK(true);
}
TEST(a_busy_sink_port_or_master_port_throws_and_leaves_nothing_running) {
  Rig first;
  DividerConfig c1 = config(); c1.sink_port = first.d.sink_port();
  Divider d1(c1, testParseDmx, testParseSink);
  CHECK_THROWS(d1.Start(), std::runtime_error);
  d1.Stop();
  DividerConfig c2 = config(); c2.master_port = first.d.master_port();
  Divider d2(c2, testParseDmx, testParseSink);
  CHECK_THROWS(d2.Start(), std::runtime_error);
  Peer p;
  CHECK(!p.connect(d2.sink_port()));          // der schon gestartete Ziel-Server wurde wieder gestoppt
  d2.Stop();
}
TEST(listens_on_loopback_only) {
  // Linux-spezifisch (/proc); andernfalls übersprungen.
  std::ifstream tcp("/proc/net/tcp");
  if (!tcp) return;
  Rig r;
  char a[8], b[8];
  std::snprintf(a, sizeof a, "%04X", r.d.master_port());
  std::snprintf(b, sizeof b, "%04X", r.d.sink_port());
  bool loopM = false, loopS = false, anyM = false, anyS = false;
  std::string line;
  while (std::getline(tcp, line)) {
    if (line.find(" 0A ") == std::string::npos) continue;
    if (line.find(std::string("0100007F:") + a) != std::string::npos) loopM = true;
    if (line.find(std::string("0100007F:") + b) != std::string::npos) loopS = true;
    if (line.find(std::string("00000000:") + a) != std::string::npos) anyM = true;
    if (line.find(std::string("00000000:") + b) != std::string::npos) anyS = true;
  }
  CHECK(loopM && loopS);
  CHECK(!anyM && !anyS);
}

// ------------------------------------------------------------------ Routing
TEST(a_master_frame_reaches_a_subscribed_sink) {
  Rig r;
  auto s = r.sink("dmx", {0});
  auto m = r.master();
  CHECK(m->sendAll(dmxMessage(0, 0x42)));
  auto got = s->readFramesUntilQuiet(300);
  CHECK(hasFrame(got, 0, 0x42));
}
TEST(universes_a_sink_did_not_ask_for_never_arrive) {
  Rig r;
  auto s = r.sink("dmx", {0});
  auto m = r.master();
  CHECK(m->sendAll(concat({dmxMessage(1, 0x11), dmxMessage(0, 0x22), dmxMessage(2, 0x33)})));
  auto got = s->readFramesUntilQuiet(300);
  CHECK(onlyUniverses(got, {0}));
  CHECK(hasFrame(got, 0, 0x22));
}
TEST(two_sinks_with_the_same_universe_both_get_it) {
  Rig r;
  auto a = r.sink("a", {5});
  auto b = r.sink("b", {5});
  auto m = r.master();
  CHECK(m->sendAll(dmxMessage(5, 0x55)));
  CHECK(hasFrame(a->readFramesUntilQuiet(300), 5, 0x55));
  CHECK(hasFrame(b->readFramesUntilQuiet(300), 5, 0x55));
}
TEST(an_all_remaining_sink_gets_only_what_nobody_claimed) {
  Rig r;
  auto wing = r.sink("wing", {3});
  auto net = r.sink("net", {}, true);
  auto m = r.master();
  CHECK(m->sendAll(concat({dmxMessage(3, 0x33), dmxMessage(4, 0x44)})));
  auto gw = wing->readFramesUntilQuiet(300);
  auto gn = net->readFramesUntilQuiet(300);
  CHECK(onlyUniverses(gw, {3}) && hasFrame(gw, 3, 0x33));
  CHECK(onlyUniverses(gn, {4}) && hasFrame(gn, 4, 0x44));
}
TEST(a_sink_that_registers_later_gets_the_cached_state) {
  Rig r;
  auto m = r.master();
  CHECK(m->sendAll(concat({dmxMessage(1, 0x11), dmxMessage(2, 0x22), dmxMessage(1, 0x12)})));
  CHECK(waitFor([&] { return r.d.Stats().router.frames_in == 3; }));
  auto s = r.sink("late", {1, 2});
  auto got = s->readFramesUntilQuiet(300);
  CHECK(hasFrame(got, 1, 0x12));              // der NEUESTE Stand von Universum 1
  CHECK(hasFrame(got, 2, 0x22));
}
TEST(a_vanishing_claiming_sink_hands_its_universe_to_all_remaining_sinks) {
  Rig r;
  auto wing = r.sink("wing", {3});
  auto net = r.sink("net", {}, true);
  auto m = r.master();
  CHECK(m->sendAll(dmxMessage(3, 0x33)));
  CHECK(hasFrame(wing->readFramesUntilQuiet(300), 3, 0x33));
  CHECK(net->readFramesUntilQuiet(200).empty());
  wing.reset();                                                // Wing wird abgezogen
  CHECK(hasFrame(net->readFramesUntilQuiet(1500), 3, 0x33));   // Rückfall mit dem letzten Stand
  CHECK(waitFor([&] { return r.d.SinkCount() == 1; }));
}
TEST(a_sink_update_changes_what_it_receives) {
  Rig r;
  auto s = r.sink("dmx", {1});
  auto m = r.master();
  CHECK(m->sendAll(dmxMessage(2, 0x22)));
  CHECK(s->readFramesUntilQuiet(200).empty());
  CHECK(s->sendAll(framed(testUpdateBytes({2}, false))));
  auto got = s->readFramesUntilQuiet(500);                      // der Cache-Stand von 2 kommt nach dem Update
  CHECK(hasFrame(got, 2, 0x22));
  CHECK(m->sendAll(concat({dmxMessage(1, 0x11), dmxMessage(2, 0x23)})));
  got = s->readFramesUntilQuiet(300);
  CHECK(onlyUniverses(got, {2}) && hasFrame(got, 2, 0x23));
}
TEST(all_remaining_can_be_switched_on_with_an_update) {
  Rig r;
  auto s = r.sink("dmx", {1});
  auto m = r.master();
  CHECK(s->sendAll(framed(testUpdateBytes({1}, true))));
  sleepMs(50);
  CHECK(m->sendAll(dmxMessage(9, 0x09)));
  CHECK(hasFrame(s->readFramesUntilQuiet(400), 9, 0x09));
}
TEST(frames_for_one_universe_arrive_in_order_and_the_last_one_is_the_newest) {
  Rig r;
  auto s = r.sink("dmx", {0});
  auto m = r.master();
  Bytes burst;
  for (int i = 1; i <= 200; ++i) { Bytes f = dmxMessage(0, static_cast<std::uint8_t>(i)); burst.insert(burst.end(), f.begin(), f.end()); }
  CHECK(m->sendAll(burst));
  auto got = s->readFramesUntilQuiet(400);
  CHECK(!got.empty());
  CHECK_EQ(got.back().first, std::uint8_t{200});              // am Ende der aktuelle Stand (Zwischenstände dürfen fehlen)
  for (std::size_t i = 1; i < got.size(); ++i) CHECK(got[i].first > got[i - 1].first);   // nie rückwärts
}
TEST(a_new_master_connection_takes_over) {
  Rig r;
  auto s = r.sink("dmx", {0});
  auto m1 = r.master();
  CHECK(m1->sendAll(dmxMessage(0, 0x01)));
  CHECK(hasFrame(s->readFramesUntilQuiet(300), 0, 0x01));
  auto m2 = r.master();
  CHECK(m1->waitForClose());
  CHECK(m2->sendAll(dmxMessage(0, 0x02)));
  CHECK(hasFrame(s->readFramesUntilQuiet(300), 0, 0x02));
}
TEST(invalid_master_content_is_skipped_and_valid_frames_still_arrive) {
  Rig r;
  auto s = r.sink("dmx", {0});
  auto m = r.master();
  CHECK(m->sendAll(concat({framed(dmxWire(0, Bytes(100, 1))), framed(Bytes{0xFF}), dmxMessage(32768, 2), dmxMessage(0, 0x77)})));
  auto got = s->readFramesUntilQuiet(300);
  CHECK(onlyUniverses(got, {0}) && hasFrame(got, 0, 0x77));
}

// ------------------------------------------------------------------ Anmeldung
TEST(the_same_name_replaces_the_old_connection) {
  Rig r;
  auto first = r.sink("dmx", {0});
  auto m = r.master();
  CHECK(m->sendAll(dmxMessage(0, 0x10)));
  CHECK(hasFrame(first->readFramesUntilQuiet(300), 0, 0x10));
  auto second = std::make_unique<Peer>();
  CHECK(second->connect(r.d.sink_port()));
  CHECK(second->sendAll(helloMsg("dmx", {0})));
  CHECK(first->waitForClose());                                 // die alte Verbindung wurde geschlossen
  CHECK(hasFrame(second->readFramesUntilQuiet(500), 0, 0x10));  // der Neue bekommt den Stand
  CHECK_EQ(r.d.SinkCount(), std::size_t{1});
  CHECK_EQ(r.d.Stats().sinks.sinks_replaced, std::uint64_t{1});
  CHECK(m->sendAll(dmxMessage(0, 0x11)));
  CHECK(hasFrame(second->readFramesUntilQuiet(300), 0, 0x11));
}
TEST(bad_hellos_close_the_connection_and_are_counted_but_the_divider_keeps_working) {
  Rig r;
  struct Case { const char* what; Bytes payload; };
  std::vector<Case> cases = {
      {"falsche Version", testHelloBytes("x", 2, 1, {0}, false)},
      {"Version 0", testHelloBytes("x", 0, 1, {0}, false)},
      {"leerer Name", testHelloBytes("", 1, 1, {0}, false)},
      {"Name zu lang", testHelloBytes(std::string(65, 'n'), 1, 1, {0}, false)},
      {"Typ fehlt", testHelloBytes("x", 1, 0, {0}, false)},
      {"Universum zu groß", testHelloBytes("x", 1, 1, {40000}, false)},
      {"erste Nachricht ist ein Update", testUpdateBytes({1}, false)},
      {"unlesbar", Bytes{0xFF, 0xFF, 0xFF}},
  };
  std::uint64_t expected = 0;
  for (auto& c : cases) {
    Peer p;
    CHECK(p.connect(r.d.sink_port()));
    CHECK(p.sendAll(framed(c.payload)));
    if (!p.waitForClose()) ARCHX_FAIL_AT(std::string("Verbindung blieb offen: ") + c.what);
    ++expected;
    if (!waitFor([&] { return r.d.Stats().sinks.hellos_rejected == expected; })) ARCHX_FAIL_AT(std::string("nicht gezählt: ") + c.what);
  }
  CHECK_EQ(r.d.SinkCount(), std::size_t{0});
  auto s = r.sink("ok", {0});                                   // danach geht alles normal
  auto m = r.master();
  CHECK(m->sendAll(dmxMessage(0, 0x42)));
  CHECK(hasFrame(s->readFramesUntilQuiet(300), 0, 0x42));
}
TEST(a_connection_without_a_hello_is_closed_after_the_timeout) {
  Rig r(250);
  Peer p;
  CHECK(p.connect(r.d.sink_port()));
  CHECK(p.waitForClose(2000));
  CHECK(waitFor([&] { return r.d.Stats().sinks.hellos_rejected == 1; }));
}
TEST(a_framing_error_before_the_hello_closes_the_connection) {
  Rig r;
  Peer p;
  CHECK(p.connect(r.d.sink_port()));
  CHECK(p.sendAll(Bytes{0, 0, 0, 0}));                           // Länge 0
  CHECK(p.waitForClose());
  CHECK(waitFor([&] { return r.d.Stats().sinks.hellos_rejected == 1; }));
}
TEST(violations_after_the_hello_close_the_connection_and_unregister_the_sink) {
  Rig r;
  struct Case { const char* what; Bytes bytes; };
  std::vector<Case> cases = {
      {"zweites Hello", framed(testHelloBytes("again", 1, 1, {0}, false))},
      {"unlesbar", framed(Bytes{0xFF, 0xFF})},
      {"Update mit ungültigem Universum", framed(testUpdateBytes({40000}, false))},
      {"Länge 0", Bytes{0, 0, 0, 0}},
      {"riesige Länge", Bytes{0xFF, 0xFF, 0xFF, 0x7F}},
  };
  std::uint64_t expected = 0;
  for (auto& c : cases) {
    auto s = r.sink("victim", {0});
    CHECK(s->sendAll(c.bytes));
    if (!s->waitForClose()) ARCHX_FAIL_AT(std::string("Verbindung blieb offen: ") + c.what);
    ++expected;
    if (!waitFor([&] { return r.d.Stats().sinks.protocol_violations == expected && r.d.SinkCount() == 0; })) ARCHX_FAIL_AT(std::string("nicht verbucht: ") + c.what);
  }
}
TEST(a_hello_sent_in_pieces_still_registers) {
  Rig r;
  Peer p;
  CHECK(p.connect(r.d.sink_port()));
  CHECK(p.sendBytewise(helloMsg("slow", {0})));
  CHECK(waitFor([&] { return r.d.SinkCount() == 1; }));
}
TEST(names_and_counts_follow_the_connections) {
  Rig r;
  auto a = r.sink("b-sink", {0});
  auto b = r.sink("a-sink", {1});
  CHECK_EQ(r.d.SinkCount(), std::size_t{2});
  CHECK((r.d.SinkNames() == std::vector<std::string>{"a-sink", "b-sink"}));
  CHECK_EQ(r.d.Stats().sinks.sinks_active, std::size_t{2});
  a.reset();
  CHECK(waitFor([&] { return r.d.SinkCount() == 1; }));
  CHECK((r.d.SinkNames() == std::vector<std::string>{"a-sink"}));
  CHECK(waitFor([&] { return r.d.Stats().sinks.sinks_active == 1; }));
}

// ------------------------------------------------------------------ Isolation und Stopp
TEST(a_sink_that_never_reads_does_not_stall_the_master_or_the_other_sinks) {
  Rig r;
  auto dead = r.sink("dead", {0});                              // liest nie
  auto live = r.sink("live", {0});
  std::atomic<int> lastFill{-1};
  std::atomic<bool> done{false};
  std::thread reader([&] {
    while (!done) { auto got = live->readFramesUntilQuiet(100); if (!got.empty()) lastFill = got.back().first; }
  });
  auto m = r.master();
  auto t0 = std::chrono::steady_clock::now();
  Bytes burst;
  for (int i = 0; i < 4000; ++i) { Bytes f = dmxMessage(0, static_cast<std::uint8_t>(i % 250 + 1)); burst.insert(burst.end(), f.begin(), f.end()); }
  CHECK(m->sendAll(burst));
  CHECK(m->sendAll(dmxMessage(0, 0xEE)));
  auto ms = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - t0).count();
  CHECK(ms < 5000);                                             // der Master wurde nicht aufgehalten
  CHECK(waitFor([&] { return lastFill == 0xEE; }, 3000));       // das lebende Ziel hat den neuesten Stand
  done = true;
  reader.join();
  CHECK_EQ(r.d.SinkCount(), std::size_t{2});                    // das tote Ziel ist noch angemeldet (nur langsam)
}
TEST(stop_returns_quickly_and_closes_every_connection) {
  Rig r;
  auto s1 = r.sink("a", {0});
  auto s2 = r.sink("b", {}, true);
  auto m = r.master();
  CHECK(m->sendAll(dmxMessage(0, 1)));
  Peer hanging;                                                 // Verbindung ohne Hello
  CHECK(hanging.connect(r.d.sink_port()));
  auto t0 = std::chrono::steady_clock::now();
  r.d.Stop();
  auto ms = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - t0).count();
  CHECK(ms < 1000);
  CHECK(s1->waitForClose(500));
  CHECK(s2->waitForClose(500));
  CHECK(m->waitForClose(500));
  CHECK(hanging.waitForClose(500));
  CHECK_EQ(r.d.SinkCount(), std::size_t{0});
}
TEST(stats_count_frames_and_deliveries) {
  Rig r;
  auto a = r.sink("a", {0});
  auto b = r.sink("b", {0});
  auto m = r.master();
  CHECK(m->sendAll(concat({dmxMessage(0, 1), dmxMessage(7, 2)})));
  CHECK(waitFor([&] { return r.d.Stats().router.frames_in == 2; }));
  DividerStats s = r.d.Stats();
  CHECK_EQ(s.router.deliveries, std::uint64_t{2});               // Universum 0 an zwei Ziele
  CHECK_EQ(s.router.frames_unrouted, std::uint64_t{1});          // Universum 7 hatte kein Ziel
  CHECK_EQ(s.master_connections, std::uint64_t{1});
  CHECK_EQ(s.sinks.connections_accepted, std::uint64_t{2});
}

ARCHX_TEST_MAIN()
