#include "../include/divider/divider.h"

#include <stdexcept>

#include "../include/divider/todo.h"

namespace archx::divider {

// Verdrahtung (fertig): Master-Server und Router-Brücke hängen am selben Router wie der Ziel-Server.
Divider::Divider(DividerConfig config, archx::dmx::link::PayloadParser master_parser, SinkMessageParser sink_parser)
    : config_(config),
      master_sink_(router_),
      master_server_(master_sink_, std::move(master_parser)),
      sink_server_(router_, std::move(sink_parser), SinkServerOptions{config.hello_timeout_ms}) {}

Divider::~Divider() { Stop(); }

void Divider::Start() {
  // ZIEL: Beide Server starten; bei einem Fehler nichts laufen lassen.
  // SCHRITTE: 1. started_ -> std::logic_error("Divider already started").
  //   2. sink_server_.Start(config_.sink_port); false -> std::runtime_error("sink_port belegt oder nicht bindbar").
  //   3. master_server_.start(config_.master_port); false -> sink_server_.Stop(); std::runtime_error("master_port ...").
  //   4. started_ = true.
  // WARUM ZUERST DIE ZIELE: Sobald der Master Rahmen schickt, sollen sich schon Ziele anmelden können (und der Router hat
  //   den Cache, falls sie später kommen).
  // FALLE: Nach einem Fehler in Schritt 3 den Ziel-Server wieder stoppen, sonst bleibt ein Port belegt (Test:
  //   a_busy_sink_port_or_master_port_throws_and_leaves_nothing_running).
  // TEST: test_divider.cpp
  if (started_) {
    throw std::logic_error("Divider already started");
  }

  if (!sink_server_.Start(config_.sink_port)) {
    throw std::runtime_error("Failed to start sink server");
  }

  try {
      if (!master_server_.start(config_.master_port)) {
        sink_server_.Stop();
        throw std::runtime_error("Failed to start master server");
      }
  }catch (...) {
    sink_server_.Stop();
    throw;
  }
  started_ = true;
}

void Divider::Stop() {
  // ZIEL: Idempotent und ohne Ausnahme stoppen. SCHRITTE: master_server_.stop();  sink_server_.Stop();  started_ = false;
  // WARUM DIESE REIHENFOLGE: Zuerst keine neuen Rahmen mehr annehmen, dann die Ziele trennen.
  // TEST: test_divider.cpp (stop_*), test_divider_e2e.cpp

  try {
    master_server_.stop();
  }catch (...) {}

  try {
    sink_server_.Stop();
  }catch (...) {}

  started_ = false;
}

DividerStats Divider::Stats() const {
  // SCHRITTE: DividerStats s; s.router = router_.Stats(); s.sinks = sink_server_.Stats();
  //   s.master_connections = master_server_.connectionsAccepted(); return s;
  // TEST: test_divider.cpp (stats_count_frames_and_deliveries)


  DividerStats stats;
  stats.router = router_.Stats();
  stats.sinks = sink_server_.Stats();
  stats.master_connections = master_server_.connectionsAccepted();
  return stats;
}

}  // namespace archx::divider
