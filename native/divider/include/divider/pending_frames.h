#pragma once
// Zwischenspeicher "neuester Rahmen je Universum" für ein Ziel: Ein langsames Ziel soll keine Warteschlange aufbauen,
// es bekommt später nur den aktuellen Stand (gleiche Idee wie im DmxLinkClient des Masters).
#include <cstddef>
#include <cstdint>
#include <map>
#include <utility>
#include <vector>

#include "../../../dmx/include/link/frame_sink.h"

namespace archx::divider {

using archx::dmx::link::UniverseData;

class PendingFrames {
 public:
  // Merkt den Rahmen; ein schon vorgemerkter Rahmen desselben Universums wird ERSETZT (der neueste gewinnt).
  void Set(std::uint16_t universe, const UniverseData& data);

  // Liefert alle vorgemerkten Rahmen aufsteigend nach Universum und leert den Speicher.
  std::vector<std::pair<std::uint16_t, UniverseData>> Take();

  bool empty() const { return frames_.empty(); }
  std::size_t size() const { return frames_.size(); }

 private:
  std::map<std::uint16_t, UniverseData> frames_;
};

}  // namespace archx::divider
