#pragma once
// Hilfe für die 2.6-Tests: UDP-Empfänger auf 127.0.0.1 und Auslesen von Art-Net-DMX-Paketen.
// Ergänzt test_support.h (gleicher Ordner).
#include <arpa/inet.h>
#include <netinet/in.h>
#include <poll.h>
#include <sys/socket.h>
#include <unistd.h>

#include <chrono>
#include <cstdint>
#include <cstring>
#include <functional>
#include <optional>
#include <stdexcept>
#include <vector>

#include "test_support.h"

namespace archx::test {

// Ein Art-Net-DMX-Paket (OpCode 0x5000), so wie es auf dem Draht steht.
struct ArtDmx {
  std::uint16_t universe = 0;  // Art-Net-Universum (15 Bit), niedriges Byte zuerst im Paket
  std::uint8_t sequence = 0;
  Bytes data;
};

inline std::optional<ArtDmx> parseArtDmx(const Bytes& p) {
  static const unsigned char id[8] = {'A', 'r', 't', '-', 'N', 'e', 't', 0};
  if (p.size() < 18 || std::memcmp(p.data(), id, 8) != 0) return std::nullopt;
  if (p[8] != 0x00 || p[9] != 0x50) return std::nullopt;   // OpCode 0x5000, niedriges Byte zuerst
  ArtDmx a;
  a.sequence = p[12];
  a.universe = static_cast<std::uint16_t>(p[14] | (p[15] << 8));
  std::size_t len = static_cast<std::size_t>((p[16] << 8) | p[17]);   // Länge: hohes Byte zuerst
  if (p.size() < 18 + len) return std::nullopt;
  a.data.assign(p.begin() + 18, p.begin() + 18 + static_cast<std::ptrdiff_t>(len));
  return a;
}

class UdpReceiver {
 public:
  UdpReceiver() {
    fd_ = ::socket(AF_INET, SOCK_DGRAM, 0);
    if (fd_ < 0) throw std::runtime_error("UDP-Socket nicht anlegbar");
    int big = 1 << 20;
    ::setsockopt(fd_, SOL_SOCKET, SO_RCVBUF, &big, sizeof big);
    sockaddr_in a{};
    a.sin_family = AF_INET;
    a.sin_addr.s_addr = htonl(INADDR_LOOPBACK);
    a.sin_port = 0;
    if (::bind(fd_, reinterpret_cast<sockaddr*>(&a), sizeof a) != 0) throw std::runtime_error("UDP-Bind fehlgeschlagen");
    socklen_t len = sizeof a;
    ::getsockname(fd_, reinterpret_cast<sockaddr*>(&a), &len);
    port_ = ntohs(a.sin_port);
  }
  ~UdpReceiver() { if (fd_ >= 0) ::close(fd_); }
  UdpReceiver(const UdpReceiver&) = delete;
  UdpReceiver& operator=(const UdpReceiver&) = delete;

  std::uint16_t port() const { return port_; }

  // Nächstes Art-Net-DMX-Paket oder nullopt nach timeoutMs. Fremde Pakete werden übersprungen.
  std::optional<ArtDmx> next(int timeoutMs) {
    auto end = std::chrono::steady_clock::now() + std::chrono::milliseconds(timeoutMs);
    for (;;) {
      auto left = std::chrono::duration_cast<std::chrono::milliseconds>(end - std::chrono::steady_clock::now()).count();
      if (left < 0) return std::nullopt;
      pollfd p{fd_, POLLIN, 0};
      if (::poll(&p, 1, static_cast<int>(left)) <= 0) return std::nullopt;
      Bytes buf(2048);
      ssize_t n = ::recv(fd_, buf.data(), buf.size(), 0);
      if (n <= 0) continue;
      buf.resize(static_cast<std::size_t>(n));
      if (auto a = parseArtDmx(buf)) return a;
    }
  }

  // Sammelt Pakete, bis ms Millisekunden vergangen sind.
  std::vector<ArtDmx> collect(int ms) {
    std::vector<ArtDmx> out;
    auto end = std::chrono::steady_clock::now() + std::chrono::milliseconds(ms);
    for (;;) {
      auto left = std::chrono::duration_cast<std::chrono::milliseconds>(end - std::chrono::steady_clock::now()).count();
      if (left <= 0) return out;
      if (auto a = next(static_cast<int>(left))) out.push_back(*a);
    }
  }

  // Wartet auf ein Paket, das pred erfüllt. true, wenn es innerhalb von timeoutMs kam.
  bool waitForPacket(const std::function<bool(const ArtDmx&)>& pred, int timeoutMs = 2000) {
    auto end = std::chrono::steady_clock::now() + std::chrono::milliseconds(timeoutMs);
    for (;;) {
      auto left = std::chrono::duration_cast<std::chrono::milliseconds>(end - std::chrono::steady_clock::now()).count();
      if (left <= 0) return false;
      auto a = next(static_cast<int>(left));
      if (!a) return false;
      if (pred(*a)) return true;
    }
  }

  // Verwirft alles, was schon angekommen ist.
  void flush() {
    for (;;) {
      pollfd p{fd_, POLLIN, 0};
      if (::poll(&p, 1, 0) <= 0) return;
      char c[2048];
      if (::recv(fd_, c, sizeof c, 0) <= 0) return;
    }
  }

 private:
  int fd_ = -1;
  std::uint16_t port_ = 0;
};

inline bool allEqual(const Bytes& b, std::uint8_t v) {
  for (auto x : b) if (x != v) return false;
  return !b.empty();
}

}  // namespace archx::test
