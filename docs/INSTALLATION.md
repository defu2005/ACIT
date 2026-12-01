# Installation and removal

Install the Android debug APK on a dedicated device or emulator:

```sh
adb -s SERIAL install -r android/app/build/outputs/apk/debug/app-debug.apk
adb -s SERIAL shell am start -n org.acit/.MainActivity
```

For instrumentation also install the test APK and run its test entry point:

```sh
adb -s SERIAL install -r -t android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s SERIAL shell am instrument -w -e playback_fixtures true -e activity_fixture true org.acit.test/org.acit.FrameDeliveryInstrumentation
```

To reproduce the cross-APK frame delivery test, also install the camera-test debug APK. Build or obtain both debug APKs with the same signing certificate. The playback instrumentation checks the receiver's PID and UID, decoded pixels and presentation time.

```sh
adb -s SERIAL install -r -t android/camera-test/build/outputs/apk/debug/camera-test-debug.apk
adb -s SERIAL shell am instrument -w -r -e playback_fixtures true -e independent_consumer true \
  org.acit.test/org.acit.FrameDeliveryInstrumentation
```

Use `adb -s SERIAL uninstall org.acit.test` and `adb -s SERIAL uninstall org.acit` to remove the test packages. Close the dedicated AVD to stop a host camera fixture. For iOS, use the Run action in Xcode against a selected simulator or a provisioned test device.

For the standalone Android camera consumer, install both camera-test APKs on the authorized target and grant the app its standard camera permission.

Unlock a physical test device before running Camera1 capture or recording, CameraX, or the NDK display preview. These probes need the test activity's visible surface. A locked screen can leave Camera2 and NDK buffer capture working while a foreground preview stalls.

```sh
adb -s SERIAL install -r -t android/camera-test/build/outputs/apk/debug/camera-test-debug.apk
adb -s SERIAL install -r -t android/camera-test/build/outputs/apk/androidTest/debug/camera-test-debug-androidTest.apk
adb -s SERIAL shell pm grant org.acit.cameratest android.permission.CAMERA
adb -s SERIAL shell am instrument -w -r -e camera_api camera2 -e facing back \
  org.acit.cameratest.test/org.acit.cameratest.CameraInstrumentation
```

The package IDs for removing the standalone consumer are `org.acit.cameratest.test` and `org.acit.cameratest`. [Camera test modes](CAMERA_API_HOOKING.md)
