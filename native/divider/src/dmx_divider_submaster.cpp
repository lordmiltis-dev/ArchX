#include "../include/divider/dmx_divider_submaster.h"

#include <stdexcept>

#include "../include/divider/todo.h"

namespace archx::divider {

namespace {
// Hilfe (fertig): DmxSinkConfig -> Einstellungen der Sendeschleife.
archx::DmxOutputConfig ToOutputConfig(const DmxSinkConfig& c) {
  archx::DmxOutputConfig out;
  out.target_ip = c.output.target_ip;
  out.port = c.output.artnet_port;
  out.frames_per_second = c.output.frames_per_second;
  return out;
}
// Hilfe (fertig): DmxSinkConfig -> Einstellungen des Dividers-Clients.
DividerClientConfig ToClientConfig(const DmxSinkConfig& c) {
  DividerClientConfig d;
  d.host = c.divider_host;
  d.port = c.divider_port;
  d.name = c.name;
  d.type = SinkType::kArtNet;
  d.universes.assign(c.universes.begin(), c.universes.end());
  d.all_remaining = c.all_remaining;
  return d;
}
}  // namespace

DmxDividerSubmaster::DmxDividerSubmaster(DmxSinkConfig config, archx::dmx::link::PayloadParser parser,
                                         SinkHelloSerializer hello_serializer, SinkUpdateSerializer update_serializer)
    : config_(std::move(config)),
      output_(ToOutputConfig(config_)),
      sink_(output_),
      client_(ToClientConfig(config_), sink_, std::move(parser), std::move(hello_serializer), std::move(update_serializer)) {}

DmxDividerSubmaster::~DmxDividerSubmaster() { Stop(); }

void DmxDividerSubmaster::Start() {
  // ZIEL: Sendeschleife und Client in der richtigen Reihenfolge starten; bei einem Fehler nichts laufen lassen.
  // SCHRITTE: 1. started_ -> std::logic_error("already started").  2. output_.Start();  (wirft std::runtime_error, wenn das
  //              UDP-Socket fehlt; dann ist nichts gestartet)  3. client_.Start();  4. started_ = true;
  // WARUM ZUERST DIE AUSGABE: Sobald der Client verbunden ist, kommen sofort Rahmen (Cache-Stand); die Sendeschleife muss
  //   dann schon bereit sein.
  // FALLE: Nach einem Fehler in Schritt 2 muss Stop()/der Destruktor trotzdem sicher sein.
  // TEST: test_divider_e2e.cpp
  (void)config_;
  ARCHX_TODO("DmxDividerSubmaster::Start");
}

void DmxDividerSubmaster::Stop() {
  // ZIEL: In umgekehrter Reihenfolge stoppen, beliebig oft aufrufbar, nie werfen.
  // SCHRITTE: client_.Stop();  output_.Stop();  started_ = false;
  // FALLE: Zuerst den Client: sonst liefert er noch Rahmen an eine schon beendete Ausgabe.
  // TEST: test_divider_e2e.cpp (everything_stops_quickly_in_the_right_order)
}

}  // namespace archx::divider
