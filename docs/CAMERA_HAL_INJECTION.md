# Camera HAL

The upstream Android [Virtual Camera service](https://android.googlesource.com/platform/frameworks/av/+/e2f098935447ca4945946de5cb69db843fe3f003/services/camera/virtualcamera/) is the current feasibility reference for a controlled AOSP target, with a Surface-based producer and separately registered camera. The project has no built HAL artifact. Verification needs a matching AOSP userdebug build, provider registration evidence, a test camera ID and an independent consumer capture. Public iOS camera APIs do not provide an equivalent HAL provider.

## Verify a registered lab camera

Use an authorized AOSP/Cuttlefish userdebug target with the provider, its fixture producer and a dedicated camera ID already configured. Install the ACIT standalone camera-test APK and its instrumentation APK, then grant the test package the standard CAMERA permission. Supply a solid red fixture to the lab camera. Run the independent check:

```sh
python3 tools/check_camera_lab.py --serial TEST_SERIAL --camera-id TEST_CAMERA_ID \
  --require-userdebug --evidence build/evidence/aosp-camera
```

The tool saves the device fingerprint, build type, ABI and camera ID. It verifies that the selected ID passed both YUV and decoded JPEG content checks, and keeps the instrumentation output. It also runs on the red-image AVD in CI to exercise the consumer path. A real HAL result still needs the corresponding provider build and registration evidence from the lab target.
