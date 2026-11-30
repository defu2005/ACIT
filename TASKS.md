# Tasks

| ID | Description | Priority | Status | Dependencies | Acceptance | Implementation / evidence | Blocker |
| --- | --- | --- | --- | --- | --- | --- | --- |
| R01 | Research and reuse review | P0 | PARTIAL | Upstream sources | Exact revisions and dispositions, build/license checks for adopted components | [Research](docs/OPEN_SOURCE_RESEARCH.md), [provenance](docs/CODE_PROVENANCE.md) | Wider ecosystem and upstream source audit pending |
| C01 | Multi-platform CI and evidence | P0 | IMPLEMENTED | GitHub Actions, SDKs, KVM | Release/sanitized host tests, mobile jobs and commit-linked evidence | [Workflow](.github/workflows/verification.yml), [CI guide](docs/BUILD.md#continuous-integration) | Hosted run pending |
| H01 | Native shared RGBA core | P0 | VERIFIED | C++20, CMake | Lifecycle, callback data and timestamp assertions | `core/`, [H01–H03](docs/TEST_REPORT.md) | Additional formats outside this slice |
| H05 | Multi-plane frame contract | P0 | VERIFIED (host) | C++20, CMake | For all six formats, validate bounds and verify bytes, resolution, sequence and timestamp at the consumer | [Native API](docs/API_REFERENCE.md), [host test](tests/session_test.cpp) | Android and iOS producers still use the RGBA bridge |
| A01 | Android app and bridge | P0 | BUILT | SDK 35, NDK, Gradle | APK, lint, RGBA and UI runtime evidence | `android/app/`, [test report](docs/TEST_REPORT.md) | See target status |
| A04 | Android headless media sink | P0 | IMPLEMENTED | Android playback, JNI | Synthetic, PNG and AVC pixels and metadata at the non-UI sink | [Delivery](docs/CAMERA_INJECTION.md), `PlaybackFixture.kt` | Updated instrumentation result pending |
| I02 | iOS headless media sink | P0 | IMPLEMENTED | AVAssetReader, XCTest | AVC pixels, timing, error and restart at the non-UI sink | [Delivery](docs/CAMERA_INJECTION.md), `PlaybackTests.swift` | Updated XCTest result pending |
| A02 | Official Android Emulator integration | P1 | EXPERIMENTAL | Camera file input, dedicated AVD | Camera2 YUV center sample proves fixture delivery | `tools/launch_avd.py`, `CameraFixture.kt` | KVM unavailable, software guest watchdog restarted Android before app installation |
| A03 | Camera1/2/X/NDK adapter lifecycle | P1 | OPEN | Separate owned consumers | Preview, capture, analysis and interruption by API | [API adapters](docs/CAMERA_API_HOOKING.md) | Camera target or compatible AVD required |
| H04 | AOSP lab provider | P1 | BLOCKED | AOSP/Cuttlefish userdebug | Separate camera ID and independent content capture | [HAL scope](docs/CAMERA_HAL_INJECTION.md) | No matching build and test target |
| I01 | iOS app | P0 | IMPLEMENTED | macOS, Xcode, iOS SDK | Simulator build and runtime, plus a separate physical-device check | `ios/`, [iOS](docs/IOS.md), [CI](.github/workflows/verification.yml) | Simulator workflow pending. No local Xcode or physical device. |
| P01 | Performance and soak | P1 | PARTIAL | Host + mobile devices | Host baseline, real device latency/leaks/24h | [Benchmark](docs/BENCHMARK.md) | No reference mobile device |
| D01 | Release and documentation | P1 | PARTIAL | Mobile verification and release tooling | Updated guides, evidence and reproducible release targets | [Final report](docs/FINAL_REPORT.md) | Signed artifacts and final audit pending |
