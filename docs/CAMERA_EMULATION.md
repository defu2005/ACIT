# Camera emulation

The current synthetic provider operates in ACIT’s application process and produces changing color-bar frames. The native host also accepts deterministic FFmpeg fixtures. The Android Emulator camera surface and iOS Simulator camera-device behavior are separate targets. Scenario coverage for front/rear devices, disconnect, timeout and camera-session interruption remains pending. See the [test report](TEST_REPORT.md).

`tools/launch_avd.py` starts a specified dedicated AVD with the installed emulator's official source arguments after checking their availability. For a red fixture:

```sh
ffmpeg -f lavfi -i color=red:s=640x480 -frames:v 1 -threads 1 red.png
python3 tools/launch_avd.py YOUR_AVD --image red.png --side back
adb -s SERIAL shell pm grant org.acit android.permission.CAMERA
adb -s SERIAL shell am instrument -w -e red_fixture_camera back org.acit.test/org.acit.FrameDeliveryInstrumentation
```

The test reads Y, U and V at the center of a Camera2 YUV capture. Choose `--video` for supported video inputs and a correspondingly red fixture. The tool uses no ADB device selection or permission changes itself.
