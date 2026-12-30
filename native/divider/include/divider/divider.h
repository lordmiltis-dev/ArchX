#pragma once
// Der Divider/Assembler (Phase 3): nimmt Rahmen vom Master entgegen und verteilt sie nach der Routing-Tabelle an die Ziele.
//
//   Master --TCP(dmx_link.proto)--> LinkServer --> RouterSink --> Router --> SinkServer --TCP--> Ziele (DMX-Submaster, ...)
//
// Der Master-Port ist derselbe Standard wie bisher beim DMX-Submaster (46101): Der Master (DmxLinkClient) bleibt unverändert.
#include <cstdint>

#include "../../../dmx/include/link/dmx_frame_proto.h"
#include "../../../dmx/include/link/frame_sink.h"
#include "../../../dmx/include/link/link_server.h"
#include "router.h"
#include "sink_server.h"

namespace archx::divider {

struct DividerConfig {
  std::uint16_t master_port = 46101;   // hier verbindet sich der Master (0 = frei wählen, für Tests)
  std::uint16_t sink_port = 46102;     // hier melden sich die Ziele an (0 = frei wählen)
  int hello_timeout_ms = 5000;
};

// Hilfe (fertig): Brücke vom LinkServer (Master-Seite) zum Router.
class RouterSink : public archx::dmx::link::FrameSink {
 public:
  explicit RouterSink(Router& router) : router_(router) {}
  void setFrame(std::uint16_t universe, const archx::dmx::link::UniverseData& data) override { router_.OnFrame(universe, data); }

 private:
  Router& router_;
};

struct DividerStats {
  RouterStats router;
  SinkServerStats sinks;
  std::uint64_t master_connections = 0;
};

class Divider {
 public:
  explicit Divider(DividerConfig config = {}, archx::dmx::link::PayloadParser master_parser = archx::dmx::link::parseDmxFrame,
                   SinkMessageParser sink_parser = parseSinkMessage);
  ~Divider();   // ruft Stop(); darf nicht werfen
  Divider(const Divider&) = delete;
  Divider& operator=(const Divider&) = delete;

  // Startet zuerst den Ziel-Server, dann den Master-Server. Zweiter Aufruf: std::logic_error. Ist einer der Ports nicht
  // bindbar: std::runtime_error, und danach läuft NICHTS mehr (schon gestartete Teile werden gestoppt).
  void Start();
  // Stoppt zuerst den Master-Server (keine neuen Rahmen), dann den Ziel-Server. Idempotent, wirft nicht.
  void Stop();

  std::uint16_t master_port() const { return master_server_.port(); }
  std::uint16_t sink_port() const { return sink_server_.port(); }
  std::size_t SinkCount() const { return router_.SinkCount(); }
  std::vector<std::string> SinkNames() const { return router_.SinkNames(); }
  DividerStats Stats() const;

 private:
  DividerConfig config_;
  // REIHENFOLGE ist Absicht (Member werden rückwärts zerstört): Router zuerst deklarieren, damit er als Letzter stirbt;
  // die Server, die auf ihn zeigen, müssen vorher weg sein.
  Router router_;
  RouterSink master_sink_;
  archx::dmx::link::LinkServer master_server_;
  SinkServer sink_server_;
  bool started_ = false;
};

}  // namespace archx::divider
