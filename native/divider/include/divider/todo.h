#pragma once
// Hilfe: Platzhalter für noch nicht implementierte Funktionen (gleiche Idee wie dmx/include/link/todo.h).
#ifndef ARCHX_TODO
#include <stdexcept>
#include <string>
namespace archx {
class NotImplemented : public std::logic_error {
 public:
  explicit NotImplemented(const std::string& what) : std::logic_error(what) {}
};
}  // namespace archx
#define ARCHX_TODO(msg) throw ::archx::NotImplemented(msg)
#endif
