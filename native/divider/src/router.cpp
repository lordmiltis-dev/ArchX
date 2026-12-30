#include "../include/divider/router.h"

#include <algorithm>
#include <stdexcept>

#include "../include/divider/todo.h"

namespace archx::divider {

namespace {
// Hilfe (fertig): Welche Ziele hat jedes gecachte Universum JETZT? Wird vor einer Änderung der Tabelle aufgenommen.
std::map<std::uint16_t, std::vector<SinkId>> TakeSnapshot(const RoutingTable& table, const std::map<std::uint16_t, UniverseData>& cache) {
  std::map<std::uint16_t, std::vector<SinkId>> snapshot;
  for (const auto& [universe, data] : cache) snapshot[universe] = table.TargetsFor(universe);
  return snapshot;
}
}  // namespace

void Router::Redeliver(const Snapshot_t& before) {
  // ZIEL
  //   Nach einer Änderung der Tabelle (Register/Update/Unregister) jedem Ziel, das ein Universum NEU bekommt, den Stand
  //   aus dem Cache nachliefern. Der Aufrufer hält mutex_ schon.
  //
  // EIN-/AUSGABE (Beispiel)
  //   vorher: Universum 3 -> {Wing(1)}; Wing wird entfernt; jetzt: Universum 3 -> {Netz(2)}
  //   -> Netz(2) bekommt cache_[3] (neu dabei). Der Wing bekommt nichts (er ist weg).
  //
  // SCHRITTE
  //   1. Schleife über cache_ (aufsteigend nach Universum): after = table_.TargetsFor(universe); b = before.at(universe).
  //   2. Für jede Id in `after`, die NICHT in `b` steht: sinks_.at(id).port->Deliver(universe, data); ++stats_.deliveries.
  //
  // FALLEN
  //   * `before` enthält alle Universen, die schon im Cache waren, als der Schnappschuss gemacht wurde: before.at() ist sicher,
  //     weil der Cache sich zwischen Schnappschuss und Redeliver nicht ändert (beides unter mutex_).
  //   * Ziele, die ein Universum VERLIEREN, bekommen nichts (siehe router.h).
  //
  // TEST: test_router.cpp (a_new_sink_gets_*, unregistering_*, registering_*, update_delivers_*)
  (void)before;
  (void)sinks_;
  (void)cache_;
  (void)table_;
  ARCHX_TODO("Router::Redeliver");
}

Router::Registration Router::Register(const std::string& name, Subscription subscription, SinkPort* port) {
  // ZIEL
  //   Ein Ziel anmelden (oder ein gleichnamiges ersetzen) und ihm sofort den Stand seiner Universen schicken.
  //
  // EIN-/AUSGABE (Beispiele)
  //   Register("dmx", {1}, p)               -> {id 1, replaced nullopt}; p bekommt cache_[1], falls vorhanden
  //   (nochmal) Register("dmx", {1}, p2)    -> {id 2, replaced 1};       Id 1 ist weg, p bekommt nichts mehr
  //   Register("x", {40000}, p)             -> std::invalid_argument und ein vorhandenes Ziel "x" bleibt unangetastet
  //
  // SCHRITTE
  //   1. std::lock_guard<std::mutex> lock(mutex_);
  //   2. Zuerst prüfen: jedes Universum <= 32767, sonst std::invalid_argument (VOR jeder Änderung!).
  //   3. auto before = TakeSnapshot(table_, cache_);
  //   4. Gleichen Namen suchen: sinks_ durchlaufen; gefunden -> r.replaced = id; table_.Remove(id); sinks_.erase(...); ++stats_.sinks_replaced.
  //   5. r.id = table_.Add(std::move(subscription)); sinks_[r.id] = Entry{name, port};
  //   6. Redeliver(before); return r;
  //
  // FALLEN
  //   * Prüfen VOR dem Ersetzen, sonst verliert ein ungültiges Hello das alte, funktionierende Ziel (Test:
  //     an_invalid_registration_does_not_replace_an_existing_sink).
  //   * Der Schnappschuss kommt vor dem Entfernen des alten Ziels, sonst fehlt der Rückfall-Fall.
  //
  // TEST: test_router.cpp (a_sink_with_the_same_name_*, replacing_a_claiming_sink_*, a_new_name_*, universes_above_the_limit_*)
  (void)name;
  (void)subscription;
  (void)port;
  (void)TakeSnapshot;
  ARCHX_TODO("Router::Register");
}

bool Router::Update(SinkId id, Subscription subscription) {
  // ZIEL: Die Zuordnung eines angemeldeten Ziels ersetzen; was es jetzt NEU bekommt, wird nachgeliefert.
  // SCHRITTE: lock; before = TakeSnapshot(...); if (!table_.Update(id, std::move(subscription))) return false; Redeliver(before); return true;
  // FALLEN: table_.Update wirft bei Universen > 32767: dann ist nichts geändert, die Ausnahme darf durchgereicht werden.
  //         Ein Update, das nichts ändert, liefert nichts nach (Redeliver liefert nur die Differenz).
  // TEST: test_router.cpp (update_*)
  (void)id;
  (void)subscription;
  ARCHX_TODO("Router::Update");
}

void Router::Unregister(SinkId id) {
  // ZIEL: Ein Ziel entfernen. Danach ruft der Router seinen Port nie wieder auf; all_remaining-Ziele bekommen dessen
  //       Universen mit dem letzten Stand nachgeliefert (Rückfall).
  // SCHRITTE: lock; before = TakeSnapshot(...); if (!table_.Remove(id)) return; sinks_.erase(id); Redeliver(before);
  // FALLEN: Unbekannte Id (zum Beispiel ein schon ersetztes Ziel meldet sich beim Beenden ab): nichts tun, nichts werfen.
  //         Die Zustellung läuft unter mutex_: wer hier zurückkehrt, kann sicher sein, dass kein Deliver mehr läuft.
  // TEST: test_router.cpp (unregistering_*, deliveries_after_unregister_*)
  (void)id;
  ARCHX_TODO("Router::Unregister");
}

void Router::OnFrame(std::uint16_t universe, const UniverseData& data) {
  // ZIEL: Einen Rahmen vom Master verteilen: als neuesten Stand merken und an alle Ziele des Universums liefern.
  // SCHRITTE: lock; ++stats_.frames_in; cache_[universe] = data; auto targets = table_.TargetsFor(universe);
  //           targets.empty() -> ++stats_.frames_unrouted; sonst für jede Id (aufsteigend): sinks_.at(id).port->Deliver(universe, data);
  //           ++stats_.deliveries.
  // FALLEN: Den Cache IMMER aktualisieren (auch ohne Ziel), sonst bekommt ein später angemeldetes Ziel keinen Stand.
  //         Deliver unter dem Lock aufrufen (siehe router.h: darf nicht blockieren).
  // TEST: test_router.cpp (a_frame_goes_to_*, a_frame_without_a_target_*, the_latest_frame_wins_*)
  (void)universe;
  (void)data;
  ARCHX_TODO("Router::OnFrame");
}

std::size_t Router::SinkCount() const {
  // SCHRITTE: lock; return sinks_.size();
  ARCHX_TODO("Router::SinkCount");
}

std::vector<std::string> Router::SinkNames() const {
  // SCHRITTE: lock; alle Namen aus sinks_ in einen Vektor, std::sort, zurückgeben.
  ARCHX_TODO("Router::SinkNames");
}

RouterStats Router::Stats() const {
  // SCHRITTE: lock; return stats_;
  ARCHX_TODO("Router::Stats");
}

}  // namespace archx::divider
