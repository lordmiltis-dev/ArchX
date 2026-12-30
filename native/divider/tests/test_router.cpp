// Tests für Router mit Attrappen-Zielen (ohne Netzwerk).
#include <algorithm>
#include <thread>

#include "../include/divider/router.h"
#include "divider_test.h"

using namespace archx::divider;
using namespace archx::divtest;

namespace {
UniverseData filled(std::uint8_t v) { UniverseData d; d.fill(v); return d; }
Subscription sub(std::initializer_list<std::uint16_t> u, bool all = false) { Subscription s; s.universes = u; s.all_remaining = all; return s; }

struct Got { std::uint16_t universe; std::uint8_t fill; };
class FakePort : public SinkPort {
 public:
  void Deliver(std::uint16_t u, const UniverseData& d) override { std::lock_guard<std::mutex> lk(m); got.push_back({u, d[0]}); }
  std::vector<Got> take() { std::lock_guard<std::mutex> lk(m); auto g = got; got.clear(); return g; }
  std::size_t count() { std::lock_guard<std::mutex> lk(m); return got.size(); }
  std::mutex m; std::vector<Got> got;
};
bool same(const std::vector<Got>& a, std::initializer_list<Got> b) {
  if (a.size() != b.size()) return false;
  auto it = b.begin();
  for (auto& g : a) { if (g.universe != it->universe || g.fill != it->fill) return false; ++it; }
  return true;
}
}  // namespace

TEST(a_frame_goes_to_every_target_of_its_universe) {
  Router r; FakePort a, b, c;
  r.Register("a", sub({1}), &a); r.Register("b", sub({1}), &b); r.Register("c", sub({2}), &c);
  r.OnFrame(1, filled(0x11));
  CHECK(same(a.take(), {{1, 0x11}}));
  CHECK(same(b.take(), {{1, 0x11}}));
  CHECK(c.take().empty());
}
TEST(a_frame_without_a_target_is_only_cached_and_counted) {
  Router r; FakePort a;
  r.Register("a", sub({1}), &a);
  r.OnFrame(9, filled(1));
  CHECK(a.take().empty());
  CHECK_EQ(r.Stats().frames_unrouted, std::uint64_t{1});
  CHECK_EQ(r.Stats().frames_in, std::uint64_t{1});
}
TEST(a_new_sink_gets_the_cached_state_of_its_universes_ascending) {
  Router r;
  r.OnFrame(5, filled(5)); r.OnFrame(1, filled(1)); r.OnFrame(3, filled(3));
  FakePort a;
  r.Register("a", sub({5, 1}), &a);
  CHECK(same(a.take(), {{1, 1}, {5, 5}}));           // aufsteigend, Universum 3 gehört ihm nicht
}
TEST(a_new_all_remaining_sink_gets_all_cached_unclaimed_universes) {
  Router r; FakePort wing;
  r.Register("wing", sub({3}), &wing);
  r.OnFrame(3, filled(3)); r.OnFrame(4, filled(4)); r.OnFrame(2, filled(2));
  wing.take();
  FakePort net;
  r.Register("net", sub({}, true), &net);
  CHECK(same(net.take(), {{2, 2}, {4, 4}}));          // 3 ist vom Wing beansprucht
}
TEST(the_latest_frame_wins_in_the_cache) {
  Router r;
  r.OnFrame(1, filled(1)); r.OnFrame(1, filled(2));
  FakePort a;
  r.Register("a", sub({1}), &a);
  CHECK(same(a.take(), {{1, 2}}));
}
TEST(unregistering_a_claiming_sink_hands_its_universes_to_all_remaining_sinks) {
  Router r; FakePort wing, net;
  auto w = r.Register("wing", sub({3}), &wing);
  r.Register("net", sub({}, true), &net);
  r.OnFrame(3, filled(3));
  wing.take(); net.take();
  r.Unregister(w.id);
  CHECK(same(net.take(), {{3, 3}}));                   // Rückfall mit dem letzten Stand
  r.OnFrame(3, filled(4));
  CHECK(same(net.take(), {{3, 4}}));                   // und ab jetzt laufend
  CHECK(wing.take().empty());                          // der entfernte Port bekommt nichts mehr
}
TEST(registering_a_claiming_sink_stops_deliveries_to_all_remaining_sinks) {
  Router r; FakePort net, wing;
  r.Register("net", sub({}, true), &net);
  r.OnFrame(3, filled(1));
  net.take();
  r.Register("wing", sub({3}), &wing);
  CHECK(same(wing.take(), {{3, 1}}));
  r.OnFrame(3, filled(2));
  CHECK(net.take().empty());                           // das Netzwerk-Ziel verliert Universum 3
  CHECK(same(wing.take(), {{3, 2}}));
}
TEST(update_delivers_only_what_is_new_for_a_sink) {
  Router r; FakePort a;
  auto reg = r.Register("a", sub({1}), &a);
  r.OnFrame(1, filled(1)); r.OnFrame(2, filled(2));
  a.take();
  CHECK(r.Update(reg.id, sub({1, 2})));
  CHECK(same(a.take(), {{2, 2}}));                     // 1 hatte er schon
  CHECK(r.Update(reg.id, sub({1, 2})));
  CHECK(a.take().empty());                             // unverändert: nichts nachliefern
}
TEST(update_of_an_unknown_id_is_false_and_harmless) {
  Router r;
  CHECK(!r.Update(42, sub({1})));
  r.Unregister(42);
  CHECK_EQ(r.SinkCount(), std::size_t{0});
}
TEST(a_sink_with_the_same_name_replaces_the_old_one) {
  Router r; FakePort oldp, newp;
  auto first = r.Register("dmx", sub({1}), &oldp);
  r.OnFrame(1, filled(1));
  oldp.take();
  auto second = r.Register("dmx", sub({1}), &newp);
  CHECK(second.replaced.has_value());
  CHECK_EQ(*second.replaced, first.id);
  CHECK_EQ(r.SinkCount(), std::size_t{1});
  CHECK(same(newp.take(), {{1, 1}}));                  // der Neue bekommt den Stand
  r.OnFrame(1, filled(2));
  CHECK(oldp.take().empty());
  CHECK(same(newp.take(), {{1, 2}}));
  CHECK_EQ(r.Stats().sinks_replaced, std::uint64_t{1});
  r.Unregister(first.id);                              // die alte Id ist unbekannt: keine Wirkung
  CHECK_EQ(r.SinkCount(), std::size_t{1});
}
TEST(replacing_a_claiming_sink_lets_all_remaining_sinks_fall_back_only_if_universes_are_freed) {
  Router r; FakePort net, oldwing, newwing;
  r.Register("net", sub({}, true), &net);
  r.Register("wing", sub({3}), &oldwing);
  r.OnFrame(3, filled(3));
  net.take(); oldwing.take();
  r.Register("wing", sub({3}), &newwing);              // beansprucht 3 weiter: kein Rückfall
  CHECK(net.take().empty());
  CHECK(same(newwing.take(), {{3, 3}}));
}
TEST(a_new_name_does_not_replace_anything) {
  Router r; FakePort a, b;
  auto x = r.Register("a", sub({1}), &a);
  auto y = r.Register("b", sub({1}), &b);
  CHECK(!x.replaced.has_value());
  CHECK(!y.replaced.has_value());
  CHECK_EQ(r.SinkCount(), std::size_t{2});
}
TEST(sink_names_are_sorted) {
  Router r; FakePort a, b, c;
  r.Register("zeta", sub({}), &a); r.Register("alpha", sub({}), &b); r.Register("mid", sub({}), &c);
  CHECK((r.SinkNames() == std::vector<std::string>{"alpha", "mid", "zeta"}));
}
TEST(universes_above_the_limit_make_register_throw_and_leave_nothing_behind) {
  Router r; FakePort a;
  Subscription bad; bad.universes = {40000};
  CHECK_THROWS(r.Register("a", bad, &a), std::invalid_argument);
  CHECK_EQ(r.SinkCount(), std::size_t{0});
}
TEST(an_invalid_registration_does_not_replace_an_existing_sink) {
  Router r; FakePort a, b;
  r.Register("dmx", sub({1}), &a);
  Subscription bad; bad.universes = {40000};
  CHECK_THROWS(r.Register("dmx", bad, &b), std::invalid_argument);
  CHECK_EQ(r.SinkCount(), std::size_t{1});            // das alte Ziel ist noch da
  r.OnFrame(1, filled(5));
  CHECK(same(a.take(), {{1, 5}}));
  CHECK(b.take().empty());
}
TEST(stats_count_frames_and_deliveries) {
  Router r; FakePort a, b;
  r.Register("a", sub({1}), &a); r.Register("b", sub({1}), &b);
  r.OnFrame(1, filled(1)); r.OnFrame(1, filled(2));
  RouterStats s = r.Stats();
  CHECK_EQ(s.frames_in, std::uint64_t{2});
  CHECK_EQ(s.deliveries, std::uint64_t{4});
  CHECK_EQ(s.frames_unrouted, std::uint64_t{0});
}
TEST(deliveries_after_unregister_never_reach_the_port_even_under_load) {
  Router r; FakePort a;
  auto reg = r.Register("a", sub({1}), &a);
  std::atomic<bool> stop{false};
  std::thread sender([&] { for (int i = 0; i < 20000 && !stop; ++i) r.OnFrame(1, filled(static_cast<std::uint8_t>(i))); });
  sleepMs(5);
  r.Unregister(reg.id);
  std::size_t at = a.count();
  sender.join();
  CHECK_EQ(a.count(), at);                             // nach Unregister kam nichts mehr an
}
TEST(concurrent_frames_and_registrations_do_not_crash) {
  Router r; std::atomic<bool> stop{false};
  FakePort net; r.Register("net", sub({}, true), &net);
  std::thread feeder([&] { std::uint8_t v = 0; while (!stop) { r.OnFrame(static_cast<std::uint16_t>(v % 8), filled(v)); ++v; } });
  std::vector<std::thread> ts;
  for (int t = 0; t < 3; ++t) ts.emplace_back([&, t] {
    FakePort p;
    for (int i = 0; i < 300; ++i) { auto reg = r.Register("w" + std::to_string(t), sub({static_cast<std::uint16_t>(t)}), &p); r.Update(reg.id, sub({static_cast<std::uint16_t>(t + 4)})); r.Unregister(reg.id); }
  });
  for (auto& t : ts) t.join();
  stop = true; feeder.join();
  CHECK_EQ(r.SinkCount(), std::size_t{1});
}

ARCHX_TEST_MAIN()
