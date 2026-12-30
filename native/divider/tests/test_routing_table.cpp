// Tests für RoutingTable (reine Logik: wer bekommt welches Universum?).
#include "../include/divider/routing_table.h"
#include "divider_test.h"

using namespace archx::divider;
using namespace archx::divtest;

namespace {
Subscription sub(std::initializer_list<std::uint16_t> u, bool all = false) { Subscription s; s.universes = u; s.all_remaining = all; return s; }
using Ids = std::vector<SinkId>;
}  // namespace

TEST(ids_start_at_one_count_up_and_are_never_reused) {
  RoutingTable t;
  SinkId a = t.Add(sub({})), b = t.Add(sub({}));
  CHECK_EQ(a, SinkId{1});
  CHECK_EQ(b, SinkId{2});
  CHECK(t.Remove(a));
  CHECK_EQ(t.Add(sub({})), SinkId{3});     // die 1 wird nicht wieder vergeben
  CHECK_EQ(t.size(), std::size_t{2});
}
TEST(an_empty_table_routes_nowhere) {
  RoutingTable t;
  CHECK(t.TargetsFor(0).empty());
  CHECK(!t.IsClaimed(0));
}
TEST(an_explicit_sink_gets_exactly_its_universes) {
  RoutingTable t;
  SinkId a = t.Add(sub({1, 2}));
  CHECK(t.TargetsFor(1) == Ids{a});
  CHECK(t.TargetsFor(2) == Ids{a});
  CHECK(t.TargetsFor(3).empty());
}
TEST(several_sinks_may_take_the_same_universe_in_ascending_id_order) {
  RoutingTable t;
  SinkId a = t.Add(sub({5})), b = t.Add(sub({5})), c = t.Add(sub({6}));
  CHECK(t.TargetsFor(5) == (Ids{a, b}));
  CHECK(t.TargetsFor(6) == (Ids{c}));
}
TEST(an_all_remaining_sink_gets_only_unclaimed_universes) {
  RoutingTable t;
  SinkId wing = t.Add(sub({3}));
  SinkId net = t.Add(sub({}, true));
  CHECK(t.IsClaimed(3));
  CHECK(t.TargetsFor(3) == (Ids{wing}));        // beansprucht: das Netzwerk-Ziel bekommt es NICHT
  CHECK(t.TargetsFor(4) == (Ids{net}));         // unbeansprucht: das Netzwerk-Ziel bekommt es
  CHECK(!t.IsClaimed(4));
}
TEST(an_all_remaining_sink_that_also_lists_a_universe_gets_it) {
  RoutingTable t;
  SinkId wing = t.Add(sub({3}));
  SinkId net = t.Add(sub({3}, true));
  CHECK(t.TargetsFor(3) == (Ids{wing, net}));
  CHECK(t.TargetsFor(9) == (Ids{net}));
}
TEST(several_all_remaining_sinks_all_get_unclaimed_universes) {
  RoutingTable t;
  SinkId a = t.Add(sub({}, true)), b = t.Add(sub({}, true));
  CHECK(t.TargetsFor(1) == (Ids{a, b}));
}
TEST(removing_a_claiming_sink_gives_its_universes_back_to_all_remaining) {
  RoutingTable t;
  SinkId wing = t.Add(sub({3}));
  SinkId net = t.Add(sub({}, true));
  CHECK(t.TargetsFor(3) == (Ids{wing}));
  CHECK(t.Remove(wing));
  CHECK(t.TargetsFor(3) == (Ids{net}));          // Rückfall
  CHECK(!t.IsClaimed(3));
}
TEST(update_replaces_the_subscription) {
  RoutingTable t;
  SinkId a = t.Add(sub({1}));
  CHECK(t.Update(a, sub({2}, true)));
  CHECK(t.TargetsFor(1) == (Ids{a}));            // unbeansprucht und all_remaining
  CHECK(t.TargetsFor(2) == (Ids{a}));
  CHECK(t.Update(a, sub({})));
  CHECK(t.TargetsFor(1).empty());
  CHECK(t.TargetsFor(2).empty());
}
TEST(unknown_ids_are_reported_and_change_nothing) {
  RoutingTable t;
  SinkId a = t.Add(sub({1}));
  CHECK(!t.Update(99, sub({2})));
  CHECK(!t.Remove(99));
  CHECK(!t.Contains(99));
  CHECK(t.Contains(a));
  CHECK(t.TargetsFor(1) == (Ids{a}));
  CHECK(t.TargetsFor(2).empty());
}
TEST(universes_above_32767_are_rejected_without_changes) {
  RoutingTable t;
  CHECK_THROWS(t.Add(sub({32768})), std::invalid_argument);
  CHECK_EQ(t.size(), std::size_t{0});
  SinkId a = t.Add(sub({32767}));                 // die Obergrenze selbst ist erlaubt
  CHECK_THROWS(t.Update(a, sub({1, 40000})), std::invalid_argument);
  CHECK(t.TargetsFor(32767) == (Ids{a}));         // unverändert
  CHECK(t.TargetsFor(1).empty());
}
TEST(universe_zero_is_a_normal_universe) {
  RoutingTable t;
  SinkId a = t.Add(sub({0}));
  CHECK(t.TargetsFor(0) == (Ids{a}));
}
TEST(a_sink_with_nothing_subscribed_gets_nothing) {
  RoutingTable t;
  t.Add(sub({}));
  CHECK(t.TargetsFor(0).empty());
  CHECK(t.TargetsFor(32767).empty());
}

ARCHX_TEST_MAIN()
