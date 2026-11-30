# Compatibility

| Platform / image | ABI | Backend | Permission / signing | Format and controls | Build | Runtime evidence |
| --- | --- | --- | --- | --- | --- | --- |
| Linux x86_64, GCC 14.2 | x86_64 | Native callback, FFmpeg fixture | User-space process | RGBA8888, fixed timestamps and dimensions | Pass | VERIFIED, H01–H03 |
| Android API 29+ target, SDK 35 | arm64-v8a, x86_64 | Owned preview and synthetic app emulation | Debug signature for debug packages. File access via document picker. | RGBA8888, 320×180/640×360/1280×720, targets 15/24/30 FPS | Pass | BLOCKED on the software AVD. Physical devices untested. |
| Android 35 AVD, default x86_64 image rev. 2 | x86_64 | Official camera file option, Camera2 independent capture | Explicit debug CAMERA grant | YUV capture from designated front/back camera | Android debug build passed | BLOCKED by guest boot watchdog. No camera sample captured. |
| Android custom AOSP or Cuttlefish | arm64 or x86_64 planned | Official provider integration, separate lab camera | System privileges and lab image | Upstream documents YUV/JPEG. ACIT formats unverified. | None | BLOCKED |
| iOS/iPadOS 17+ | arm64 target, simulator varies | Owned preview and synthetic app emulation | Xcode and signing for physical device, system picker for files | RGBA8888, same UI presets as Android | iOS 18.5 Simulator built at `829fdad` | Simulator XCTest passed at that commit. Physical devices untested. |
| iOS/iPadOS stock and simulator | Varies | Public camera HAL provider | No public provider API | No target | N/A | UNSUPPORTED |
| Other Android firmware and iOS devices | Varies | Camera API adapters / other targets | Varies by owned app and environment | No tested contract | None | UNTESTED |

Version, CPU, device model and firmware claims are limited to rows with named evidence. See [test results](TEST_REPORT.md) for hashes, tools, runtime details and output.
