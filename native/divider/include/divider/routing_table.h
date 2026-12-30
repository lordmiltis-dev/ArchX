#pragma once
// Reine Routing-Logik ohne Sockets, Threads und Rahmen: Welches Ziel bekommt welches Universum?
#include <cstddef>
#include <cstdint>
#include <map>
#include <set>
#include <vector>

namespace archx::divider {

using SinkId = std::uint64_t;

// Was ein Ziel haben will.
struct Subscription {
  std::set<std::uint16_t> universes;   // ausdrücklich genannte Universen (0..32767)
  bool all_remaining = false;          // zusätzlich alle Universen, die KEIN Ziel ausdrücklich nennt
};

// Regeln (test_routing_table.cpp):
//  - Ein Universum ist "beansprucht", wenn mindestens ein Ziel es ausdrücklich nennt.
//  - Ziele für Universum u:  beansprucht -> genau die Ziele, die u ausdrücklich nennen;
//                            nicht beansprucht -> alle Ziele mit all_remaining.
//    (Ein all_remaining-Ziel bekommt ein beanspruchtes Universum also NICHT, außer es nennt es selbst.)
//  - Die Ergebnisliste ist aufsteigend nach SinkId sortiert (deterministische Reihenfolge).
//  - SinkIds beginnen bei 1, zählen immer weiter und werden nie wiederverwendet.
//  - Universen > 32767 sind ungültig: Add/Update werfen std::invalid_argument und ändern nichts.
class RoutingTable {
 public:
  SinkId Add(Subscription subscription);
  bool Update(SinkId id, Subscription subscription);   // false, wenn unbekannt (dann keine Änderung)
  bool Remove(SinkId id);                              // false, wenn unbekannt
  bool Contains(SinkId id) const;
  std::size_t size() const;

  std::vector<SinkId> TargetsFor(std::uint16_t universe) const;
  bool IsClaimed(std::uint16_t universe) const;

 private:
  // Vorschlag für den Zustand (anpassen, wenn du es anders löst). std::map sortiert nach Schlüssel: dadurch ist die
  // Ergebnisliste von TargetsFor schon aufsteigend.
  std::map<SinkId, Subscription> sinks_;
  SinkId next_id_ = 1;
};

}  // namespace archx::divider
