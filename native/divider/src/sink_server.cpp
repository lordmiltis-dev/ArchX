#include "../include/divider/sink_server.h"

#include <arpa/inet.h>
#include <netinet/in.h>
#include <netinet/tcp.h>
#include <poll.h>
#include <fcntl.h>
#include <sys/socket.h>

#include "../../dmx/include/link/frame_codec.h"
#include "../include/divider/todo.h"

namespace archx::divider {

SinkServer::SinkServer(Router& router, SinkMessageParser parser, SinkServerOptions options, DmxFrameSerializer serializer)
    : router_(router), parser_(std::move(parser)), options_(options), serializer_(std::move(serializer)) {}

SinkServer::~SinkServer() { Stop(); }

// ---------------------------------------------------------------------------------------------------------------------
// Die Klasse Connection (eine Ziel-Verbindung) schreibst du in DIESER Datei, nach diesem Muster:
//
//   class SinkServer::Connection : public SinkPort {
//    public:
//     Connection(SinkServer& server, int fd);            // fd = angenommener Socket; legt die Wecker-Pipe an (nicht blockierend)
//     void Start();                                      // startet den Thread, der Run() ausführt
//     void Join();                                       // wartet auf das Ende des Threads
//     void Close();                                      // von außen: closing_ = true und wecken (Stop(), Verdrängung)
//     bool done() const;                                 // Thread ist fertig (zum Aufräumen im Accept-Thread)
//     SinkId sink_id() const;                            // 0, solange nicht angemeldet (std::atomic, wird von anderen Threads gelesen)
//     void Deliver(std::uint16_t universe, const UniverseData& data) override;   // SinkPort: pending_.Set(...) unter eigenem
//                                                        // Mutex und wecken. NIE blockieren, NIE in den Router zurückrufen.
//    private:
//     void Run();
//     ... fd_, Wecker-Pipe, thread_, closing_/done_ (atomic), sink_id_ (atomic), pending_mutex_, PendingFrames pending_ ...
//   };
//
// Run() ist EINE Schleife je Verbindung mit poll() über [Socket (POLLIN, bei offenem Ausgabepuffer auch POLLOUT), Wecker]:
//
//   Zustand: FrameDecoder decoder; bool registered = false; Ausgabepuffer std::vector<uint8_t> out + Versatz off;
//            Frist für das Hello: jetzt + options_.hello_timeout_ms.
//   Jede Runde:
//     1. closing_ gesetzt -> Schleife verlassen.
//     2. Ist registered und der Ausgabepuffer leer: pending_.Take() (unter pending_mutex_), jeden Rahmen als
//        DmxFrame{universe, 512 Bytes} mit serializer_ serialisieren und mit encodeFrame (aus frame_codec.h) an `out` hängen
//        (alle in EINEN Puffer: ein einziges send() für den ganzen Stapel).
//     3. Ausgabepuffer nicht leer: send(fd_, ..., MSG_DONTWAIT | MSG_NOSIGNAL); Versatz fortschreiben; EAGAIN ist kein Fehler
//        (dann in poll auf POLLOUT warten), andere Fehler beenden die Verbindung. Solange nicht alles raus ist, wird NICHT
//        neu aufgenommen: neue Rahmen sammeln sich in pending_ (je Universum nur der neueste) - das hält den Speicher klein.
//     4. poll(): Timeout = bis zur Hello-Frist, solange nicht registriert, sonst unendlich. Frist abgelaufen ->
//        ++hellos_rejected_ und Schleife verlassen.
//     5. Wecker lesbar: Pipe leer lesen (nicht blockierend). Socket lesbar: recv(MSG_DONTWAIT); 0 oder Fehler -> Ende.
//        Bytes durch decoder.feed(); für jede fertige Payload HandlePayload (unten); false -> Ende. Hat feed() false geliefert
//        (Framing-Fehler), NACH den fertigen Rahmen: Verletzung zählen (vor dem Hello: hellos_rejected_, danach violations_) -> Ende.
//   Nach der Schleife: registered -> router_.Unregister(sink_id_) und --active_; fd schließen; done_ = true.
//
// HandlePayload(payload):
//   msg = parser_(...); nullopt -> Verletzung (s. o.), false.
//   Nicht registriert: nur ein SinkHello ist erlaubt. ValidateHello(hello) liefert einen Fehler -> ++hellos_rejected_, false.
//     Sonst Subscription bauen (jedes Universum in std::set<uint16_t>), router_.Register(name, sub, this) -> Registration;
//     registered = true; sink_id_ = reg.id; ++active_.
//     Hat reg.replaced einen Wert: ++replaced_ und die Verbindung mit dieser sink_id() in connections_ finden (unter mutex_)
//     und Close() aufrufen. Achtung: nicht sich selbst schließen.
//   Registriert: nur SinkUpdate erlaubt. ValidateUniverses(...) Fehler -> ++violations_, false. Sonst router_.Update(sink_id_, sub).
//     Ein Hello oder etwas anderes -> ++violations_, false.
//
// FALLEN (alle haben einen Test in test_divider.cpp)
//   * Pro Verbindung ein EIGENER Thread: ein totes/langsames Ziel darf weder den Router noch andere Ziele aufhalten.
//   * Deliver() wird vom Router MIT gehaltenem Router-Lock aufgerufen: kein blockierendes send(), kein Router-Aufruf.
//   * Nach Router::Unregister (am Ende von Run) darf der Router den Port nicht mehr aufrufen; deshalb wird die Connection erst
//     NACH Run() zerstört (Join) und nie vorher aus connections_ gelöscht.
//   * Ein ersetztes Ziel meldet sich beim Beenden mit seiner alten Id ab: Router::Unregister ignoriert unbekannte Ids.
//   * TCP_NODELAY auf jeder angenommenen Verbindung (setsockopt, IPPROTO_TCP): ohne das hält Nagle kleine Folgeschreibvorgänge zurück.
//   * Stop() muss auch Verbindungen beenden, die in poll hängen (Wecker) oder deren Gegenseite nie liest (nicht blockierend senden).
// ---------------------------------------------------------------------------------------------------------------------

  class SinkServer::Connection : public SinkPort {
  public:
  Connection(SinkServer& server, int fd)
      : server_(server), fd_(fd) {
    int one = 1;
    ::setsockopt(fd_.get(), IPPROTO_TCP, TCP_NODELAY, &one, sizeof(one));

    int wake_fds[2] = {-1, -1};
    if (::pipe2(wake_fds, O_CLOEXEC | O_NONBLOCK) == 0) {
      wake_read_.reset(wake_fds[0]);
      wake_write_.reset(wake_fds[1]);
    }
  }

  void Start() {
    thread_ = std::thread([this] { Run(); });
  }

  void Join() {
    if (thread_.joinable()) {
      thread_.join();
    }
  }

  void Close() {
    closing_.store(true);
    Wake();
  }

  bool done() const { return done_.load(); }
  SinkId sink_id() const { return sink_id_.load(); }

  void Deliver(std::uint16_t universe, const UniverseData& data) override {
    {
      std::lock_guard<std::mutex> lock(pending_mutex_);
      pending_.Set(universe, data);
    }
    Wake();
  }

 private:
  void Wake() {
    if (!wake_write_) {
      return;
    }
    const char b = 1;
    (void)::write(wake_write_.get(), &b, 1);
  }

  void DrainWake() {
    if (!wake_read_) {
      return;
    }
    char buf[64];
    while (::read(wake_read_.get(), buf, sizeof(buf)) > 0) {
    }
  }

  bool HandlePayload(const std::vector<std::uint8_t>& payload, bool& registered) {
    auto msg = server_.parser_(payload.data(), payload.size());
    if (!msg) {
      if (!registered) {
        ++server_.hellos_rejected_;
      } else {
        ++server_.violations_;
      }
      return false;
    }

    if (!registered) {
      const auto* hello = std::get_if<SinkHello>(&*msg);
      if (!hello || ValidateHello(*hello).has_value()) {
        ++server_.hellos_rejected_;
        return false;
      }

      Subscription sub;
      sub.all_remaining = hello->all_remaining;
      for (std::uint16_t u : hello->universes) {
        sub.universes.insert(u);
      }

      auto reg = server_.router_.Register(hello->name, sub, this);
      registered = true;
      sink_id_.store(reg.id);
      ++server_.active_;

      if (reg.replaced.has_value()) {
        ++server_.replaced_;
        const SinkId old_id = *reg.replaced;
        std::shared_ptr<Connection> victim;
        {
          std::lock_guard<std::mutex> lock(server_.mutex_);
          for (const auto& conn : server_.connections_) {
            if (conn.get() != this && conn->sink_id() == old_id) {
              victim = conn;
              break;
            }
          }
        }
        if (victim) {
          victim->Close();
        }
      }
      return true;
    }

    const auto* update = std::get_if<SinkUpdate>(&*msg);
    if (!update || ValidateUniverses(update->universes).has_value()) {
      ++server_.violations_;
      return false;
    }

    Subscription sub;
    sub.all_remaining = update->all_remaining;
    for (std::uint16_t u : update->universes) {
      sub.universes.insert(u);
    }
    server_.router_.Update(sink_id_.load(), sub);
    return true;
  }

  void Run() {
    using Clock = std::chrono::steady_clock;
    dmx::link::FrameDecoder decoder;
    bool registered = false;
    std::vector<std::uint8_t> out;
    std::size_t off = 0;
    const auto deadline =
        Clock::now() + std::chrono::milliseconds(server_.options_.hello_timeout_ms);

    while (!closing_.load()) {
      if (registered && off == out.size()) {
        out.clear();
        off = 0;
        std::vector<std::pair<std::uint16_t, UniverseData>> batch;
        {
          std::lock_guard<std::mutex> lock(pending_mutex_);
          batch = pending_.Take();
        }
        for (const auto& [universe, data] : batch) {
          archx::dmx::link::DmxFrame frame;
          frame.universe = universe;
          frame.data.assign(data.begin(), data.end());
          const auto serialized = server_.serializer_(frame);
          const auto encoded = dmx::link::encodeFrame(serialized);
          out.insert(out.end(), encoded.begin(), encoded.end());
        }
      }

      if (off < out.size()) {
        const ssize_t sent =
            ::send(fd_.get(), out.data() + off, out.size() - off, MSG_DONTWAIT | MSG_NOSIGNAL);
        if (sent > 0) {
          off += static_cast<std::size_t>(sent);
          if (off == out.size()) {
            out.clear();
            off = 0;
          }
        } else if (sent < 0 && errno != EAGAIN && errno != EWOULDBLOCK && errno != EINTR) {
          break;
        }
      }

      int timeout_ms = -1;
      if (!registered) {
        const auto remaining =
            std::chrono::duration_cast<std::chrono::milliseconds>(deadline - Clock::now()).count();
        if (remaining <= 0) {
          ++server_.hellos_rejected_;
          break;
        }
        timeout_ms = static_cast<int>(remaining);
      }

      pollfd fds[2]{};
      fds[0].fd = fd_.get();
      fds[0].events = POLLIN | (off < out.size() ? POLLOUT : 0);
      fds[1].fd = wake_read_ ? wake_read_.get() : -1;
      fds[1].events = POLLIN;

      const int rc = ::poll(fds, 2, timeout_ms);
      if (rc < 0) {
        if (errno == EINTR) {
          continue;
        }
        break;
      }
      if (rc == 0) {
        if (!registered) {
          ++server_.hellos_rejected_;
          break;
        }
        continue;
      }

      if (fds[1].revents & POLLIN) {
        DrainWake();
      }

      if (fds[0].revents & (POLLIN | POLLHUP | POLLERR)) {
        std::uint8_t buf[4096];
        const ssize_t n = ::recv(fd_.get(), buf, sizeof(buf), MSG_DONTWAIT);
        if (n == 0) {
          break;
        }
        if (n < 0) {
          if (errno != EAGAIN && errno != EWOULDBLOCK && errno != EINTR) {
            break;
          }
        } else {
          std::vector<std::vector<std::uint8_t>> payloads;
          const bool ok = decoder.feed(buf, static_cast<std::size_t>(n), payloads);
          bool keep_going = true;
          for (const auto& payload : payloads) {
            if (!HandlePayload(payload, registered)) {
              keep_going = false;
              break;
            }
          }
          if (!keep_going) {
            break;
          }
          if (!ok) {
            if (!registered) {
              ++server_.hellos_rejected_;
            } else {
              ++server_.violations_;
            }
            break;
          }
        }
      }
    }

    if (registered) {
      server_.router_.Unregister(sink_id_.load());
      --server_.active_;
    }
    fd_.reset();
    done_.store(true);
  }

  SinkServer& server_;
  archx::dmx::link::UniqueFd fd_;
  archx::dmx::link::UniqueFd wake_read_;
  archx::dmx::link::UniqueFd wake_write_;
  std::thread thread_;
  std::atomic<bool> closing_{false};
  std::atomic<bool> done_{false};
  std::atomic<SinkId> sink_id_{0};
  std::mutex pending_mutex_;
  PendingFrames pending_;
};



bool SinkServer::Start(std::uint16_t port) {
  // ZIEL: Auf 127.0.0.1:port lauschen und den Accept-Thread starten.
  // SCHRITTE: 1. running_ schon true -> false.  2. socket(AF_INET, SOCK_STREAM | SOCK_CLOEXEC), SO_REUSEADDR, bind an
  //   htonl(INADDR_LOOPBACK) (NICHT INADDR_ANY!), listen.  3. getsockname -> port_ (wichtig bei port 0).  4. pipe2(O_CLOEXEC) als
  //   Wecker für den Accept-Thread.  5. running_ = true; accept_thread_ = std::thread([this] { AcceptLoop(); }); return true.
  //   Bei jedem Fehler alles wieder schließen und false zurückgeben.
  // FALLE: Nur Loopback: ein Divider auf 0.0.0.0 wäre aus dem Netzwerk erreichbar (Test: listens_on_loopback_only).
  // TEST: test_divider.cpp (start_*, a_busy_*, listens_on_loopback_only)

    if (running_) {
      return false;
    }

    archx::dmx::link::UniqueFd listen_fd(::socket(AF_INET, SOCK_STREAM | SOCK_CLOEXEC, 0));
    if (!listen_fd) {
      return false;
    }

    int reuse = 1;
    if (::setsockopt(listen_fd.get(), SOL_SOCKET, SO_REUSEADDR, &reuse, sizeof(reuse)) != 0) {
      return false;
    }

    sockaddr_in addr{};
    addr.sin_family = AF_INET;
    addr.sin_port = htons(port);
    addr.sin_addr.s_addr = htonl(INADDR_LOOPBACK);
    if (::bind(listen_fd.get(), reinterpret_cast<const sockaddr*>(&addr), sizeof(addr)) != 0) {
      return false;
    }

    if (::listen(listen_fd.get(), SOMAXCONN) != 0) {
      return false;
    }

    sockaddr_in bound{};
    socklen_t bound_len = sizeof(bound);
    if (::getsockname(listen_fd.get(), reinterpret_cast<sockaddr*>(&bound), &bound_len) != 0) {
      return false;
    }

    int wake_fds[2] = {-1, -1};
    if (::pipe2(wake_fds, O_CLOEXEC) != 0) {
      return false;
    }
    archx::dmx::link::UniqueFd wake_read(wake_fds[0]);
    archx::dmx::link::UniqueFd wake_write(wake_fds[1]);

    listen_ = std::move(listen_fd);
    wake_read_ = std::move(wake_read);
    wake_write_ = std::move(wake_write);
    port_ = ntohs(bound.sin_port);
    running_ = true;

    try {
      accept_thread_ = std::thread([this] { AcceptLoop(); });
    } catch (...) {
      running_ = false;
      port_ = 0;
      listen_.reset();
      wake_read_.reset();
      wake_write_.reset();
      return false;
    }
    return true;
  }


void SinkServer::AcceptLoop() {
  // ZIEL: Verbindungen annehmen, für jede eine Connection anlegen und starten; fertige Connections aufräumen.
  // SCHRITTE: Schleife solange running_: poll([Wecker, listen_], Timeout 100 ms).
  //   a) Jede Runde: connections_ (unter mutex_) durchgehen; done() -> Join() und aus dem Vektor nehmen (so wachsen tote
  //      Verbindungen nicht an; ein Ziel, das sich oft neu verbindet, würde sonst Threads anhäufen).
  //   b) Wecker lesbar -> Schleife verlassen. listen_ lesbar -> accept4(SOCK_CLOEXEC); TCP_NODELAY setzen; ++accepted_;
  //      auto conn = std::make_shared<Connection>(*this, fd); in connections_ legen (unter mutex_); conn->Start().
  // FALLE: Start() der Connection erst NACH dem Eintragen in connections_, sonst kann die Verdrängung eine noch nicht
  //   eingetragene Verbindung nicht finden.
  // TEST: test_divider.cpp

  while (running_.load()) {
    pollfd fds[2]{};
    fds[0].fd = wake_read_.get();
    fds[0].events = POLLIN;
    fds[1].fd = listen_.get();
    fds[1].events = POLLIN;

    const int rc = ::poll(fds, 2, 100);

    std::vector<std::shared_ptr<Connection>> finished;
    {
      std::lock_guard<std::mutex> lock(mutex_);
      for (auto it = connections_.begin(); it != connections_.end();) {
        if ((*it)->done()) {
          finished.push_back(std::move(*it));
          it = connections_.erase(it);
        } else {
          ++it;
        }
      }
    }
    for (auto& conn : finished) {
      conn->Join();
    }

    if (rc < 0) {
      if (errno == EINTR) {
        continue;
      }
      break;
    }
    if (rc == 0) {
      continue;
    }

    if (fds[0].revents & POLLIN) {
      break;
    }

    if (fds[1].revents & POLLIN) {
      const int fd = ::accept4(listen_.get(), nullptr, nullptr, SOCK_CLOEXEC);
      if (fd < 0) {
        if (errno == EINTR || errno == EAGAIN || errno == EWOULDBLOCK) {
          continue;
        }
        continue;
      }

      int one = 1;
      ::setsockopt(fd, IPPROTO_TCP, TCP_NODELAY, &one, sizeof(one));
      ++accepted_;

      auto conn = std::make_shared<Connection>(*this, fd);
      {
        std::lock_guard<std::mutex> lock(mutex_);
        connections_.push_back(conn);
      }
      conn->Start();
    }
  }
}

void SinkServer::Stop() {
  // ZIEL: Idempotent beenden, in unter 1 s, auch mit hängenden Verbindungen. Darf nicht werfen.
  // SCHRITTE: 1. if (!running_.exchange(false)) return;  2. Byte in die Wecker-Pipe schreiben; accept_thread_.join().
  //   3. connections_ unter mutex_ in einen lokalen Vektor verschieben; jede Close(); danach jede Join().
  //   4. Deskriptoren schließen (listen_.reset() usw.).
  //   Jede Connection meldet sich am Ende ihres Threads selbst beim Router ab: nach Stop() ist SinkCount() == 0.
  // FALLE: write() auf die Pipe hat warn_unused_result: `if (::write(fd, &b, 1) < 0) { /* egal */ }`.
  // TEST: test_divider.cpp (stop_returns_quickly_and_closes_every_connection)

  if (!running_.exchange(false)) {
    return;
  }

  try {
    if (wake_write_) {
      const char b = 1;
      if (::write(wake_write_.get(), &b, 1) < 1) {}
    }

    if (accept_thread_.joinable()) {
      accept_thread_.join();
    }

    std::vector<std::shared_ptr<Connection>> stopped;
    {
      std::lock_guard<std::mutex> lock(mutex_);
      stopped = std::move(connections_);
      connections_.clear();
    }

    for (auto& conn : stopped) {
      if (conn) {
        conn->Close();
      }
    }
    for (auto& conn : stopped) {
      if (conn) {
        conn->Join();
      }
    }

    listen_.reset();
    wake_read_.reset();
    wake_write_.reset();
  }catch (...){}
}

SinkServerStats SinkServer::Stats() const {
  // SCHRITTE: SinkServerStats s; s.connections_accepted = accepted_; s.hellos_rejected = hellos_rejected_;
  //   s.protocol_violations = violations_; s.sinks_replaced = replaced_; s.sinks_active = active_; return s;
  // TEST: test_divider.cpp (names_and_counts_*, stats_count_*, the_same_name_replaces_*)
  SinkServerStats stats;
  stats.connections_accepted = accepted_;
  stats.hellos_rejected = hellos_rejected_;
  stats.protocol_violations = violations_;
  stats.sinks_replaced = replaced_;
  stats.sinks_active = active_;
  return stats;
}

}  // namespace archx::divider
