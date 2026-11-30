# Tasks

| ID | Description | Priority | Status | Dependencies | Acceptance | Implementation / evidence | Blocker |
| --- | --- | --- | --- | --- | --- | --- | --- |
| R01 | Research and reuse review | P0 | PARTIAL | Upstream sources | Exact revisions and dispositions, build/license checks for adopted components | [Research](docs/OPEN_SOURCE_RESEARCH.md), [provenance](docs/CODE_PROVENANCE.md) | Wider ecosystem and upstream source audit pending |
| H01 | Native shared RGBA core | P0 | VERIFIED | C++20, CMake | Lifecycle, callback data and timestamp assertions | `core/`, [H01–H03](docs/TEST_REPORT.md) | Additional formats outside this slice |
| A01 | Android app and bridge | P0 | BUILT | SDK 35, NDK, Gradle | APK, lint, RGBA and UI runtime evidence | `android/app/`, [test report](docs/TEST_REPORT.md) | See target status |
| A02 | Official Android Emulator integration | P1 | EXPERIMENTAL | Camera file input, dedicated AVD | Camera2 YUV center sample proves fixture delivery | `tools/launch_avd.py`, `CameraFixture.kt` | KVM unavailable, software guest watchdog restarted Android before app installation |
| A03 | Camera1/2/X/NDK adapter lifecycle | P1 | OPEN | Separate owned consumers | Preview, capture, analysis and interruption by API | [API adapters](docs/CAMERA_API_HOOKING.md) | Camera target or compatible AVD required |
| H04 | AOSP lab provider | P1 | BLOCKED | AOSP/Cuttlefish userdebug | Separate camera ID and independent content capture | [HAL scope](docs/CAMERA_HAL_INJECTION.md) | No matching build and test target |
| I01 | iOS app | P0 | BLOCKED | macOS, Xcode, iOS SDK | Signed/device or simulator build and test | `ios/`, [iOS](docs/IOS.md) | Linux host, missing Xcode and device |
| P01 | Performance and soak | P1 | PARTIAL | Host + mobile devices | Host baseline, real device latency/leaks/24h | [Benchmark](docs/BENCHMARK.md) | No reference mobile device |
| D01 | Release and documentation | P1 | PARTIAL | Mobile verification and release tooling | Updated guides, evidence and reproducible release targets | [Final report](docs/FINAL_REPORT.md) | Signed artifacts and final audit pending |
