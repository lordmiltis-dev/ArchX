#pragma once
// Nachrichten Ziel -> Divider (schema/divider_link.proto), unabhängig vom generierten Protobuf-Code.
#include <cstddef>
#include <cstdint>
#include <functional>
#include <optional>
#include <string>
#include <variant>
#include <vector>

namespace archx::divider {

enum class SinkType : std::uint32_t { kUnspecified = 0, kArtNet = 1, kSacn = 2, kDmxPort = 3 };

inline constexpr std::uint32_t kProtocolVersion = 1;
inline constexpr std::size_t kMaxSinkNameBytes = 64;
inline constexpr std::uint32_t kMaxUniverse = 32767;

struct SinkHello {
  std::uint32_t protocol_version = 0;
  std::string name;
  SinkType type = SinkType::kUnspecified;
  std::vector<std::uint32_t> universes;
  bool all_remaining = false;
};

struct SinkUpdate {
  std::vector<std::uint32_t> universes;
  bool all_remaining = false;
};

using SinkMessage = std::variant<SinkHello, SinkUpdate>;
using SinkMessageParser = std::function<std::optional<SinkMessage>(const std::uint8_t*, std::size_t)>;
using SinkHelloSerializer = std::function<std::vector<std::uint8_t>(const SinkHello&)>;
using SinkUpdateSerializer = std::function<std::vector<std::uint8_t>(const SinkUpdate&)>;

// Verwenden den aus schema/divider_link.proto GENERIERTEN Code (ADR 0003: nichts von Hand nachbauen).
//  parseSinkMessage:  nullopt bei kaputten Bytes (abgeschnitten, ungültiger Tag) UND wenn kein oneof gesetzt ist.
//                     Unbekannte Felder werden ignoriert. Es wird NICHT inhaltlich geprüft (Version, Name, Universen):
//                     das macht der SinkServer.
//  serializeSink*:    kanonische proto3-Serialisierung (Standardwerte weglassen, Zahlenlisten "packed").
std::optional<SinkMessage> parseSinkMessage(const std::uint8_t* payload, std::size_t size);
std::vector<std::uint8_t> serializeSinkHello(const SinkHello& hello);
std::vector<std::uint8_t> serializeSinkUpdate(const SinkUpdate& update);

// Hilfe (fertig): Prüft ein Hello auf Gültigkeit. nullopt = in Ordnung, sonst eine verständliche Fehlermeldung.
//   Version muss kProtocolVersion sein; Name 1..64 Bytes; Typ gesetzt; jedes Universum <= 32767.
inline std::optional<std::string> ValidateHello(const SinkHello& h) {
  if (h.protocol_version != kProtocolVersion) return "protocol_version muss " + std::to_string(kProtocolVersion) + " sein";
  if (h.name.empty() || h.name.size() > kMaxSinkNameBytes) return "name muss 1.." + std::to_string(kMaxSinkNameBytes) + " Bytes lang sein";
  if (h.type == SinkType::kUnspecified) return "type fehlt";
  for (std::uint32_t u : h.universes) if (u > kMaxUniverse) return "Universum " + std::to_string(u) + " > " + std::to_string(kMaxUniverse);
  return std::nullopt;
}

// Hilfe (fertig): Prüft Universen einer Update-Nachricht.
inline std::optional<std::string> ValidateUniverses(const std::vector<std::uint32_t>& universes) {
  for (std::uint32_t u : universes) if (u > kMaxUniverse) return "Universum " + std::to_string(u) + " > " + std::to_string(kMaxUniverse);
  return std::nullopt;
}

}  // namespace archx::divider
