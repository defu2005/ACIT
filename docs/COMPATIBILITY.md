# Compatibility

| Platform / image | ABI | Backend | Permission / signing | Format and controls | Build | Runtime evidence |
| --- | --- | --- | --- | --- | --- | --- |
| Linux x86_64, GCC 14.2 | x86_64 | Native callback, FFmpeg fixture | User-space process | RGBA8888, fixed timestamps and dimensions | Pass | VERIFIED, H01–H03 |
| Android API 29 AVD | x86_64 | Owned playback, JNI and activity | Debug signature and MediaStore fixtures | RGBA8888, synthetic pattern, PNG, sequential AVC and track rotation | Debug APK passed | Sequential color and rotation checks passed at `9c50c3e`. [Hosted evidence](TEST_REPORT.md#hosted-verification) |
| Android API 35 AVD | x86_64 | Owned playback, JNI and activity | Debug signature and MediaStore fixtures | RGBA8888, synthetic pattern, PNG and AVC | Debug APK passed | VERIFIED in hosted KVM CI for the commits in the test report. |
| Android API 35, 16 KB AVD | x86_64 | Owned playback, JNI, activity and independent debug APK | Debug signature and MediaStore fixtures | RGBA8888, synthetic pattern, PNG and AVC, layout negotiation over Binder | ELF and ZIP alignment passed for playback APKs | Playback and IPC layout negotiation passed at `6488a41` with a confirmed 16384-byte guest page size. [Hosted evidence](TEST_REPORT.md#hosted-verification) |
| Android API 35 AVD | x86_64 | Camera1, Camera2, CameraX and NDK in separate test APK | Explicit debug CAMERA grant | Front/rear capture and video/image emulator inputs | Debug APK passed | VERIFIED in hosted KVM CI for the commits in the test report. |
| Android 17 AOSP Cuttlefish userdebug | x86_64 | Official Virtual Camera provider | Pinned lab image and standard Binder controls | Separate camera ID and independent YUV/JPEG capture pending | Upstream build `16968706` lists the provider and init definition | PARTIAL. QEMU/KVM boot and Binder provider registration confirmed with SELinux enforcing. [Lab evidence](CAMERA_HAL_INJECTION.md) |
| iOS/iPadOS 17+ | arm64 target, simulator varies | Owned preview and synthetic app emulation | Xcode and signing for physical device, system picker for files | RGBA8888, same UI presets as Android | iOS 18.5 Simulator built at `829fdad` | Simulator XCTest passed at that commit. Physical devices untested. |
| iOS/iPadOS physical | arm64 | Owned AVCaptureSession test host | Development signing and camera permission | Source-timed BGRA and video-range NV12 before and after restart, rear JPEG and MOV capture | Unsigned app and XCTest at `d65bbe7` | Synthetic BGRA and NV12 passed on Simulator. Signed camera runtime pending. [CI build](https://github.com/defu2005/ACIT/actions/runs/46572693695/artifacts/15451676595) |
| iOS/iPadOS stock and simulator | Varies | Public camera HAL provider | No public provider API | No target | N/A | UNSUPPORTED |
| Other Android firmware and iOS devices | Varies | Camera API adapters / other targets | Varies by owned app and environment | No tested contract | None | UNTESTED |

Version, CPU, device model and firmware claims are limited to rows with named evidence. See [test results](TEST_REPORT.md) for hashes, tools, runtime details and output.
