# Test plan

| ID | Test | Acceptance |
| --- | --- | --- |
| H01 | Native lifecycle and clock | Dimensions and timestamps correct. Invalid inputs rejected. Pause, consumer error and 100 repeated start/stop cycles recover correctly. |
| H02 | Host media delivery | Decoded MP4 and PNG frames match the downstream output byte for byte. Truncated frame input fails. |
| H03 | Sanitizers | H01 and H02 pass using AddressSanitizer and UndefinedBehaviorSanitizer. |
| H04 | Android JNI declarations on Linux | Java invokes the built Kotlin declarations and the same C++ JNI bridge. Verify data, state transitions and Java callback exceptions. |
| A01 | Android native bridge | Debug instrumentation receives four known pixels at expected sequence and timestamp. Pause blocks delivery and restart succeeds. |
| A02 | Emulator Camera2 fixture | Dedicated AVD uses official camera file input. Camera2 captures a YUV image with chroma consistent with the red fixture. |
| A03 | Android application media | Synthetic, PNG and H.264 reach the owned preview. Start and Stop update the visible activity. Check loop, invalid media, background and recovery separately. |
| I01 | iOS build and media | Xcode build succeeds. Test modes on simulator and physical iOS/iPadOS devices with selected local media and interruption/restart. |
| S01 | AOSP lab provider | A controlled system image boots, provider registers a separate camera, independent consumer captures expected content, physical camera remains available. |
| P01 | Mobile performance | Measure 720p30, 1080p30 and 1080p60 where supported. Record latency, drops, CPU, memory and thermals with a 24-hour soak on a target device. |

Expected host frame hashes depend on FFmpeg version. Tests use only generated media.
