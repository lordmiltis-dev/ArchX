#include "../include/link/dmx_output_sink.h"

#include <stdexcept>
#include <vector>

#include "../include/link/todo.h"

namespace archx::dmx::link {

void DmxOutputSink::setFrame(std::uint16_t universe, const UniverseData& data) {
  // ZIEL
  //   Einen vom Master empfangenen Rahmen an die 44-Hz-Sendeschleife (DmxOutput) übergeben.
  //
  // EIN-/AUSGABE (Beispiele)
  //   setFrame(0,     512 x 0x42)  ->  output_.SetFrame(1,     512 x 0x42)   -> Art-Net-Universum 0
  //   setFrame(1,     ...)         ->  output_.SetFrame(2,     ...)          -> Art-Net-Universum 1
  //   setFrame(32767, ...)         ->  output_.SetFrame(32768, ...)          -> Art-Net-Universum 32767 (Maximum)
  //   setFrame(32768, ...)         ->  verworfen, rejectedFrames() == 1      (DmxOutput würde 32769 ablehnen)
  //   setFrame(65535, ...)         ->  verworfen; 65535 + 1 in uint16_t wäre 0 (ungültig!)
  //
  // SCHRITTE
  //   1. Ist universe >= 32768 (also Leitung + 1 > 32768): ++rejected_, return. Das ist die klare Variante.
  //      Ohne diese Prüfung würde Schritt 4 den Fall ebenfalls auffangen (32769 und das überlaufene 0 lehnt
  //      DmxOutput ab), aber die explizite Prüfung zeigt die Absicht und spart den Vektor.
  //   2. Aus data (std::array<uint8_t, 512>) einen std::vector<uint8_t> bauen:
  //        std::vector<std::uint8_t> frame(data.begin(), data.end());
  //      (DmxOutput::SetFrame erwartet einen Vektor und kopiert ihn selbst in seine Map.)
  //   3. output_.SetFrame(static_cast<std::uint16_t>(universe + 1), frame);
  //   4. In try/catch (const std::invalid_argument&): ++rejected_ und NICHT weiterwerfen.
  //
  // FALLEN
  //   * Ausnahmen dürfen diese Funktion nie verlassen: Sie läuft im Netzwerk-Thread des LinkServer,
  //     eine nicht abgefangene Ausnahme beendet das ganze Programm (std::terminate).
  //   * Nicht in Vektoren mit 511 oder 513 Werten kopieren: immer genau kUniverseSize (512).
  //   * Mindestens EINE der beiden Absicherungen (Schritt 1 oder 4) muss da sein; die Tests akzeptieren beide Lösungen,
  //     weil nach außen dasselbe sichtbar ist (verworfen und gezählt).
  //   * Hier NICHT loggen oder blockieren: der Aufruf liegt auf dem Weg jedes Rahmens (bis 44x pro Sekunde je Universum).
  //
  // TEST
  //   test_dmx_output_sink.cpp: Universen-Zuordnung (0, 1, 32767), alle 512 Bytes, neuer Rahmen ersetzt alten,
  //   Universen 32768 und 65535 werden ohne Ausnahme verworfen und gezählt.

  if (universe >= 32768) {
    ++rejected_;
    return;
  }

  try {
    std::vector<std::uint8_t> frame(data.begin(), data.end());
    output_.SetFrame(static_cast<std::uint16_t>(universe + 1), frame);
  }catch (const std::invalid_argument&) {
    rejected_++;
  }
}

}  // namespace archx::dmx::link
