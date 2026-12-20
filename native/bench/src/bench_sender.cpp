#include "../include/bench/bench_sender.h"

#include <arpa/inet.h>
#include <netinet/in.h>
#include <netinet/tcp.h>
#include <sys/socket.h>
#include <unistd.h>

#include <cerrno>
#include <chrono>
#include <cstring>
#include <thread>
#include <vector>

#include "../include/bench/clock.h"
#include "../include/bench/pacer.h"
#include "../include/bench/probe.h"
// Rahmenbildung der Link-Leitung wiederverwenden (4 Bytes Länge + Payload):
#include "../../dmx/include/link/frame_codec.h"

namespace archx::bench {

namespace {

// Connects to host:port (IPv4 address), retrying every 10 ms until the timeout. Returns the socket or -1 and sets error.
int ConnectWithTimeout(const SenderOptions& options, std::string& error) {
  sockaddr_in addr{};
  addr.sin_family = AF_INET;
  addr.sin_port = htons(options.port);
  if (inet_pton(AF_INET, options.host.c_str(), &addr.sin_addr) != 1) {
    error = "invalid IPv4 address: " + options.host;
    return -1;
  }
  const auto give_up = std::chrono::steady_clock::now() + std::chrono::milliseconds(options.connect_timeout_ms);
  int last_errno = 0;
  for (;;) {
    const int fd = ::socket(AF_INET, SOCK_STREAM, 0);
    if (fd < 0) {
      error = std::string("socket: ") + std::strerror(errno);
      return -1;
    }
    if (::connect(fd, reinterpret_cast<const sockaddr*>(&addr), sizeof addr) == 0) return fd;
    last_errno = errno;
    ::close(fd);
    if (std::chrono::steady_clock::now() >= give_up) break;
    std::this_thread::sleep_for(std::chrono::milliseconds(10));
  }
  error = "connect to " + options.host + ":" + std::to_string(options.port) + " failed: " + std::strerror(last_errno);
  return -1;
}

// Writes the whole buffer; send() may write less. MSG_NOSIGNAL: a closed receiver is an error, not SIGPIPE.
bool SendAll(int fd, const std::vector<std::uint8_t>& buf, std::string& error) {
  std::size_t off = 0;
  while (off < buf.size()) {
    const ssize_t n = ::send(fd, buf.data() + off, buf.size() - off, MSG_NOSIGNAL);
    if (n < 0) {
      if (errno == EINTR) continue;
      error = std::string("send: ") + std::strerror(errno);
      return false;
    }
    off += static_cast<std::size_t>(n);
  }
  return true;
}

struct StreamState {
  explicit StreamState(const StreamSpec& s) : spec(s), planner(s.hz) {}
  StreamSpec spec;
  TickPlanner planner;
  bool has_plan = false;
  TickPlan plan;
};

}  // namespace

SenderResult RunSender(const Scenario& scenario, const SenderOptions& options) {
  // ZIEL
  //   Ein Szenario genau so auf die Leitung schicken, wie der Master später Rahmen schickt, und dabei jede Nachricht mit
  //   Nummer und Sendezeit versehen.
  //
  // EIN-/AUSGABE (Beispiele)
  //   Szenario dmx_1u_44hz, 1 s        -> sent ~ 44, skipped_ticks 0, connected true
  //   Szenario dmx_64u_44hz_burst, 1 s -> sent ~ 44 * 64 = 2816 (jede Nachricht ein eigenes send())
  //   Szenario dmx_64u_44hz_batched    -> dieselbe Anzahl, aber 44 send()-Aufrufe (je Takt einer mit 64 Rahmen)
  //   niemand lauscht auf dem Port     -> connected false, error "...", sent 0, KEINE Ausnahme
  //
  // SCHRITTE
  //   1. Verbinden: socket(AF_INET, SOCK_STREAM), connect an host:port. Mit Timeout (connect_timeout_ms): nicht blockierend
  //      verbinden und mit poll(POLLOUT) warten, danach SO_ERROR prüfen; oder einfach im Abstand von 10 ms bis zum Zeitlimit
  //      wiederholen. Scheitert alles: SenderResult mit connected = false und error zurückgeben.
  //   2. options.tcp_nodelay: setsockopt(fd, IPPROTO_TCP, TCP_NODELAY, &eins, sizeof eins) (nur wenn true; false lässt Nagle an).
  //   3. Pro Strom einen TickPlanner(hz) anlegen und die nächste Fälligkeit merken (Planner.Next liefert Takt + Sollzeit).
  //      Dauer = options.seconds > 0 ? options.seconds : scenario.seconds. Start = NowNs().
  //   4. Schleife, solange NowNs() - start < Dauer:
  //        a) Den Strom mit der frühesten Sollzeit wählen (bei einem Strom trivial).
  //        b) Bis dahin schlafen (sleep_until auf einen absoluten Zeitpunkt, wie in pacer.cpp).
  //        c) Wurde der Takt übersprungen: skipped_ticks += plan.skipped.
  //        d) Nachrichten dieses Takts senden:
  //             nicht batched: für jede der `burst` Nachrichten: seq++, MakeProbe(seq, NowNs(), size),
  //                            link::encodeFrame(...) und EIN send().
  //             batched:       ts = NowNs() EINMAL nehmen; alle `burst` Nachrichten mit diesem ts und fortlaufender seq in
  //                            einen Puffer hängen; EIN send() für den ganzen Puffer.
  //        e) send in einer Schleife bis alles geschrieben ist (send kann weniger schreiben); MSG_NOSIGNAL verwenden.
  //           Bei einem Fehler: error setzen, Schleife beenden.
  //   5. Ende: shutdown(fd, SHUT_WR) (damit der Empfänger EOF sieht), kurz warten oder direkt close(fd).
  //   6. SenderResult füllen: sent = Zahl der Nachrichten, duration_s = (NowNs() - start) / 1e9.
  //
  // FALLEN
  //   * Die Sequenznummer zählt über ALLE Ströme gemeinsam (ein Zähler), sonst sieht der Empfänger "Duplikate".
  //   * Planner und Pacer nicht mischen: der Pacer schläft selbst, hier brauchst du die Planung mehrerer Ströme und schläfst
  //     einmal bis zur frühesten Fälligkeit.
  //   * Ohne MSG_NOSIGNAL beendet ein geschlossener Empfänger das ganze Programm (SIGPIPE).
  //   * Der Zeitstempel kommt UNMITTELBAR vor dem send(), nicht schon beim Planen: sonst misst du deine eigene Wartezeit.
  //
  // TEST
  //   test_bench_loopback.cpp
  SenderResult result;
  const int fd = ConnectWithTimeout(options, result.error);
  if (fd < 0) return result;
  result.connected = true;

  if (options.tcp_nodelay) {
    const int one = 1;
    ::setsockopt(fd, IPPROTO_TCP, TCP_NODELAY, &one, sizeof one);
  }

  std::vector<StreamState> streams;
  streams.reserve(scenario.streams.size());
  for (const auto& spec : scenario.streams) streams.emplace_back(spec);

  const double seconds = options.seconds > 0 ? options.seconds : scenario.seconds;
  const auto duration_ns = static_cast<std::int64_t>(seconds * 1e9);
  const std::int64_t start = NowNs();
  std::uint64_t seq = 0;   // one counter for all streams: no gaps, no duplicates at the receiver

  while (!streams.empty()) {
    // Plan every stream that has no pending tick, judged by the current time (a late stream skips ahead here).
    const std::int64_t now = NowNs() - start;
    StreamState* next = nullptr;
    for (auto& st : streams) {
      if (!st.has_plan) {
        st.plan = st.planner.Next(now);
        st.has_plan = true;
      }
      if (next == nullptr || st.plan.deadline_ns < next->plan.deadline_ns) next = &st;
    }
    if (next->plan.deadline_ns >= duration_ns) break;

    if (next->plan.deadline_ns > NowNs() - start) {
      std::this_thread::sleep_until(
          std::chrono::steady_clock::time_point(std::chrono::nanoseconds(start + next->plan.deadline_ns)));
    }
    result.skipped_ticks += next->plan.skipped;
    next->has_plan = false;

    const StreamSpec& spec = next->spec;
    if (spec.batched) {
      const std::int64_t ts = NowNs();   // one timestamp for the whole tick, taken before the buffer is built
      std::vector<std::uint8_t> buf;
      for (int i = 0; i < spec.burst; ++i) {
        const auto frame = archx::dmx::link::encodeFrame(MakeProbe(seq + static_cast<std::uint64_t>(i), ts, spec.message_size));
        buf.insert(buf.end(), frame.begin(), frame.end());
      }
      if (!SendAll(fd, buf, result.error)) break;
      seq += static_cast<std::uint64_t>(spec.burst);
      result.sent += static_cast<std::uint64_t>(spec.burst);
    } else {
      bool failed = false;
      for (int i = 0; i < spec.burst; ++i) {
        const auto frame = archx::dmx::link::encodeFrame(MakeProbe(seq, NowNs(), spec.message_size));
        if (!SendAll(fd, frame, result.error)) {
          failed = true;
          break;
        }
        ++seq;
        ++result.sent;
      }
      if (failed) break;
    }
  }

  result.duration_s = static_cast<double>(NowNs() - start) / 1e9;
  ::shutdown(fd, SHUT_WR);   // the receiver sees EOF
  ::close(fd);
  return result;
}

}  // namespace archx::bench
