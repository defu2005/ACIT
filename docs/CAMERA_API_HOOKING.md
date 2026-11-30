# Camera API test adapters

The separate Android `org.acit.cameratest` app opens a camera with Camera2, configures a YUV ImageReader preview stream and verifies data at the reader. The same session captures stills into a JPEG ImageReader. The probe decodes the JPEG and checks its dimensions, timestamp and center pixel. The app also opens Camera1 against a foreground SurfaceView, receives NV21 callbacks, captures a JPEG and confirms preview restarts. Camera1 reports callback arrival time. The emulator supplies the camera.

CameraX binds PreviewView, YUV ImageAnalysis and ImageCapture to the activity lifecycle. Instrumentation checks preview streaming, analysis pixels and timestamps, and the JPEG callback.

CameraX tests silent recording by rebinding preview and VideoCapture after the still/analysis checks. It waits for recorded data, pauses for 450 ms, observes Pause and Resume events, then waits for at least 400 ms of additional recorded data. The probe verifies finalization and decodes a frame from the temporary MP4. For the rear video fixture, the decoded center must be red. The test removes the MP4 after inspection. OS-driven camera interruptions and recovery are tracked separately.

The NDK probe selects a YUV stream through camera2ndk, receives native image planes from AImageReader and passes borrowed planes to the shared ACIT core. It checks camera timestamps and the core's independent media timestamps and sequence. It has no visible preview or recording output.

Pass `-e camera_api camera1`, `camera2`, `camerax` or `ndk` and `-e facing back` or `front`. `expect_red` applies to the Camera2 and NDK file-fixture checks. See the [verification workflow](../.github/workflows/verification.yml).

The iOS XCTest host can own an AVCaptureSession and verify its BGRA buffers at the shared native callback. This device test uses the public AVFoundation capture path. See the [device prerequisites](IOS.md).
