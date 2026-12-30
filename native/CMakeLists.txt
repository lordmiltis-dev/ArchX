cmake_minimum_required(VERSION 3.20)
project(archx_native CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(protobuf_MODULE_COMPATIBLE ON)

enable_testing()
find_package(Protobuf CONFIG QUIET)
if(NOT TARGET protobuf::libprotobuf)
    find_package(Protobuf REQUIRED)
endif()
find_package(nlohmann_json 3.2.0 REQUIRED)

# --- Schema-Code (aus schema/*.proto), einmal gebaut und von allen Modulen genutzt ---
protobuf_generate_cpp(PROTO_SRCS PROTO_HDRS
        ${CMAKE_CURRENT_SOURCE_DIR}/../schema/fader.proto
        ${CMAKE_CURRENT_SOURCE_DIR}/../schema/showfile.proto
        ${CMAKE_CURRENT_SOURCE_DIR}/../schema/dmx_link.proto
        ${CMAKE_CURRENT_SOURCE_DIR}/../schema/divider_link.proto
)


add_library(archx_schema STATIC ${PROTO_SRCS} ${PROTO_HDRS})
target_include_directories(archx_schema PUBLIC ${CMAKE_CURRENT_BINARY_DIR})
target_link_libraries(archx_schema PUBLIC protobuf::libprotobuf)


# --- Bisherige Tests ---
add_executable(archx_hello tests/main.cpp)
add_test(NAME smoke COMMAND archx_hello)

add_executable(fader_test tests/fader_test.cpp)
target_link_libraries(fader_test PRIVATE archx_schema)
target_compile_definitions(fader_test PRIVATE
    TESTDATA_DIR="${CMAKE_CURRENT_SOURCE_DIR}/../schema/testdata")
add_test(NAME fader_roundtrip COMMAND fader_test)

# --- Fixtures-Library: Importer für das OFL-Format ---
add_library(archx_fixtures STATIC fixtures/ofl_importer.cpp)
target_include_directories(archx_fixtures PUBLIC ${CMAKE_CURRENT_SOURCE_DIR}/fixtures)
target_link_libraries(archx_fixtures PUBLIC archx_schema nlohmann_json::nlohmann_json)

add_executable(ofl_importer_test fixtures/tests/ofl_importer_test.cpp)
target_link_libraries(ofl_importer_test PRIVATE archx_fixtures)
add_test(NAME ofl_importer COMMAND ofl_importer_test)

# --- DMX / Art-Net ---
add_library(archx_dmx STATIC dmx/ArtNet/artnet_packet.cpp dmx/ArtNet/dmx_output.cpp)
target_include_directories(archx_dmx PUBLIC ${CMAKE_CURRENT_SOURCE_DIR}/dmx)

add_executable(artnet_packet_test dmx/ArtNet/tests/artnet_packet_test.cpp)
target_link_libraries(artnet_packet_test PRIVATE archx_dmx)
add_test(NAME artnet_packet COMMAND artnet_packet_test)



# Werkzeuge zum Ausprobieren (nur Linux und WSL)
add_executable(artnet_monitor dmx/ArtNet/tools/artnet_monitor.cpp)
target_link_libraries(artnet_monitor PRIVATE archx_dmx)

add_executable(artnet_send dmx/ArtNet/tools/artnet_send.cpp)
target_link_libraries(artnet_send PRIVATE archx_dmx)

add_executable(artnet_out dmx/ArtNet/tools/artnet_out.cpp)
target_link_libraries(artnet_out PRIVATE archx_dmx)

# --- DMX-Ausgabe (Sendeschleife) ---
find_package(Threads REQUIRED)
target_link_libraries(archx_dmx PUBLIC Threads::Threads)

add_executable(dmx_output_test dmx/ArtNet/tests/dmx_output_test.cpp)
target_link_libraries(dmx_output_test PRIVATE archx_dmx)
add_test(NAME dmx_output COMMAND dmx_output_test)




add_library(archx_dmx_link STATIC
        dmx/link/frame_codec.cpp
        dmx/link/dmx_frame_proto.cpp
        dmx/link/link_session.cpp
        dmx/link/link_server.cpp)
target_include_directories(archx_dmx_link PUBLIC ${CMAKE_CURRENT_LIST_DIR})
target_compile_features(archx_dmx_link PUBLIC cxx_std_20)
target_link_libraries(archx_dmx_link PUBLIC Threads::Threads)
target_compile_options(archx_dmx_link PRIVATE -Wall -Wextra -pedantic)
target_link_libraries(archx_dmx_link PUBLIC archx_schema)



get_filename_component(ARCHX_VECTORS_FILE
        ${CMAKE_CURRENT_LIST_DIR}/../schema/testdata/dmx_link_vectors.txt ABSOLUTE)

foreach(t frame_codec dmx_frame_proto link_session link_server)
    add_executable(test_${t} dmx/tests/link/test_${t}.cpp)
    target_link_libraries(test_${t} PRIVATE archx_dmx_link)
    target_compile_definitions(test_${t} PRIVATE ARCHX_VECTORS_PATH="${ARCHX_VECTORS_FILE}")
    add_test(NAME link_${t} COMMAND test_${t})
endforeach()


# --- 2.6: DMX-Submaster ---
target_sources(archx_dmx_link PRIVATE
        dmx/link/dmx_output_sink.cpp
        dmx/link/submaster_config.cpp
        dmx/link/dmx_submaster.cpp)
target_link_libraries(archx_dmx_link PUBLIC archx_dmx)

add_executable(dmx_submaster dmx/submaster/dmx_submaster_main.cpp)
target_link_libraries(dmx_submaster PRIVATE archx_dmx_link)

foreach(t dmx_output_sink submaster_config dmx_submaster)
    add_executable(test_${t} dmx/tests/link/test_${t}.cpp)
    target_link_libraries(test_${t} PRIVATE archx_dmx_link)
    target_compile_definitions(test_${t} PRIVATE ARCHX_VECTORS_PATH="${ARCHX_VECTORS_FILE}")
    add_test(NAME link_${t} COMMAND test_${t})
endforeach()

# --- 3.1: Leitungsmessung ---
add_library(archx_bench STATIC
        bench/src/probe.cpp bench/src/stats.cpp bench/src/pacer.cpp bench/src/recorder.cpp
        bench/src/report.cpp bench/src/bench_sender.cpp bench/src/bench_receiver.cpp)
target_include_directories(archx_bench PUBLIC ${CMAKE_CURRENT_LIST_DIR}/bench/include)
target_compile_features(archx_bench PUBLIC cxx_std_20)
target_link_libraries(archx_bench PUBLIC archx_dmx_link Threads::Threads)
target_compile_options(archx_bench PRIVATE -Wall -Wextra -pedantic)

get_filename_component(ARCHX_BENCH_VECTORS_FILE
        ${CMAKE_CURRENT_LIST_DIR}/../schema/testdata/bench_probe_vectors.txt ABSOLUTE)
foreach(t probe stats pacer recorder report scenario loopback)
    add_executable(test_bench_${t} bench/tests/test_bench_${t}.cpp)
    target_link_libraries(test_bench_${t} PRIVATE archx_bench)
    target_compile_definitions(test_bench_${t} PRIVATE ARCHX_BENCH_VECTORS_PATH="${ARCHX_BENCH_VECTORS_FILE}")
    add_test(NAME bench_${t} COMMAND test_bench_${t})
endforeach()

# Tests mit echter Zeit können auf ausgelasteten CI-Rechnern wackeln: in der CI mit `ctest -LE timing` auslassen.
set_tests_properties(bench_pacer bench_loopback PROPERTIES LABELS timing)

add_executable(link_bench_rx bench/tools/link_bench_rx.cpp)
target_link_libraries(link_bench_rx PRIVATE archx_bench)
add_executable(link_bench_tx bench/tools/link_bench_tx.cpp)
target_link_libraries(link_bench_tx PRIVATE archx_bench)

# --- 3.2: Divider/Assembler ---
add_library(archx_divider_lib STATIC
        divider/src/routing_table.cpp divider/src/pending_frames.cpp divider/src/router.cpp divider/src/sink_messages.cpp
        divider/src/sink_server.cpp divider/src/divider.cpp divider/src/divider_client.cpp divider/src/universe_list.cpp
        divider/src/dmx_sink_config.cpp divider/src/dmx_divider_submaster.cpp)
target_compile_features(archx_divider_lib PUBLIC cxx_std_20)
target_link_libraries(archx_divider_lib PUBLIC archx_dmx_link archx_dmx archx_schema Threads::Threads)
target_compile_options(archx_divider_lib PRIVATE -Wall -Wextra -pedantic)

get_filename_component(ARCHX_DIVIDER_VECTORS_FILE
        ${CMAKE_CURRENT_LIST_DIR}/../schema/testdata/divider_vectors.txt ABSOLUTE)
foreach(t routing_table pending_frames router sink_messages universe_list dmx_sink_config divider divider_client divider_e2e)
    add_executable(test_${t} divider/tests/test_${t}.cpp)
    target_link_libraries(test_${t} PRIVATE archx_divider_lib)
    target_compile_definitions(test_${t} PRIVATE ARCHX_DIVIDER_VECTORS_PATH="${ARCHX_DIVIDER_VECTORS_FILE}")
    add_test(NAME divider_${t} COMMAND test_${t})
endforeach()
set_tests_properties(divider_divider divider_divider_client divider_divider_e2e PROPERTIES LABELS timing)

add_executable(archx_divider divider/tools/divider_main.cpp)
target_link_libraries(archx_divider PRIVATE archx_divider_lib)
add_executable(dmx_sink divider/tools/dmx_sink_main.cpp)
target_link_libraries(dmx_sink PRIVATE archx_divider_lib)

