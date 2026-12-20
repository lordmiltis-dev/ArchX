#include "../include/bench/stats.h"

#include <algorithm>
#include <cmath>
#include <stdexcept>


namespace archx::bench {

double Percentile(const std::vector<double>& sorted_ascending, double p) {
  // ZIEL
  //   Das p-te Perzentil nach der Nearest-Rank-Methode (kein Mischen zwischen Werten): immer ein tatsächlich
  //   gemessener Wert.
  //
  // EIN-/AUSGABE (Beispiele; Liste = 1, 2, ..., 100)
  //   Percentile(l, 50)   -> 50        (Rang ceil(0.50 * 100) = 50)
  //   Percentile(l, 99)   -> 99
  //   Percentile(l, 100)  -> 100
  //   Percentile(l, 0)    -> 1         (Minimum)
  //   Liste = 1, 2, ..., 1000:  Percentile(l, 99.9) -> 999    <- hier lauert die Falle, siehe unten
  //
  // SCHRITTE
  //   1. Leere Liste, p < 0, p > 100 oder std::isnan(p) -> std::invalid_argument.
  //   2. p == 0 -> sorted_ascending.front().
  //   3. n = Größe; rank = static_cast<std::size_t>(std::ceil(p * n / 100.0 - 1e-9));   // Rang ab 1
  //   4. rank auf 1..n begrenzen (std::clamp) und sorted_ascending[rank - 1] zurückgeben.
  //
  // FALLEN
  //   * Fließkomma: 99.9 / 100 * 1000 ergibt 999.0000000000001, ceil davon ist 1000 statt 999. Deshalb p * n / 100.0
  //     rechnen und die kleine Toleranz (1e-9) abziehen. Der Test "percentile_999_on_1000_values" prüft genau das.
  //   * Die Liste MUSS aufsteigend sortiert sein; das prüfst du hier nicht (Summarize sortiert vorher).
  //
  // TEST
  //   test_bench_stats.cpp
  if (sorted_ascending.empty() || std::isnan(p) || p < 0.0 || p > 100.0) {
    throw std::invalid_argument("Percentile: empty list or p outside 0..100");
  }
  if (p == 0.0) return sorted_ascending.front();
  const auto n = sorted_ascending.size();
  // The small tolerance keeps 99.9 % of 1000 at rank 999 (99.9 * 1000 / 100 is 999.0000000000001 in floating point).
  auto rank = static_cast<std::size_t>(std::ceil(p * static_cast<double>(n) / 100.0 - 1e-9));
  rank = std::clamp<std::size_t>(rank, 1, n);
  return sorted_ascending[rank - 1];
}

Summary Summarize(std::vector<double> samples) {
  // ZIEL
  //   Aus einer Messreihe Anzahl, Minimum, Maximum, Mittelwert, Standardabweichung und die Perzentile berechnen.
  //
  // EIN-/AUSGABE (Beispiele)
  //   {}                          -> count 0, alle Werte 0
  //   {5}                         -> count 1, min = max = mean = p50 = ... = 5, stddev 0
  //   {2, 4, 4, 4, 5, 5, 7, 9}    -> mean 5, stddev 2 (Populations-Standardabweichung: durch N), min 2, max 9
  //   {3, 1, 2}                   -> unsortierte Eingabe geht; min 1, max 3, p50 2
  //
  // SCHRITTE
  //   1. NaN in samples -> std::invalid_argument (std::any_of + std::isnan). Leere Eingabe: Summary{} zurückgeben.
  //   2. std::sort(samples.begin(), samples.end());   (samples ist eine Kopie, die Eingabe des Aufrufers bleibt unverändert)
  //   3. count, min = samples.front(), max = samples.back().
  //   4. mean = Summe / N. Für die Summe long double oder Kahan nutzen, wenn du magst: bei 1e6 Werten ist double ok.
  //   5. stddev = sqrt( Summe((x - mean)^2) / N )   (durch N, nicht durch N-1).
  //   6. p50, p90, p99, p999 = Percentile(samples, 50 / 90 / 99 / 99.9).
  //
  // FALLEN
  //   * Zahlen nicht als float, sondern als double rechnen (Mikrosekunden mit Nachkommastellen).
  //   * Bei Messreihen aus 1e6+ Werten nicht ständig kopieren; EINE Sortierung genügt für alle Perzentile.
  //
  // TEST
  //   test_bench_stats.cpp
  if (std::any_of(samples.begin(), samples.end(), [](double v) { return std::isnan(v); })) {
    throw std::invalid_argument("Summarize: NaN in samples");
  }
  Summary s;
  if (samples.empty()) return s;
  std::sort(samples.begin(), samples.end());
  const auto n = static_cast<double>(samples.size());
  s.count = samples.size();
  s.min = samples.front();
  s.max = samples.back();
  long double sum = 0;
  for (double v : samples) sum += v;
  const auto mean = static_cast<double>(sum / samples.size());
  s.mean = mean;
  long double sq = 0;
  for (double v : samples) sq += static_cast<long double>(v - mean) * (v - mean);
  s.stddev = std::sqrt(static_cast<double>(sq / n));
  s.p50 = Percentile(samples, 50);
  s.p90 = Percentile(samples, 90);
  s.p99 = Percentile(samples, 99);
  s.p999 = Percentile(samples, 99.9);
  return s;
}

}  // namespace archx::bench
