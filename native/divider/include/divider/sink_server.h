#pragma once
// TCP-Server für die Ziele (Sinks) des Dividers. Pro Verbindung ein Thread; Verbindungen laufen unabhängig voneinander,
// ein langsames oder totes Ziel hält die anderen nicht auf.
#include <atomic>
#include <cstdint>
#include <functional>
#include <memory>
#include <mutex>
#include <thread>
#include <vector>

#include "../../../dmx/include/link/dmx_frame_proto.h"
#include "../../../dmx/include/link/unique_fd.h"
#include "router.h"
#include "sink_messages.h"

namespace archx::divider {

using DmxFrameSerializer = std::function<std::vector<std::uint8_t>(const archx::dmx::link::DmxFrame&)>;

struct SinkServerOptions {
  int hello_timeout_ms = 5000;   // so lange darf eine Verbindung ohne gültiges Hello offen bleiben
};

struct SinkServerStats {
  std::uint64_t connections_accepted = 0;
  std::uint64_t hellos_rejected = 0;      // ungültiges Hello, kein Hello rechtzeitig, falsche erste Nachricht
  std::uint64_t protocol_violations = 0;  // nach dem Hello: unlesbare/ungültige Nachricht, zweites Hello, Framing-Fehler
  std::uint64_t sinks_replaced = 0;       // durch gleichen Namen verdrängt (alte Verbindung geschlossen)
  std::size_t sinks_active = 0;           // angemeldet und noch verbunden
};

// Ablauf je Verbindung und Regeln (test_divider.cpp):
//  1. Lauscht NUR auf 127.0.0.1. Jede angenommene Verbindung bekommt TCP_NODELAY.
//  2. Die ERSTE Nachricht muss ein gültiges SinkHello sein ([ValidateHello]); sonst wird die Verbindung geschlossen
//     (hellos_rejected++). Kommt innerhalb von options.hello_timeout_ms keine, ebenfalls.
//  3. Gültiges Hello: Router::Register(name, Subscription, Port der Verbindung). Das Ziel bekommt sofort die Cache-Stände seiner
//     Universen (Router). Ein Ziel mit gleichem Namen wird verdrängt: seine Verbindung wird geschlossen (sinks_replaced++).
//  4. Danach sind nur noch SinkUpdate-Nachrichten erlaubt (ersetzen die Zuordnung; ungültige Universen -> Verletzung).
//     Alles andere (zweites Hello, unlesbar, Framing-Fehler, Länge 0 oder > 65536) schließt die Verbindung (protocol_violations++).
//  5. Rahmen vom Router gehen als `4 Bytes Länge + DmxFrame` (dmx_link.proto) an das Ziel. Alle Rahmen, die sich bis zum
//     nächsten Schreiben angesammelt haben, gehen in EINEM send() hinaus (aufsteigend nach Universum); je Universum zählt nur
//     der neueste. Das Schreiben blockiert nie die anderen Ziele und nie den Router.
//  6. Verbindung weg (EOF, Fehler, Verletzung, Verdrängung, Stop): Router::Unregister, dadurch Rückfall der Universen an
//     all_remaining-Ziele.
//  7. Stop() ist idempotent und kehrt auch bei hängenden Verbindungen zügig zurück (< 1 s); danach ist kein Ziel mehr im Router.
class SinkServer {
 public:
  SinkServer(Router& router, SinkMessageParser parser = parseSinkMessage, SinkServerOptions options = {},
             DmxFrameSerializer serializer = archx::dmx::link::serializeDmxFrame);
  ~SinkServer();   // ruft Stop()
  SinkServer(const SinkServer&) = delete;
  SinkServer& operator=(const SinkServer&) = delete;

  bool Start(std::uint16_t port);   // 0 = frei wählen. false: schon gestartet oder Port nicht bindbar
  std::uint16_t port() const { return port_; }
  void Stop();
  SinkServerStats Stats() const;

 private:
  class Connection;   // eine Ziel-Verbindung (SinkPort des Routers); Definition in sink_server.cpp
  void AcceptLoop();

  Router& router_;
  SinkMessageParser parser_;
  SinkServerOptions options_;
  DmxFrameSerializer serializer_;

  // Vorschlag für den Zustand (anpassen, wenn du es anders löst).
  archx::dmx::link::UniqueFd listen_, wake_read_, wake_write_;   // Pipe zum Wecken von accept()
  std::thread accept_thread_;
  mutable std::mutex mutex_;                                      // schützt connections_
  std::vector<std::shared_ptr<Connection>> connections_;
  std::atomic<bool> running_{false};
  std::atomic<std::uint64_t> accepted_{0}, hellos_rejected_{0}, violations_{0}, replaced_{0};
  std::atomic<std::size_t> active_{0};
  std::uint16_t port_ = 0;
};

}  // namespace archx::divider
