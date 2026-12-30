#!/usr/bin/env bash
# Baut und startet die Divider-Tests direkt mit g++ (ohne CMake). Aufruf aus beliebigem Ordner.
#
#   ./run_divider_tests.sh                       alle Tests
#   ./run_divider_tests.sh routing_table router  nur diese
#   (routing_table | pending_frames | router | sink_messages | universe_list | dmx_sink_config | divider | divider_client | divider_e2e)
#
# sink_messages.cpp und dmx_frame_proto.cpp brauchen den generierten Protobuf-Code. Ohne CMake:
#   EXTRA_SRC="build/divider_link.pb.cc build/dmx_link.pb.cc" EXTRA_FLAGS="-Ibuild $(pkg-config --cflags --libs protobuf)" ./run_divider_tests.sh
# Einfacher ist der CMake-Weg (docs/step-3-2.md). divider, divider_client und divider_e2e laufen mehrere Sekunden (echte Zeit).
set -u
cd "$(dirname "$0")"
VEC="$(cd ../../schema/testdata && pwd)/divider_vectors.txt"
OUT="${TMPDIR:-/tmp}/archx_divider_tests"
mkdir -p "$OUT"
TESTS=("$@")
[ ${#TESTS[@]} -eq 0 ] && TESTS=(routing_table pending_frames router sink_messages universe_list dmx_sink_config divider divider_client divider_e2e)
status=0
for t in "${TESTS[@]}"; do
  echo "=== test_$t"
  # shellcheck disable=SC2086
  if ! g++ -std=c++20 -Wall -Wextra -pedantic -g -O1 -pthread -I../dmx \
        -DARCHX_DIVIDER_VECTORS_PATH="\"$VEC\"" \
        "tests/test_$t.cpp" src/*.cpp ../dmx/link/*.cpp ../dmx/ArtNet/*.cpp ${EXTRA_SRC:-} ${EXTRA_FLAGS:-} \
        -o "$OUT/test_$t"; then
    echo "  BUILD-FEHLER"; status=1; continue
  fi
  timeout 180 "$OUT/test_$t" || status=1
done
exit $status
