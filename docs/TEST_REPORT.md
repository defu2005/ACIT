# Test report

The host CTest case `camera_lab_evidence` exercises ten cases with simulated ADB responses, including provider and baseline registration, userdebug enforcement and app-visible camera ID remapping. The remapping checks reject connection events for the wrong HAL camera and events that predate the test. An AOSP/Cuttlefish runtime result requires an authorized lab image. [Lab procedure](CAMERA_HAL_INJECTION.md)

## Hosted verification

[iOS job 142334645144](https://github.com/defu2005/ACIT/actions/runs/46557046950/job/142334645144) at `1dae81c` passed Simulator XCTest and the unsigned arm64 device build. All seven benchmark reports included maximum gap, cadence deficit, process CPU time and peak RSS. The 1080p/30 BGRA-decoded AVC profile measured 1.07 delivered FPS, a 1551.73 ms longest callback gap and 6594.08 ms of process CPU time. The synthetic profile at the same dimensions and target delivered 29.96 FPS, with zero cadence deficit and 80.72 ms of process CPU time. These figures are from the Simulator.

[Android job 142334645908](https://github.com/defu2005/ACIT/actions/runs/46557046950/job/142334645908) from the same run completed the 65-second soak and all six benchmarks on standard API 35. The 1080p/30 AVC fixture delivered 28.88 FPS and two fewer callback intervals than the target cadence in its sampling window. The wake-lock-enabled soak delivered 1945 frames and passed three restarts. The CI benchmark parser rejected the trailing decoder name before the job reached API 29 and 16 KB testing. [Android artifact](https://github.com/defu2005/ACIT/actions/runs/46557046950/artifacts/15445095761)

[iOS job 142330612992](https://github.com/defu2005/ACIT/actions/runs/46555862097/job/142330612992) at `5251fb0` passed Simulator XCTest and the unsigned arm64 device build. The 65-second soak delivered 1951 frames, recorded a 68.1 ms maximum callback gap and one checkpoint, and restarted in 6.6, 7.4 and 6.4 ms. The device-only idle timer change was built for arm64. It still needs a signed physical-device run.

[Android job 142330613231](https://github.com/defu2005/ACIT/actions/runs/46555862097/job/142330613231) from the same run passed API 29, API 35 and the 16384-byte guest. The standard API 35 soak delivered 1951 frames, recorded a 74.4 ms maximum callback gap and one checkpoint, and restarted in 2.1, 2.2 and 2.3 ms. All four jobs passed for this commit. [Android artifact](https://github.com/defu2005/ACIT/actions/runs/46555862097/artifacts/15444496305)

[Android job 142326974875](https://github.com/defu2005/ACIT/actions/runs/46554778393/job/142326974875) at `0ef4cc5` verified Camera1 NV21 at the shared native consumer for both facings on API 35. The rear 320×240 and front 176×144 preview probes each delivered native sequence 3 after JPEG capture and preview restart. The reported callback arrival intervals from the first frame were 537710250 ns and 2478881734 ns respectively. [Android artifact](https://github.com/defu2005/ACIT/actions/runs/46554778393/artifacts/15444146367)

[Android job 142325755547](https://github.com/defu2005/ACIT/actions/runs/46554417785/job/142325755547) at `4e34910` passed API 29, API 35 and the API 35 guest with 16384-byte pages. All three restored the selected image URI across Activity recreation and rendered the expected green center pixel. All three verified the Messenger sender UIDs in both directions across separate APKs. On API 35, Camera2, CameraX and NDK each verified native sequence 2, camera-relative presentation time, dimensions and center YUV on the front and rear cameras. [Android artifact](https://github.com/defu2005/ACIT/actions/runs/46554417785/artifacts/15442333175)

[Run 46543049664](https://github.com/defu2005/ACIT/actions/runs/46543049664) at `d81c3b7` passed Linux Release, ASan/UBSan, iOS Simulator and the unsigned arm64 iOS build. The synthetic BGRA sample-buffer XCTest verified irregular source presentation times at the native consumer. Standard Android API 35 passed the URI recreation and cross-APK UID checks. NDK delivered camera-relative YUV presentation times of 66666666 ns from rear camera `10` and 67612219 ns from front camera `1` on the third frame. API 29 rejected the second insertion of the green PNG due to a MediaStore `files._data` uniqueness error. The job ended before starting its 16 KB stage. [Android log](https://github.com/defu2005/ACIT/actions/runs/46543049664/job/142286457285) · [Android artifact](https://github.com/defu2005/ACIT/actions/runs/46543049664/artifacts/15438511808) · [iOS log](https://github.com/defu2005/ACIT/actions/runs/46543049664/job/142286456618)

[Android job 142275284216](https://github.com/defu2005/ACIT/actions/runs/46539826636/job/142275284216) at `7045c7e` verified both Messenger sender UIDs on standard API 35 (producer 10210, consumer 10209) and API 29 (producer 10147, consumer 10146). The 16 KB guest reported a 16384-byte page size, then failed during APK installation. Its logcat recorded a `system_server` crash followed by the package-service broken pipe, before instrumentation ran on that guest. [Android artifact](https://github.com/defu2005/ACIT/actions/runs/46539826636/artifacts/15437142553)

[Android job 142270297358](https://github.com/defu2005/ACIT/actions/runs/46538384541/job/142270297358) at `0d778e2` passed on API 29, API 35 and the API 35 guest with 16 KB pages. The independently installed camera-test APK verified three H.264 frames from shared memory on each guest. The test asserted that its PID and UID differed from the playback app's and checked the returned RGBA pixels, dimensions, sequence and presentation time. The APK manifest checks verified the debug receiver's signature permission and its absence from the playback release APK.

[iOS job 142270297152](https://github.com/defu2005/ACIT/actions/runs/46538384541/job/142270297152) at `0d778e2` verified that 90° clockwise rotation moved the first and last synthetic bars to the top and bottom at the native RGBA consumer. The Simulator suite and unsigned arm64 device build passed.

[Android job 142264211689](https://github.com/defu2005/ACIT/actions/runs/46536644983/job/142264211689) at `d4b0f3a` passed on API 29, API 35 and the API 35 guest with 16 KB pages. The headless RGBA consumer checked both pixel locations for the 90° clockwise synthetic bars on each guest. The playback test also verified the rotated H.264 fixture through the compatibility path.

[iOS job 142264211065](https://github.com/defu2005/ACIT/actions/runs/46536644983/job/142264211065) at `d4b0f3a` passed Simulator XCTest and the unsigned arm64 build. The 1080p/30 bi-planar YUV reader passed format, pixel, alpha and timestamp checks and delivered 1.96 FPS, compared with 1.81 FPS with BGRA. The still-image preview test also passed the same-image identity check on successive callbacks. [Benchmark details](BENCHMARK.md#ios-avc-playback)

[iOS job 142260100505](https://github.com/defu2005/ACIT/actions/runs/46535462791/job/142260100505) at `db7a300` passed Simulator XCTest and the unsigned arm64 build. The rational-time video tests verified the sample boundary immediately before and at 400 ms, along with EOF and clock continuity when looping.

[Android job 142255717583](https://github.com/defu2005/ACIT/actions/runs/46534204213/job/142255717583) at `9c0b32d` passed the API 29 and API 35 AVD runs, including the 16 KB image provisioned with 4096 MB RAM. The artifact records a 16384-byte page size and `MemTotal: 4014388 kB` on that guest. Its separate process verified three shared-memory H.264 frames. On the standard API 35 image, the 65-second soak delivered 1951 callbacks, with a 61.5 ms longest gap, 853 ms of process CPU time and one checkpoint. Restart startup was 1.9, 2.0 and 2.0 ms. All four jobs passed. [Android artifact](https://github.com/defu2005/ACIT/actions/runs/46534204213/artifacts/15433767528)

[iOS job 142255717470](https://github.com/defu2005/ACIT/actions/runs/46534204213/job/142255717470) at `9c0b32d` passed Simulator XCTest and the unsigned arm64 build. Its 65-second soak delivered 1948 callbacks and reported a 121.7 ms longest gap, one checkpoint and 1395.4 ms of process CPU time for the continuous trial. Restart startup was 7.6, 4.9 and 6.5 ms. [Soak procedure](BENCHMARK.md#continuous-playback-and-restart)

[iOS job 142253795669](https://github.com/defu2005/ACIT/actions/runs/46533648964/job/142253795669) at `2efb2c2` passed Simulator XCTest, including the pause/resume consumer check and the default-versus-software Core Image comparison at 1080p/30. Both renderer configurations verified output metadata and pixels. Both measured below 2 FPS. [Timing and scope](BENCHMARK.md#ios-avc-playback)

[iOS job 142252301049](https://github.com/defu2005/ACIT/actions/runs/46533217186/job/142252301049) at `7aa3877` passed Simulator XCTest and the unsigned arm64 build. The 15 FPS video fixture produced 24 ordered callbacks at a 30 FPS output target, with the expected red-to-blue transition and continuous timestamps. The source retained the same image between sample timestamps. The still-image test also verified identical bytes in successive fit and fill outputs with advancing timestamps. [Benchmark details](BENCHMARK.md#ios-avc-playback)

[Run 46531926964](https://github.com/defu2005/ACIT/actions/runs/46531926964) at `0c7c5ce` passed iOS Simulator and both Linux jobs. Android passed the standard API 35 and API 29 playback probes. The 16 KB guest reached instrumentation, but its low-memory killer terminated the separate frame consumer under guest memory pressure. The emulator log reports 2560 MB of guest RAM. The workflow now requests 4096 MB for this guest and records its memory before instrumentation. The 16384-byte page-size and shared-memory consumer gates still apply. [Android job](https://github.com/defu2005/ACIT/actions/runs/46531926964/job/142247799480) · [Logcat and emulator artifacts](https://github.com/defu2005/ACIT/actions/runs/46531926964/artifacts/15431754579)

[Run 46530021324](https://github.com/defu2005/ACIT/actions/runs/46530021324) at `7065ede` passed all four jobs. Android passed on API 29, API 35 and the API 35 16 KB guest, including native-size AVC, the scaled comparison and synthetic label progression through original and mirrored output. The standard API 35 run measured 29.82, 30.42 and 58.89 FPS for AVC at 720p/30, 1080p/30 and 1080p/60. The 65-second synthetic soak received 1951 callbacks and completed three restarts. On iOS Simulator, synthetic delivery measured 29.98, 29.98 and 59.93 FPS, while AVC measured 1.73, 1.22 and 1.60 FPS on the same profiles. [Android job](https://github.com/defu2005/ACIT/actions/runs/46530021324/job/142241174969) · [iOS job](https://github.com/defu2005/ACIT/actions/runs/46530021324/job/142241173839)

[Android at `7b363a8`](https://github.com/defu2005/ACIT/actions/runs/46528479215/job/142235792947) and [iOS at `fd787d1`](https://github.com/defu2005/ACIT/actions/runs/46529012577/job/142237621370) verified 60 callbacks at each of three AVC profiles. The tests checked dimensions, timestamps, sequence and red-to-blue pixel progression. Delivered FPS remained below target in both guest environments. [Numbers and scope](BENCHMARK.md#first-hosted-avc-results)

[Run 46526663162](https://github.com/defu2005/ACIT/actions/runs/46526663162) at `621d407` passed all four jobs. The API 35 NDK preview displayed 640×480 buffers on rear camera `10` and front camera `1`. PixelCopy returned center RGB `248,1,0` and `232,214,139` respectively. Rear NDK recording delivered a 933 ms sensor span, then decoded a 640×480, 1000 ms MP4 with center RGB `233,15,13`. The APK manifest verified the private debug consumer and its distinct process, plus the release variant's capture permission and debuggable boundaries. [Android job](https://github.com/defu2005/ACIT/actions/runs/46526663162/job/142229383435)

[Run 46525060266](https://github.com/defu2005/ACIT/actions/runs/46525060266) at `7bbfd4c` passed all four jobs. On the standard API 35 AVD, the independent Camera1 APK recorded a 640×480, 1500 ms MP4 with center RGB `248,1,0`. The NDK verified YUV and decoded a 320×240 JPEG on both facings. The rear JPEG was RGB `233,15,13` and the front JPEG was RGB `115,107,68`. Android delivered 1934 frames in 65.014 s and iOS Simulator delivered 1845 frames in 65.023 s. Each recorded one intermediate telemetry checkpoint and three successful restarts. [Android log](https://github.com/defu2005/ACIT/actions/runs/46525060266/job/142223771669) · [iOS log](https://github.com/defu2005/ACIT/actions/runs/46525060266/job/142223770982)

[Run 46523299629](https://github.com/defu2005/ACIT/actions/runs/46523299629) at `a931ba7` passed all four jobs. Locked-Bitmap JNI delivery and recovery after callback rejection passed on API 29, API 35 and the API 35 16 KB guest. The standard API 35 AVD measured both bitmap transfer paths at 720p and 1080p on the same runner. [Transfer and playback results](BENCHMARK.md#mobile-playback-diagnostics)

[Run 46522204418](https://github.com/defu2005/ACIT/actions/runs/46522204418) at `97af3cf` passed all four jobs. Android verified the Kotlin/C++ bridge with Linux `-Xcheck:jni` before emulator tests. API 29, API 35 and API 35 with 16 KB pages rejected malformed PNG and MP4 with the expected errors, then delivered valid media in a new session. Camera2 on the standard API 35 rear fixture recorded and decoded a 640×480 MP4 from camera `10`, with duration 1233 ms and center RGB `233,15,13`. [Android job](https://github.com/defu2005/ACIT/actions/runs/46522204418/job/142213683605)

[iOS job 142210365455](https://github.com/defu2005/ACIT/actions/runs/46521268639/job/142210365455) at `b0069b5` passed the Simulator EOF/loop test. It verified six red and six blue AVC frames, EOF with looping disabled, and a red first frame after looping with contiguous sequence and output time. The separate `iphoneos` build succeeded, then the workflow confirmed arm64 and the `IOS` Mach-O platform for the app, debug dylib and XCTest executable. It uploaded the unsigned archive, checksum and reports. [Device build artifact](https://github.com/defu2005/ACIT/actions/runs/46521268639/artifacts/15427128664)

[Android job 142207568899](https://github.com/defu2005/ACIT/actions/runs/46520480654/job/142207568899) at `198b2c6` passed on API 29, API 35 and the API 35 16 KB guest. A private debug service in a distinct PID read three strict H.264 frames via shared memory and returned RGBA center pixels, dimensions, sequence and presentation time. The activity instrumentation preserved 320×180/15, rotation, loop, mirror and crop through recreation, then started and stopped a new synthetic session. Both checks ran on all three guests.

[Run 46518686090](https://github.com/defu2005/ACIT/actions/runs/46518686090) at `1156332` passed all four jobs. The additional Android API 35 x86_64 guest reported a 16384-byte page size, then passed JNI, headless AVC and PNG playback, preview backpressure and activity instrumentation. On the standard API 35 video boot, the owned Camera2 client received `onDisconnected` on camera `10` and recovered red YUV and JPEG when reopened. Camera1 and CameraX also reported red center YUV and decoded JPEG pixels for the rear fixture. [Android job](https://github.com/defu2005/ACIT/actions/runs/46518686090/job/142201195447)

[iOS job 142197123045](https://github.com/defu2005/ACIT/actions/runs/46517547160/job/142197123045) at `c1201b9` verified the updated short soak. It delivered 240 frames over 8004.9 ms, completed three restarts, and recorded thermal state `0` at both boundaries with battery values unavailable on Simulator. Process CPU time was 909.3 ms and the reported peak RSS was 261177344 bytes at both observations. Physical-device battery drain and long-run stability remain open.

[Android job 142197123815](https://github.com/defu2005/ACIT/actions/runs/46517547160/job/142197123815) from the same run passed the backpressure regression on API 29 and 35. The ordered headless sink kept receiving frames while the blocked preview dropped four, then preview recovered. Camera2 resumed repeating capture, switched rear `10` → front `1` → rear `10`, and captured YUV and JPEG on the remaining rear camera after detecting a disabled front. The API 35 short soak delivered 226 callbacks in 8002.8 ms and logged status `0`, 100% charge and charging at both boundaries. Those battery readings were from the emulator.

[iOS job 142195960376](https://github.com/defu2005/ACIT/actions/runs/46517213809/job/142195960376) at `b0c02f7` passed `testHeadlessSinkContinuesWhenPreviewIsNotRead`. XCTest verified continuous headless sequence and media timestamps while the one-frame preview buffer dropped older images, then read the latest preview and its drop count.

[Run 46516077306](https://github.com/defu2005/ACIT/actions/runs/46516077306) at `da4cddf` passed all four jobs, including the host camera-lab evidence parser checks and the updated explicit camera ID probe on API 35. Camera ID `10` passed red YUV and decoded JPEG checks in the AVD. The iOS build includes the rear JPEG/MOV device test, which was skipped on Simulator. AOSP provider runtime and physical iOS camera capture remain pending.

[Android job 142188491949](https://github.com/defu2005/ACIT/actions/runs/46515114288/job/142188491949) at `3b914f6` passed both API 35 and API 29 playback checks. Both x86_64 AVDs verified synthetic and PNG pixels, sequential H.264 through EOF and rewind, rotated H.264 through the compatibility decoder, JNI timestamps and lifecycle, and resolution/rate switching in the activity. The minimum-version boot checked `ro.build.version.sdk=29` before instrumentation and saved `instrumentation-api29.txt`.

[Run 46513826646](https://github.com/defu2005/ACIT/actions/runs/46513826646) at `201fd81` passed all four jobs. Both the [iOS Simulator](https://github.com/defu2005/ACIT/actions/runs/46513826646/job/142183942835) and [Android API 35 AVD](https://github.com/defu2005/ACIT/actions/runs/46513826646/job/142183943682) verified PNG fit/fill at a headless consumer and applied a new output resolution and frame rate. The Android activity changed from 640×360/30 to 320×180/15 before stopping preview.

[Android job 142180582929](https://github.com/defu2005/ACIT/actions/runs/46512873399/job/142180582929) at `aba7fd3` passed the separate APK build, lint and packaging steps. The run verified debug signatures, 16 KB APK and ELF load alignment for both ABIs, and the libyuv notices in debug and unsigned release APKs.

[Run 46512060296](https://github.com/defu2005/ACIT/actions/runs/46512060296) at `240ef78` passed all four jobs. Android delivered 238 validated frames over 8.004 seconds and restarted three times after the soak. iOS delivered 241 frames over 8.002 seconds and also restarted three times. Android sequential AVC and the two-boot camera matrix passed in the same run.

[iOS job 142176746572](https://github.com/defu2005/ACIT/actions/runs/46511783395/job/142176746572) at `2556510` passed eight Simulator tests, including backend source routing and the 720p/30 continuous playback probe. Two physical-camera tests were skipped. Eight seconds delivered 226 frames, with 13.0 ms startup and three restart measurements of 8.7, 7.8 and 7.5 ms. This is short simulator coverage.

[Android job 142173886101](https://github.com/defu2005/ACIT/actions/runs/46510976470/job/142173886101) at `e4baae1` passed both AVD boots. The activity probe checked backend gating and preview playback. The two APKs were installed after the PNG boot. Camera ID `10` passed the explicit red YUV and JPEG probe, and the disabled front-facing probe reported it unavailable.

[Android job 141856561218](https://github.com/defu2005/ACIT/actions/runs/46421209839/job/141856561218) at `36e3481` built both Android ABIs and passed the first AVD boot probes. The strict MediaCodec/libyuv path delivered AVC to the headless sink. The red/blue fixture advanced by PTS, reached EOF and rewound to red. CameraX paused, resumed and decoded MP4 on both facings. The second boot could not find the standalone instrumentation package. The latest workflow installs the APKs and grants permission after each boot.

[iOS job 141853098210](https://github.com/defu2005/ACIT/actions/runs/46420202497/job/141853098210) at `f40d5cf` passed Simulator XCTest, including color, alpha and moving-marker checks on the direct synthetic path. See [benchmark results](BENCHMARK.md#after-direct-ios-synthetic-rendering).

[Android job 141848498945](https://github.com/defu2005/ACIT/actions/runs/46418860904/job/141848498945) at `3081190` passed the second AVD boot with a rear PNG fixture and front camera disabled. The independent Camera2 probe reported rear center YUV `81,90,237` and decoded JPEG center RGB `234,16,14`. Camera discovery reported no front-facing camera and listed only camera ID `10`.

[Android job 141844211387](https://github.com/defu2005/ACIT/actions/runs/46417613970/job/141844211387) at `fa565a4` passed Camera2 YUV plus JPEG and CameraX recording on both facings. The rear fixture decoded to center RGB `233,15,13` in both the 320×240 Camera2 JPEG and the 1,034 ms CameraX MP4. The front CameraX file also decoded successfully and recorded a duration of 953 ms.

[Run 46395161617](https://github.com/defu2005/ACIT/actions/runs/46395161617) at `08c31c5` passed all four jobs. The NDK back and front probes each delivered three YUV frames and reported native sequence 2 with advancing camera timestamps. The back red fixture reached the native callback with center YUV `80,90,237`. iOS Simulator passed four media tests, compiled the AVCaptureSession probe and skipped two physical-camera tests as intended.

[Run 46394220681](https://github.com/defu2005/ACIT/actions/runs/46394220681/job/141763995840) at `90435ca` passed Android API 35 instrumentation, including CameraX on both facings. Preview streamed, each YUV analysis probe read three 640×480 frames with advancing timestamps, and the still capture callback delivered JPEG. The rear report recorded 90° analysis rotation and a 1280×960 JPEG. The front report recorded 270° rotation and a 1920×1440 JPEG.

[Run 46393696384](https://github.com/defu2005/ACIT/actions/runs/46393696384/job/141762207451) at `3bbd69b` passed Android API 35 runtime. The independent Camera2 consumer received three frames per camera and the rear video fixture produced center YUV `80,90,237`. Both Camera1 facings produced NV21 callbacks, a JPEG and another preview frame after restart. The three ACIT app probes also passed. This run predates CameraX and the NDK probe.

[Run 46393237055](https://github.com/defu2005/ACIT/actions/runs/46393237055) at `b576e03` passed both Linux jobs. iOS Simulator passed all four XCTest cases, including AVC delivery, consumer error and restart. Android's API 35 x86_64 accelerated AVD reported PASS for JNI lifecycle, headless synthetic/PNG/AVC frames and the visible activity preview. The old status parser stopped the job before running the separate camera app.

[Run 46392741926](https://github.com/defu2005/ACIT/actions/runs/46392741926) at `7e58d39` booted the accelerated Android AVD and installed both ACIT APKs. The JNI, playback and activity probes each reported PASS. The CI gate failed before launching the independent camera consumer because the formatted instrumentation stream omits the terminal status code. The next workflow requests raw output and checks both the instrumentation code and evidence lines.

[Run 46390127342](https://github.com/defu2005/ACIT/actions/runs/46390127342) checked commit `829fdad62f22b8c39cbe9247b155868ac63b0fc6`. Both Linux jobs and iOS Simulator XCTest passed. The Android APK builds, lint, dependency reports and wrapper license check passed. The Android runtime step timed out before installation. The uploaded logs show the emulator could not find the AVD and `adb` was absent from PATH.

[Run 46389481662](https://github.com/defu2005/ACIT/actions/runs/46389481662) checked commit `ad2c53d0be9461bedc2ea8c2772eec9742c192de`. Linux Release and sanitizer jobs passed. Android could not find the hosted SDK command-line tools on PATH. The iOS application compiled, but the XCTest target could not resolve a header through the application module's bridging header. The workflow now finds the installed SDK tools and the XcodeGen project applies the C include path to both targets.

## Native host

The pinned libyuv static target built on Ubuntu 24.04 with GCC 13.3.0, both from the upstream CMake project and through the ACIT integration with a locally unpacked archive. The host CTest suite passed 2/2 after the build changes. Android ABI and sequential decode runtime verification use the hosted AVD.

The expanded FFmpeg integration compares 12 decoded MP4 frames in each of RGBA, BGRA, NV12, NV21 and I420 byte for byte at the downstream process. It also checks one PNG RGBA frame and rejects a truncated final frame for every layout. CTest passed 2/2 in Release and 2/2 in a clean GCC ASan/UBSan build on Ubuntu 24.04 WSL, using FFmpeg 7.0.2.

The multi-plane milestone passed both CTest cases in Release and GCC ASan/UBSan on Ubuntu 24.04 x86_64 with CMake 3.28.3, GCC 13.3.0 and FFmpeg 7.0.2. The native consumer verified all six format layouts, odd chroma dimensions, aliased chroma planes, row padding, and rejection of invalid plane counts, zero strides and truncated input. The legacy FFmpeg media test still verifies byte-for-byte RGBA delivery.

Environment: Linux x86_64, GCC 14.2.0, CMake 3.31.6, Python 3.12 and FFmpeg 7.1.5 Debian. The observations below were recorded before the initial commit and are retained as baseline evidence.

| ID | Result | Observed evidence |
| --- | --- | --- |
| H01 | PASS | Release native session test validates frame transforms, data/stride, drift-free timing, pause, resume, failure isolation and 100 restarts. |
| H02 | PASS | Downstream output matched all 12 decoded 96×64 MP4 frames and one 96×64 PNG frame byte for byte. Truncated frames were rejected. |
| H03 | PASS | Both host tests passed under ASan and UBSan. |
| H04 | PASS | Built the Android JNI bridge for Linux and called the Kotlin declarations compiled with Kotlin 2.1.20 on JDK 21. With `-Xcheck:jni`, verified the transform, borrowed bytes, rejection of heap, null and undersized buffers, rejection of null consumer and zero stride, pause/resume, sequence and propagation of callback exceptions. [Android runtime evidence](#hosted-verification) |

Decoded MP4 RGBA SHA-256 `0f1057b30c0ad8a7cbea2d8fd96e214951cd853737b6e5855fdecfcdbd76fccc`. Decoded PNG RGBA SHA-256 `a4baf174e9eb652f5b90402d643228f02e5168f352596aedeffbb167c11b4823`.

## Local mobile trial

This table records the earlier local trial. See hosted verification above for subsequent Android and iOS results.

| ID | Result | Observed evidence |
| --- | --- | --- |
| Android build | PASS | JDK 21.0.11, Gradle 8.11.1, AGP 8.9.2, SDK 35, NDK 27.2.12479018. App and instrumentation debug APKs and an unsigned release APK assembled. Android lint reported 0 errors and 10 warnings. AAPT2 verified CAMERA exists only in the debug manifest. |
| A01 JNI instrumentation | BLOCKED | APK compiled and its v2 signature verified. The software AVD restarted before completing boot or installing the app. |
| A02 Camera2 image fixture | BLOCKED | Emulator 37.3.10 advertises the image and video options and accepted the solid-red PNG argument. The guest system watchdog killed the system process before the instrumentation could run. |
| A03 app UI and local playback | BLOCKED | Compiled fixtures exercise synthetic, PNG and H.264 delivery plus Start/Stop in the activity. No usable Android target completed boot. |
| I01 iOS | BLOCKED | Swift source parsed and all XcodeGen source paths exist. No macOS, Xcode, simulator or signed device is available for compilation and runtime verification. |
| S01 AOSP provider | BLOCKED | No compatible AOSP/Cuttlefish test image or camera provider build. |
| P01 device benchmark | UNTESTED | [Host benchmark](BENCHMARK.md) is available. |

The AVD used image `system-images;android-35;default;x86_64` revision 2 and reported fingerprint `Android/sdk_phone64_x86_64/emu64x:15/AE3A.240806.019/12368160:userdebug/test-keys`. KVM was unavailable. In the TCG trial, `sys.boot_completed` never became 1. The guest logged `WATCHDOG KILLING SYSTEM PROCESS: Blocked in handler on main thread (main) for 65s` and restarted system_server. The next startup also ended in a system_server watchdog restart. ADB did not complete an app installation.

The core and media commands are in [BUILD.md](BUILD.md). See [Camera emulation](CAMERA_EMULATION.md) for optional AVD capture.

## APK hashes

The APKs from the local trial passed `zipalign -c -P 16 4`. All loadable segments in their arm64-v8a and x86_64 JNI libraries had ELF alignment `0x4000`. Both debug APK signatures verified. Later hosted builds passed runtime on the x86_64 16 KB guest. A physical arm64 16 KB device run remains pending. [Hosted verification](#hosted-verification)

| APK | SHA-256 |
| --- | --- |
| Debug app | `3306d134e2a99cd2f7415964822623d4886891540ded04003418a81f67cf6bd9` |
| Debug instrumentation | `e741aa9acc868ea7afc904f1ce55efbd5e3eee2f7af5a06131632d69ab676bba` |
| Unsigned release | `3d7c7c8227333aa1521d7567fdb6437ae41c0ee179019406ec34842bf71f453e` |
