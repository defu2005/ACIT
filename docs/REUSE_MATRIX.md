# Reuse matrix

| Component | Disposition | Reason |
| --- | --- | --- |
| Android media, image decoding and Canvas | REUSED | Platform APIs already provide frame extraction, orientation-aware image input and scaling. |
| Apple AVFoundation, ImageIO and Core Image | REUSED | Platform frameworks provide sample reading, format conversion and compositing. |
| MetalPetal 1.25.2 | REFERENCE ONLY | The reviewed Metal/CVPixelBuffer path leaves CPU-readable RGBA, synchronization and output color handling to the integration. Test those costs before adopting a dependency. [Source review](OPEN_SOURCE_RESEARCH.md) |
| FFmpeg CLI | REUSED | Existing test-pattern filter, fixture encoding and pixel format conversion. |
| Gradle wrapper | REUSED | Reproducible verified Gradle distribution. |
| SDK media APIs | ADAPTED | Platform-owned source adapters implement the app-local frame contract. |
| Frame validation, timestamps and callback contract | NEWLY DEVELOPED | Thin shared C ABI covering only the custom data and state contract. |
| Android Camera Samples and AndroidX Media | REFERENCE ONLY | Neither is required for the current application path. |
| AndroidX CameraX 1.5.3 | REUSED | Camera2, Lifecycle, View and Video artifacts support preview, analysis, still capture and MP4 recording in the standalone test app. [Source and license](CODE_PROVENANCE.md) |
| libyuv | REUSED | Pinned static library converts flexible YUV to Android RGBA. It supplies color matrices and platform-optimized conversion. |
| AOSP Virtual Camera and Camera HAL AIDL | REFERENCE ONLY | Upstream Binder registration, stream handling and provider interface define the controlled lab targets. [Source review](OPEN_SOURCE_RESEARCH.md) |
| Cuttlefish camera configuration | REFERENCE ONLY | The phone product's vendor camera supplies a distinct baseline. A matching lab image still needs to verify the upstream framework provider. [Source review](OPEN_SOURCE_RESEARCH.md) |
| AOSP VirtualCameraDemo | REFERENCE ONLY | Its MediaPlayer producer can supply a video fixture on a provisioned virtual device. The privileged sample target requires a matching AOSP checkout and a companion association. |
| System-wide camera replacement candidates | REJECTED | Exceeds the app-owned fixture boundary. |

No forks, imported camera source refactors, or upstream patches are shipped.
