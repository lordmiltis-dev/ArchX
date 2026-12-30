#pragma once
// Ziel-Seite (Sink): verbindet sich mit dem Divider, meldet sich an und reicht die empfangenen Rahmen an einen FrameSink weiter.
// Allgemein gehalten, damit später auch der USB-Submaster dieselbe Klasse nutzen kann.
#include <atomic>
#include <cstdint>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#include "../../../dmx/include/link/dmx_frame_proto.h"
#include "../../../dmx/include/link/frame_sink.h"
#include "../../../dmx/include/link/unique_fd.h"
#include "sink_messages.h"

namespace archx::divider {

struct DividerClientConfig {
  std::string host = "127.0.0.1";
  std::uint16_t port = 46102;
  std::string name = "dmx-artnet";
  SinkType type = SinkType::kArtNet;
  std::vector<std::uint32_t> universes;   // ausdrücklich gewünscht
  bool all_remaining = true;
  int reconnect_delay_ms = 500;
};

// Regeln (test_divider_client.cpp):
//  - Start() startet einen Thread, der sich verbindet (bei Misserfolg nach reconnect_delay_ms erneut; die Pause lässt sich
//    durch Stop() sofort abbrechen) und direkt nach dem Verbinden EIN Hello als Rahmen sendet. Die Zuordnung im Hello ist die
//    AKTUELLE (nach UpdateSubscription die geänderte).
//  - Empfangene Bytes gehen durch eine LinkSession (Rahmenzerlegung, DmxFrame lesen, prüfen) an den FrameSink: ungültiger Inhalt
//    wird übersprungen, ein Framing-Fehler beendet die Verbindung.
//  - Verbindung weg (EOF, Fehler, Framing-Fehler): connected() wird false, nach der Pause wird neu verbunden und neu angemeldet.
//    Der FrameSink wird dabei NICHT geleert (die Ausgabe läuft mit den letzten Rahmen weiter).
//  - UpdateSubscription() merkt die neue Zuordnung und schickt, wenn verbunden, sofort eine SinkUpdate-Nachricht.
//  - Stop() ist idempotent, wirft nicht und kehrt auch beim Verbinden/Warten/Lesen zügig zurück (< 1 s).
class DividerClient {
 public:
  DividerClient(DividerClientConfig config, archx::dmx::link::FrameSink& sink,
                archx::dmx::link::PayloadParser parser = archx::dmx::link::parseDmxFrame,
                SinkHelloSerializer hello_serializer = serializeSinkHello,
                SinkUpdateSerializer update_serializer = serializeSinkUpdate);
  ~DividerClient();   // ruft Stop()
  DividerClient(const DividerClient&) = delete;
  DividerClient& operator=(const DividerClient&) = delete;

  void Start();   // zweiter Aufruf: std::logic_error
  void Stop();

  bool connected() const { return connected_.load(); }                  // true: verbunden UND Hello gesendet
  std::uint64_t connections() const { return connections_.load(); }     // wie oft Hello gesendet wurde
  void UpdateSubscription(std::vector<std::uint32_t> universes, bool all_remaining);

 private:
  void Run();

  DividerClientConfig config_;
  archx::dmx::link::FrameSink& sink_;
  archx::dmx::link::PayloadParser parser_;
  SinkHelloSerializer hello_serializer_;
  SinkUpdateSerializer update_serializer_;

  std::atomic<bool> connected_{false};
  std::atomic<std::uint64_t> connections_{0};
  std::atomic<bool> running_{false};
  std::thread thread_;
  // Vorschlag für den weiteren Zustand (anpassen, wenn du es anders löst).
  std::mutex mutex_;                         // schützt die aktuelle Zuordnung, fd_ und das Senden (Hello/Update nie gleichzeitig)
  std::vector<std::uint32_t> universes_;     // aktuelle Zuordnung (Start: aus config_)
  bool all_remaining_ = false;
  int fd_ = -1;                              // aktueller Socket, nur unter mutex_ lesen/schreiben
  archx::dmx::link::UniqueFd wake_read_, wake_write_;   // Pipe: Stop() weckt poll() und die Wartepause
};

}  // namespace archx::divider
