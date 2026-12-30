#pragma once
// Kommandozeilen-Listen wie "0,1,5-8" in Universumsnummern umwandeln.
#include <cstdint>
#include <optional>
#include <string>
#include <vector>

namespace archx::divider {

// Regeln (test_universe_list.cpp):
//   "0,1,5-8"  -> {0,1,5,6,7,8}      Bereiche A-B (A <= B) werden ausgeschrieben
//   "5,3,5"    -> {3,5}              aufsteigend sortiert, ohne Doppelte
//   "007"      -> {7}                führende Nullen sind erlaubt
//   "0-32767"  -> 32768 Einträge     erlaubt ist 0..32767
//  Ungültig (nullopt): leerer Text, leerer Eintrag ("1,,2", "1,", ",1"), Leerzeichen irgendwo, Vorzeichen ("+5", "-5"),
//  Bereich rückwärts ("8-5"), offener Bereich ("1-", "-5"), Zahl über 32767, Buchstaben, Dezimalzahlen ("1.5"), Hex ("0x10"),
//  zu große Zahlen ("99999999999999999999") ohne Überlauf (nullopt statt falschem Wert).
std::optional<std::vector<std::uint16_t>> ParseUniverseList(const std::string& text);

}  // namespace archx::divider
