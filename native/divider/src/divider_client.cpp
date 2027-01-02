#include "../include/divider/divider_client.h"

#include <arpa/inet.h>
#include <fcntl.h>
#include <netinet/in.h>
#include <netinet/tcp.h>
#include <poll.h>
#include <sys/socket.h>

#include <stdexcept>

#include "../../dmx/include/link/frame_codec.h"
#include "../../dmx/include/link/link_session.h"
#include "../include/divider/todo.h"

namespace archx::divider {

DividerClient::DividerClient(DividerClientConfig config, archx::dmx::link::FrameSink& sink, archx::dmx::link::PayloadParser parser,
                             SinkHelloSerializer hello_serializer, SinkUpdateSerializer update_serializer)
    : config_(std::move(config)),
      sink_(sink),
      parser_(std::move(parser)),
      hello_serializer_(std::move(hello_serializer)),
      update_serializer_(std::move(update_serializer)),
      universes_(config_.universes),
      all_remaining_(config_.all_remaining) {}

DividerClient::~DividerClient() { Stop(); }

void DividerClient::Start() {
  // ZIEL: Den Verbindungs-Thread starten.
  // SCHRITTE: 1. if (running_.exchange(true)) throw std::logic_error("already started");  2. pipe2(O_CLOEXEC | O_NONBLOCK) ->
  //   wake_read_/wake_write_ (Fehler: running_ = false; std::runtime_error).  3. thread_ = std::thread([this] { Run(); });
  // TEST: test_divider_client.cpp (start_twice_throws_*)
  if (running_.exchange(true)) {
    throw std::logic_error("DividerClient already started");
  }

  try {
    int wake_fds[2] = {-1, -1};
    if (pipe2(wake_fds, O_CLOEXEC | O_NONBLOCK) == 0 ) {
      wake_read_.reset(wake_fds[0]);
      wake_write_.reset(wake_fds[1]);
    }
  }catch (...) {
    running_ = false;
    throw std::runtime_error("DividerClient::Start() failed");
  }

  try {
    thread_ = std::thread([this] {Run();});
  }catch (...) {
    running_ = false;
    throw std::runtime_error("DividerClient::Start() failed at thread run()");
  }
}

void DividerClient::Stop() {
  // ZIEL: Idempotent beenden (< 1 s), nie werfen, auch ohne vorherigen Start.
  // SCHRITTE: if (!running_.exchange(false)) return;  Byte in wake_write_ schreiben (weckt poll in Run und die Wartepause);
  //   thread_.join();  wake_read_.reset(); wake_write_.reset();
  // FALLE: Run() muss nach dem Wecken wirklich zurückkehren, auch mitten im connect() (nicht blockierend verbinden, siehe Run).
  // TEST: test_divider_client.cpp (stop_is_quick_*, destructor_stops_the_thread)
  if (!running_.exchange(false)) {
    return;
  }
  try {
    if (wake_write_) {
      const char b = 1;
      if (::write(wake_write_.get(), &b, 1) < 0) {
      }
    }
    if (thread_.joinable()) {
      thread_.join();
    }

    wake_read_.reset();
    wake_write_.reset();
  }catch (...) {}

}

void DividerClient::UpdateSubscription(std::vector<std::uint32_t> universes, bool all_remaining) {
  // ZIEL: Neue Zuordnung merken; ist die Verbindung da, sofort ein Update senden; sonst gilt sie im nächsten Hello.
  // SCHRITTE: std::lock_guard<std::mutex> lock(mutex_); universes_ = std::move(universes); all_remaining_ = all_remaining;
  //   if (connected_ && fd_ >= 0): SinkUpdate u{universes_, all_remaining_}; Rahmen = encodeFrame(update_serializer_(u)); komplett senden
  //   (Schleife über send(..., MSG_NOSIGNAL), bis alles raus ist; Fehler ignorieren, Run() bemerkt die tote Verbindung selbst).
  // FALLE: Hello und Update dürfen nie gleichzeitig laufen: beide unter mutex_, und `connected_ = true` in Run() wird ebenfalls
  //   unter mutex_ NACH dem Senden des Hellos gesetzt (sonst kann ein Update VOR dem Hello hinausgehen).
  // TEST: test_divider_client.cpp (update_*, an_update_before_the_first_connect_*, a_subscription_changed_while_disconnected_*)
  std::lock_guard<std::mutex> lock(mutex_);
  universes_ = std::move(universes);
  all_remaining_ = all_remaining;

  if (connected_ && fd_ >= 0) {
    SinkUpdate u{universes_, all_remaining_};
    const auto frame = dmx::link::encodeFrame(update_serializer_(u));

    std::size_t off = 0;
    while (off < frame.size()) {
      const ssize_t sent =
          ::send(fd_, frame.data() + off, frame.size() - off, MSG_NOSIGNAL);
      if (sent > 0) {
        off += static_cast<std::size_t>(sent);
      } else if (sent < 0 && errno == EINTR) {
        continue;
      } else {
        break;
      }
    }
  }
}

void DividerClient::Run() {
  // ZIEL
  //   Immer wieder: verbinden, anmelden, lesen. Bei jedem Abbruch nach der Pause von vorn. Hört nur auf, wenn Stop() gerufen wird.
  //
  // SCHRITTE (eine Runde der äußeren Schleife `while (running_)`)
  //   1. Verbinden: socket(AF_INET, SOCK_STREAM | SOCK_CLOEXEC | SOCK_NONBLOCK), inet_pton(config_.host), connect (nicht blockierend).
  //      EINPROGRESS: poll([Socket POLLOUT, Wecker], 2000 ms), danach SO_ERROR prüfen (0 = verbunden). Wecker lesbar -> Ende.
  //      Misserfolg: Pause (poll auf den Wecker mit config_.reconnect_delay_ms), nächste Runde.
  //   2. Socket wieder blockierend machen (fcntl) und TCP_NODELAY setzen.
  //   3. Unter mutex_: SinkHello bauen (protocol_version = kProtocolVersion, name, type, universes_, all_remaining_ - die AKTUELLEN
  //      Werte), mit hello_serializer_ serialisieren, mit encodeFrame verpacken, in EINEM send() hinausschicken;
  //      danach fd_ = Socket; connected_ = true; ++connections_.   Misslingt das Senden: nächste Runde (ohne connected_).
  //   4. Lesen: archx::dmx::link::LinkSession session(sink_, parser_); Schleife solange running_: poll([Socket, Wecker]);
  //      Wecker lesbar -> Ende; Socket lesbar: recv; <= 0 -> Ende; session.onBytes(...) false (Framing-Fehler) -> Ende.
  //   5. Ende der Verbindung: unter mutex_ connected_ = false; fd_ = -1; Socket schließen; wenn running_: Pause (wie in 1).
  //
  // FALLEN
  //   * Die Pause über poll() auf den Wecker, NICHT sleep_for: sonst dauert Stop() bis zu reconnect_delay_ms.
  //   * Ein blockierendes connect() zu einem nicht antwortenden Rechner hält Stop() minutenlang auf: deshalb nicht blockierend.
  //   * Der FrameSink wird nie geleert (die Ausgabe läuft mit den letzten Rahmen weiter, siehe the_sink_keeps_its_last_frames_*).
  //   * Das Hello gehört in die Runde NACH dem Verbinden, nicht in den Konstruktor: nach einem Neustart muss die zwischenzeitlich
  //     geänderte Zuordnung gelten (Test: a_subscription_changed_while_disconnected_is_used_in_the_next_hello).
  //   * Pro Verbindung eine NEUE LinkSession (alter halber Rahmen darf nicht in die nächste Verbindung rutschen).
  //
  // TEST: test_divider_client.cpp
  ARCHX_TODO("DividerClient::Run");
}

}  // namespace archx::divider
