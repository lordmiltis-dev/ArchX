#pragma once
// Der komplette DMX-Submaster als Klasse (testbar ohne eigenen Prozess):
//   Master --TCP--> LinkServer --> DmxOutputSink --> DmxOutput --UDP--> Art-Net-Ziel
#include <cstdint>

#include "../../ArtNet/dmx_output.h"
#include "dmx_frame_proto.h"
#include "dmx_output_sink.h"
#include "link_server.h"
#include "submaster_config.h"

namespace archx::dmx::link {

class DmxSubmaster {
 public:
  // parser: nur für Tests austauschbar; Standard ist der Protobuf-Parser.
  explicit DmxSubmaster(SubmasterConfig config, PayloadParser parser = parseDmxFrame);
  ~DmxSubmaster();  // ruft Stop(); darf nicht werfen
  DmxSubmaster(const DmxSubmaster&) = delete;
  DmxSubmaster& operator=(const DmxSubmaster&) = delete;

  // Startet zuerst die Sendeschleife, dann den LinkServer.
  //  - zweiter Aufruf: std::logic_error
  //  - Link-Port belegt/nicht bindbar: std::runtime_error, und es läuft danach NICHTS mehr
  //    (die schon gestartete Sendeschleife wird wieder gestoppt)
  //  - Sendesocket nicht anlegbar: std::runtime_error von DmxOutput::Start (ebenfalls nichts übrig)
  void Start();

  // Stoppt zuerst den LinkServer (keine neuen Rahmen), dann die Sendeschleife. Idempotent, wirft nicht.
  void Stop();

  // Der tatsächlich gebundene Link-Port (nach Start; bei link_port == 0 der vom System gewählte).
  std::uint16_t link_port() const { return server_.port(); }

  std::uint64_t PacketsSent() const { return output_.PacketsSent(); }
  std::uint64_t RejectedFrames() const { return sink_.rejectedFrames(); }

 private:
  SubmasterConfig config_;
  // REIHENFOLGE ist Absicht: Member werden in umgekehrter Reihenfolge zerstört. Der Server (liest
  // und ruft den Sink) muss vor Sink und Ausgabe weg sein, der Sink vor der Ausgabe, auf die er zeigt.
  archx::DmxOutput output_;
  DmxOutputSink sink_;
  LinkServer server_;
  bool started_ = false;
};

}  // namespace archx::dmx::link
