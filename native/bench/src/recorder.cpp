#include "../include/bench/recorder.h"

#include <algorithm>

namespace archx::bench {

void LatencyRecorder::OnReceive(std::uint64_t seq, std::int64_t send_ns, std::int64_t recv_ns) {
  // ZIEL
  //   Eine angekommene Probe verbuchen: Duplikat? Reihenfolge? Latenz? Abstand zur vorigen Ankunft?
  //
  // EIN-/AUSGABE (Beispiele)
  //   OnReceive(0, 1000, 1500)  -> Latenz 0.5 µs (500 ns), neue Nummer
  //   OnReceive(0, 1000, 1700)  -> Duplikat: duplicates_++, KEINE zweite Latenz, aber received_ zählt mit
  //   OnReceive(5, ...); OnReceive(3, ...) -> die 3 ist neu, aber kleiner als die höchste gesehene (5): reordered_++
  //   OnReceive(7, 2000, 1900)  -> recv < send: negative_latency_++, nicht in latencies_us_
  //
  // SCHRITTE
  //   1. ++received_.
  //   2. Abstand zur vorigen Ankunft: have_last_ ? recv_ns - last_recv_ns_ : (keiner). Nur wenn >= 0 in
  //      interarrival_us_ (Mikrosekunden, double: ns / 1000.0). Danach last_recv_ns_ = recv_ns; have_last_ = true.
  //      (Das gilt auch für Duplikate: der Abstand zwischen zwei Ankünften ist unabhängig von der Nummer.)
  //   3. seen_.insert(seq).second == false -> ++duplicates_; return.
  //   4. Neue Nummer: ist seq < highest_seq_ -> ++reordered_ (highest_seq_ startet bei 0). Danach
  //      highest_seq_ = std::max(highest_seq_, seq).
  //   5. Latenz = recv_ns - send_ns: < 0 -> ++negative_latency_; sonst (Latenz / 1000.0) in latencies_us_.
  //
  // FALLEN
  //   * highest_seq_ muss nach jeder NEUEN Nummer das MAXIMUM aller gesehenen sein (std::max), nicht die zuletzt gesehene.
  //     Test: 0, 5, 3, 4 -> 3 und 4 sind beide umsortiert (beide kamen nach der 5). Die erste Probe zählt nie als
  //     umsortiert, weil highest_seq_ bei 0 startet und keine Nummer kleiner als 0 ist.
  //   * Zahlen als uint64_t vergleichen, Zeiten als int64_t: nicht mischen (Vorzeichen-Vergleich!).
  //   * Bei 1e6 Aufrufen darf das nicht quadratisch werden (kein Suchen in einer Liste, unordered_set verwenden).
  //
  // TEST
  //   test_bench_recorder.cpp
  ++received_;
  if (have_last_ && recv_ns >= last_recv_ns_) {
    interarrival_us_.push_back(static_cast<double>(recv_ns - last_recv_ns_) / 1000.0);
  }
  last_recv_ns_ = recv_ns;
  have_last_ = true;

  if (!seen_.insert(seq).second) {
    ++duplicates_;
    return;
  }
  if (seq < highest_seq_) ++reordered_;
  highest_seq_ = std::max(highest_seq_, seq);

  const std::int64_t latency_ns = recv_ns - send_ns;
  if (latency_ns < 0) {
    ++negative_latency_;
  } else {
    latencies_us_.push_back(static_cast<double>(latency_ns) / 1000.0);
  }
}

BenchReport LatencyRecorder::Finish(std::uint64_t expected_sent, double duration_s, const std::string& scenario) const {
  // ZIEL
  //   Aus dem Gesammelten den Bericht bauen.
  //
  // EIN-/AUSGABE (Beispiel)
  //   drei Proben mit Nummern 0, 1, 1 und Latenzen 100, 200 µs, expected_sent = 4
  //   -> sent 4, received 3, unique 2, duplicates 1, lost 2, latency_us.count 2, latency_us.max 200
  //
  // SCHRITTE
  //   1. BenchReport r; scenario, duration_s, sent = expected_sent übernehmen.
  //   2. received = received_, unique = seen_.size(), duplicates, reordered, negative_latency, bad_probes, framing_errors.
  //   3. lost = unique < expected_sent ? expected_sent - unique : 0   (nie negativ: Nummern über expected_sent sind kein Verlust).
  //   4. latency_us = Summarize(latencies_us_); interarrival_us = Summarize(interarrival_us_).
  //   5. jitter_us = latency_us.stddev.
  //
  // FALLEN
  //   * Finish ist const und darf den Zustand nicht verändern (Summarize bekommt eine Kopie, das ist gewollt).
  //   * Bei expected_sent == 0 nicht durch 0 teilen (es gibt hier keine Division, aber auch keinen Verlust).
  //
  // TEST
  //   test_bench_recorder.cpp
  BenchReport r;
  r.scenario = scenario;
  r.sent = expected_sent;
  r.duration_s = duration_s;
  r.received = received_;
  r.unique = seen_.size();
  r.duplicates = duplicates_;
  r.reordered = reordered_;
  r.negative_latency = negative_latency_;
  r.bad_probes = bad_probes_;
  r.framing_errors = framing_errors_;
  r.lost = r.unique < expected_sent ? expected_sent - r.unique : 0;
  r.latency_us = Summarize(latencies_us_);
  r.interarrival_us = Summarize(interarrival_us_);
  r.jitter_us = r.latency_us.stddev;
  return r;
}

}  // namespace archx::bench
