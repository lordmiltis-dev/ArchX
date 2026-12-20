#include "../include/bench/pacer.h"

#include <cmath>
#include <stdexcept>
#include <thread>

#include "../include/bench/clock.h"

namespace archx::bench {

std::int64_t TickTimeNs(double hz, std::uint64_t k) {
  // ZIEL
  //   Der Sollzeitpunkt des k-ten Takts, ohne dass sich Rundungsfehler über viele Takte ansammeln.
  //
  // EIN-/AUSGABE (Beispiele)
  //   TickTimeNs(44.0, 0)     -> 0
  //   TickTimeNs(44.0, 44)    -> 1000000000        (genau eine Sekunde, obwohl 1e9/44 nicht aufgeht)
  //   TickTimeNs(1000.0, 1)   -> 1000000
  //   TickTimeNs(100.0, 3)    -> 30000000
  //   TickTimeNs(0.0, 1)      -> std::invalid_argument
  //
  // SCHRITTE
  //   1. hz <= 0, NaN oder unendlich -> std::invalid_argument  (std::isfinite).
  //   2. return std::llround(static_cast<double>(k) * 1e9 / hz);
  //
  // FALLEN
  //   * NICHT eine gerundete Periode mit k multiplizieren (22727273 ns * 44 = 1000000012 ns): erst k * 1e9, dann durch hz.
  //
  // TEST
  //   test_bench_pacer.cpp
  if (!std::isfinite(hz) || hz <= 0.0) {
    throw std::invalid_argument("TickTimeNs: hz must be finite and > 0");
  }
  return std::llround(static_cast<double>(k) * 1e9 / hz);
}

TickPlanner::TickPlanner(double hz) : hz_(hz) {
  // TODO: hz prüfen (wie TickTimeNs: <= 0, NaN, unendlich -> std::invalid_argument).
  //       Tipp: TickTimeNs(hz, 1) aufrufen, es wirft schon für ungültige Werte.
  TickTimeNs(hz, 1);   // throws for invalid rates
}

TickPlan TickPlanner::Next(std::int64_t now_ns) {
  // ZIEL
  //   Entscheiden, welcher Takt als Nächstes dran ist, und zählen, wie viele wir wegen Verspätung übersprungen haben.
  //
  // EIN-/AUSGABE (hz = 100, also Periode 10 ms; next_ steht auf 5, Sollzeit 50 ms)
  //   Next(48 ms)  -> index 5, deadline 50 ms, skipped 0     (pünktlich: warten bis 50 ms)
  //   Next(55 ms)  -> index 5, deadline 50 ms, skipped 0     (5 ms zu spät: wird nachgeholt, kein Überspringen)
  //   Next(60 ms)  -> index 5, deadline 50 ms, skipped 0     (genau eine Periode später: Grenze, noch nachholen)
  //   Next(61 ms)  -> index 6, deadline 60 ms, skipped 1     (mehr als eine Periode: auf den Takt springen,
  //                                                           dessen Fenster 61 ms enthält = floor(61 / 10) = 6)
  //   Next(75 ms)  -> index 7, deadline 70 ms, skipped 2     (danach ist next_ = 8)
  //
  // SCHRITTE
  //   1. deadline = TickTimeNs(hz_, next_);  period_after = TickTimeNs(hz_, next_ + 1).
  //   2. Ist now_ns <= period_after (also höchstens eine Periode nach der Sollzeit): index = next_, skipped = 0.
  //   3. Sonst: index = floor(now_ns * hz_ / 1e9) als uint64_t; falls das kleiner als next_ ist (kann bei Rundung vorkommen),
  //      auf next_ setzen. skipped = index - next_. deadline = TickTimeNs(hz_, index).
  //   4. next_ = index + 1; TickPlan zurückgeben.
  //
  // FALLEN
  //   * "Mehr als eine Periode zu spät" heißt now > Sollzeit(next_ + 1), nicht now > Sollzeit(next_) + gerundete Periode.
  //   * Es darf NIE ein Stoß aus mehreren Takten nachgeholt werden (das würde bei 44 Hz plötzlich 3 Rahmen auf einmal senden).
  //   * Negatives now_ns (Test von vor dem Start): wie pünktlich behandeln (index = next_).
  //
  // TEST
  //   test_bench_pacer.cpp (planner_*).
  TickPlan plan;
  if (now_ns <= TickTimeNs(hz_, next_ + 1)) {
    plan.index = next_;
    plan.deadline_ns = TickTimeNs(hz_, next_);
  } else {
    auto index = static_cast<std::uint64_t>(static_cast<double>(now_ns) * hz_ / 1e9);
    if (index < next_) index = next_;
    plan.index = index;
    plan.skipped = index - next_;
    plan.deadline_ns = TickTimeNs(hz_, index);
  }
  next_ = plan.index + 1;
  return plan;
}

Pacer::Pacer(double hz) : planner_(hz), start_ns_(NowNs()) {}

TickPlan Pacer::WaitNext() {
  // ZIEL
  //   Bis zum nächsten Takt schlafen und den Plan zurückgeben.
  //
  // SCHRITTE
  //   1. now = NowNs() - start_ns_;  plan = planner_.Next(now);
  //   2. Liegt plan.deadline_ns in der Zukunft: bis start + deadline schlafen:
  //        auto wake = std::chrono::steady_clock::time_point(std::chrono::nanoseconds(start_ns_ + plan.deadline_ns));
  //        std::this_thread::sleep_until(wake);
  //   3. return plan;
  //
  // FALLEN
  //   * sleep_until auf einen ABSOLUTEN Zeitpunkt, nicht sleep_for(Periode): sonst addiert sich die Verspätung jedes Takts.
  //   * start_ns_ stammt aus NowNs() (Epoche der steady_clock); time_point(nanoseconds(...)) rechnet in derselben Epoche.
  //
  // TEST
  //   test_bench_pacer.cpp (pacer_*): Anzahl der Takte in 300 ms und keine Drift.
  const TickPlan plan = planner_.Next(NowNs() - start_ns_);
  if (NowNs() - start_ns_ < plan.deadline_ns) {
    std::this_thread::sleep_until(
        std::chrono::steady_clock::time_point(std::chrono::nanoseconds(start_ns_ + plan.deadline_ns)));
  }
  return plan;
}

}  // namespace archx::bench
