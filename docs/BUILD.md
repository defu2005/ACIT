# Build

## Linux host

Install a C++20 compiler, CMake 3.22+, Python 3 and FFmpeg. The FFmpeg build must provide the `testsrc2` filter, MPEG-4 Part 2 and PNG encoders, and raw RGBA output.

```sh
cmake -S . -B build/host -DCMAKE_BUILD_TYPE=Release
cmake --build build/host --parallel
ctest --test-dir build/host --output-on-failure
```

CMake reports when optional media-test tools are missing. A complete host verification run executes `session`, `camera_lab_evidence` and `media_delivery`.

## Android

The native playback bridge fetches the SHA-256-pinned libyuv archive during the first configure. CMake can also use a locally unpacked copy of the exact revision via `FETCHCONTENT_SOURCE_DIR_ACIT_LIBYUV`.

Install JDK 17 or later, Android SDK command-line tools, and the pinned packages:

```sh
sdkmanager 'platforms;android-35' 'platforms;android-36' 'build-tools;35.0.0' 'platform-tools' \
  'ndk;27.2.12479018' 'cmake;3.22.1'
export ANDROID_HOME=/path/to/Android/Sdk
./gradlew :android:app:assembleDebug :android:app:assembleDebugAndroidTest :android:app:lintDebug
./gradlew :android:camera-test:assembleDebug :android:camera-test:assembleDebugAndroidTest
```

Gradle is pinned to 8.11.1 with an official distribution checksum. The JVM needs a trusted CA store and access to Gradle, Google Maven and Maven Central. Existing Gradle 8.11.1 installations can invoke the same tasks directly. Output lives in `android/app/build/outputs/apk`. To verify the C++ JNI bridge against the Gradle-built Kotlin classes on a Linux JVM, set `JAVA_HOME` and run `tools/check_jni_linux.sh`.

## iOS

On macOS use Xcode 15.4+ with the iOS 17 SDK or higher and XcodeGen 2.44.1. Generate the local project, then compile the simulator target:

```sh
cd ios
xcodegen generate
xcodebuild -project ACIT.xcodeproj -scheme ACIT -sdk iphonesimulator \
  -configuration Debug CODE_SIGNING_ALLOWED=NO build
```

The hosted workflow also calls `xcodebuild build-for-testing` with the `iphoneos` SDK and the generic iOS destination. It checks arm64 and the iOS Mach-O platform for the app and XCTest executable, then saves the unsigned bundles with logs and SHA-256. Review the test report for the result of this build. For installation on a physical device, set the development team in Xcode or pass `DEVELOPMENT_TEAM` with a valid provisioning profile. [Xcode build-for-testing](https://developer.apple.com/library/archive/technotes/tn2339/_index.html) · [Runtime and build results](TEST_REPORT.md#hosted-verification)


## Continuous integration

GitHub Actions runs one Android job at a time per ref. New Android jobs join the queue alongside jobs already waiting, so intermediate verification commits can retain their own emulator evidence. [GitHub Actions concurrency queue](https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-workflow-concurrency#example-queueing-multiple-pending-runs)

The Android job also assembles an unsigned release APK. It saves APK SHA-256 checksums and verifies both debug APK signatures. The 16 KB ZIP check covers both playback packages and the camera-test debug APK. The ELF gate covers every packaged playback library and the owned camera-test library. The job checks both shipped ABIs, rejects a separate `libyuv.so` in the playback APKs and compares the packaged libyuv and Kotlin notices with the repository copies.

The packaging audit saves both playback manifests using `apkanalyzer`. It verifies the private consumer and its separate process in debug. The release package must be non-debuggable, with the debug service and camera/microphone permissions absent. CI also saves the release runtime graph and both instrumentation graphs, and fails on unresolved modules. [APK Analyzer](https://developer.android.com/tools/apkanalyzer)

After the Gradle build, a Linux JVM smoke test checks the actual Kotlin declarations against the C++ JNI implementation with `-Xcheck:jni`. It records the result in `linux-jni.txt` before the AVD runtime steps.

The verification workflow runs Linux Release and ASan/UBSan CTest, Android debug and instrumentation builds with lint, and iOS Simulator XCTest on macOS. With KVM, Android CI runs JNI, playback and activity instrumentation on API 29 and 35 and repeats those tests on a dedicated API 35 guest after checking that its page size is 16384 bytes. The standard API 35 boots run Camera1, Camera2, CameraX and NDK against the emulator camera in the separate `org.acit.cameratest` APK. The workflow records when KVM, the video fixture or the image fixture is unavailable. [Verification workflow](../.github/workflows/verification.yml) · [Runtime results](TEST_REPORT.md#hosted-verification)

Download each job's artifact from the [workflow runs](https://github.com/defu2005/ACIT/actions/workflows/verification.yml). Artifact names include the checked-out commit SHA. The Android job checks the Gradle Wrapper JAR and its license, and saves the app and test dependency reports. The iOS job verifies the XcodeGen archive digest and saves its license. These checks cover selected build tools. A full transitive release audit is tracked separately.

To run the same iOS XCTest scheme locally:

```sh
cd ios
xcodegen generate
xcrun simctl list devices available
xcodebuild test -project ACIT.xcodeproj -scheme ACIT \
  -destination 'platform=iOS Simulator,id=<simulator-udid>' \
  -parallel-testing-enabled NO CODE_SIGNING_ALLOWED=NO
```
