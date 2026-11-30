# Camera emulation

The synthetic provider produces changing color-bar frames inside ACIT. The Android Emulator can also supply camera data to the separate `org.acit.cameratest` app. Hosted API 35 tests verified rear video and an emulated front camera. The workflow also boots the dedicated AVD with a red PNG at the rear and the front camera disabled. The test checks rear YUV and JPEG pixels when image input is available, and checks that Camera2 cannot discover a front-facing camera. Disconnect and in-session interruption remain separate cases. See the [test report](TEST_REPORT.md).

`tools/launch_avd.py` starts a specified dedicated AVD with the installed emulator's official source arguments after checking their availability. For a red fixture:

```sh
ffmpeg -f lavfi -i color=red:s=640x480 -frames:v 1 -threads 1 red.png
python3 tools/launch_avd.py YOUR_AVD --image red.png --side back
adb -s SERIAL shell pm grant org.acit android.permission.CAMERA
adb -s SERIAL shell am instrument -w -e red_fixture_camera back org.acit.test/org.acit.FrameDeliveryInstrumentation
```

The test reads Y, U and V at the center of a Camera2 capture and checks a decoded JPEG. Choose `--video` for supported video inputs and a correspondingly red fixture. The launcher leaves ADB device selection and permission grants to the caller.
