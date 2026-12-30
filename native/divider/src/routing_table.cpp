#include "../include/divider/routing_table.h"

#include <stdexcept>

#include "../include/divider/todo.h"

namespace archx::divider {

SinkId RoutingTable::Add(Subscription subscription) {
  // ZIEL
  //   Ein neues Ziel in die Tabelle aufnehmen und ihm eine neue, nie wiederverwendete Id geben.
  //
  // EIN-/AUSGABE (Beispiele)
  //   Add({universes {1,2}})            -> 1
  //   Add({all_remaining})              -> 2
  //   (Remove(1); Add(...))             -> 3   (die 1 wird nicht noch einmal vergeben)
  //   Add({universes {32768}})          -> std::invalid_argument, Tabelle unverändert
  //
  // SCHRITTE
  //   1. Prüfen: jedes Universum in subscription.universes <= 32767, sonst std::invalid_argument. Das passiert VOR jeder Änderung.
  //   2. SinkId id = next_id_++; sinks_.emplace(id, std::move(subscription)); return id;
  //
  // FALLEN
  //   * std::set<std::uint16_t> kann bis 65535 halten: die Grenze 32767 musst du selbst prüfen.
  //   * next_id_ darf bei einer Ausnahme nicht schon erhöht sein (erst prüfen, dann zählen).
  //
  // TEST: test_routing_table.cpp (ids_*, universes_above_32767_*)
  (void)subscription;
  ARCHX_TODO("RoutingTable::Add");
}

bool RoutingTable::Update(SinkId id, Subscription subscription) {
  // ZIEL: Die Zuordnung eines Ziels ersetzen. false, wenn die Id unbekannt ist (dann keine Änderung).
  // SCHRITTE: 1. Universen wie in Add prüfen (wirft std::invalid_argument, auch bei unbekannter Id). 2. sinks_.find(id);
  //           nicht gefunden -> false. 3. it->second = std::move(subscription); return true;
  // FALLE: Ein ungültiges Update darf die alte Zuordnung nicht beschädigen (erst prüfen, dann zuweisen).
  // TEST: test_routing_table.cpp (update_*, unknown_ids_*, universes_above_32767_*)
  (void)id;
  (void)subscription;
  ARCHX_TODO("RoutingTable::Update");
}

bool RoutingTable::Remove(SinkId id) {
  // ZIEL: Ein Ziel entfernen. true, wenn es da war. SCHRITTE: return sinks_.erase(id) > 0;
  (void)id;
  ARCHX_TODO("RoutingTable::Remove");
}

bool RoutingTable::Contains(SinkId id) const {
  // SCHRITTE: return sinks_.count(id) > 0;
  (void)id;
  ARCHX_TODO("RoutingTable::Contains");
}

std::size_t RoutingTable::size() const {
  // SCHRITTE: return sinks_.size();
  ARCHX_TODO("RoutingTable::size");
}

bool RoutingTable::IsClaimed(std::uint16_t universe) const {
  // ZIEL: Nennt mindestens ein Ziel dieses Universum ausdrücklich? (all_remaining zählt NICHT als Beanspruchung.)
  // SCHRITTE: Schleife über sinks_; sobald subscription.universes.count(universe) > 0: true. Sonst false.
  (void)universe;
  ARCHX_TODO("RoutingTable::IsClaimed");
}

std::vector<SinkId> RoutingTable::TargetsFor(std::uint16_t universe) const {
  // ZIEL
  //   Die Regel aus routing_table.h: beanspruchte Universen gehen nur an die ausdrücklich nennenden Ziele, alle anderen
  //   an die all_remaining-Ziele.
  //
  // EIN-/AUSGABE (Beispiele; Ziel 1 = Wing {3}, Ziel 2 = Netzwerk all_remaining)
  //   TargetsFor(3) -> {1}        (beansprucht: das Netzwerk-Ziel bekommt es NICHT)
  //   TargetsFor(4) -> {2}        (unbeansprucht)
  //   Ziel 3 = {3, all_remaining} dazu:  TargetsFor(3) -> {1, 3},  TargetsFor(4) -> {2, 3}
  //   leere Tabelle                 -> {}
  //
  // SCHRITTE
  //   1. bool claimed = IsClaimed(universe);
  //   2. Schleife über sinks_ (aufsteigend nach Id, weil std::map): wenn claimed, nimm Ziele mit universes.count(universe) > 0;
  //      sonst nimm Ziele mit all_remaining == true. In einen Vektor.
  //
  // FALLEN
  //   * Ein Ziel mit all_remaining UND ausdrücklicher Nennung kommt nur EINMAL in die Liste.
  //   * Nicht die all_remaining-Ziele zusätzlich zu den ausdrücklichen nehmen (das war die falsche Regel).
  //
  // TEST: test_routing_table.cpp (an_all_remaining_sink_*, removing_a_claiming_sink_*)
  (void)universe;
  ARCHX_TODO("RoutingTable::TargetsFor");
}

}  // namespace archx::divider
