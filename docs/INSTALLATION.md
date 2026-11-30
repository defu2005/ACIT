# Installation and removal

Install the Android debug APK on a dedicated device or emulator:

```sh
adb -s SERIAL install -r android/app/build/outputs/apk/debug/app-debug.apk
adb -s SERIAL shell am start -n org.acit/.MainActivity
```

For instrumentation also install the test APK and run its test entry point:

```sh
adb -s SERIAL install -r android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s SERIAL shell am instrument -w -e playback_fixtures true -e activity_fixture true org.acit.test/org.acit.FrameDeliveryInstrumentation
```

Use `adb -s SERIAL uninstall org.acit.test` and `adb -s SERIAL uninstall org.acit` to remove the test packages. Close the dedicated AVD to stop a host camera fixture. For iOS, use the Run action in Xcode against a selected simulator or a provisioned test device.
