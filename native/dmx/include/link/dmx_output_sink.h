#pragma once
// Brücke zwischen der Netzwerk-Seite (LinkServer/LinkSession) und der Art-Net-Sendeschleife (DmxOutput, Schritt 2.3).
//
// Include-Pfade: bewusst relativ geschrieben, damit es unabhängig von den Include-Verzeichnissen
// in CMake kompiliert. Passe sie an deinen Stil an (z. B. "ArtNet/dmx_output.h").
#include <atomic>
#include <cstdint>

#include "../../ArtNet/dmx_output.h"
#include "frame_sink.h"

namespace archx::dmx::link {

// Nimmt fertige Rahmen vom LinkServer entgegen und legt sie als "letzten Rahmen" in die DmxOutput-Schleife.
//
// Universen-Zählung (wichtig, hier liegt der einzige Umrechnungspunkt):
//   Leitung (Link):  0 .. 32767   (nullbasiert, steht so auch im Art-Net-Paket)
//   DmxOutput:       1 .. 32768   (einsbasiert; DmxOutput zieht beim Senden selbst 1 ab)
//   => DmxOutput::SetFrame(linkUniverse + 1, ...)
//
// Thread-Sicherheit: setFrame() läuft im Netzwerk-Thread des LinkServer, die Sendeschleife in
// DmxOutput liest in einem anderen Thread. DmxOutput::SetFrame schützt das schon mit einem Mutex,
// der Adapter braucht daher kein eigenes Lock.
class DmxOutputSink : public FrameSink {
 public:
  explicit DmxOutputSink(archx::DmxOutput& output) : output_(output) {}

  void setFrame(std::uint16_t universe, const UniverseData& data) override;

  // Wie viele Rahmen der Adapter verworfen hat (Universum außerhalb des Bereichs oder DmxOutput lehnte ab).
  std::uint64_t rejectedFrames() const { return rejected_.load(); }

 private:
  archx::DmxOutput& output_;
  std::atomic<std::uint64_t> rejected_{0};
};

}  // namespace archx::dmx::link
