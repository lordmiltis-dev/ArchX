// Tests für PendingFrames (neuester Rahmen je Universum).
#include "../include/divider/pending_frames.h"
#include "divider_test.h"

using namespace archx::divider;
using namespace archx::divtest;

namespace {
UniverseData filled(std::uint8_t v) { UniverseData d; d.fill(v); return d; }
}

TEST(a_new_store_is_empty) {
  PendingFrames p;
  CHECK(p.empty());
  CHECK_EQ(p.size(), std::size_t{0});
  CHECK(p.Take().empty());
}
TEST(take_returns_frames_ascending_by_universe_and_empties_the_store) {
  PendingFrames p;
  p.Set(7, filled(7)); p.Set(0, filled(1)); p.Set(3, filled(3));
  CHECK_EQ(p.size(), std::size_t{3});
  auto all = p.Take();
  CHECK_EQ(all.size(), std::size_t{3});
  CHECK_EQ(all[0].first, std::uint16_t{0});
  CHECK_EQ(all[1].first, std::uint16_t{3});
  CHECK_EQ(all[2].first, std::uint16_t{7});
  CHECK(all[1].second == filled(3));
  CHECK(p.empty());
  CHECK(p.Take().empty());
}
TEST(the_newest_frame_of_a_universe_replaces_the_older_one) {
  PendingFrames p;
  p.Set(1, filled(1)); p.Set(1, filled(2)); p.Set(1, filled(3));
  CHECK_EQ(p.size(), std::size_t{1});
  auto all = p.Take();
  CHECK(all[0].second == filled(3));
}
TEST(a_frame_set_after_take_starts_a_new_batch) {
  PendingFrames p;
  p.Set(1, filled(1));
  p.Take();
  p.Set(2, filled(2));
  auto all = p.Take();
  CHECK_EQ(all.size(), std::size_t{1});
  CHECK_EQ(all[0].first, std::uint16_t{2});
}
TEST(all_512_bytes_are_kept_unchanged) {
  PendingFrames p;
  UniverseData d; for (std::size_t i = 0; i < d.size(); ++i) d[i] = static_cast<std::uint8_t>(i * 7 + 3);
  p.Set(9, d);
  CHECK(p.Take()[0].second == d);
}
TEST(the_stored_copy_does_not_change_when_the_caller_reuses_its_buffer) {
  PendingFrames p;
  UniverseData d = filled(1);
  p.Set(1, d);
  d.fill(9);
  CHECK(p.Take()[0].second == filled(1));
}
TEST(extreme_universes_are_fine) {
  PendingFrames p;
  p.Set(32767, filled(1)); p.Set(0, filled(2));
  auto all = p.Take();
  CHECK_EQ(all.front().first, std::uint16_t{0});
  CHECK_EQ(all.back().first, std::uint16_t{32767});
}

ARCHX_TEST_MAIN()
