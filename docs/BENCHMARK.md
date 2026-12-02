# Benchmark

Linux x86_64, GCC 14.2.0 Release, FFmpeg 7.1.5 Debian package, 300 FFmpeg synthetic RGBA frames through a kernel pipe to the native consumer. Output went to the null device. The run includes FFmpeg startup, pattern generation, conversion and interprocess transfer.

| Resolution | Fixture rate | Elapsed | Throughput | Undelivered |
| --- | ---: | ---: | ---: | ---: |
| 1280×720 | 30 FPS | 1.267 s | 236.74 FPS | 0 |
| 1920×1080 | 30 FPS | 1.821 s | 164.72 FPS | 0 |
| 1920×1080 | 60 FPS | 1.762 s | 170.26 FPS | 0 |

Reproduce with `python3 tools/benchmark.py build/host --size WIDTHxHEIGHT --fps RATE --frames 300`. This unpaced test measures host pipeline throughput. The mobile sections below report the measurements available for each device and simulator.

## Mobile playback diagnostics

Android and iOS report measured delivery FPS from the first and latest callback arrival on a monotonic clock. The estimate restarts after pause or resume. The per-frame time to callback covers source frame acquisition, rendering and delivery to the native callback. The displayed drop count covers the preview queue. These measurements describe the app pipeline. Sensor-to-display latency and device benchmark runs remain separate acceptance items.

Playback schedules against the previous monotonic deadline to avoid accumulating wake-up delay. When processing misses the next deadline, it rebases at the current time. Pause and resume reset the pacing anchor. Media sequence and timestamps still describe delivered frames.

Android playback borrows the rendered software bitmap during the JNI callback. This removes one full RGBA copy and one session-sized allocation from the path to the headless consumer. Preview and shared-memory IPC still make their own copies for their separate lifetimes. [Android NDK Bitmap API](https://developer.android.com/ndk/reference/group/bitmap)

The Android `TRANSFER` probe compares both paths in the same process, at 720p and 1080p. After six warmup pairs it alternates the order of 60 measured pairs. Each path feeds the same synchronous consumer and validates RGBA, sequence and timestamp. The report gives p50, p95 and the full-frame byte count copied by the old path. These timings cover submission through callback completion. The separate playback benchmark includes source rendering and pacing.

The API 35 x86_64 AVD at `a931ba7` measured the following times for 60 pairs per resolution.

| Resolution | Old copy per frame | Copy p50 (µs) | Copy p95 (µs) | Borrow p50 (µs) | Borrow p95 (µs) |
| --- | ---: | ---: | ---: | ---: | ---: |
| 1280×720 | 3,686,400 bytes | 267.832 | 546.845 | 4.308 | 8.987 |
| 1920×1080 | 8,294,400 bytes | 705.936 | 5,994.833 | 6.077 | 12.669 |

The same AVD delivered 16.64, 27.83 and 39.11 FPS in the separate 720p/30, 1080p/30 and 1080p/60 playback cases. A second pre-optimization run at `621d407` recorded 19.93, 20.97 and 40.36 FPS at those settings. The variation between runners limits comparisons across individual runs. Both results were below their respective targets. [First run](https://github.com/defu2005/ACIT/actions/runs/46523299629/job/142217563544) · [Second run](https://github.com/defu2005/ACIT/actions/runs/46526663162/job/142229383435)

Unrotated and unmirrored Android synthetic playback now submits the generated RGBA bitmap directly. This removes the extra output bitmap, full-frame clear and Canvas draw for the source used in the playback benchmark. The first hosted results after this change are recorded below. [Playback implementation](../android/app/src/main/java/org/acit/Playback.kt)

The synthetic generator keeps the static upper color bars in the existing bitmap. Each frame redraws the rows behind the changing label and the antialiased band edge. The headless fixture checks that the label changes on consecutive frames and verifies the expected bar color both with and without mirroring. [Generator](../android/app/src/main/java/org/acit/FrameSource.kt) · [Pixel checks](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt)

## Mobile benchmark harness

The Android instrumentation option `-e benchmark true` and iOS `PlaybackBenchmarkTests` each measure 60 consecutive synthetic RGBA callbacks at 720p/30, 1080p/30 and 1080p/60. Each run checks dimensions, sequence and media timestamps, then reports delivered FPS, elapsed time to first callback and p95 absolute deviation from the nominal callback interval. The measurements use headless playback, including source draw, conversion and the native callback. CI keeps the logs and the XCTest result bundle.

Run the same probes on a provisioned phone or tablet to collect hardware results. The AVD and iOS Simulator measure their own runtime environments. GPU load, battery, thermal behavior, long soak and physical-device performance still need separate collection.

### Android AVC playback

Generate the three instrumented fixtures with `sh tools/generate_avc_benchmark.sh` before assembling the Android test APK. The script uses FFmpeg with libx264 and writes three-second H.264 clips into the Gradle build directory. Each clip changes from red to blue after half a second. The assets ship in the instrumentation APK. Record the FFmpeg version and SHA-256 hashes when comparing runs.

Run the installed Android instrumentation with:

```sh
adb shell am instrument -w -r -e benchmark_avc true \
  org.acit.test/org.acit.FrameDeliveryInstrumentation
```

The three `AVC_BENCHMARK` lines identify the decoder selected for each fixture and report delivered FPS, startup and p95 callback jitter. The benchmark uses the playback decoder selector with the fixture's own track format and reports unsupported when Android returns no matching decoder. Each measured case verifies 60 RGBA callbacks, sequence and media time, and checks the red and blue pixels. The measurement includes strict MediaCodec decoding, libyuv conversion and native delivery. Playback borrows the opaque software bitmap when the decoder output matches the output size and the transform is identity. CI requires 720p/30 and 1080p/30 to run.

### iOS AVC playback

Run `sh tools/generate_avc_benchmark.sh ios/build/benchmark-assets` from the repository root, then generate the Xcode project. Run `ACITTests/PlaybackBenchmarkTests/testAVCDeliveryProfiles` on the selected Simulator or provisioned device. XcodeGen includes these optional files in the XCTest bundle. The test measures 60 consecutive callbacks through AVAssetReader, Core Image and native delivery for each profile and checks resolution, media time, sequence, center color and alpha. It publishes `AVC_BENCHMARK` lines and XCTest attachments. Hosted CI requires three reports and retains FFmpeg version, fixture checksums and the result bundle. The 1080p profiles exercise the headless test configuration.

When H.264 fills the exact output bounds and the track and output transforms are identity, Core Image renders the source into the RGBA destination without adding the black compositing layer. Other inputs use the full pipeline. A Simulator 1080p/30 run with black compositing enabled emits `AVC_COMPOSITED` for a same-run comparison. The `opaque_video_renders` count records fresh renders that took the shorter path. CI verifies that the default comparison takes this path and the composited comparison does not. A separate XCTest checks RGBA parity within one byte per component and requires opaque output.

The iOS Simulator comparison at `64c6525` passed pixel parity and measured the following 60-callback profiles. Removing black compositing with BGRA input improved delivered rate from 0.87 to 1.17 FPS and reduced p95 render time from 1559.62 to 1257.60 ms. Bi-planar YUV input reached 1.66 FPS in the same run. All three profiles remained below the 30 FPS target. These results describe this hosted Simulator run. [iOS job](https://github.com/defu2005/ACIT/actions/runs/46558328424/job/142338981044)

| 1080p/30 path | Delivered FPS | p95 render (ms) | Process CPU (ms) | Fresh renders without compositing |
| --- | ---: | ---: | ---: | ---: |
| BGRA with compositing | 0.87 | 1559.62 | 7779.54 | 0 |
| BGRA without compositing | 1.17 | 1257.60 | 6041.77 | 60 |
| Bi-planar YUV without compositing | 1.66 | 872.38 | 3531.43 | 60 |

A repeat at `7fca00c` passed the same parity and path-selection checks. It measured 1.00 FPS without compositing, 1.24 FPS with compositing and 1.23 FPS with bi-planar YUV. Render p95 was 1418.17, 1217.19 and 1079.60 ms, respectively. The ranking of the two BGRA paths changed across Simulator runs. [Repeat iOS job](https://github.com/defu2005/ACIT/actions/runs/46559285344/job/142342274828)

To measure all three paths on a signed iPhone or iPad, generate the benchmark fixtures and run the same XCTest with the comparison flag. Preserve the result bundle and the device's OS, model and power conditions.

```sh
TEST_RUNNER_ACIT_COMPARE_AVC_PATHS=1 xcodebuild test \
  -project ios/ACIT.xcodeproj -scheme ACIT -destination 'id=TEST_DEVICE_UDID' \
  -only-testing:ACITTests/PlaybackBenchmarkTests/testAVCDeliveryProfiles \
  -resultBundlePath build/evidence/ios-avc-device.xcresult
```

### First hosted AVC results

Each sample passed the callback and fixture checks. Results are specific to the hosted guests. Startup includes opening the source and preparing the first output.

| Target | Android AVD FPS | Android startup (ms) | iOS Simulator FPS | iOS startup (ms) |
| --- | ---: | ---: | ---: | ---: |
| 720p/30 | 24.02 | 567.50 | 0.72 | 34558.14 |
| 1080p/30 | 16.07 | 494.48 | 1.38 | 817.87 |
| 1080p/60 | 33.12 | 176.52 | 1.39 | 414.72 |

Android at `7b363a8` used `c2.goldfish.h264.decoder` and still drew decoded bitmaps through Canvas. Its separate synthetic benchmark with direct submission reached 28.20, 29.00 and 49.53 FPS at the same targets. iOS at `fd787d1` decoded through AVAssetReader and rendered through Core Image. [Android job](https://github.com/defu2005/ACIT/actions/runs/46528479215/job/142235792947) · [iOS job](https://github.com/defu2005/ACIT/actions/runs/46529012577/job/142237621370)

### Android after direct AVC bitmap submission

The API 35 AVD on `7065ede` used the same decoder as the first AVC run. The earlier and later runs were on separate hosted runners, so the difference includes runner variability.

| Target | AVC FPS | Startup (ms) | Callback jitter p95 (ms) | Synthetic FPS |
| --- | ---: | ---: | ---: | ---: |
| 720p/30 | 29.82 | 130.02 | 23.94 | 27.10 |
| 1080p/30 | 30.42 | 125.27 | 20.74 | 30.34 |
| 1080p/60 | 58.89 | 66.94 | 10.59 | 55.55 |

The same job passed the native-size AVC pixel check on API 29, API 35 and the API 35 16 KB guest. Hosted FPS and jitter have separate acceptance from physical-device performance. [Android job](https://github.com/defu2005/ACIT/actions/runs/46530021324/job/142241174969)

The benchmark now also reports `source_p95_ms` for per-frame source acquisition and `render_p95_ms` for preparing the output bitmap. Android source timing includes MediaCodec and libyuv. The iOS direct synthetic path generates pixels in the render interval. The intervals exclude stream opening, pacing waits and consumer work. The transfer microbenchmark remains the measurement for Android JNI callback delivery.

### Android Redmi K40G

The interrupted 720p/30 synthetic soak at `147b174` retained 159 minute checkpoints. Between the first and last recorded checkpoints, 283,930 frames arrived over 9,483.939 seconds, or 29.94 FPS. The process consumed 997,792 ms of CPU time in that window, averaging 10.52% of one core. PSS rose from 26,932 to 54,463 KiB. Over the last hour the 60 samples ranged from 53,934 to 54,463 KiB. All sampled thermal status values were 0. These observations cover the recorded interval. Long-term memory stability and 24-hour completion remain open. [Checkpoint log](evidence/redmi-k40g-147b174-partial-soak.txt) · [Test environment](TEST_REPORT.md#physical-android-device)

The Redmi K40G ran the debug APK and instrumentation at `8cc5cab` on Android 14 (API 34, arm64-v8a) over USB. Each row examined 60 AVC frames with `c2.mtk.avc.decoder` and the existing per-frame pixel, sequence and pacing checks. The cadence deficit was zero in all three probes. [Test environment](TEST_REPORT.md#physical-android-device)

| Target | AVC FPS | Startup (ms) | Callback jitter p95 (ms) | Maximum callback gap (ms) | Synthetic FPS |
| --- | ---: | ---: | ---: | ---: | ---: |
| 720p/30 | 30.38 | 156.21 | 7.95 | 43.56 | 30.00 |
| 1080p/30 | 30.28 | 124.89 | 8.95 | 42.46 | 30.00 |
| 1080p/60 | 60.30 | 173.18 | 7.06 | 24.75 | 59.84 |

The decoder selection fix at `147b174` measured 30.10, 30.21 and 60.28 AVC FPS for the same profiles. The device codec log still showed the MediaTek decoder for all three large profiles. Startup measured 332.41, 253.75 and 229.08 ms in this repeat, so the two one-off runs show a startup difference without establishing a repeatable regression. These measurements and the separate 65-second synthetic soak cover one device and firmware.

### iOS Simulator stage timing

On iOS Simulator at `0c7c5ce`, the measured stages were:

| Target | Source p95 (ms) | Render p95 (ms) |
| --- | ---: | ---: |
| 720p/30 | 1171.63 | 1078.05 |
| 1080p/30 | 0.80 | 1133.48 |
| 1080p/60 | 1.06 | 1341.49 |

Rendering dominates both 1080p measurements. The 720p measurement also encountered long source waits. The Simulator benchmark now repeats 1080p/30 with Core Image's software rendering option and reports `AVC_SOFTWARE_RENDERER` after applying the same output checks. Apple notes the option can have no effect on platforms without OpenCL. [iOS job](https://github.com/defu2005/ACIT/actions/runs/46531926964/job/142247799035) · [Core Image renderer option](https://developer.apple.com/documentation/coreimage/cicontextoption/usesoftwarerenderer)

At `7aa3877`, Simulator XCTest verified output bitmap reuse across repeated source samples. The same-rate AVC benchmarks measured 4.29, 2.02 and 3.60 FPS on a separate runner. Their render p95s were 413.51, 1176.08 and 322.10 ms. The same-rate results remain below target, with substantial variation across CI runs. [iOS job](https://github.com/defu2005/ACIT/actions/runs/46533217186/job/142252301049)

At `2efb2c2`, the same Simulator runner measured 1.40 FPS and 1061.69 ms render p95 with the default renderer at 1080p/30. Requesting software rendering yielded 1.54 FPS and 935.75 ms render p95. Both cases verified 60 callbacks including pixel and timestamp checks. These results keep the default rendering configuration in app playback. The comparison records the requested configuration because the option can have no effect on some platforms. [iOS job](https://github.com/defu2005/ACIT/actions/runs/46533648964/job/142253795669)

The Simulator comparison now repeats the same 1080p/30 AVC clip with AVAssetReader requesting video-range bi-planar YUV instead of BGRA. The reader checks the actual CVPixelBuffer format. Core Image still produces sRGB RGBA for the consumer, and the same pixel, alpha and timestamp checks apply. The result appears as `AVC_YUV_DECODE`. App playback defaults to BGRA while this comparison is evaluated. [Apple's decoder format guidance](https://developer.apple.com/documentation/AVFoundation/AVAssetReaderTrackOutput)

At `d4b0f3a`, 1080p/30 delivered 1.81 FPS with BGRA and 1.96 FPS with bi-planar YUV on the same runner. Render p95 was 836.55 ms with BGRA and 921.68 ms with YUV. Both cases passed the format, pixel, alpha and timestamp checks. The measured rendering tail still dominated, and production playback keeps the BGRA reader. [iOS job](https://github.com/defu2005/ACIT/actions/runs/46536644983/job/142264211065)

On the standard Android API 35 AVD at the same commit, AVC source acquisition and conversion measured 55.41, 20.72 and 26.20 ms p95 at the same three targets. Render preparation measured 0.01 ms p95 in each case with direct bitmap submission. Delivered rates were 28.13, 30.35 and 57.11 FPS. These measurements completed before the separate 16 KB guest ran out of memory. [Android job](https://github.com/defu2005/ACIT/actions/runs/46531926964/job/142247799480)

## Continuous playback and restart

The 60-frame synthetic and AVC profiles report process CPU time from just before playback startup through teardown. Android samples process PSS at both boundaries. iOS records the process-wide resident-memory high-water mark at both boundaries, so a later profile may inherit an earlier peak. These figures include test-host work within the measurement window. The continuous probe below collects additional samples over time.

Each profile records the longest callback gap and `cadence_deficit_frames`. The latter counts complete target frame periods between the first and last callbacks, subtracts the observed callback intervals, and floors the result at zero. The probe separately verifies that delivered sequences are contiguous. Preview queue drops have their own counter, and source sample repeats can occur when source and output rates differ.

The hosted 65-second 720p/30 soak passed on both platforms with a minute-level checkpoint and three restarts. The probes check RGBA pixels, dimensions, contiguous sequence numbers and expected media timestamps before starting three new sessions. Logs report callback count, elapsed time, the longest interval between consecutive callbacks, and initial and restart startup times. Android measures process CPU time and samples PSS. iOS measures process CPU time and reports the process-wide peak resident size. The two end samples are taken after the continuous session and before the restart trials. Memory and OS thermal status are sampled once per minute. [Test report](TEST_REPORT.md#hosted-verification)

The soak report includes OS thermal status and battery readings at the boundaries of continuous playback. Android records charge percentage, charge counter in µAh when exposed, and charging status. iOS records charge percentage and battery state on devices and reports battery data as unavailable on Simulator. Battery samples describe the entire device. For a physical comparison, record whether power was connected and keep the display and workload comparable between runs. [Android battery API](https://developer.android.com/reference/android/os/BatteryManager) · [iOS battery API](https://developer.apple.com/documentation/uikit/uidevice/batterylevel)

On an authorized Android device with the debug app and instrumentation installed:

```sh
python3 tools/run_android_soak.py --serial TEST_SERIAL --seconds 86400 \
  --evidence build/evidence/android-soak
```

The runner records the device fingerprint, ABI, Android API, model, source checkout and exact instrumentation command. It records SHA-256 for each installed playback and instrumentation APK, including splits. Devices that restrict ADB reads report the missing checksums explicitly. Compare the recorded hashes with the build artifacts to identify the APK build commit. The runner streams checkpoints into the evidence directory. A valid summary requires success, the requested duration, three restart measurements and at least one checkpoint for runs of 60 seconds or longer.

GitHub Actions uses this runner and archives the Android soak under `evidence/soak`. The hosted AVD checks the installed playback and instrumentation APK hashes against the outputs of the same job and saves the comparison in `apk-verification.txt`. To check a saved run without a device, invoke `python3 tools/run_android_soak.py --validate-log evidence/soak/instrumentation.txt --seconds 65` with the requested duration.

Android soak instrumentation holds a timed partial wake lock in the debug APK until the continuous trial and restarts end. This keeps the CPU awake while allowing the display to turn off. For battery measurements record display state and power connection alongside the result. [Android PowerManager](https://developer.android.com/reference/android/os/PowerManager#PARTIAL_WAKE_LOCK)

On a provisioned iOS device, run the XcodeGen-generated scheme with normal development signing. XCTest forwards the duration from `TEST_RUNNER_ACIT_SOAK_SECONDS`. The command allows 24 hours for playback plus five minutes for startup and restart checks. The test host keeps the display awake and restores its previous idle timer setting on exit. [Xcode timeout options](https://developer.apple.com/documentation/xcode-release-notes/xcode-11_4-release-notes) · [UIKit idle timer](https://developer.apple.com/documentation/uikit/uiapplication/isidletimerdisabled)

```sh
TEST_RUNNER_ACIT_SOAK_SECONDS=86400 xcodebuild test \
  -project ios/ACIT.xcodeproj -scheme ACIT -destination 'id=TEST_DEVICE_UDID' \
  -only-testing:ACITTests/PlaybackSoakTests/testContinuousDeliveryAndRestart \
  -test-timeouts-enabled YES -default-test-execution-time-allowance 86700 \
  -maximum-test-execution-time-allowance 86700 \
  -resultBundlePath build/evidence/ios-soak.xcresult
```

Use a dedicated device, retain the runner logs and record the device, OS, ABI and commit alongside the result. A 24-hour run remains pending on both platforms.

### Hosted baseline

GitHub Actions measured the synthetic pipeline at commit `a1e55c3`. Each row is one 60-callback sample.

| Runtime | Profile | Delivered FPS | Startup (ms) | p95 interval deviation (ms) |
| --- | --- | ---: | ---: | ---: |
| Android API 35 x86_64 AVD | 720p/30 | 16.43 | 12.59 | 129.74 |
| Android API 35 x86_64 AVD | 1080p/30 | 20.94 | 294.34 | 81.97 |
| Android API 35 x86_64 AVD | 1080p/60 | 43.82 | 25.61 | 66.43 |
| iOS 18.5 Simulator | 720p/30 | 2.02 | 878.94 | 929.11 |
| iOS 18.5 Simulator | 1080p/30 | 1.32 | 680.21 | 1279.26 |
| iOS 18.5 Simulator | 1080p/60 | 1.29 | 658.86 | 1188.40 |

These runs did not achieve their target rates. The single short sample on each hosted profile is sensitive to runner load. [Android log](https://github.com/defu2005/ACIT/actions/runs/46418540841/job/141847391281) · [iOS log](https://github.com/defu2005/ACIT/actions/runs/46418540841/job/141847391653)

### After direct iOS synthetic rendering

The hosted iOS Simulator used the same headless harness at `f40d5cf`. Each profile delivered 60 callbacks.

| Profile | Baseline FPS | Delivered FPS | Startup (ms) | p95 interval deviation (ms) |
| --- | ---: | ---: | ---: | ---: |
| 720p/30 | 2.02 | 28.10 | 27.73 | 4.63 |
| 1080p/30 | 1.32 | 28.26 | 14.40 | 3.54 |
| 1080p/60 | 1.29 | 53.86 | 15.91 | 3.04 |

The result covers the unrotated, unmirrored synthetic path on the simulator. Media, transformed synthetic input and hardware performance require their own measurements. [CI log](https://github.com/defu2005/ACIT/actions/runs/46420202497/job/141853098210)

### After deadline-based pacing

At `240ef78`, iOS Simulator delivered 29.99, 29.98 and 60.00 FPS on the three synthetic profiles. The Android API 35 AVD delivered 21.56, 25.32 and 33.28 FPS. Each sample contains 60 callbacks. The separate 720p/30 short soak delivered 241 frames on iOS and 238 on Android over just over eight seconds. Runner load varied between short samples. [CI run](https://github.com/defu2005/ACIT/actions/runs/46512060296)
