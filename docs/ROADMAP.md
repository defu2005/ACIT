# Roadmap

| Phase | Status | Evidence or gap |
| --- | --- | --- |
| 0. Research and feasibility | Partial | Pinned reference review, toolchain inventory and reuse ADR. Full ecosystem audit pending. |
| 1. Project foundation | Verified on CI | Native Release and sanitizers, Android APKs, iOS Simulator and unsigned arm64 iOS device archive. [Hosted results](TEST_REPORT.md#hosted-verification) |
| 2. Frame engine | Partial | Host tests validate six pixel layouts. Mobile playback delivers RGBA. Hardware timing and broader mobile format coverage remain open. [Native API](API_REFERENCE.md) |
| 3. Android backends | Partial | AVD coverage includes APK playback and separate Camera1, Camera2, CameraX and NDK probes. Physical devices and the AOSP HAL lab remain open. [Compatibility](COMPATIBILITY.md) |
| 4. iOS backends | Partial | Simulator passed media and synthetic delivery. AVCaptureSession still needs signing and a physical device. iOS HAL registration is unsupported. [iOS](IOS.md) |
| 5. Cross-platform integration | Partial | Common native session and consistent controls. Capabilities remain scoped to implemented modes. |
| 6. Testing and compatibility | Partial | API 29 and 35 AVD, API 35 16 KB guest and iOS Simulator passed the scoped runtime checks. [Test report](TEST_REPORT.md#hosted-verification) |
| 7. Performance | Partial | Hosted mobile AVC and synthetic benchmarks and 65-second soaks are recorded. Device profiling and 24-hour soak remain open. [Benchmarks](BENCHMARK.md) |
| 8. Audit | Partial | Native sanitizers and Android lint. Full distribution and device audit pending. |
| 9. Documentation and release | Partial | Working documentation and APK debug build. Signed release pending. |
