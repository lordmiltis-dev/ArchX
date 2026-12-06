// Tests für ParseSubmasterArgs (Kommandozeile des DMX-Submasters).
#include <string>
#include <vector>

#include "../../include/link/submaster_config.h"
#include "test_support.h"

using namespace archx::dmx::link;
using namespace archx::test;

namespace {
ParseResult parse(std::vector<std::string> args) {
  std::vector<std::string> all{"dmx_submaster"};
  all.insert(all.end(), args.begin(), args.end());
  std::vector<const char*> argv;
  for (auto& s : all) argv.push_back(s.c_str());
  return ParseSubmasterArgs(static_cast<int>(argv.size()), argv.data());
}

// Erwartet einen Fehler, dessen Meldung `needle` enthält (die Option muss benannt sein).
void expectError(std::vector<std::string> args, const std::string& needle) {
  ParseResult r = parse(args);
  if (r.ok) {
    std::string joined;
    for (auto& a : args) joined += a + " ";
    ARCHX_FAIL_AT("sollte abgelehnt werden: " + joined);
  }
  if (r.error.find(needle) == std::string::npos) ARCHX_FAIL_AT("Fehlermeldung nennt '" + needle + "' nicht: " + r.error);
}
}  // namespace

TEST(no_arguments_gives_the_defaults) {
  ParseResult r = parse({});
  CHECK(r.ok);
  CHECK(!r.help);
  CHECK_EQ(r.config.link_port, std::uint16_t{46101});
  CHECK_EQ(r.config.target_ip, std::string("127.0.0.1"));
  CHECK_EQ(r.config.artnet_port, std::uint16_t{6454});
  CHECK(r.config.frames_per_second == 44.0);
}

TEST(all_options_are_applied) {
  ParseResult r = parse({"--link-port", "5000", "--target-ip", "192.168.1.255", "--artnet-port", "6455", "--fps", "30.5"});
  CHECK(r.ok);
  CHECK_EQ(r.config.link_port, std::uint16_t{5000});
  CHECK_EQ(r.config.target_ip, std::string("192.168.1.255"));
  CHECK_EQ(r.config.artnet_port, std::uint16_t{6455});
  CHECK(r.config.frames_per_second == 30.5);
}

TEST(help_is_ok_and_flagged) {
  for (const char* h : {"--help", "-h"}) {
    ParseResult r = parse({h});
    CHECK(r.ok);
    CHECK(r.help);
  }
}

TEST(the_last_occurrence_of_an_option_wins) {
  ParseResult r = parse({"--link-port", "1000", "--link-port", "2000"});
  CHECK(r.ok);
  CHECK_EQ(r.config.link_port, std::uint16_t{2000});
}

TEST(link_port_accepts_zero_and_the_maximum) {
  CHECK_EQ(parse({"--link-port", "0"}).config.link_port, std::uint16_t{0});
  ParseResult r = parse({"--link-port", "65535"});
  CHECK(r.ok);
  CHECK_EQ(r.config.link_port, std::uint16_t{65535});
}

TEST(invalid_port_values_are_rejected_not_truncated) {
  for (const char* bad : {"65536", "70000", "-1", "abc", "12abc", "", "1.5", " 5", "0x10"}) {
    expectError({"--link-port", bad}, "--link-port");
    expectError({"--artnet-port", bad}, "--artnet-port");
  }
}

TEST(artnet_port_zero_is_rejected) {
  expectError({"--artnet-port", "0"}, "--artnet-port");
  CHECK(parse({"--artnet-port", "1"}).ok);
}

TEST(fps_range_and_garbage) {
  CHECK(parse({"--fps", "1"}).ok);
  CHECK(parse({"--fps", "100"}).ok);
  for (const char* bad : {"0", "0.5", "100.5", "-5", "nan", "inf", "abc", "12abc", ""}) expectError({"--fps", bad}, "--fps");
}

TEST(target_ip_must_be_ipv4) {
  CHECK(parse({"--target-ip", "255.255.255.255"}).ok);   // Broadcast ist erlaubt
  CHECK(parse({"--target-ip", "10.0.0.7"}).ok);
  for (const char* bad : {"999.1.1.1", "1.2.3", "abc", "", "::1", "1.2.3.4.5", "1.2.3.4 "}) expectError({"--target-ip", bad}, "--target-ip");
}

TEST(a_missing_value_is_an_error_naming_the_option) {
  for (const char* opt : {"--link-port", "--target-ip", "--artnet-port", "--fps"}) expectError({opt}, opt);
}

TEST(an_option_is_not_accepted_as_a_value) {
  expectError({"--link-port", "--fps", "30"}, "--link-port");
}

TEST(unknown_options_and_loose_words_are_errors) {
  expectError({"--bogus"}, "--bogus");
  expectError({"stray"}, "stray");
  expectError({"--link-port", "5000", "extra"}, "extra");
}

TEST(a_failed_parse_is_not_ok_even_after_valid_options) {
  ParseResult r = parse({"--link-port", "5000", "--fps", "nan"});
  CHECK(!r.ok);
  CHECK(!r.error.empty());
}

ARCHX_TEST_MAIN()
