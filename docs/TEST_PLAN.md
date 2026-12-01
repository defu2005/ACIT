# Test plan

| ID | Test | Acceptance |
| --- | --- | --- |
| H01, H05 | Native lifecycle, clock and plane layouts | Verify dimensions, timestamps, sequence and bytes at the callback. Reject invalid buffers. Exercise pause, consumer errors and repeated start/stop. Check RGBA, BGRA, NV12, NV21, I420 and flexible YUV420. |
| C01 | Host media and sanitizers | FFmpeg MP4 and PNG frames match downstream bytes. Truncated input fails. Run the host suite in Release and under ASan/UBSan. On Linux, the JNI declaration probe can also invoke the C++ bridge via the built Kotlin declarations. |
| A01, A04, A05 | Android JNI and media | Instrumentation reads four known JNI pixels at the expected time and sequence. Pause blocks delivery and restart succeeds. The headless consumer verifies positions of synthetic bars after mirroring and 90° rotation, PNG fit/fill, and sequential H.264 through EOF and rewind. A rotated AVC track verifies portrait fit, landscape borders, and the effect of a user quarter turn through the sequential decoder. Corrupt PNG and MP4 report distinct errors, then valid fixtures deliver pixels again. Run on API 29 and 35. |
| A06 | Android 16 KB | Verify APK and ELF alignment for the release package. Require guest page size 16384 before the JNI, headless playback and activity tests. Run on physical arm64 when available. |
| A02, A03 | Independent Android camera consumers | Exercise rear video, rear image, synthetic front and disabled front. Check Camera1 preview and JPEG, Camera2 YUV/JPEG and lifecycle, CameraX analysis and MP4, and native NDK YUV. Validate decoded fixture pixels at each implemented output. Check external interruptions and additional recording paths on authorized targets. |
| M01, M02, M03 | Backend routing and playback outputs | Verify the owned emulation source, gate unavailable backends, change resolution and rate in a running session, and verify ordered frames at the sink while preview consumption is stalled. |
| I01, I02, I03, I04 | iOS simulator and device | Run XCTest on Simulator for PNG, AVC color transitions, EOF and looping, synthetic input, rotation at the headless consumer, error handling, restarts and backpressure. Verify the unsigned arm64 app and XCTest bundle target the iOS device SDK. On a signed device check front/rear BGRA delivery, rear JPEG/MOV, and test hardware interruptions. |
| H04 | AOSP lab provider | Build and boot the designated userdebug image. Confirm Binder registration and a separate virtual camera ID, capture expected YUV and decoded JPEG at the independent consumer, and verify physical cameras remain available. |
| P01 | Mobile performance | Measure 720p30, 1080p30 and 1080p60 where supported. Record latency, drops, CPU, memory, thermal and power context. Repeat on physical hardware and run the 24-hour soak. |

The IDs above match [the project tracker](../TASKS.md). Fixture-based tests use generated media. Host hashes depend on the FFmpeg version. [Test results](TEST_REPORT.md)
