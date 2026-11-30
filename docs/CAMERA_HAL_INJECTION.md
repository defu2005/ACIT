# Camera HAL

The upstream Android [Virtual Camera service](https://android.googlesource.com/platform/frameworks/av/+/e2f098935447ca4945946de5cb69db843fe3f003/services/camera/virtualcamera/) is the current feasibility reference for a controlled AOSP target, with a Surface-based producer and separately registered camera. The project has no built HAL artifact. Verification needs a matching AOSP userdebug build, provider registration evidence, a test camera ID and an independent consumer capture. Public iOS camera APIs do not provide an equivalent HAL provider.

## Build the upstream provider in a lab image

Select a single AOSP manifest with an x86_64 Cuttlefish phone product and a release configuration that includes Virtual Camera. Start with the `aosp_cf_x86_64_only_phone` product and use the release configuration listed by that checkout. On platform/build revisions with the release flag, the product must resolve `RELEASE_PACKAGE_VIRTUAL_CAMERA` to `virtual_camera`. The handheld system configuration uses that same flag to enable access from Virtual Device Manager. [Cuttlefish build and host requirements](https://android.googlesource.com/device/google/cuttlefish/+/refs/tags/android-16.0.0_r4/) · [Product integration](https://android.googlesource.com/platform/build/+/31276401c0abdbb25000965d2849e5250c471e70/target/product/handheld_system.mk)

After selecting the lab product and release configuration with `lunch`, build `m virtual_camera virtual_camera_tests` and then build the complete image. Keep the pinned repo manifest, build command and log, and SHA-256 of the host package and images from that build. Verify the built system contains `/system/bin/virtual_camera` and its init configuration before booting the Cuttlefish image with its matching host package. [Soong modules](https://android.googlesource.com/platform/frameworks/av/+/e2f098935447ca4945946de5cb69db843fe3f003/services/camera/virtualcamera/Android.bp) · [Init configuration](https://android.googlesource.com/platform/frameworks/av/+/e2f098935447ca4945946de5cb69db843fe3f003/services/camera/virtualcamera/virtual_camera.hal.rc)

The revision above is the source reference. A Cuttlefish build that contains it has yet to be verified here.

## Verify a registered lab camera

Use an authorized AOSP/Cuttlefish userdebug target with the provider, its fixture producer and a dedicated camera ID already configured. Install the ACIT standalone camera-test APK and its instrumentation APK, then grant the test package the standard CAMERA permission. Supply a solid red fixture to the lab camera. Run the independent check:

```sh
python3 tools/check_camera_lab.py --serial TEST_SERIAL --camera-id TEST_CAMERA_ID \
  --require-aosp-provider --baseline-camera-id BASELINE_CAMERA_ID \
  --evidence build/evidence/aosp-camera
```

The tool checks for the upstream Binder provider `android.hardware.camera.provider.ICameraProvider/virtual/0` on userdebug and requires an exact ID under the virtual device namespace in the camera service dump. It records the target fingerprint, model, API level, ABI and selected IDs, then opens the fixture ID with Camera2 and checks the red YUV and decoded JPEG pixels. If a baseline ID is supplied, the tool verifies its registration under another provider and requires it to keep delivering YUV and JPEG after the virtual camera probe. Keep the manifest, image hashes and fixture registration log alongside these results. CI exercises the fixture consumer check on a red-image AVD. [Upstream dump format](https://android.googlesource.com/platform/frameworks/av/+/e2f098935447ca4945946de5cb69db843fe3f003/services/camera/libcameraservice/common/CameraProviderManager.cpp)
