#include "../include/divider/universe_list.h"

#include <charconv>
#include <set>

#include "../include/divider/todo.h"

namespace archx::divider {

std::optional<std::vector<std::uint16_t>> ParseUniverseList(const std::string& text) {
  // ZIEL
  //   "0,1,5-8" in {0,1,5,6,7,8} umwandeln; jede ungültige Eingabe ergibt std::nullopt (nie eine Ausnahme, nie ein falscher Wert).
  //
  // EIN-/AUSGABE (Beispiele; die vollständige Liste der Fälle steht in test_universe_list.cpp)
  //   "5-8"        -> {5,6,7,8}        "5,3,5" -> {3,5}       "007" -> {7}       "0-32767" -> 32768 Einträge
  //   ""  "1,,2"  "1,"  " 1"  "+5"  "-5"  "8-5"  "1-"  "1.5"  "0x10"  "32768"  "99999999999999999999"  -> nullopt
  //
  // SCHRITTE
  //   1. text.empty() -> nullopt.
  //   2. std::set<std::uint16_t> result (sortiert, ohne Doppelte).
  //   3. Am Komma zerlegen (text.find(',', pos)); ein leerer Eintrag (auch am Anfang/Ende) -> nullopt.
  //   4. Eintrag: enthält er '-', dann Anfang und Ende getrennt als Zahlen lesen (beide nicht leer), Anfang <= Ende, alle
  //      Zahlen einfügen; sonst eine einzelne Zahl.
  //   5. Eine Zahl lesen: NUR Ziffern 0-9 erlaubt (vorher jedes Zeichen prüfen: from_chars akzeptiert "-5", aber kein "+5",
  //      das fangen deine Ziffernprüfung und der nächste Punkt ab), dann std::from_chars in unsigned long long (Überlauf ->
  //      ec == errc::result_out_of_range -> nullopt), Wert > 32767 -> nullopt.
  //   6. Ergebnis als std::vector<std::uint16_t> aus dem Set.
  //
  // FALLEN
  //   * Erst in einen GROSSEN Typ lesen und DANN auf 32767 prüfen: 65537 in uint16_t wäre still 1, 4294967296 in 32 Bit 0.
  //   * "1-2-3" und "1--2" sind ungültig: nach dem ersten '-' darf keines mehr im Rest stehen (der Rest ist eine reine Zahl).
  //   * Ein Bereich bis 32767 hat 32768 Einträge: das ist erlaubt und schnell genug (nicht quadratisch bauen).
  //
  // TEST: test_universe_list.cpp
  (void)text;
  ARCHX_TODO("ParseUniverseList");
}

}  // namespace archx::divider
