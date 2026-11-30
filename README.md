# ACIT — Android Camera Injection Toolkit

ACIT is an Android and iOS camera QA toolkit for feeding synthetic patterns and local media into a consumer owned by the test application. The shared C++ engine validates pixel buffers, assigns media timestamps and controls session state. Platform frameworks handle media decoding and rendering.

| Target | Current scope |
| --- | --- |
| Linux x86_64 | Headless RGBA consumer, native lifecycle tests, and FFmpeg media integration tests |
| Android API 29+ | Kotlin control app, local media and synthetic frame sources, JNI delivery, and an instrumentation test APK |
| iOS/iPadOS 17+ | SwiftUI control app with AVFoundation and Core Image integration. Requires build and verification on macOS |

## Quick start

On a machine with CMake 3.22+, a C++20 compiler, Python 3, and FFmpeg:

```sh
cmake -S . -B build/host -DCMAKE_BUILD_TYPE=Release
cmake --build build/host --parallel
ctest --test-dir build/host --output-on-failure
python3 tools/benchmark.py build/host
```

See the [build guide](docs/BUILD.md), [installation guide](docs/INSTALLATION.md), [user guide](docs/USER_GUIDE.md), and [test report](docs/TEST_REPORT.md).

## Current limits

Frame delivery and synthetic emulation operate inside ACIT’s own consumer. Camera1, Camera2, CameraX, NDK and AVCaptureSession interception and a custom AOSP provider remain pending. Public iOS APIs do not expose a camera HAL provider. Mobile frame-rate settings are targets. See [compatibility](docs/COMPATIBILITY.md) and [limitations](docs/LIMITATIONS.md).

## Engineering documentation

[Architecture](docs/ARCHITECTURE.md) · [Android](docs/ANDROID.md) · [iOS](docs/IOS.md) · [API reference](docs/API_REFERENCE.md) · [Developer guide](docs/DEVELOPER_GUIDE.md) · [Open-source research](docs/OPEN_SOURCE_RESEARCH.md) · [Reuse matrix](docs/REUSE_MATRIX.md) · [Code provenance](docs/CODE_PROVENANCE.md) · [Licenses](docs/THIRD_PARTY_LICENSES.md) · [Security](docs/SECURITY.md) · [Roadmap](docs/ROADMAP.md) · [Tasks](TASKS.md) · [Release assessment](docs/FINAL_REPORT.md)
