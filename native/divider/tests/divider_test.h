#pragma once
// Hilfe: Mini-Testrahmen und Werkzeuge für die Divider-Tests (ohne Abhängigkeiten).
#include <arpa/inet.h>
#include <netinet/in.h>
#include <poll.h>
#include <sys/socket.h>
#include <unistd.h>

#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <fstream>
#include <functional>
#include <optional>
#include <sstream>
#include <string>
#include <thread>
#include <type_traits>
#include <vector>

#include "../include/divider/sink_messages.h"
#include "../include/divider/todo.h"
#include "../../dmx/include/link/dmx_frame_proto.h"

namespace archx::divtest {

using Bytes = std::vector<std::uint8_t>;

struct CheckFailure : std::runtime_error { using std::runtime_error::runtime_error; };
struct TestCase { const char* name; void (*fn)(); };
inline std::vector<TestCase>& registry() { static std::vector<TestCase> r; return r; }
struct Registrar { Registrar(const char* n, void (*f)()) { registry().push_back({n, f}); } };

template <class T>
std::string show(const T& v) {
  if constexpr (std::is_enum_v<T>) {
    return std::to_string(static_cast<long long>(v));
  } else if constexpr (std::is_same_v<T, Bytes>) {
    static const char* d = "0123456789abcdef";
    std::string s;
    for (std::size_t i = 0; i < v.size() && i < 24; ++i) { s += d[v[i] >> 4]; s += d[v[i] & 15]; }
    return v.size() > 24 ? s + "..(" + std::to_string(v.size()) + " Bytes)" : (s.empty() ? "(leer)" : s);
  } else {
    std::ostringstream o;
    o << v;
    return o.str();
  }
}

#define TEST(name)                                                  \
  static void name();                                               \
  static ::archx::divtest::Registrar registrar_##name(#name, &name); \
  static void name()
#define ARCHX_FAIL_AT(msg) \
  throw ::archx::divtest::CheckFailure(std::string(__FILE__) + ":" + std::to_string(__LINE__) + ": " + (msg))
#define CHECK(cond) do { if (!(cond)) ARCHX_FAIL_AT("CHECK(" #cond ")"); } while (0)
#define CHECK_EQ(a, b)                                                                     \
  do {                                                                                     \
    auto&& va_ = (a);                                                                      \
    auto&& vb_ = (b);                                                                      \
    if (!(va_ == vb_))                                                                     \
      ARCHX_FAIL_AT(std::string("CHECK_EQ(" #a ", " #b "): ") + ::archx::divtest::show(va_) + \
                    " != " + ::archx::divtest::show(vb_));                                 \
  } while (0)
#define CHECK_THROWS(expr, ExcType)                                       \
  do {                                                                    \
    bool thrown_ = false;                                                 \
    try { (void)(expr); } catch (const ExcType&) { thrown_ = true; }       \
    if (!thrown_) ARCHX_FAIL_AT("erwartet " #ExcType " bei " #expr);      \
  } while (0)

inline int runAll() {
  int failed = 0, todo = 0, passed = 0;
  for (auto& t : registry()) {
    try {
      t.fn();
      ++passed;
      std::printf("  ok    %s\n", t.name);
    } catch (const archx::NotImplemented& e) {
      ++todo; ++failed;
      std::printf("  TODO  %s  (%s)\n", t.name, e.what());
    } catch (const std::exception& e) {
      ++failed;
      std::printf("  FAIL  %s\n        %s\n", t.name, e.what());
    }
  }
  std::printf("%d ok, %d fehlgeschlagen (davon %d noch TODO)\n", passed, failed, todo);
  return failed == 0 ? 0 : 1;
}
#define ARCHX_TEST_MAIN() int main() { return ::archx::divtest::runAll(); }

inline bool waitFor(const std::function<bool()>& pred, int timeoutMs = 2000) {
  auto end = std::chrono::steady_clock::now() + std::chrono::milliseconds(timeoutMs);
  while (std::chrono::steady_clock::now() < end) {
    if (pred()) return true;
    std::this_thread::sleep_for(std::chrono::milliseconds(2));
  }
  return pred();
}
inline void sleepMs(int ms) { std::this_thread::sleep_for(std::chrono::milliseconds(ms)); }

inline Bytes fromHex(const std::string& h) {
  Bytes b;
  for (std::size_t i = 0; i + 1 < h.size(); i += 2) b.push_back(static_cast<std::uint8_t>(std::stoi(h.substr(i, 2), nullptr, 16)));
  return b;
}
inline Bytes framed(const Bytes& payload) {
  Bytes o;
  for (int k = 0; k < 4; ++k) o.push_back(static_cast<std::uint8_t>((payload.size() >> (8 * k)) & 0xFF));
  o.insert(o.end(), payload.begin(), payload.end());
  return o;
}
inline Bytes concat(std::initializer_list<Bytes> parts) { Bytes o; for (auto& p : parts) o.insert(o.end(), p.begin(), p.end()); return o; }

// ------------------------------------------------------------------ Referenzwerte (divider_vectors.txt)
struct HelloVector { std::string name; std::uint32_t version; std::uint32_t type; std::vector<std::uint32_t> universes; bool all_remaining; Bytes wire; };
struct UpdateVector { std::string label; std::vector<std::uint32_t> universes; bool all_remaining; Bytes wire; };
struct Vectors { std::vector<HelloVector> hellos; std::vector<UpdateVector> updates; };
inline std::vector<std::uint32_t> parseList(const std::string& s) {
  std::vector<std::uint32_t> v;
  if (s == "-") return v;
  std::stringstream ss(s); std::string part;
  while (std::getline(ss, part, ',')) v.push_back(static_cast<std::uint32_t>(std::stoul(part)));
  return v;
}
inline const Vectors& vectors() {
  static Vectors v = [] {
    Vectors out;
    std::ifstream in(ARCHX_DIVIDER_VECTORS_PATH);
    if (!in) throw std::runtime_error(std::string("Referenzdatei nicht lesbar: ") + ARCHX_DIVIDER_VECTORS_PATH);
    std::string line;
    while (std::getline(in, line)) {
      if (line.empty() || line[0] == '#') continue;
      std::vector<std::string> f; std::stringstream ss(line); std::string part;
      while (std::getline(ss, part, '|')) f.push_back(part);
      if (f[0] == "hello" && f.size() == 7)
        out.hellos.push_back({f[1] == "-" ? "" : f[1], static_cast<std::uint32_t>(std::stoul(f[2])), static_cast<std::uint32_t>(std::stoul(f[3])), parseList(f[4]), f[5] == "1", fromHex(f[6])});
      else if (f[0] == "update" && f.size() == 5)
        out.updates.push_back({f[1], parseList(f[2]), f[3] == "1", fromHex(f[4])});
    }
    if (out.hellos.empty() || out.updates.empty()) throw std::runtime_error("Referenzdatei leer/unlesbar");
    return out;
  }();
  return v;
}

// ------------------------------------------------------------------ unabhängige Test-Kodierung (kein protobuf)
// Format der Test-Nachrichten (nur für die Tests): Text "H|name|version|type|u1,u2|all" bzw. "U|u1,u2|all".
inline Bytes testHelloBytes(const std::string& name, std::uint32_t version, std::uint32_t type, const std::vector<std::uint32_t>& u, bool all) {
  std::string s = "H|" + name + "|" + std::to_string(version) + "|" + std::to_string(type) + "|";
  for (std::size_t i = 0; i < u.size(); ++i) s += (i ? "," : "") + std::to_string(u[i]);
  s += std::string("|") + (all ? "1" : "0");
  return Bytes(s.begin(), s.end());
}
inline Bytes testUpdateBytes(const std::vector<std::uint32_t>& u, bool all) {
  std::string s = "U|";
  for (std::size_t i = 0; i < u.size(); ++i) s += (i ? "," : "") + std::to_string(u[i]);
  s += std::string("|") + (all ? "1" : "0");
  return Bytes(s.begin(), s.end());
}
inline std::optional<archx::divider::SinkMessage> testParseSink(const std::uint8_t* p, std::size_t n) {
  using namespace archx::divider;
  std::string s(reinterpret_cast<const char*>(p), n);
  std::vector<std::string> f; std::stringstream ss(s); std::string part;
  while (std::getline(ss, part, '|')) f.push_back(part);
  if (!s.empty() && s.back() == '|') f.push_back("");
  try {
    if (f.size() == 6 && f[0] == "H") {
      SinkHello h; h.name = f[1]; h.protocol_version = static_cast<std::uint32_t>(std::stoul(f[2])); h.type = static_cast<SinkType>(std::stoul(f[3]));
      h.universes = (f[4].empty() ? std::vector<std::uint32_t>{} : parseList(f[4])); h.all_remaining = f[5] == "1"; return SinkMessage{h};
    }
    if (f.size() == 3 && f[0] == "U") {
      SinkUpdate u; u.universes = (f[1].empty() ? std::vector<std::uint32_t>{} : parseList(f[1])); u.all_remaining = f[2] == "1"; return SinkMessage{u};
    }
  } catch (...) {}
  return std::nullopt;
}
inline Bytes testSerializeHello(const archx::divider::SinkHello& h) { return testHelloBytes(h.name, h.protocol_version, static_cast<std::uint32_t>(h.type), h.universes, h.all_remaining); }
inline Bytes testSerializeUpdate(const archx::divider::SinkUpdate& u) { return testUpdateBytes(u.universes, u.all_remaining); }

// DmxFrame (dmx_link.proto) von Hand, unabhängig vom Produktcode: Universum + data
inline void putVarint(Bytes& o, std::uint64_t v) { while (v >= 0x80) { o.push_back(static_cast<std::uint8_t>(v | 0x80)); v >>= 7; } o.push_back(static_cast<std::uint8_t>(v)); }
inline Bytes dmxWire(std::uint32_t universe, const Bytes& data) {
  Bytes o;
  if (universe != 0) { o.push_back(0x08); putVarint(o, universe); }
  if (!data.empty()) { o.push_back(0x12); putVarint(o, data.size()); o.insert(o.end(), data.begin(), data.end()); }
  return o;
}
// Kompletter Rahmen für den Master-Port: universe (Leitung, ab 0), 512 x fill.
inline Bytes dmxMessage(std::uint32_t universe, std::uint8_t fill) { return framed(dmxWire(universe, Bytes(512, fill))); }
inline std::optional<archx::dmx::link::DmxFrame> testParseDmx(const std::uint8_t* p, std::size_t n) {
  archx::dmx::link::DmxFrame f; std::size_t i = 0;
  auto varint = [&](std::uint64_t& v) { v = 0; for (int s = 0; s < 70; s += 7) { if (i >= n) return false; std::uint8_t b = p[i++]; v |= static_cast<std::uint64_t>(b & 0x7F) << s; if (!(b & 0x80)) return true; } return false; };
  while (i < n) {
    std::uint64_t tag, v;
    if (!varint(tag)) return std::nullopt;
    if (tag == 0x08) { if (!varint(v)) return std::nullopt; f.universe = static_cast<std::uint32_t>(v); }
    else if (tag == 0x12) { if (!varint(v) || v > n - i) return std::nullopt; f.data.assign(p + i, p + i + v); i += v; }
    else return std::nullopt;
  }
  return f;
}

// ------------------------------------------------------------------ TCP-Gegenstelle für Tests
class Peer {
 public:
  ~Peer() { close(); }
  bool connect(std::uint16_t port) {
    close();
    fd_ = ::socket(AF_INET, SOCK_STREAM, 0);
    sockaddr_in a{}; a.sin_family = AF_INET; a.sin_addr.s_addr = htonl(INADDR_LOOPBACK); a.sin_port = htons(port);
    if (fd_ < 0 || ::connect(fd_, reinterpret_cast<sockaddr*>(&a), sizeof a) != 0) { close(); return false; }
    return true;
  }
  bool sendAll(const Bytes& b) {
    std::size_t off = 0;
    while (off < b.size()) { ssize_t n = ::send(fd_, b.data() + off, b.size() - off, MSG_NOSIGNAL); if (n <= 0) return false; off += static_cast<std::size_t>(n); }
    return true;
  }
  bool sendBytewise(const Bytes& b) {
    for (auto x : b) { if (::send(fd_, &x, 1, MSG_NOSIGNAL) != 1) return false; std::this_thread::sleep_for(std::chrono::microseconds(200)); }
    return true;
  }
  // Liest genau n Bytes (oder weniger bei Ende/Zeitüberschreitung).
  Bytes recvExact(std::size_t n, int timeoutMs) {
    Bytes out;
    auto end = std::chrono::steady_clock::now() + std::chrono::milliseconds(timeoutMs);
    while (out.size() < n) {
      auto left = std::chrono::duration_cast<std::chrono::milliseconds>(end - std::chrono::steady_clock::now()).count();
      if (left <= 0) break;
      pollfd p{fd_, POLLIN, 0};
      if (::poll(&p, 1, static_cast<int>(left)) <= 0) break;
      std::uint8_t buf[4096];
      ssize_t r = ::recv(fd_, buf, std::min(sizeof buf, n - out.size()), 0);
      if (r <= 0) break;
      out.insert(out.end(), buf, buf + r);
    }
    return out;
  }
  // Liest einen Rahmen (4 Bytes Länge + Payload); leer bei Zeitüberschreitung/Ende.
  Bytes readFrame(int timeoutMs) {
    Bytes h = recvExact(4, timeoutMs);
    if (h.size() < 4) return {};
    std::size_t len = h[0] | (h[1] << 8) | (h[2] << 16) | (static_cast<std::size_t>(h[3]) << 24);
    Bytes p = recvExact(len, timeoutMs);
    return p.size() == len ? p : Bytes{};
  }
  // Liest DmxFrame-Rahmen, bis quietMs lang nichts mehr kommt; Ergebnis: Liste (Universum, Füllbyte des ersten Datenbytes, Länge).
  struct Got { std::uint32_t universe; std::uint8_t first; std::size_t size; bool uniform; };
  std::vector<Got> readFramesUntilQuiet(int quietMs) {
    std::vector<Got> out;
    for (;;) {
      Bytes p = readFrame(quietMs);
      if (p.empty()) return out;
      auto f = testParseDmx(p.data(), p.size());
      if (!f) continue;
      bool uni = !f->data.empty(); for (auto b : f->data) if (b != f->data[0]) uni = false;
      out.push_back({f->universe, f->data.empty() ? std::uint8_t{0} : f->data[0], f->data.size(), uni});
    }
  }
  // true, sobald die Gegenseite geschlossen hat (EOF oder Reset) - ohne dabei Daten zu verlieren (liest und verwirft).
  bool waitForClose(int timeoutMs = 2000) {
    auto end = std::chrono::steady_clock::now() + std::chrono::milliseconds(timeoutMs);
    while (std::chrono::steady_clock::now() < end) {
      pollfd p{fd_, POLLIN, 0};
      if (::poll(&p, 1, 20) > 0) { char c[4096]; ssize_t n = ::recv(fd_, c, sizeof c, 0); if (n <= 0) return true; }
    }
    return false;
  }
  void close() { if (fd_ >= 0) ::close(fd_); fd_ = -1; }
  int fd() const { return fd_; }
  void adopt(int fd) { close(); fd_ = fd; }   // einen angenommenen Socket übernehmen (TestServer::accept)
  bool ok() const { return fd_ >= 0; }
 private:
  int fd_ = -1;
};

// Ein Test-Server, der den Divider nachspielt (für DividerClient-Tests): nimmt Verbindungen an und liefert sie nacheinander aus.
class TestServer {
 public:
  explicit TestServer(std::uint16_t port = 0) {   // port 0 = frei wählen
    fd_ = ::socket(AF_INET, SOCK_STREAM, 0);
    int one = 1; ::setsockopt(fd_, SOL_SOCKET, SO_REUSEADDR, &one, sizeof one);
    sockaddr_in a{}; a.sin_family = AF_INET; a.sin_addr.s_addr = htonl(INADDR_LOOPBACK); a.sin_port = htons(port);
    if (::bind(fd_, reinterpret_cast<sockaddr*>(&a), sizeof a) != 0 || ::listen(fd_, 4) != 0) throw std::runtime_error("TestServer: bind/listen");
    socklen_t len = sizeof a; ::getsockname(fd_, reinterpret_cast<sockaddr*>(&a), &len); port_ = ntohs(a.sin_port);
  }
  ~TestServer() { if (fd_ >= 0) ::close(fd_); }
  std::uint16_t port() const { return port_; }
  // Nimmt eine Verbindung an (oder gibt -1 nach timeoutMs zurück).
  int accept(int timeoutMs = 3000) {
    pollfd p{fd_, POLLIN, 0};
    if (::poll(&p, 1, timeoutMs) <= 0) return -1;
    return ::accept(fd_, nullptr, nullptr);
  }
  void closeListener() { if (fd_ >= 0) ::close(fd_); fd_ = -1; }
 private:
  int fd_ = -1; std::uint16_t port_ = 0;
};

// ------------------------------------------------------------------ Art-Net lesen (für die Ende-zu-Ende-Tests)
struct ArtDmx { std::uint16_t universe = 0; Bytes data; };
inline std::optional<ArtDmx> parseArtDmx(const Bytes& p) {
  static const unsigned char id[8] = {'A', 'r', 't', '-', 'N', 'e', 't', 0};
  if (p.size() < 18 || std::memcmp(p.data(), id, 8) != 0 || p[8] != 0x00 || p[9] != 0x50) return std::nullopt;
  ArtDmx a; a.universe = static_cast<std::uint16_t>(p[14] | (p[15] << 8));
  std::size_t len = static_cast<std::size_t>((p[16] << 8) | p[17]);
  if (p.size() < 18 + len) return std::nullopt;
  a.data.assign(p.begin() + 18, p.begin() + 18 + static_cast<std::ptrdiff_t>(len));
  return a;
}
class UdpReceiver {
 public:
  UdpReceiver() {
    fd_ = ::socket(AF_INET, SOCK_DGRAM, 0);
    int big = 1 << 20; ::setsockopt(fd_, SOL_SOCKET, SO_RCVBUF, &big, sizeof big);
    sockaddr_in a{}; a.sin_family = AF_INET; a.sin_addr.s_addr = htonl(INADDR_LOOPBACK); a.sin_port = 0;
    if (::bind(fd_, reinterpret_cast<sockaddr*>(&a), sizeof a) != 0) throw std::runtime_error("UDP-Bind");
    socklen_t len = sizeof a; ::getsockname(fd_, reinterpret_cast<sockaddr*>(&a), &len); port_ = ntohs(a.sin_port);
  }
  ~UdpReceiver() { if (fd_ >= 0) ::close(fd_); }
  std::uint16_t port() const { return port_; }
  std::optional<ArtDmx> next(int timeoutMs) {
    auto end = std::chrono::steady_clock::now() + std::chrono::milliseconds(timeoutMs);
    for (;;) {
      auto left = std::chrono::duration_cast<std::chrono::milliseconds>(end - std::chrono::steady_clock::now()).count();
      if (left < 0) return std::nullopt;
      pollfd p{fd_, POLLIN, 0};
      if (::poll(&p, 1, static_cast<int>(left)) <= 0) return std::nullopt;
      Bytes buf(2048); ssize_t n = ::recv(fd_, buf.data(), buf.size(), 0);
      if (n <= 0) continue;
      buf.resize(static_cast<std::size_t>(n));
      if (auto a = parseArtDmx(buf)) return a;
    }
  }
  bool waitForPacket(const std::function<bool(const ArtDmx&)>& pred, int timeoutMs = 2000) {
    auto end = std::chrono::steady_clock::now() + std::chrono::milliseconds(timeoutMs);
    for (;;) {
      auto left = std::chrono::duration_cast<std::chrono::milliseconds>(end - std::chrono::steady_clock::now()).count();
      if (left <= 0) return false;
      auto a = next(static_cast<int>(left)); if (!a) return false; if (pred(*a)) return true;
    }
  }
  std::vector<ArtDmx> collect(int ms) {
    std::vector<ArtDmx> out; auto end = std::chrono::steady_clock::now() + std::chrono::milliseconds(ms);
    for (;;) { auto left = std::chrono::duration_cast<std::chrono::milliseconds>(end - std::chrono::steady_clock::now()).count(); if (left <= 0) return out; if (auto a = next(static_cast<int>(left))) out.push_back(*a); }
  }
  void flush() { for (;;) { pollfd p{fd_, POLLIN, 0}; if (::poll(&p, 1, 0) <= 0) return; char c[2048]; if (::recv(fd_, c, sizeof c, 0) <= 0) return; } }
 private:
  int fd_ = -1; std::uint16_t port_ = 0;
};
inline bool allEqual(const Bytes& b, std::uint8_t v) { for (auto x : b) if (x != v) return false; return !b.empty(); }

}  // namespace archx::divtest
