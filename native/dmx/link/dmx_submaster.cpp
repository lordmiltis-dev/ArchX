#include "../include/link/dmx_submaster.h"

#include <stdexcept>
#include <utility>

#include "../include/link/todo.h"

namespace archx::dmx::link {

namespace {
// Hilfe (fertig): SubmasterConfig -> DmxOutputConfig.
archx::DmxOutputConfig ToOutputConfig(const SubmasterConfig& c) {
  archx::DmxOutputConfig out;
  out.target_ip = c.target_ip;
  out.port = c.artnet_port;
  out.frames_per_second = c.frames_per_second;
  return out;
}
}  // namespace

DmxSubmaster::DmxSubmaster(SubmasterConfig config, PayloadParser parser)
    : config_(std::move(config)),
      output_(ToOutputConfig(config_)),   // config_ ist als erstes Member schon fertig initialisiert
      sink_(output_),
      server_(sink_, std::move(parser)) {}

DmxSubmaster::~DmxSubmaster() { Stop(); }

void DmxSubmaster::Start() {
  // ZIEL
  //   Alle Teile in der richtigen Reihenfolge starten und bei einem Fehler nichts laufen lassen.
  //
  // SCHRITTE
  //   1. started_ schon true -> throw std::logic_error("DmxSubmaster already started").
  //   2. output_.Start();                     (wirft std::runtime_error, wenn das UDP-Socket fehlt; dann ist nichts gestartet)
  //   3. if (!server_.start(config_.link_port)) {
  //        output_.Stop();                    // sonst bleibt die Sendeschleife als Leiche zurück
  //        throw std::runtime_error("Link-Port ... belegt oder nicht bindbar");
  //      }
  //   4. started_ = true;
  //
  // WARUM DIESE REIHENFOLGE
  //   Zuerst die Ausgabe: Sobald der Server Verbindungen annimmt, können Rahmen schon ankommen, und die
  //   Sendeschleife muss bereit sein, sie weiterzugeben.
  //
  // FALLEN
  //   * Nach einem fehlgeschlagenen Start muss Stop()/der Destruktor trotzdem sicher sein.
  //   * Ein zweiter Start nach einem fehlgeschlagenen ist erlaubt (started_ blieb false).
  //
  // TEST
  //   test_dmx_submaster.cpp: start_twice_throws, start_on_busy_link_port_throws_and_leaves_nothing_running.

  if (started_) {
    throw std::logic_error("DmxSubmaster already started");
  }

  output_.Start();

  if (!server_.start(config_.link_port)) {
    output_.Stop();
    throw std::runtime_error("Link Port allready taken or not bound");
  }

  started_ = true;
}

void DmxSubmaster::Stop() {
  // ZIEL
  //   Sauber herunterfahren, in umgekehrter Startreihenfolge, beliebig oft aufrufbar.
  //
  // SCHRITTE
  //   1. server_.stop();    (idempotent; trennt den Master, beendet den Netzwerk-Thread)
  //   2. output_.Stop();    (idempotent laut dmx_output.h; beendet die Sendeschleife)
  //   3. started_ = false;
  //
  // FALLEN
  //   * Darf nicht werfen (läuft im Destruktor).
  //   * Reihenfolge nicht vertauschen: stoppst du zuerst die Ausgabe, kann der Server noch Rahmen an
  //     einen toten DmxOutput geben.
  //
  // TEST
  //   test_dmx_submaster.cpp: stop_is_idempotent..., stop_returns_quickly_and_silences_the_output.

  server_.stop();
  output_.Stop();
  started_ = false;
}

}  // namespace archx::dmx::link
