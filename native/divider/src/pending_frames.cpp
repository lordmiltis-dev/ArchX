#include "../include/divider/pending_frames.h"

#include "../include/divider/todo.h"

namespace archx::divider {

void PendingFrames::Set(std::uint16_t universe, const UniverseData& data) {
  // ZIEL: Den Rahmen vormerken; ein älterer Rahmen desselben Universums wird ersetzt (der neueste gewinnt).
  // SCHRITTE: frames_[universe] = data;   (operator[] + Zuweisung ersetzt; frames_.emplace würde den alten BEHALTEN)
  // FALLE: emplace/insert überschreiben nicht. Test: the_newest_frame_of_a_universe_replaces_the_older_one
  // TEST: test_pending_frames.cpp
  (void)universe;
  (void)data;
  ARCHX_TODO("PendingFrames::Set");
}

std::vector<std::pair<std::uint16_t, UniverseData>> PendingFrames::Take() {
  // ZIEL: Alles Vorgemerkte herausgeben (aufsteigend nach Universum) und den Speicher leeren.
  // SCHRITTE: std::vector<std::pair<std::uint16_t, UniverseData>> out(frames_.begin(), frames_.end()); frames_.clear(); return out;
  //           (std::map ist schon nach Universum sortiert.)
  // FALLE: nach Take() muss empty() true sein, ein zweites Take() liefert einen leeren Vektor.
  // TEST: test_pending_frames.cpp
  ARCHX_TODO("PendingFrames::Take");
}

}  // namespace archx::divider
