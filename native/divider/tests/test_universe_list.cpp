// Tests für ParseUniverseList ("0,1,5-8").
#include "../include/divider/universe_list.h"
#include "divider_test.h"

using namespace archx::divider;
using namespace archx::divtest;
using U = std::vector<std::uint16_t>;

namespace {
void bad(const std::string& s) { if (ParseUniverseList(s).has_value()) ARCHX_FAIL_AT("sollte abgelehnt werden: '" + s + "'"); }
U good(const std::string& s) { auto r = ParseUniverseList(s); if (!r) ARCHX_FAIL_AT("sollte gültig sein: '" + s + "'"); return *r; }
}

TEST(single_numbers_and_lists) {
  CHECK(good("0") == (U{0}));
  CHECK(good("5") == (U{5}));
  CHECK(good("0,1,2") == (U{0, 1, 2}));
}
TEST(ranges_are_expanded) {
  CHECK(good("5-8") == (U{5, 6, 7, 8}));
  CHECK(good("3-3") == (U{3}));
  CHECK(good("0,1,5-8") == (U{0, 1, 5, 6, 7, 8}));
}
TEST(the_result_is_sorted_without_duplicates) {
  CHECK(good("5,3,5") == (U{3, 5}));
  CHECK(good("1-3,2-4") == (U{1, 2, 3, 4}));
  CHECK(good("9,1,5") == (U{1, 5, 9}));
}
TEST(leading_zeros_are_allowed) {
  CHECK(good("007") == (U{7}));
  CHECK(good("00-02") == (U{0, 1, 2}));
}
TEST(the_whole_range_up_to_32767_is_allowed) {
  U all = good("0-32767");
  CHECK_EQ(all.size(), std::size_t{32768});
  CHECK_EQ(all.front(), std::uint16_t{0});
  CHECK_EQ(all.back(), std::uint16_t{32767});
  CHECK(good("32767") == (U{32767}));
}
TEST(numbers_above_32767_are_rejected) {
  bad("32768"); bad("65535"); bad("65536"); bad("0-32768"); bad("1,40000");
}
TEST(overflowing_numbers_are_rejected_not_wrapped) {
  bad("99999999999999999999");
  bad("4294967296");              // 2^32 würde in 32 Bit zu 0
  bad("65537");                   // 65537 in uint16_t wäre 1
  bad("1-99999999999999999999");
}
TEST(empty_input_and_empty_items_are_rejected) {
  bad(""); bad(","); bad("1,"); bad(",1"); bad("1,,2");
}
TEST(spaces_signs_and_other_characters_are_rejected) {
  bad(" 1"); bad("1 "); bad("1, 2"); bad("1 ,2"); bad("+5"); bad("-5"); bad("a"); bad("1a"); bad("1.5"); bad("0x10"); bad("1;2");
}
TEST(backwards_and_open_ranges_are_rejected) {
  bad("8-5"); bad("1-"); bad("-"); bad("1-2-3"); bad("1--2"); bad("--");
}

ARCHX_TEST_MAIN()
