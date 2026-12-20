#include "../include/bench/report.h"

#include <cstdio>

namespace archx::bench {

// Hilfe (fertig).
std::string Fixed3(double v) {
  char buf[64];
  std::snprintf(buf, sizeof buf, "%.3f", v);
  std::string s(buf);
  for (char& c : s) {
    if (c == ',') c = '.';   // auch bei deutscher Spracheinstellung des Prozesses
  }
  return s;
}

namespace {

// Escapes a string for JSON: quote, backslash, \n \r \t and other control characters below 0x20 as \u00XX.
// Measured values are finite; Fixed3 would print "nan"/"inf" (invalid JSON) for anything else.
std::string Escape(const std::string& in) {
  std::string out;
  for (const char ch : in) {
    const auto c = static_cast<unsigned char>(ch);
    switch (c) {
      case '"': out += "\\\""; break;
      case '\\': out += "\\\\"; break;
      case '\n': out += "\\n"; break;
      case '\r': out += "\\r"; break;
      case '\t': out += "\\t"; break;
      default:
        if (c < 0x20) {
          char buf[8];
          std::snprintf(buf, sizeof buf, "\\u%04x", c);
          out += buf;
        } else {
          out += ch;
        }
    }
  }
  return out;
}

}  // namespace

std::string ToJson(const BenchReport& r) {
  // ZIEL
  //   Den Bericht als EINE JSON-Zeile ausgeben, die tools/bench_summary.py lesen kann.
  //
  // EIN-/AUSGABE (Beispiel, hier mit Zeilenumbrüchen nur zur Lesbarkeit; die echte Ausgabe ist EINE Zeile ohne Leerzeichen)
  //   {"scenario":"x","sent":4,"received":3,"unique":2,"duplicates":1,"reordered":0,"lost":2,"negative_latency":0,
  //    "framing_errors":0,"bad_probes":0,"duration_s":1.500,"jitter_us":50.000,
  //    "latency_us":{"count":2,"min":100.000,"max":200.000,"mean":150.000,"stddev":50.000,"p50":100.000,"p90":200.000,"p99":200.000,"p999":200.000},
  //    "interarrival_us":{ ...gleiche Schlüssel... }}
  //
  // SCHRITTE
  //   1. Hilfsfunktion für Texte: maskiert " -> \", \ -> \\, \n -> \n, \r -> \r, \t -> \t und andere Zeichen < 0x20 als \u00XX
  //      (vier Hexziffern, klein geschrieben).
  //   2. Hilfsfunktion für eine Summary: {"count":N,"min":F,"max":F,"mean":F,"stddev":F,"p50":F,"p90":F,"p99":F,"p999":F}
  //      mit F = Fixed3(...), count als Ganzzahl.
  //   3. Alles in der festen Schlüsselreihenfolge aus report.h aneinanderhängen (std::string, kein Streamen mit Locale).
  //
  // FALLEN
  //   * Ganzzahlen (uint64_t) mit std::to_string, nicht über double (ab 2^53 geht sonst Genauigkeit verloren).
  //   * NaN/unendlich kommt bei sauberen Messwerten nicht vor; wenn doch, Fixed3 würde "nan" schreiben und das JSON
  //     ungültig machen. Behandle es mit "null" oder lass es bewusst so und schreibe das als Kommentar.
  //
  // TEST
  //   test_bench_report.cpp (Gold-String).
  std::string out;
  const auto num = [](std::uint64_t v) { return std::to_string(v); };
  const auto summary = [&](const Summary& s) {
    return "{\"count\":" + num(s.count) + ",\"min\":" + Fixed3(s.min) + ",\"max\":" + Fixed3(s.max) +
           ",\"mean\":" + Fixed3(s.mean) + ",\"stddev\":" + Fixed3(s.stddev) + ",\"p50\":" + Fixed3(s.p50) +
           ",\"p90\":" + Fixed3(s.p90) + ",\"p99\":" + Fixed3(s.p99) + ",\"p999\":" + Fixed3(s.p999) + "}";
  };
  out += "{\"scenario\":\"" + Escape(r.scenario) + "\"";
  out += ",\"sent\":" + num(r.sent);
  out += ",\"received\":" + num(r.received);
  out += ",\"unique\":" + num(r.unique);
  out += ",\"duplicates\":" + num(r.duplicates);
  out += ",\"reordered\":" + num(r.reordered);
  out += ",\"lost\":" + num(r.lost);
  out += ",\"negative_latency\":" + num(r.negative_latency);
  out += ",\"framing_errors\":" + num(r.framing_errors);
  out += ",\"bad_probes\":" + num(r.bad_probes);
  out += ",\"duration_s\":" + Fixed3(r.duration_s);
  out += ",\"jitter_us\":" + Fixed3(r.jitter_us);
  out += ",\"latency_us\":" + summary(r.latency_us);
  out += ",\"interarrival_us\":" + summary(r.interarrival_us);
  out += "}";
  return out;
}

std::string ToText(const BenchReport& r) {
  // ZIEL
  //   Eine lesbare Zusammenfassung für das Terminal.
  //
  // MUSS ENTHALTEN: r.scenario, "lost", "jitter", "p50", "p99", "max" (die Tests suchen danach; der Rest ist frei).
  //
  // SCHRITTE (Vorschlag)
  //   Zeile 1: Szenario und Dauer; Zeile 2: gesendet/empfangen/verloren/Duplikate/umsortiert;
  //   Zeile 3: Latenz in µs mit p50, p90, p99, p999, max; Zeile 4: Jitter und Ankunftsabstand p99.
  //   Mit Fixed3 formatieren.
  //
  // TEST
  //   test_bench_report.cpp
  std::string out;
  out += "Szenario " + r.scenario + ", Dauer " + Fixed3(r.duration_s) + " s\n";
  out += "gesendet " + std::to_string(r.sent) + ", empfangen " + std::to_string(r.received) + ", lost " +
         std::to_string(r.lost) + ", Duplikate " + std::to_string(r.duplicates) + ", umsortiert " +
         std::to_string(r.reordered) + "\n";
  out += "Latenz us: p50 " + Fixed3(r.latency_us.p50) + ", p90 " + Fixed3(r.latency_us.p90) + ", p99 " +
         Fixed3(r.latency_us.p99) + ", p999 " + Fixed3(r.latency_us.p999) + ", max " + Fixed3(r.latency_us.max) + "\n";
  out += "jitter " + Fixed3(r.jitter_us) + " us, Ankunftsabstand p99 " + Fixed3(r.interarrival_us.p99) + " us\n";
  return out;
}

}  // namespace archx::bench
