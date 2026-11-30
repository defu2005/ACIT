# Camera API test adapters

The separate Android `org.acit.cameratest` app opens a camera with Camera2, configures a YUV ImageReader preview stream and verifies data at the reader. The emulator supplies the camera. The test uses the Android API directly. Camera1, CameraX, NDK and iOS AVCaptureSession harnesses remain open. The app-owned media adapters implement a separate replaceable frame source and receiver contract.
