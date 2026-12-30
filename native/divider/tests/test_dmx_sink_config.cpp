// Tests für ParseDmxSinkArgs (Kommandozeile von dmx_sink).
#include <string>
#include <vector>

#include "../include/divider/dmx_sink_config.h"
#include "divider_test.h"

using namespace archx::divider;
using namespace archx::divtest;

namespace {
DmxSinkParseResult parse(std::vector<std::string> args) {
  std::vector<std::string> all{"dmx_sink"};
  all.insert(all.end(), args.begin(), args.end());
  std::vector<const char*> argv;
  for (auto& s : all) argv.push_back(s.c_str());
  return ParseDmxSinkArgs(static_cast<int>(argv.size()), argv.data());
}
void expectError(std::vector<std::string> args, const std::string& needle) {
  DmxSinkParseResult r = parse(args);
  if (r.ok) { std::string j; for (auto& a : args) j += a + " "; ARCHX_FAIL_AT("sollte abgelehnt werden: " + j); }
  if (r.error.find(needle) == std::string::npos) ARCHX_FAIL_AT("Fehlermeldung nennt '" + needle + "' nicht: " + r.error);
}
}  // namespace

TEST(no_arguments_give_the_defaults) {
  auto r = parse({});
  CHECK(r.ok);
  CHECK_EQ(r.config.divider_host, std::string("127.0.0.1"));
  CHECK_EQ(r.config.divider_port, std::uint16_t{46102});
  CHECK_EQ(r.config.name, std::string("dmx-artnet"));
  CHECK(r.config.universes.empty());
  CHECK(r.config.all_remaining);
  CHECK_EQ(r.config.output.target_ip, std::string("127.0.0.1"));
  CHECK_EQ(r.config.output.artnet_port, std::uint16_t{6454});
  CHECK(r.config.output.frames_per_second == 44.0);
}
TEST(all_options_are_applied) {
  auto r = parse({"--divider-host", "localhost", "--divider-port", "5000", "--name", "net-2", "--universes", "0,2-3",
                  "--all-remaining", "off", "--target-ip", "192.168.1.255", "--artnet-port", "6455", "--fps", "30"});
  CHECK(r.ok);
  CHECK_EQ(r.config.divider_host, std::string("localhost"));
  CHECK_EQ(r.config.divider_port, std::uint16_t{5000});
  CHECK_EQ(r.config.name, std::string("net-2"));
  CHECK((r.config.universes == std::vector<std::uint16_t>{0, 2, 3}));
  CHECK(!r.config.all_remaining);
  CHECK_EQ(r.config.output.target_ip, std::string("192.168.1.255"));
  CHECK_EQ(r.config.output.artnet_port, std::uint16_t{6455});
  CHECK(r.config.output.frames_per_second == 30.0);
}
TEST(help_is_ok_and_flagged) {
  for (const char* h : {"--help", "-h"}) { auto r = parse({h}); CHECK(r.ok); CHECK(r.help); }
}
TEST(the_last_occurrence_wins) {
  CHECK_EQ(parse({"--divider-port", "1000", "--divider-port", "2000"}).config.divider_port, std::uint16_t{2000});
  CHECK_EQ(parse({"--name", "a", "--name", "b"}).config.name, std::string("b"));
}
TEST(divider_port_range_and_garbage) {
  CHECK(parse({"--divider-port", "1"}).ok);
  CHECK(parse({"--divider-port", "65535"}).ok);
  for (const char* b : {"0", "65536", "-1", "abc", "12abc", "", "1.5", " 5"}) expectError({"--divider-port", b}, "--divider-port");
}
TEST(host_must_not_be_empty_or_contain_spaces) {
  expectError({"--divider-host", ""}, "--divider-host");
  expectError({"--divider-host", "a b"}, "--divider-host");
  CHECK(parse({"--divider-host", "my-host.local"}).ok);
}
TEST(name_must_be_1_to_64_bytes) {
  expectError({"--name", ""}, "--name");
  expectError({"--name", std::string(65, 'x')}, "--name");
  CHECK(parse({"--name", std::string(64, 'x')}).ok);
}
TEST(universes_use_the_list_syntax) {
  CHECK((parse({"--universes", "5-7"}).config.universes == std::vector<std::uint16_t>{5, 6, 7}));
  for (const char* b : {"", "1,,2", "8-5", "32768", "a", "1 2"}) expectError({"--universes", b}, "--universes");
}
TEST(all_remaining_accepts_only_on_and_off) {
  CHECK(parse({"--all-remaining", "on"}).config.all_remaining);
  CHECK(!parse({"--all-remaining", "off", "--universes", "1"}).config.all_remaining);
  for (const char* b : {"yes", "true", "1", "", "ON"}) expectError({"--all-remaining", b}, "--all-remaining");
}
TEST(a_sink_that_would_never_receive_anything_is_an_error) {
  expectError({"--all-remaining", "off"}, "--universes");
  CHECK(parse({"--all-remaining", "off", "--universes", "0"}).ok);
  CHECK(parse({"--all-remaining", "on"}).ok);
}
TEST(the_art_net_options_are_validated_like_in_the_submaster) {
  expectError({"--target-ip", "999.1.1.1"}, "--target-ip");
  expectError({"--artnet-port", "0"}, "--artnet-port");
  expectError({"--artnet-port", "70000"}, "--artnet-port");
  expectError({"--fps", "nan"}, "--fps");
  expectError({"--fps", "0"}, "--fps");
}
TEST(link_port_does_not_exist_in_divider_mode) {
  expectError({"--link-port", "5000"}, "--link-port");
}
TEST(a_missing_value_names_the_option) {
  for (const char* o : {"--divider-host", "--divider-port", "--name", "--universes", "--all-remaining", "--target-ip", "--artnet-port", "--fps"}) expectError({o}, o);
}
TEST(an_option_is_not_accepted_as_a_value) {
  expectError({"--divider-port", "--name", "x"}, "--divider-port");
}
TEST(unknown_options_and_loose_words_are_errors) {
  expectError({"--bogus"}, "--bogus");
  expectError({"stray"}, "stray");
  expectError({"--name", "a", "extra"}, "extra");
}

ARCHX_TEST_MAIN()
