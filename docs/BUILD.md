# Build

## Linux host

Install a C++20 compiler, CMake 3.22+, Python 3 and FFmpeg. The FFmpeg build must provide the `testsrc2` filter, MPEG-4 Part 2 and PNG encoders, and raw RGBA output.

```sh
cmake -S . -B build/host -DCMAKE_BUILD_TYPE=Release
cmake --build build/host --parallel
ctest --test-dir build/host --output-on-failure
```

CMake reports when optional media-test tools are missing. A complete host verification run executes both `session` and `media_delivery`.

## Android

The native playback bridge fetches the SHA-256-pinned libyuv archive during the first configure. CMake can also use a locally unpacked copy of the exact revision via `FETCHCONTENT_SOURCE_DIR_ACIT_LIBYUV`.

Install JDK 17 or later, Android SDK command-line tools, and the pinned packages:

```sh
sdkmanager 'platforms;android-35' 'build-tools;35.0.0' 'platform-tools' \
  'ndk;27.2.12479018' 'cmake;3.22.1'
export ANDROID_HOME=/path/to/Android/Sdk
./gradlew :android:app:assembleDebug :android:app:assembleDebugAndroidTest :android:app:lintDebug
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

For a physical device set the development team in Xcode or pass `DEVELOPMENT_TEAM` with a valid provisioning profile. Physical-device builds and signing remain unverified.


## Continuous integration

The Android job also assembles an unsigned release APK. It verifies both signed debug APKs, checks APK alignment at 16 KB and checks the load segments of the app and test-harness libraries for both shipped ABIs. It compares packaged libyuv notices with the repository copies. The alignment check validates packaging. A 16 KB Android runtime remains a separate test.

The [verification workflow](../.github/workflows/verification.yml) runs Linux Release and ASan/UBSan builds with both CTest cases, Android debug and instrumentation APK builds with lint, and iOS Simulator XCTest on macOS. With KVM, Android CI runs JNI, playback and activity instrumentation and installs the separate `org.acit.cameratest` consumer to read Camera2 frames from front and rear cameras. When the emulator advertises video input, the rear Camera2 test requires the red fixture to reach its YUV reader. The workflow records when KVM or the video option is unavailable.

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
