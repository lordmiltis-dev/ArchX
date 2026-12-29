# AGENTS.md — Instructions for AI agents working on ArchX

## 1. Project overview

**ArchX** is an experimental, modular lighting-control software framework. It is work in progress, not production-ready, and APIs and file formats may change.

- **License:** GNU GPL v3.0 (`LICENSE.md`)
- **Goal:** Connect modern and legacy lighting consoles through extensible hardware, protocol, fixture, import/export, and UI components.
- **Target architecture:** A Kotlin **Master** owns the in-memory show state and manages specialized **Submasters** (GUI, USB, DMX/Art-Net, Pixel-Mapping, Fixtures-Library). A Rust **Savefile-Interpreter** handles `.archx` show files. Communication between Master and Submasters is language-neutral (Protocol Buffers over IPC links).
- **Language split (ADR 0001):**
  - Master, GUI: **Kotlin** (JVM, Compose Multiplatform)
  - Timing-critical / hardware: **C++20** (Divider/Assembler, DMX/Art-Net, USB, Pixel-Mapping, Fixtures-Library)
  - Savefile-Interpreter: **Rust**
  - `tools/`: Python helper scripts, **not part of the product**

## 2. AI working rules (from `docs/workflow-roadmap/`)

These rules are mandatory for any AI agent working on this project:

1. **`docs/workflow-roadmap/` is context only.** Read it for background and roadmap information, but **never implement TODOs from older steps**.
2. **Always create a `step-x-x.md` file** with TODOs for the current step being worked on (for example `step-2-6.md` or `step-3-2.md`).
3. **AI builds frameworks only: TODOs + tests, never implementations.** The AI writes the skeleton, test stubs, and a manual-style TODO description; it does not fill in the implementation.
4. **TODOs are a manual for the user** to implement and learn programming from. Each TODO should describe goal, examples, steps, pitfalls, and the test that verifies it.
5. **Manuals for next steps** are contained in the roadmap file at `docs/workflow-roadmap/ArchX-Roadmap`.
6. **Never change anything under `/docs`.** All files in `docs/` (including `docs/workflow-roadmap/` and `docs/adr/`) are read-only for AI agents.

## 3. Repository structure

| Path | Contents |
|------|----------|
| `master/` | Kotlin/JVM Master: `app/` (MasterApp, MasterConfig, MasterMain), `dmxlink/` (FrameCodec, DmxFrameProto, DmxLinkClient, OutputLink), `guilink/` (GuiBridge, GuiLinkServer, GuiLinkHandler, AttributeNames, GuiViewBuilder), `patchbuilding/` (ExampleShow, ShowBuilder, ShowValidation, SnapshotCurrentState), `valueengine/` (ValueEngine), `bench/` (Probe, LinkBenchTx) |
| `gui/` | Compose Desktop/Multiplatform GUI: `guilink/` (GuiMessages, FrameCodec, FrameDecoder, GuiProto, GuiLinkClient), `panel/FaderPanelModel.kt`, `ui/` (Main, FaderPanel), theme/components/modules/Layout/Dock |
| `native/` | C++20: `dmx/` (ArtNet packets, DMX output, link layer: frame_codec, dmx_frame_proto, link_session, link_server, dmx_output_sink, submaster_config, dmx_submaster; submaster main; tests), `bench/` (probe, stats, pacer, recorder, report, bench_sender/receiver; tools link_bench_rx/tx; tests), `fixtures/` (OFL importer); `common/`, `divider/`, `pixelmapper/`, `usb/` are `place.txt` placeholders |
| `schema/` | Protocol Buffer definitions: `showfile.proto`, `fader.proto`, `dmx_link.proto`, `gui_link.proto`; test data (`.bin`, `.archx`, vector text files) |
| `interpreter/` | Rust: `main.rs` (pack/unpack/info CLI), `container.rs` (17-byte header + Protobuf block), `autosave.rs` (rotating backups, load_with_fallback) |
| `extensions/` | Reserved extension directories (mostly placeholders): `importer-onyx-fixtures`, `importer-onyx-showfile`, `importer-pixelmapping` |
| `docs/` | Architecture documentation, ADRs 0001–0008 (German), `ideas.md`, `workflow-roadmap/` (roadmap + step manuals) |
| `tools/` | Python helper scripts (NOT product code): `fake_master.py`, `gui_link_wire.py`, `dmx_link_send.py`, bench/vector generators |
| `bench-results/` | JSONL benchmark output |

## 4. Building and testing

### Kotlin (Master + GUI)

Requirements: JDK 21, Gradle wrapper present.

```bash
cd master
./gradlew build
```

```bash
cd gui
./gradlew build
```

GUI run modes:

```bash
cd gui
./gradlew run --args="46100"      # with Master or tools/fake_master.py
./gradlew run --args="--demo"     # local demo show, no Master needed
./gradlew run --args="--gallery"  # all building blocks individually
```

The Gradle build generates Kotlin Protobuf bindings from `schema/*.proto`.

### Rust interpreter

Requirements: Rust 1.85 or newer. `protoc` is supplied through the vendored build dependency.

```bash
cd interpreter
cargo build
cargo test
```

Usage after building:

```bash
cargo run -- pack ../schema/testdata/showfile_example.bin show.archx
cargo run -- info show.archx
cargo run -- unpack show.archx show.bin
```

### Native C++

Requirements: CMake 3.20 or newer, C++20 compiler, Protobuf development tools, `nlohmann-json`, pthreads.

```bash
cmake -S native -B build -G Ninja
cmake --build build
ctest --test-dir build --output-on-failure
```

CI installs: `cmake ninja-build libusb-1.0-0-dev libprotobuf-dev protobuf-compiler nlohmann-json3-dev`. Timing-sensitive tests carry the `timing` label and can be excluded with `ctest -LE timing`.

### Bench tooling (step 3.1 — already implemented)

```bash
# From repo root, after building the bench programs:
NODELAY_VARIANTS="on off" tools/run_bench.sh
TX=kotlin NODELAY_VARIANTS="on off" tools/run_bench.sh
python3 tools/bench_summary.py bench-results/<file>.jsonl
```

### CI

`.github/workflows/ci.yml` runs Kotlin, GUI, C++, and Rust jobs on push and pull requests.

## 5. Coding conventions

- **Protobuf schema** lives in `schema/` (`showfile.proto`, `fader.proto`, `dmx_link.proto`, `gui_link.proto`). Generated code is **not committed** to the repository. Schema changes require regenerating Kotlin/C++/Rust bindings; coordinate with the project owner first.
- **Framing (ADR 0003 / steps 2.4–2.5):** 4-byte little-endian unsigned length prefix + Protobuf payload. Valid length: 1–65,536 bytes. localhost (`127.0.0.1`) only. One active connection per server; a new connection replaces the old. No sequence field (TCP is ordered).
- **Universe counting:** Show-internal universes are 1-based; on the wire they are 0-based (matching Art-Net). Convert at exactly two places: `GuiBridge.linkUniverseOf` (show − 1) and `DmxOutputSink` (wire + 1).
- **Kotlin:** Kotlin 2.3, Java 21. Follow existing package structure (`archx.master.app`, `archx.master.dmxlink`, `archx.master.guilink`, `archx.master.bench`, etc.).
- **C++:** C++20, CMake. Compiler warnings enabled (`-Wall -WExtra -pedantic` on link libraries). Tests use `ctest`.
- **Rust:** Edition per `Cargo.toml`; run `cargo build` and `cargo test` before submitting.
- **Python in `tools/`:** Reference/prototype only — hand-written wire encoders, fake masters, vector generators. Not part of the runtime system.
- **Docs / ADRs:** Primarily German. New ADRs follow the existing `NNNN-title.md` numbering in `docs/adr/`. Never modify anything under `/docs`.

## 6. Testing after changes

Every time source code is changed or edited in any way, **all tests for the affected folder must be run at least once**:

- **Kotlin (`master/` or `gui/`):** `./gradlew test` in the affected module
- **Rust (`interpreter/`):** `cargo test` in `interpreter/`
- **C++ (`native/`):** `cmake --build build && ctest --test-dir build --output-on-failure`

No change is considered complete until the tests for the touched folder have been executed and pass.

## 7. Roadmap phases (from `docs/workflow-roadmap/ArchX-Roadmap`)

| Phase | Focus | "Done when" |
|-------|-------|-------------|
| 0 | Fundament | Empty skeleton builds in CI; dummy message round-trips Kotlin ↔ C++ |
| 1 | Data model and `.archx` | Showfile saves and loads losslessly; simulated crash loses no data |
| 2 | Vertical slice "Erste Lampe" | A UI fader controls a real lamp or visualizer |
| 3 | Process infrastructure | Master survives a killed-and-restarted Submaster without output stopping |
| 4 | Extension-API v0 | An extension loads without changes to the Core |
| 5 | Console logic ("Erste Show") | A small show is programmed via UI, saved, and played back error-free |
| 6 | Fixture library | Real Onyx fixtures are patched and respond correctly |
| 7 | First console | A physical fader controls a lamp live; screen faders follow |
| 8 | Savefile interpreter | A real Onyx show loads and runs sensibly |
| 9 | UI expansion | Onyx-like views: Patch, 2D plan, Playbacks, Layouts, Programmer |
| 10 | Pixel-mapping + DyLOS | GPU-based mapping and DyLOS content compatibility |
| 11 | Hardening + ArchXOs | RT-kernel image, autostart, failover, 24h+ soak tests |

**Project rules for all phases:** Simulator before hardware. Tests before features. No new module until the previous one passes its "done when" test. Schema and IPC contracts change only in a versioned way. Legal questions (licenses, reverse engineering, trademarks) are settled early, not before a release.

## 7. Pull request / contribution process

1. Read `README.md` and relevant documentation under `docs/`, especially `docs/architecture.md` and applicable ADRs.
2. For substantial changes or new extensions, open an issue or discussion first so the design can be coordinated.
3. Create your own branch (e.g. `extension/console-driver-name` or `feature/autosave-recovery`). Do not commit directly to `main` or shared branches.
4. Keep changes focused. If an extension depends on core-interface changes, discuss that dependency before implementing.
5. Push your branch and open a pull request against the appropriate target branch.
6. Review is required: every contribution must be previewed and reviewed by the project owner or a designated team member before merging. Do not merge your own pull requests.
7. Relevant tests must pass; documentation and schemas must be updated when needed.

### AI-assisted development policy (from `CONTRIBUTING.md`)

AI tools may assist development, but:
- Review and understand all generated code, including behavior and dependencies.
- Preview and test generated code where practical; do not submit unchecked code.
- Verify no security, licensing, privacy, or attribution issues are introduced.
- Disclose substantial AI assistance in the PR description and identify which parts were AI-assisted.

## 8. Known TODOs and code issues

- `native/CMakeLists.txt` lists `dmx/ArtNet/dmx_output.cpp` twice (once in `add_library(archx_dmx ...)`, once in `target_sources(...)`); remove the `target_sources()` duplicate.

**Already resolved** (do not reopen):
- `ExampleShow.kt` is already in `master/src/main/kotlin/patchbuilding/` with `package patchbuilding`.
- Gradle `application` plugin with `mainClass = "archx.master.app.MasterMainKt"` is already in `master/build.gradle.kts`.
- `schema/gui_link.proto` now has optional `cell` field (field 4) on `SetValue` and `ValueChanged` for pixel-fixture support.
- `MasterConfig.parse` already returns `Args.Help` immediately on `--help`/`-h` without reading remaining args.
- Typos fixed: `MasterConfig.kt` ("prt" → "port" ×2, "argumnent" → "argument"); `MasterApp.kt` ("allready" → "already").

**Cannot be done by AI** (read-only `/docs`, one-time permission granted for ADR 0008):
- None currently — ADR 0008 was finalized after step 2.6 handtest with one-time permission.

## 9. When in doubt

Open an issue or discussion before investing in a large implementation, especially regarding extension interfaces, branch targets, schema changes, or design decisions.

## 10. Features, TODOs, ideas, and bugs — use GitHub issues

For anything that is not part of an active `step-x-x.md` manual, use GitHub issues:

- **New features** — Create an issue describing the feature, its goal, and which roadmap phase it belongs to.
- **TODOs** — Track larger TODO items as issues; link them from the relevant `step-x-x.md` if they belong to the current step.
- **Ideas** — Create an issue (label it `idea` or similar) so it can be discussed before implementation. Do not implement ideas directly from `docs/workflow-roadmap/ideas.md` without an issue.
- **Bugs** — Create an issue with steps to reproduce, expected vs. actual behavior, and which component is affected.

**Workflow:**
1. Check if an issue already exists; if not, create one.
2. Link the issue from the relevant `step-x-x.md` or PR.
3. Update the issue status as work progresses (open → in progress → review → closed).
4. Never implement a feature, idea, or bug fix without an associated issue.

