# Camera API test adapters

The separate Android `org.acit.cameratest` app opens a camera with Camera2, configures a YUV ImageReader preview stream and verifies data at the reader. It also opens the legacy Camera1 API against a foreground SurfaceView, receives NV21 callback buffers, captures a JPEG and confirms preview restarts. Camera1 reports monotonic callback arrival time because its callback does not carry sensor time. The emulator supplies the camera. CameraX, NDK and iOS AVCaptureSession harnesses remain open. The app-owned media adapters implement a separate replaceable frame source and receiver contract.

Pass `-e camera_api camera1` or `-e camera_api camera2` and `-e facing back` or `-e facing front` to the test package runner. `expect_red` applies to Camera2 when the emulator has loaded the red fixture. See the [verification workflow](../.github/workflows/verification.yml) for installation, permission and evidence collection.
