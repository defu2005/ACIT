# Camera API test adapters

The separate Android `org.acit.cameratest` app opens a camera with Camera2, configures a YUV ImageReader preview stream and verifies data at the reader. It also opens Camera1 against a foreground SurfaceView, receives NV21 callbacks, captures a JPEG and confirms preview restarts. Camera1 reports callback arrival time. The emulator supplies the camera. NDK and iOS AVCaptureSession harnesses remain open.

CameraX binds PreviewView, YUV ImageAnalysis and ImageCapture to the activity lifecycle. Instrumentation checks preview streaming, analysis pixels and timestamps, and the JPEG callback. Pass `-e camera_api camera1`, `-e camera_api camera2` or `-e camera_api camerax` and `-e facing back` or `-e facing front`. `expect_red` applies to the Camera2 file fixture. See the [verification workflow](../.github/workflows/verification.yml).
