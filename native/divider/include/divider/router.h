#pragma once
// Router: Routing-Tabelle + Cache der neuesten Rahmen + Zustellung an die Ziele. Ohne Sockets (dadurch ohne Netzwerk testbar).
#include <cstddef>
#include <cstdint>
#include <map>
#include <mutex>
#include <optional>
#include <string>
#include <vector>

#include "pending_frames.h"
#include "routing_table.h"

namespace archx::divider {

// Das Ziel eines Rahmens. Deliver() wird mit gehaltenem Router-Lock aufgerufen und deshalb gilt:
//  - darf NICHT blockieren (typisch: PendingFrames::Set + Wecken eines Schreib-Threads),
//  - darf NICHT in den Router zurückrufen (Deadlock).
class SinkPort {
 public:
  virtual ~SinkPort() = default;
  virtual void Deliver(std::uint16_t universe, const UniverseData& data) = 0;
};

struct RouterStats {
  std::uint64_t frames_in = 0;         // OnFrame-Aufrufe
  std::uint64_t deliveries = 0;        // Deliver-Aufrufe (auch Nachlieferungen aus dem Cache)
  std::uint64_t frames_unrouted = 0;   // Rahmen, für die es beim Eintreffen kein Ziel gab
  std::uint64_t sinks_replaced = 0;    // durch gleichen Namen verdrängt
};

// Regeln (test_router.cpp):
//  - OnFrame(u, d): speichert d als neuesten Rahmen von u (Cache) und liefert ihn an jedes Ziel von u (TargetsFor(u)),
//    in aufsteigender SinkId. Ohne Ziel: nur Cache, frames_unrouted++.
//  - Register/Update/Unregister ändern die Zuordnung. Danach bekommt jedes Ziel, das ein Universum NEU bekommt
//    (vorher nicht Ziel, jetzt Ziel), den Cache-Stand dieses Universums nachgeliefert, in aufsteigender Universumsnummer.
//    Beispiele: ein neues Ziel bekommt sofort den Stand seiner Universen; verschwindet ein Ziel, bekommen die
//    all_remaining-Ziele dessen Universen nachgeliefert (Rückfall); ein Update, das nichts ändert, liefert nichts.
//    Ziele, die ein Universum VERLIEREN, werden nicht benachrichtigt (offene Frage: Ausgabe dort ausblenden?).
//  - Register mit schon vorhandenem Namen ersetzt das alte Ziel: es wird entfernt (keine Zustellung mehr an seinen Port),
//    Registration::replaced nennt seine Id (damit der Aufrufer die Verbindung schließen kann).
//  - Alle Methoden sind thread-sicher. Nach Rückkehr von Unregister()/Register() (bei replaced) ruft der Router den
//    alten Port nicht mehr auf.
class Router {
 public:
  struct Registration {
    SinkId id = 0;
    std::optional<SinkId> replaced;
  };

  Registration Register(const std::string& name, Subscription subscription, SinkPort* port);
  bool Update(SinkId id, Subscription subscription);
  void Unregister(SinkId id);   // unbekannte Id: nichts

  void OnFrame(std::uint16_t universe, const UniverseData& data);

  std::size_t SinkCount() const;
  std::vector<std::string> SinkNames() const;   // sortiert
  RouterStats Stats() const;

 private:
  // Vorschlag für den Zustand (anpassen, wenn du es anders löst).
  using Snapshot_t = std::map<std::uint16_t, std::vector<SinkId>>;   // Universum -> Ziele VOR einer Änderung
  struct Entry {
    std::string name;
    SinkPort* port = nullptr;
  };
  // Hilfe für Register/Update/Unregister: liefert an jedes Ziel, das ein Universum NEU bekommt (nicht in `before`), den Cache-Stand.
  void Redeliver(const Snapshot_t& before);

  mutable std::mutex mutex_;
  RoutingTable table_;
  std::map<SinkId, Entry> sinks_;
  std::map<std::uint16_t, UniverseData> cache_;
  RouterStats stats_;
};

}  // namespace archx::divider
