#pragma once
// Der DMX-Submaster als Ziel des Dividers:
//   Divider --TCP--> DividerClient --> DmxOutputSink --> DmxOutput --UDP--> Art-Net-Ziel
#include <cstdint>

#include "../../../dmx/include/link/dmx_output_sink.h"
#include "../../../dmx/ArtNet/dmx_output.h"
#include "divider_client.h"
#include "dmx_sink_config.h"

namespace archx::divider {

class DmxDividerSubmaster {
 public:
  explicit DmxDividerSubmaster(DmxSinkConfig config, archx::dmx::link::PayloadParser parser = archx::dmx::link::parseDmxFrame,
                               SinkHelloSerializer hello_serializer = serializeSinkHello,
                               SinkUpdateSerializer update_serializer = serializeSinkUpdate);
  ~DmxDividerSubmaster();   // ruft Stop(); darf nicht werfen
  DmxDividerSubmaster(const DmxDividerSubmaster&) = delete;
  DmxDividerSubmaster& operator=(const DmxDividerSubmaster&) = delete;

  // Startet zuerst die Sendeschleife, dann den Client. Zweiter Aufruf: std::logic_error. Scheitert die Sendeschleife
  // (std::runtime_error von DmxOutput::Start), läuft danach nichts.
  void Start();
  // Stoppt zuerst den Client, dann die Sendeschleife. Idempotent, wirft nicht.
  void Stop();

  bool connected() const { return client_.connected(); }
  std::uint64_t connections() const { return client_.connections(); }
  std::uint64_t PacketsSent() const { return output_.PacketsSent(); }
  std::uint64_t RejectedFrames() const { return sink_.rejectedFrames(); }
  void UpdateSubscription(std::vector<std::uint32_t> universes, bool all_remaining) {
    client_.UpdateSubscription(std::move(universes), all_remaining);
  }

 private:
  DmxSinkConfig config_;
  // REIHENFOLGE ist Absicht (rückwärts zerstört): Client (liest, ruft Sink) zuerst weg, dann Sink, dann Ausgabe.
  archx::DmxOutput output_;
  archx::dmx::link::DmxOutputSink sink_;
  DividerClient client_;
  bool started_ = false;
};

}  // namespace archx::divider
