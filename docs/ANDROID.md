# Android

The Kotlin activity offers local image/video delivery and synthetic color bars with a frame counter. The picker uses the Storage Access Framework. ImageDecoder handles stills. MediaMetadataRetriever samples local video at the requested time. Canvas fits the result into a fixed RGBA frame. A JNI bridge sends the native callback to the owned Android preview consumer.

The APK targets API 35 and has a minimum SDK of 29. Its arm64-v8a and x86_64 libraries are built for flexible page sizes, with 16 KB alignment verified in the APK. The optional Camera2 fixture instrumentation needs the debug manifest’s CAMERA permission. The release manifest has no camera permission. The Camera API and HAL modes display prerequisites with Start disabled. Build, install and instrumentation commands are in the [build guide](BUILD.md) and [installation guide](INSTALLATION.md).
